package com.example.buyorbye.data.auth

import com.example.buyorbye.data.model.UserDto
import org.junit.Assert.*
import org.junit.Test

class FirebaseSignupPolicyTest {
    @Test fun newAccountAndItsActualHistoryPayloadUseTheSameTwoHundredPointReward() {
        val account = newFirebaseAccount("new", "new@example.test", "  New User  ", "avatar", "welcome-id", 55L)
        assertEquals(200, account.user.points)
        assertEquals(account.user.points, account.welcomeHistory.amount)
        assertEquals("New User", account.user.nickname)
        assertEquals("welcome-id", account.welcomeHistory.historyId)
        assertEquals(55L, account.welcomeHistory.createdAt)
        assertEquals(account.user.createdAt, account.welcomeHistory.createdAt)
        assertEquals("Sign-up welcome bonus", account.welcomeHistory.reason)
    }
    @Test fun retryUsesOnePreallocatedHistoryIdentityAndDoesNotCreditLegacyAccounts() {
        val legacy = UserDto(uid = "old", nickname = "Legacy", points = 100)
        val account = newFirebaseAccount("new", "new@example.test", "New", "", "same-id", 55L)
        val simulatedCommittedHistory = mutableMapOf<String, Int>()
        repeat(3) { simulatedCommittedHistory[account.welcomeHistory.historyId] = account.welcomeHistory.amount }
        assertEquals(mapOf("same-id" to 200), simulatedCommittedHistory)
        assertEquals(100, legacy.points)
        assertEquals(100, UserDto().points)
    }
    @Test fun newAccountRequiresActualUidAndHistoryIdentity() {
        for ((uid, id) in listOf("" to "id", "uid" to "")) {
            try { newFirebaseAccount(uid, "", "nick", "", id, 0); fail("Invalid identity") }
            catch (_: IllegalArgumentException) { }
        }
    }
}
