package com.example.buyorbye.data.alerts

import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.WishReadAccessPolicy
import com.example.buyorbye.data.feed.read.WishReadDocument
import com.example.buyorbye.data.feed.read.WishReadGateway
import com.example.buyorbye.data.feed.read.WishReadMapper
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal data class AlertReceipt(val id: String, val recipient: String, val createdAt: Long, val isRead: Boolean)
internal data class AlertBody(
    val type: String, val actorId: String, val nickname: String?, val wishId: String?,
    val message: String?, val choice: String?, val status: String?, val rating: Double?, val review: String?,
)
internal data class InboxAlert(val receipt: AlertReceipt, val body: AlertBody?, val accessibleWishId: String? = null)

internal fun decodeAlert(uid: String, id: String, f: Map<String, Any?>): InboxAlert {
    require(validAlertPathId(id) && f["alertId"] == id && f["targetUserId"] == uid)
    val time = f["createdAt"] as? Long ?: error("Invalid alert time")
    require(time >= 0)
    val receipt = AlertReceipt(id, uid, time, f["isRead"] as? Boolean ?: error("Missing read state"))
    val type = f["type"] as? String
    val wishId = (f["wishId"] as? String)?.takeIf(::validAlertPathId)
    val actor = f["actorId"] as? String
    val body = if ((type == "RESULT" || (type == "VOTE" && wishId != null)) &&
        validAlertPathId(actor) && actor != uid) {
        AlertBody(type, requireNotNull(actor), f["actorNickname"] as? String, wishId,
            f["message"] as? String, f["voterChoice"] as? String, f["resultStatus"] as? String,
            (f["satisfactionRating"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it in 0.0..5.0 },
            f["purchaseReview"] as? String)
    } else if (type == "ENDING" && actor == "" && wishId != null && f["message"] is String) {
        AlertBody(type, "", null, wishId, f["message"] as String, null, null, null, null)
    } else null
    return InboxAlert(receipt, body)
}

internal sealed interface InboxState {
    data object Loading : InboxState
    data object Error : InboxState
    data class Content(val alerts: List<InboxAlert>) : InboxState
}

private sealed interface Change {
    data class Inbox(val snapshot: ReadSnapshot<List<InboxAlert>>?) : Change
    data class Parent(val id: String, val token: Any, val doc: WishReadDocument?) : Change
    data class Relations(val token: Any, val access: Set<String>?) : Change
}

private fun <T> ReadSnapshot<T>.confirmed() = value.takeUnless { fromCache || hasPendingWrites }

internal class AlertReadRepository(
    private val alerts: (String) -> Flow<ReadSnapshot<List<InboxAlert>>>,
    private val wishes: WishReadGateway,
) {
    fun observe(uid: String): Flow<InboxState> = flow {
        if (!validAlertPathId(uid) || wishes.authenticatedUserId != uid) {
            emit(InboxState.Error)
            return@flow
        }
        emit(InboxState.Loading)
        coroutineScope {
            val changes = Channel<Change>()
            launch {
                alerts(uid).map { Change.Inbox(it) }.catch { emit(Change.Inbox(null)) }
                    .collect { changes.send(it) }
            }
            val listeners = mutableMapOf<String, Pair<Any, Job>>()
            val parents = mutableMapOf<String, Wish>()
            var relationJob: Job? = null
            var relationToken: Any? = null
            var access: Set<String>? = null
            var inbox: List<InboxAlert>? = null
            var failed = false
            for (change in changes) {
                if (wishes.authenticatedUserId != uid) {
                    coroutineContext.cancelChildren()
                    emit(InboxState.Error)
                    return@coroutineScope
                }
                when (change) {
                    is Change.Inbox -> {
                        val rows = change.snapshot?.confirmed()
                        failed = change.snapshot == null || rows?.any { it.receipt.recipient != uid } == true
                        inbox = rows?.takeUnless { failed }?.sortedWith(
                            compareByDescending<InboxAlert> { it.receipt.createdAt }.thenByDescending { it.receipt.id })
                        // Local isRead writes briefly invalidate the query. Keep live access listeners
                        // until a confirmed inbox changes membership, while hiding all unconfirmed rows.
                        val ids = if (rows == null && !failed) listeners.keys.toSet()
                            else inbox.orEmpty().mapNotNull { it.body?.wishId }.toSet()
                        for (id in listeners.keys - ids) {
                            listeners.remove(id)?.second?.cancel()
                            parents.remove(id)
                        }
                        for (id in ids - listeners.keys) {
                            val token = Any()
                            listeners[id] = token to launch {
                                wishes.observeWishById(id).map { snap ->
                                    Change.Parent(id, token, snap.confirmed()?.takeUnless { it.hasPendingWrites })
                                }.catch { emit(Change.Parent(id, token, null)) }.collect { changes.send(it) }
                            }
                        }
                        if (ids.isEmpty()) {
                            relationJob?.cancel()
                            relationJob = null
                            relationToken = null
                            access = null
                        } else if (relationJob == null) {
                            val token = Any()
                            relationToken = token
                            relationJob = launch {
                                wishes.observeFollowingIds(uid).map { snapshot ->
                                    Change.Relations(token, snapshot.confirmed())
                                }.catch { emit(Change.Relations(token, null)) }.collect { changes.send(it) }
                            }
                        }
                    }
                    is Change.Parent -> {
                        if (listeners[change.id]?.first !== change.token) continue
                        val wish = change.doc?.takeIf { it.documentId == change.id }
                            ?.let { WishReadMapper.map(it, uid, null)?.wish }
                        if (wish == null) parents.remove(change.id) else parents[change.id] = wish
                    }
                    is Change.Relations -> {
                        if (relationToken !== change.token) continue
                        access = change.access
                    }
                }
                val current = inbox
                emit(when {
                    failed || wishes.authenticatedUserId != uid -> InboxState.Error
                    current == null -> InboxState.Loading
                    else -> InboxState.Content(current.map { alert ->
                        val body = alert.body
                        val target = body?.takeIf { canOpen(uid, it, parents[it.wishId], access) }?.wishId
                        alert.copy(body = body?.takeIf { it.type == "RESULT" || target != null },
                            accessibleWishId = target)
                    })
                })
            }
        }
    }.distinctUntilChanged()

    private fun canOpen(uid: String, body: AlertBody, wish: Wish?, access: Set<String>?): Boolean {
        if (wish == null || access == null) return false
        val expectedOwner = if (body.type == "RESULT") body.actorId else uid
        return wish.authorUserId == expectedOwner && WishReadAccessPolicy.canRead(
            wish.scope, wish.authorUserId, uid, access, wish.id)
    }
}
