package com.example.buyorbye.data.feed

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Storage protocol fake only: the production operation supplies all business decisions. */
internal class FakeParticipationStore : ParticipationStore {
    override var authenticatedUserId: String? = "viewer"
    val docs = linkedMapOf<String, Map<String, Any?>>()
    val traces = mutableListOf<List<String>>()
    val revision = MutableStateFlow(0)
    var queryFailure = false
    var replayNext = false
    var failCommit = false
    var loseAcknowledgement = false
    var queryBarrier: CompletableDeferred<Unit>? = null
    private val arrivals = AtomicInteger()
    private val ids = AtomicInteger()
    private val mutex = Mutex()
    override fun newId(collectionPath: String) = "generated-${ids.incrementAndGet()}"
    override suspend fun hasCommentBy(wishId: String, userId: String): Boolean {
        check(!queryFailure) { "Legacy query failed" }
        val exists = docs.any { (p, d) -> p.startsWith("wishes/$wishId/comments/") && d["authorId"] == userId }
        queryBarrier?.let { gate -> if (arrivals.incrementAndGet()==2) gate.complete(Unit); gate.await() }
        return exists
    }
    override suspend fun <T> transaction(action: (ParticipationTransaction) -> T): T = mutex.withLock {
        fun attempt(commit: Boolean): T {
            val working = docs.toMutableMap()
            val trace = mutableListOf<String>()
            var writing = false
            val tx = object : ParticipationTransaction {
                override fun get(path: String): Map<String, Any?>? {
                    check(!writing) { "Read after write: $path" };trace += "get:$path";return working[path]?.toMap()
                }
                override fun set(path: String, fields: Map<String, Any?>) { writing=true;trace += "set:$path";working[path]=fields.toMap() }
                override fun update(path: String, fields: Map<String, Any?>) { writing=true;trace += "update:$path";working[path]=checkNotNull(working[path])+fields }
                override fun increment(path: String, field: String, amount: Long) {
                    writing=true;trace += "increment:$path:$field"
                    val d=checkNotNull(working[path]);working[path]=d+(field to ((d[field] as? Number)?.toLong().orZero()+amount))
                }
                override fun delete(path: String) { writing=true;trace += "delete:$path";working.remove(path) }
            }
            try {
                val result=action(tx)
                if (commit) {
                    check(!failCommit) { "Commit rejected by fake" }
                    docs.clear();docs.putAll(working);revision.value++
                    if (loseAcknowledgement) { loseAcknowledgement=false;error("Commit acknowledgement lost") }
                }
                return result
            } finally { traces += trace.toList() }
        }
        if (replayNext) { replayNext=false;attempt(false) }
        attempt(true)
    }
    fun seed() {
        for (id in listOf("viewer","owner","second")) docs["users/$id"]=mapOf("uid" to id,"nickname" to id,"points" to 200,"followingIds" to listOf("owner"))
        for (id in listOf("wish","other")) docs["wishes/$id"]=mapOf("authorId" to "owner","title" to "Product","price" to 100L,
            "createdAt" to 1L,"visibility" to "ALL","status" to "VOTING","deadlineMillis" to 0L,
            "buyCount" to 3,"byeCount" to 2,"commentCount" to 0,"aiSummaryUpdatedAt" to 42L)
    }
    fun points(uid: String="viewer")=(docs["users/$uid"]!!["points"] as Number).toInt()
    fun history(uid: String="viewer")=docs.filterKeys { it.startsWith("users/$uid/pointHistory/") }.values.toList()
    fun comments(wish: String="wish")=docs.filterKeys { it.startsWith("wishes/$wish/comments/") }
    fun legacyComment(id: String="legacy") {
        docs["wishes/wish/comments/$id"]=mapOf("commentId" to id,"wishId" to "wish","authorId" to "viewer","content" to "Legacy","voteChoice" to "BUY","createdAt" to 1L)
        docs["wishes/wish"]=docs["wishes/wish"]!!+("commentCount" to comments().size)
    }
}
private fun Long?.orZero()=this ?: 0L
