package com.sparkbox.domain

import android.content.Context
import com.sparkbox.data.Account
import com.sparkbox.data.Binding
import com.sparkbox.data.SendLog
import com.sparkbox.security.AccountCipher
import com.sparkbox.security.KeystoreKeys
import com.sparkbox.webview.CookieCodec
import com.sparkbox.webview.DouyinDomScript
import com.sparkbox.webview.LoginFlow
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 双边发送编排：A→B、B→A 各至多一次，当天成功/待定即阻断，失败按最小间隔决定补发。
 *
 * 调度、通知与 UI 都只调用 runManual / runScheduled，不直接碰 WebView。
 */
class SparkService(
    private val store: SparkStore,
    private val gateway: SessionGateway,
    private val cipher: AccountCipher,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val random: () -> Double = { Math.random() },
    private val sleeper: suspend (Long) -> Unit = { delay(it) }
) {

    /** 用户手动触发：立即执行，不加随机等待。 */
    suspend fun runManual(binding: Binding, templates: List<String>, now: Long): List<SendLog> =
        runOnce(binding, templates, now, randomDelay = false)

    /** 定时任务触发：按设置加随机等待，降低风控命中。 */
    suspend fun runScheduled(binding: Binding, templates: List<String>, now: Long): List<SendLog> =
        runOnce(binding, templates, now, randomDelay = true)

    /** 只读检查两个账号的登录态，不发消息。 */
    suspend fun checkLogin(now: Long): List<LoginCheck> {
        val results = mutableListOf<LoginCheck>()
        for (account in store.accounts().sortedBy { it.slot }) {
            val cookies = decryptCookies(account)
            if (cookies == null || !LoginFlow.hasLoginCookie(cookies)) {
                store.markAccountChecked(account.id, now, ACCOUNT_STATUS_NEED_LOGIN)
                results += LoginCheck(account.slot, ChatPageState(false, false, "Cookie 缺失或无效"))
                continue
            }
            val state = try {
                gateway.clearSession()
                gateway.injectCookies(cookies)
                gateway.loadChatPage()
            } catch (e: Exception) {
                ChatPageState(false, false, "检查失败：" + (e.message ?: "未知异常"))
            }
            store.markAccountChecked(
                account.id,
                now,
                if (state.loggedIn && state.chatReady) ACCOUNT_STATUS_OK else ACCOUNT_STATUS_NEED_LOGIN
            )
            results += LoginCheck(account.slot, state)
        }
        return results
    }

    data class LoginCheck(val slot: Int, val state: ChatPageState)

    private suspend fun runOnce(
        binding: Binding,
        templates: List<String>,
        now: Long,
        randomDelay: Boolean
    ): List<SendLog> {
        val day = dayString(now)
        val accounts = store.accounts().associateBy { it.slot }
        val accountA = accounts[0]
        val accountB = accounts[1]
        val results = mutableListOf<SendLog>()

        if (accountA == null || accountB == null) {
            val missing = if (accountA == null) "账号 A" else "账号 B"
            results += record(
                day = day,
                accountId = (accountA ?: accountB)?.id ?: 0L,
                direction = Direction.A2B,
                targetName = "",
                message = "",
                status = SendStatus.NEED_LOGIN,
                evidence = missing + "未登录",
                now = now
            )
            return results
        }

        val plans = listOf(
            DirectionPlan(Direction.A2B, accountA, accountB, binding.conversationIdA, binding.targetNameA),
            DirectionPlan(Direction.B2A, accountB, accountA, binding.conversationIdB, binding.targetNameB)
        )

        for (plan in plans) {
            val logs = store.logsForDay(day)
            val directionLogs = logs.filter { it.direction == plan.direction.value && it.status != STATUS_SKIPPED }
            val latest = directionLogs.maxByOrNull { it.createdAt }

            val status = SendLedger.latestStatus(logs, day, plan.direction)
            if (SendLedger.isBlocked(status)) {
                results += record(
                    day, plan.sender.id, plan.direction, plan.targetName, "",
                    SendStatus.valueOf(status!!.name), "今日已处理，跳过", now, statusRaw = STATUS_SKIPPED
                )
                continue
            }
            if (!SendLedger.shouldSend(latest, now, MIN_INTERVAL_MS, day)) {
                results += record(
                    day, plan.sender.id, plan.direction, plan.targetName, "",
                    SendStatus.FAILED, "距上次发送不足 4 小时，跳过", now, statusRaw = STATUS_SKIPPED
                )
                continue
            }

            val cookies = decryptCookies(plan.sender)
            if (cookies == null || !LoginFlow.hasLoginCookie(cookies)) {
                results += record(
                    day, plan.sender.id, plan.direction, plan.targetName, "",
                    SendStatus.NEED_LOGIN, "账号 Cookie 缺失或无效", now
                )
                store.markAccountChecked(plan.sender.id, now, ACCOUNT_STATUS_NEED_LOGIN)
                break
            }

            gateway.clearSession()
            gateway.injectCookies(cookies)
            val page = gateway.loadChatPage()
            if (!page.loggedIn || !page.chatReady) {
                results += record(
                    day, plan.sender.id, plan.direction, plan.targetName, "",
                    SendStatus.NEED_LOGIN, page.loginHint ?: "聊天页未就绪，需重新登录", now
                )
                store.markAccountChecked(plan.sender.id, now, ACCOUNT_STATUS_NEED_LOGIN)
                break
            }

            val conversations = gateway.listConversations()
            val target = resolveConversation(conversations, plan.conversationId, plan.targetName)
            if (target == null) {
                results += record(
                    day, plan.sender.id, plan.direction, plan.targetName, "",
                    SendStatus.FAILED, "会话未找到或标题不唯一", now
                )
                continue
            }

            val selected = gateway.selectConversation(target.id)
            if (!selectionMatches(selected, target)) {
                results += record(
                    day, plan.sender.id, plan.direction, plan.targetName, "",
                    SendStatus.FAILED,
                    "会话身份校验失败：期望 id=" + target.id + "，实际 id=" + selected.matchedId.orEmpty(),
                    now
                )
                continue
            }

            val message = renderMessage(templates, plan, now)
            if (randomDelay) {
                val maxSeconds = randomDelayMaxSeconds()
                if (maxSeconds > 0) {
                    val waitMs = (random().coerceIn(0.0, 0.999999) * maxSeconds * 1000L).toLong()
                    if (waitMs > 0) sleeper(waitMs)
                }
            }

            val startedAt = clock()
            val outcome = gateway.sendMessage(target.id, message)
            val duration = (clock() - startedAt).coerceAtLeast(0L)
            results += record(
                day, plan.sender.id, plan.direction, target.name, message,
                outcome.status, outcome.evidence, now, durationMs = duration
            )

            if (outcome.status == SendStatus.SUCCESS) {
                store.markAccountChecked(plan.sender.id, now, ACCOUNT_STATUS_OK)
                saveRotatedCookies(plan.sender, now)
            }
            if (outcome.status == SendStatus.NEED_LOGIN || outcome.status == SendStatus.LIMIT) {
                if (outcome.status == SendStatus.NEED_LOGIN) {
                    store.markAccountChecked(plan.sender.id, now, ACCOUNT_STATUS_NEED_LOGIN)
                }
                break
            }
        }
        return results
    }

    private data class DirectionPlan(
        val direction: Direction,
        val sender: Account,
        val receiver: Account,
        val conversationId: String,
        val targetName: String
    )

    private fun decryptCookies(account: Account): List<Pair<String, String>>? = try {
        CookieCodec.parseCookieHeader(cipher.decryptCookie(account.cookieCipher, account.slot))
    } catch (e: Exception) {
        null
    }

    private suspend fun saveRotatedCookies(account: Account, now: Long) {
        try {
            val cookies = gateway.captureCookies()
            if (cookies.isEmpty()) return
            val header = CookieCodec.toCookieHeader(cookies)
            store.saveAccountLogin(
                accountId = account.id,
                slot = account.slot,
                cookieCipher = cipher.encryptCookie(header, account.slot),
                storageCipher = null,
                at = now
            )
        } catch (e: Exception) {
            // Cookie 回写失败不改变本次发送判定；下次发送仍可用旧 Cookie。
        }
    }

    private fun resolveConversation(
        conversations: List<DouyinDomScript.Conversation>,
        savedId: String,
        savedTitle: String
    ): DouyinDomScript.Conversation? {
        if (savedId.isNotBlank()) {
            conversations.firstOrNull { it.id == savedId }?.let { return it }
        }
        if (savedTitle.isNotBlank()) {
            val matches = conversations.filter { it.name == savedTitle }
            if (matches.size == 1) return matches[0]
        }
        return null
    }

    private fun selectionMatches(
        outcome: SelectOutcome,
        target: DouyinDomScript.Conversation
    ): Boolean {
        if (target.id.isNotBlank()) return outcome.matchedId == target.id
        return target.name.isNotBlank() && outcome.matchedTitle == target.name
    }

    private fun renderMessage(templates: List<String>, plan: DirectionPlan, now: Long): String {
        val list = templates.ifEmpty { DEFAULT_TEMPLATES }
        val template = TemplateEngine.pickRandom(list, random)
        val calendar = java.util.Calendar.getInstance().apply { timeInMillis = now }
        val date = SimpleDateFormat("M月d日", Locale.CHINA).format(Date(now))
        val time = String.format(Locale.CHINA, "%02d:%02d", calendar.get(java.util.Calendar.HOUR_OF_DAY), calendar.get(java.util.Calendar.MINUTE))
        val days = ((now - plan.sender.lastLoginAt) / DAY_MS).coerceAtLeast(0L).toString()
        return TemplateEngine.render(
            template,
            mapOf(
                "date" to date,
                "days" to days,
                "nickname" to plan.targetName,
                "time" to time
            )
        )
    }

    private suspend fun randomDelayMaxSeconds(): Int =
        store.setting("random_delay_max")?.toIntOrNull()?.coerceIn(0, 300) ?: DEFAULT_RANDOM_DELAY_SECONDS

    private suspend fun record(
        day: String,
        accountId: Long,
        direction: Direction,
        targetName: String,
        message: String,
        status: SendStatus,
        evidence: String,
        now: Long,
        durationMs: Long = 0L,
        statusRaw: String = status.name
    ): SendLog {
        val log = SendLog(
            day = day,
            accountId = accountId,
            direction = direction.value,
            targetName = targetName,
            message = message,
            status = statusRaw,
            evidence = evidence,
            durationMs = durationMs,
            createdAt = now
        )
        store.insertLog(log)
        return log
    }

    private fun dayString(now: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))

    companion object {
        const val KEY_ALIAS = "sparkbox.master"
        const val MIN_INTERVAL_MS = 4 * 60 * 60 * 1000L
        const val ACCOUNT_STATUS_OK = 1
        const val ACCOUNT_STATUS_NEED_LOGIN = 2
        const val STATUS_SKIPPED = "SKIPPED"
        const val DEFAULT_RANDOM_DELAY_SECONDS = 30
        private const val DAY_MS = 24 * 60 * 60 * 1000L
        val DEFAULT_TEMPLATES = listOf(
            "早安～今天也要开心呀",
            "来续个火花，{nickname}",
            "今天也想你啦",
            "滴，今日火花已续上"
        )

        /** 生产构造：Room + Keystore。 */
        fun create(context: Context, gateway: SessionGateway): SparkService = SparkService(
            store = AndroidSparkStore(context.applicationContext),
            gateway = gateway,
            cipher = AccountCipher(
                keySupplier = { KeystoreKeys.secretKey(KEY_ALIAS, allowSlowWork = true) },
                persistent = true
            )
        )
    }
}
