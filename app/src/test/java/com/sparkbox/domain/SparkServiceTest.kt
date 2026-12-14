package com.sparkbox.domain

import com.sparkbox.data.Account
import com.sparkbox.data.Binding
import com.sparkbox.data.SendLog
import com.sparkbox.security.AccountCipher
import com.sparkbox.webview.DouyinDomScript.Conversation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

class SparkServiceTest {

    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
    private val cipher = AccountCipher({ key }, persistent = true)
    private val now = 1_766_000_000_000L

    private fun account(slot: Int, id: Long): Account = Account(
        id = id,
        slot = slot,
        nickname = "账号" + slot,
        cookieCipher = cipher.encryptCookie("sessionid=ok" + slot, slot),
        lastLoginAt = now
    )

    private fun binding(): Binding = Binding(
        id = 1,
        accountAId = 1,
        accountBId = 2,
        conversationIdA = "c-b",
        conversationIdB = "c-a",
        targetNameA = "B 小号",
        targetNameB = "A 小号",
        enabled = true,
        createdAt = now
    )

    private fun store(): FakeStore = FakeStore(
        mutableListOf(account(0, 1), account(1, 2)),
        binding()
    )

    private fun service(store: FakeStore, gateway: FakeGateway): SparkService = SparkService(
        store = store,
        gateway = gateway,
        cipher = cipher,
        clock = { now },
        random = { 0.0 },
        sleeper = {}
    )

    @Test
    fun sendsBothDirectionsOnce() = runTest {
        val store = store()
        val gateway = FakeGateway()
        val result = service(store, gateway).runManual(store.binding!!, listOf("早安"), now)

        assertEquals(2, result.size)
        assertEquals("SUCCESS", result[0].status)
        assertEquals("SUCCESS", result[1].status)
        assertEquals("c-b", gateway.sendCalls[0].first)
        assertEquals("c-a", gateway.sendCalls[1].first)
        assertEquals(2, store.logs.size)
        assertEquals(2, gateway.clearCount)
    }

    @Test
    fun successSameDayIsNotSentAgain() = runTest {
        val store = store()
        val gateway = FakeGateway()
        val svc = service(store, gateway)

        svc.runManual(store.binding!!, listOf("早安"), now)
        val second = svc.runManual(store.binding!!, listOf("早安"), now)

        assertEquals(2, gateway.sendCalls.size)
        assertEquals(2, second.size)
        assertTrue(second.all { it.status == "SKIPPED" })
    }

    @Test
    fun pendingSameDayIsNotSentAgain() = runTest {
        val store = store()
        val gateway = FakeGateway().apply { sendStatus = SendStatus.PENDING }
        val svc = service(store, gateway)

        val first = svc.runManual(store.binding!!, listOf("早安"), now)
        assertEquals(2, first.size)
        assertTrue(first.all { it.status == "PENDING" })

        val second = svc.runManual(store.binding!!, listOf("早安"), now)
        assertEquals(2, gateway.sendCalls.size)
        assertTrue(second.all { it.status == "SKIPPED" })
    }

    @Test
    fun needLoginStopsBothDirections() = runTest {
        val store = store()
        val gateway = FakeGateway().apply {
            chatState = ChatPageState(loggedIn = false, chatReady = false, loginHint = "请先登录")
        }
        val result = service(store, gateway).runManual(store.binding!!, listOf("早安"), now)

        assertEquals(1, result.size)
        assertEquals("NEED_LOGIN", result[0].status)
        assertTrue(gateway.sendCalls.isEmpty())
    }

    @Test
    fun identityMismatchFailsWithoutSending() = runTest {
        val store = store()
        val gateway = FakeGateway().apply {
            selectOverride = SelectOutcome(matchedId = "other", matchedTitle = "B 小号")
        }
        val result = service(store, gateway).runManual(store.binding!!, listOf("早安"), now)

        assertEquals(2, result.size)
        assertTrue(result.all { it.status == "FAILED" })
        assertTrue(gateway.sendCalls.isEmpty())
    }

    @Test
    fun limitStopsRemainingDirection() = runTest {
        val store = store()
        val gateway = FakeGateway().apply { sendStatus = SendStatus.LIMIT }
        val result = service(store, gateway).runManual(store.binding!!, listOf("早安"), now)

        assertEquals(1, result.size)
        assertEquals("LIMIT", result[0].status)
        assertEquals(1, gateway.sendCalls.size)
    }

    @Test
    fun staleIdFallsBackToUniqueTitle() = runTest {
        val store = store()
        val gateway = FakeGateway()
        val bind = store.binding!!.copy(conversationIdA = "c-old")
        val result = service(store, gateway).runManual(bind, listOf("早安"), now)

        assertEquals(2, result.size)
        assertEquals("c-b", gateway.sendCalls[0].first)
    }

    @Test
    fun invalidCookieStopsBeforeSending() = runTest {
        val store = FakeStore(
            mutableListOf(
                account(0, 1).copy(cookieCipher = cipher.encryptCookie("ttwid=only", 0)),
                account(1, 2)
            ),
            binding()
        )
        val gateway = FakeGateway()
        val result = service(store, gateway).runManual(store.binding!!, listOf("早安"), now)

        assertEquals(1, result.size)
        assertEquals("NEED_LOGIN", result[0].status)
        assertTrue(gateway.sendCalls.isEmpty())
    }

    private class FakeStore(
        private val accountList: MutableList<Account>,
        var binding: Binding?
    ) : SparkStore {
        val logs = mutableListOf<SendLog>()

        override suspend fun accounts(): List<Account> = accountList.toList()

        override suspend fun activeBinding(): Binding? = binding

        var friendList: MutableList<com.sparkbox.data.Friend> = mutableListOf()
        var settings: MutableMap<String, String> = mutableMapOf()

        override suspend fun friends(): List<com.sparkbox.data.Friend> = friendList.toList()

        override suspend fun logsForDay(day: String): List<SendLog> =
            logs.filter { it.day == day }

        override suspend fun insertLog(log: SendLog): Long {
            logs += log
            return logs.size.toLong()
        }

        override suspend fun setting(key: String): String? = settings[key]

        override suspend fun saveAccountLogin(
            accountId: Long,
            slot: Int,
            cookieCipher: ByteArray,
            storageCipher: ByteArray?,
            at: Long
        ) {
            val index = accountList.indexOfFirst { it.slot == slot }
            if (index >= 0) {
                accountList[index] = accountList[index].copy(
                    cookieCipher = cookieCipher,
                    storageCipher = storageCipher ?: accountList[index].storageCipher,
                    lastLoginAt = at
                )
            }
        }

        override suspend fun markAccountChecked(accountId: Long, checkedAt: Long, status: Int) {
            val index = accountList.indexOfFirst { it.id == accountId }
            if (index >= 0) {
                accountList[index] = accountList[index].copy(lastCheckedAt = checkedAt, status = status)
            }
        }
    }

    // —— 单方面好友模式 ——

    private fun friend(id: Long, accountId: Long, conversationId: String, name: String) =
        com.sparkbox.data.Friend(
            id = id,
            accountId = accountId,
            conversationId = conversationId,
            name = name,
            enabled = true,
            createdAt = now
        )

    @Test
    fun friendModeSendsOnlyToConfiguredFriends() = runTest {
        val store = store()
        store.friendList = mutableListOf(friend(1, 1, "c-b", "B 小号"))
        val gateway = FakeGateway()
        val binding = store.binding!!

        val result = service(store, gateway).runManual(binding, listOf("早安"), now)

        assertEquals(1, result.size)
        assertEquals(SparkService.DIR_FRIEND, result[0].direction)
        assertEquals("c-b", result[0].targetName)
        assertEquals(SendStatus.SUCCESS.name, result[0].status)
        assertEquals(listOf("c-b"), gateway.sendCalls.map { it.first })
    }

    @Test
    fun friendModeSupportsMultipleFriendsOnSameAccount() = runTest {
        val store = store()
        store.friendList = mutableListOf(
            friend(1, 1, "c-b", "B 小号"),
            friend(2, 1, "c-c", "C 好友")
        )
        val gateway = FakeGateway()
        gateway.conversations = gateway.conversations + Conversation("c-c", "C 好友", "")

        val result = service(store, gateway).runManual(store.binding!!, listOf("早安"), now)

        assertEquals(2, result.size)
        assertEquals(setOf("c-b", "c-c"), gateway.sendCalls.map { it.first }.toSet())
    }

    @Test
    fun friendModeSkipsDisabledFriends() = runTest {
        val store = store()
        store.friendList = mutableListOf(
            friend(1, 1, "c-b", "B 小号"),
            friend(2, 1, "c-c", "C 好友").copy(enabled = false)
        )
        val gateway = FakeGateway()
        gateway.conversations = gateway.conversations + Conversation("c-c", "C 好友", "")

        service(store, gateway).runManual(store.binding!!, listOf("早安"), now)

        assertEquals(listOf("c-b"), gateway.sendCalls.map { it.first })
    }

    @Test
    fun friendModeRespectsGlobalSwitch() = runTest {
        val store = store()
        store.friendList = mutableListOf(friend(1, 1, "c-b", "B 小号"))
        store.settings[SparkService.KEY_FRIEND_ENABLED] = "false"
        val gateway = FakeGateway()

        val result = service(store, gateway).runManual(store.binding!!, listOf("早安"), now)

        assertTrue(result.isEmpty())
        assertTrue(gateway.sendCalls.isEmpty())
    }

    @Test
    fun friendModeOnlyOneSideConfiguredStillSends() = runTest {
        // 只登录、只配置 A 的好友：这正是「单方面续火花」。
        val store = store()
        store.friendList = mutableListOf(friend(1, 1, "c-b", "B 小号"))
        val gateway = FakeGateway()

        val result = service(store, gateway).runManual(store.binding!!, listOf("早安"), now)

        assertEquals(1, result.size)
        assertEquals("c-b", gateway.sendCalls.single().first)
    }

    @Test
    fun friendModeDoesNotDoubleCountSameDay() = runTest {
        val store = store()
        store.friendList = mutableListOf(friend(1, 1, "c-b", "B 小号"))
        val gateway = FakeGateway()
        val svc = service(store, gateway)

        svc.runManual(store.binding!!, listOf("早安"), now)
        val second = svc.runManual(store.binding!!, listOf("早安"), now)

        assertEquals(1, gateway.sendCalls.size)
        assertTrue(second.isNotEmpty())
        assertEquals(SparkService.STATUS_SKIPPED, second[0].status)
    }

    private class FakeGateway : SessionGateway {
        var chatState = ChatPageState(loggedIn = true, chatReady = true)
        var conversations = listOf(
            Conversation("c-b", "B 小号", ""),
            Conversation("c-a", "A 小号", "")
        )
        var selectOverride: SelectOutcome? = null
        var sendStatus = SendStatus.SUCCESS
        val sendCalls = mutableListOf<Pair<String, String>>()
        var clearCount = 0

        override suspend fun clearSession() {
            clearCount++
        }

        override suspend fun injectCookies(cookies: List<Pair<String, String>>) = Unit

        override suspend fun loadChatPage(): ChatPageState = chatState

        override suspend fun listConversations(): List<Conversation> = conversations

        override suspend fun selectConversation(conversationId: String): SelectOutcome {
            selectOverride?.let { return it }
            val found = conversations.firstOrNull { it.id == conversationId }
            return if (found == null) SelectOutcome(null, null) else SelectOutcome(found.id, found.name)
        }

        override suspend fun sendMessage(conversationId: String, text: String): SendOutcome {
            sendCalls += conversationId to text
            return SendOutcome(sendStatus, "echo=" + (sendStatus == SendStatus.SUCCESS))
        }

        override suspend fun captureCookies(): List<Pair<String, String>> =
            listOf("sessionid" to "rotated")
    }
}
