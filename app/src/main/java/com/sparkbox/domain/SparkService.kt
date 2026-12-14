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
 * 双边发送编排：A→B、B→A 各至多一次。
 *
 * 「此刻能不能发」不再是硬编码规则，而是统一交给 [RiskPolicy] 判定：
 * 时间窗 → 补发闸门 → 当日上限 → 最小间隔 → 抖动延迟。
 * 当天已成功或回显不明（PENDING）即阻断，保守模式下即使失败也不补发。
 *
 * 两种目标来源：
 * 1. 双向 [Binding]（A↔B 各一条），老用户沿用的路径；
 * 2. 单方面好友（friends 表）：某账号 → 某好友，一个账号可配多名好友，也可以只配 A 不配 B。
 *    好友模式的台账用 direction = [DIR_FRIEND] + accountId + conversationId 区分，不会互相占名额。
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

    /**
     * 用户手动触发。用户明确要求「此刻发送」，因此不受时间窗限制；
     * 但仍受当日上限与最小间隔约束——不能靠连点绕过风控。
     */
    suspend fun runManual(binding: Binding, templates: List<String>, now: Long): List<SendLog> =
        runOnce(binding, templates, now, respectWindow = false, isRetry = false)

    /**
     * 定时任务触发。受完整风控：时间窗、当日上限、最小间隔；
     * [isRetry] 为 true 时还要再过补发闸门（总开关 + 模式上限）。
     */
    suspend fun runScheduled(
        binding: Binding,
        templates: List<String>,
        now: Long,
        isRetry: Boolean = false
    ): List<SendLog> = runOnce(binding, templates, now, respectWindow = true, isRetry = isRetry)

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
        respectWindow: Boolean,
        isRetry: Boolean
    ): List<SendLog> {
        val day = dayString(now)
        val mode = RiskMode.fromSetting(store.setting(KEY_RISK_MODE))
        val retryEnabled = store.setting(KEY_RETRY_ENABLED)?.toBooleanStrictOrNull() ?: true
        val randomSource = java.util.Random(now)
        val accounts = store.accounts().associateBy { it.slot }

        // 单方面好友优先：只要配了至少一位启用中的好友，就走好友模式。
        val friendTargets = store.friends().filter { it.enabled }
        if (friendTargets.isNotEmpty()) {
            return runFriendTargets(
                targets = friendTargets,
                accounts = accounts,
                templates = templates,
                now = now,
                respectWindow = respectWindow,
                isRetry = isRetry,
                mode = mode,
                retryEnabled = retryEnabled,
                day = day
            )
        }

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
            val succeeded = directionLogs.filter { it.status == SendStatus.SUCCESS.name }

            // PENDING 表示回显不明、无法确认是否已发出：按「名额已占用」处理，当天绝不再发。
            val hasPendingToday = directionLogs.any {
                it.status == SendStatus.PENDING.name && it.day == day
            }

            val decision = if (hasPendingToday) {
                SendDecision.Skip(SkipReason.DAILY_LIMIT_REACHED)
            } else {
                RiskPolicy.decide(
                    now = now,
                    mode = mode,
                    lastSuccessAt = succeeded.maxByOrNull { it.createdAt }?.createdAt,
                    sentTodayCount = succeeded.count { it.day == day },
                    retryEnabled = retryEnabled,
                    isRetry = isRetry,
                    random = randomSource,
                    ignoreWindow = !respectWindow
                )
            }

            if (decision is SendDecision.Skip) {
                results += record(
                    day, plan.sender.id, plan.direction, plan.targetName, "",
                    SendStatus.FAILED, decision.reason.message, now, statusRaw = STATUS_SKIPPED
                )
                continue
            }
            val allowed = decision as SendDecision.Allow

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
            // 抖动延迟由 RiskPolicy 按模式给出（保守 0–5 分钟，平衡 0–30 秒）。
            // random_delay_max 只作为用户自设的「上限」：可以把抖动收得更小，但放大不了。
            val userCapSeconds = store.setting(KEY_RANDOM_DELAY)?.toIntOrNull()?.coerceIn(0, 300)
            val waitMs = if (userCapSeconds == null) {
                allowed.delayMs
            } else {
                allowed.delayMs.coerceAtMost(userCapSeconds * 1000L)
            }
            if (waitMs > 0L) sleeper(waitMs)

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

    /**
     * 单方面好友模式：给每一位好友发一条。
     *
     * 与双向模式的两点不同：
     * 1. 台账按「账号 + 会话」计数，所以同一账号给不同好友各发一条互不影响；
     * 2. 开关名为 spark_enabled：总开关打开时才每天续，关掉就等于「只保留配置、不再发送」。
     */
    private suspend fun runFriendTargets(
        targets: List<com.sparkbox.data.Friend>,
        accounts: Map<Int, Account>,
        templates: List<String>,
        now: Long,
        respectWindow: Boolean,
        isRetry: Boolean,
        mode: RiskMode,
        retryEnabled: Boolean,
        day: String
    ): List<SendLog> {
        val results = mutableListOf<SendLog>()
        if (store.setting(KEY_FRIEND_ENABLED) == "false") {
            return results
        }
        val randomSource = java.util.Random(now)

        for (friend in targets.sortedWith(compareBy({ it.accountId }, { it.id }))) {
            val sender = accounts.values.firstOrNull { it.id == friend.accountId } ?: continue
            val logs = store.logsForDay(day).filter {
                it.direction == DIR_FRIEND &&
                    it.accountId == sender.id &&
                    it.targetName == friend.conversationId
            }
            val succeeded = logs.filter { it.status == SendStatus.SUCCESS.name }
            val hasPendingToday = logs.any { it.status == SendStatus.PENDING.name }

            val decision = if (hasPendingToday) {
                SendDecision.Skip(SkipReason.DAILY_LIMIT_REACHED)
            } else {
                RiskPolicy.decide(
                    now = now,
                    mode = mode,
                    lastSuccessAt = succeeded.maxByOrNull { it.createdAt }?.createdAt,
                    sentTodayCount = succeeded.size,
                    retryEnabled = retryEnabled,
                    isRetry = isRetry,
                    random = randomSource,
                    ignoreWindow = !respectWindow
                )
            }

            if (decision is SendDecision.Skip) {
                results += record(
                    day, sender.id, Direction.A2B, friend.conversationId, "",
                    SendStatus.FAILED, decision.reason.message, now, statusRaw = STATUS_SKIPPED
                )
                continue
            }
            val allowed = decision as SendDecision.Allow

            val cookies = decryptCookies(sender)
            if (cookies == null || !LoginFlow.hasLoginCookie(cookies)) {
                results += record(
                    day, sender.id, Direction.A2B, friend.conversationId, "",
                    SendStatus.NEED_LOGIN, "账号 Cookie 缺失或无效", now
                )
                store.markAccountChecked(sender.id, now, ACCOUNT_STATUS_NEED_LOGIN)
                break
            }

            gateway.clearSession()
            gateway.injectCookies(cookies)
            val page = gateway.loadChatPage()
            if (!page.loggedIn || !page.chatReady) {
                results += record(
                    day, sender.id, Direction.A2B, friend.conversationId, "",
                    SendStatus.NEED_LOGIN, page.loginHint ?: "聊天页未就绪，需重新登录", now
                )
                store.markAccountChecked(sender.id, now, ACCOUNT_STATUS_NEED_LOGIN)
                break
            }

            val conversations = gateway.listConversations()
            val target = resolveConversation(conversations, friend.conversationId, friend.name)
            if (target == null) {
                results += record(
                    day, sender.id, Direction.A2B, friend.conversationId, "",
                    SendStatus.FAILED, "会话未找到或标题不唯一", now
                )
                continue
            }

            val selected = gateway.selectConversation(target.id)
            if (!selectionMatches(selected, target)) {
                results += record(
                    day, sender.id, Direction.A2B, friend.conversationId, "",
                    SendStatus.FAILED,
                    "会话身份校验失败：期望 id=" + target.id + "，实际 id=" + selected.matchedId.orEmpty(),
                    now
                )
                continue
            }

            val message = renderFriendMessage(templates, friend, now)
            val userCapSeconds = store.setting(KEY_RANDOM_DELAY)?.toIntOrNull()?.coerceIn(0, 300)
            val waitMs = if (userCapSeconds == null) {
                allowed.delayMs
            } else {
                allowed.delayMs.coerceAtMost(userCapSeconds * 1000L)
            }
            if (waitMs > 0L) sleeper(waitMs)

            val startedAt = clock()
            val outcome = gateway.sendMessage(target.id, message)
            val duration = (clock() - startedAt).coerceAtLeast(0L)
            results += recordFriend(
                day, sender.id, friend, target.name, message, outcome, now, duration
            )

            if (outcome.status == SendStatus.SUCCESS) {
                store.markAccountChecked(sender.id, now, ACCOUNT_STATUS_OK)
                saveRotatedCookies(sender, now)
            }
            if (outcome.status == SendStatus.NEED_LOGIN || outcome.status == SendStatus.LIMIT) {
                if (outcome.status == SendStatus.NEED_LOGIN) {
                    store.markAccountChecked(sender.id, now, ACCOUNT_STATUS_NEED_LOGIN)
                }
                break
            }
        }
        return results
    }

    /** 好友模式的台账写入：direction 固定为 [DIR_FRIEND]，targetName 存会话 id 用于去重。 */
    private suspend fun recordFriend(
        day: String,
        accountId: Long,
        friend: com.sparkbox.data.Friend,
        displayName: String,
        message: String,
        outcome: SendOutcome,
        now: Long,
        durationMs: Long
    ): SendLog {
        val log = SendLog(
            day = day,
            accountId = accountId,
            direction = DIR_FRIEND,
            targetName = friend.conversationId,
            message = message,
            status = outcome.status.name,
            evidence = if (displayName.isNotBlank() && displayName != friend.conversationId) {
                "to:" + displayName + " " + outcome.evidence
            } else {
                outcome.evidence
            },
            durationMs = durationMs,
            createdAt = now
        )
        store.insertLog(log)
        return log
    }

    private fun renderFriendMessage(
        templates: List<String>,
        friend: com.sparkbox.data.Friend,
        now: Long
    ): String {
        val list = templates.ifEmpty { DEFAULT_TEMPLATES }
        val template = TemplateEngine.pickRandom(list, random)
        val calendar = java.util.Calendar.getInstance().apply { timeInMillis = now }
        val date = SimpleDateFormat("M月d日", Locale.CHINA).format(Date(now))
        val time = String.format(
            Locale.CHINA,
            "%02d:%02d",
            calendar.get(java.util.Calendar.HOUR_OF_DAY),
            calendar.get(java.util.Calendar.MINUTE)
        )
        return TemplateEngine.render(
            template,
            mapOf(
                "date" to date,
                "days" to "0",
                "nickname" to friend.name,
                "time" to time
            )
        )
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

        /** 风控模式：conservative（默认）/ balanced。 */
        const val KEY_RISK_MODE = "risk_mode"
        /** 补发总开关。是否真的补发还要看当前模式的补发上限。 */
        const val KEY_RETRY_ENABLED = "retry_enabled"
        /** 用户自设的抖动上限（秒），只收紧不放大。 */
        const val KEY_RANDOM_DELAY = "random_delay_max"

        const val MIN_INTERVAL_MS = 4 * 60 * 60 * 1000L
        const val ACCOUNT_STATUS_OK = 1
        const val ACCOUNT_STATUS_NEED_LOGIN = 2
        const val STATUS_SKIPPED = "SKIPPED"

        /** 好友模式的台账标识（direction 列）。 */
        const val DIR_FRIEND = "FRIEND"
        /** 好友模式总开关：false 时只保留配置不发送。 */
        const val KEY_FRIEND_ENABLED = "spark_enabled"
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
