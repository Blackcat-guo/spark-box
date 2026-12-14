package com.sparkbox.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sparkbox.data.Account
import com.sparkbox.data.Binding
import com.sparkbox.data.SendLog
import com.sparkbox.data.SparkDatabase
import com.sparkbox.domain.RiskMode
import com.sparkbox.domain.ScheduleMath
import com.sparkbox.domain.SparkService
import com.sparkbox.domain.TemplatePersistence
import com.sparkbox.security.AccountCipher
import com.sparkbox.security.KeystoreKeys
import com.sparkbox.webview.CookieCodec
import com.sparkbox.webview.DouyinDomScript
import com.sparkbox.webview.LoginFlow
import com.sparkbox.webview.WebSessionGateway
import com.sparkbox.work.SparkScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AccountRow(
    val id: Long,
    val slot: Int,
    val nickname: String,
    val avatarUrl: String,
    val status: Int,
    val lastCheckedAt: Long
) {
    val loggedIn: Boolean get() = status == SparkService.ACCOUNT_STATUS_OK
    val needLogin: Boolean get() = status == SparkService.ACCOUNT_STATUS_NEED_LOGIN
}

data class HomeState(
    val accounts: List<AccountRow> = emptyList(),
    val binding: Binding? = null,
    /** 单方面续火花的好友（一个账号可配多名，也可以只配一侧）。 */
    val friends: List<com.sparkbox.data.Friend> = emptyList(),
    /** 好友模式总开关。 */
    val sparkEnabled: Boolean = true,
    val logs: List<SendLog> = emptyList(),
    val todayLogs: List<SendLog> = emptyList(),
    val scheduleHour: Int = 9,
    val nextRunAt: Long = 0,
    val templates: List<String> = emptyList(),
    val retryEnabled: Boolean = true,
    val riskMode: RiskMode = RiskMode.CONSERVATIVE,
    val randomDelayMax: Int = SparkService.DEFAULT_RANDOM_DELAY_SECONDS,
    /** 上次用过的登录方式名（LoginMethod.name），选择器里排最前。 */
    val loginMethodDefault: String = "",
    val running: Boolean = false,
    val message: String = ""
) {
    fun todayStatus(direction: String): String? =
        todayLogs.filter { it.direction == direction }.maxByOrNull { it.createdAt }?.status
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = SparkDatabase.getInstance(application)
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    private var gateway: WebSessionGateway? = null
    private var running = false

    init {
        viewModelScope.launch {
            val hour = db.settingDao().get(KEY_SCHEDULE_HOUR)?.toIntOrNull()?.coerceIn(0, 23) ?: 9
            SparkScheduler.schedule(getApplication(), hour)
        }
        viewModelScope.launch {
            combine(
                db.accountDao().observeAll(),
                db.bindingDao().observeActive(),
                db.sendLogDao().observeRecent(200),
                db.settingDao().observeAll(),
                db.friendDao().observeAll()
            ) { accounts, binding, logs, settings, friends ->
                val current = _state.value
                val hour = settings.firstOrNull { it.key == KEY_SCHEDULE_HOUR }
                    ?.value?.toIntOrNull()?.coerceIn(0, 23) ?: 9
                val retry = settings.firstOrNull { it.key == KEY_RETRY_ENABLED }
                    ?.value?.toBooleanStrictOrNull() ?: true
                val mode = RiskMode.fromSetting(
                    settings.firstOrNull { it.key == KEY_RISK_MODE }?.value
                )
                val delay = settings.firstOrNull { it.key == KEY_RANDOM_DELAY }
                    ?.value?.toIntOrNull()?.coerceIn(0, 300) ?: SparkService.DEFAULT_RANDOM_DELAY_SECONDS
                val templates = TemplatePersistence.decode(settings.firstOrNull { it.key == KEY_TEMPLATES }?.value)
                val now = System.currentTimeMillis()
                HomeState(
                    accounts = accounts.map {
                        AccountRow(
                            id = it.id,
                            slot = it.slot,
                            nickname = it.nickname,
                            avatarUrl = it.avatarUrl,
                            status = it.status,
                            lastCheckedAt = it.lastCheckedAt
                        )
                    },
                    binding = binding,
                    friends = friends,
                    sparkEnabled = settings.firstOrNull { it.key == KEY_FRIEND_ENABLED }
                        ?.value?.toBooleanStrictOrNull() ?: true,
                    logs = logs,
                    todayLogs = logs.filter { it.day == dayString(now) },
                    scheduleHour = hour,
                    nextRunAt = now + ScheduleMath.nextHourMillis(hour, now),
                    templates = templates,
                    retryEnabled = retry,
                    riskMode = mode,
                    randomDelayMax = delay,
                    loginMethodDefault = settings
                        .firstOrNull { it.key == "login_method_default" }?.value ?: "",
                    running = current.running,
                    message = current.message
                )
            }.collect { _state.value = it }
        }
    }

    fun nowRun() {
        if (running) return
        val binding = _state.value.binding
        if (binding == null) {
            setMessage("请先完成双账号登录与会话绑定")
            return
        }
        val gateway = obtainGateway()
        running = true
        _state.value = _state.value.copy(running = true, message = "正在续火花…")
        val templates = _state.value.templates
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val service = SparkService.create(getApplication(), gateway)
                val result = service.runManual(binding, templates, System.currentTimeMillis())
                val success = result.count { it.status == "SUCCESS" }
                val pending = result.count { it.status == "PENDING" }
                val failed = result.count { it.status == "FAILED" }
                val needLogin = result.count { it.status == "NEED_LOGIN" }
                val limit = result.count { it.status == "LIMIT" }
                setMessage("完成：成功 " + success + "，待确认 " + pending + "，失败 " + failed +
                    "，需登录 " + needLogin + "，限流 " + limit)
            } catch (e: Exception) {
                setMessage("执行失败：" + (e.message ?: e.javaClass.simpleName))
            } finally {
                running = false
                _state.value = _state.value.copy(running = false)
            }
        }
    }

    fun checkLogin() {
        if (running) return
        val gateway = obtainGateway()
        running = true
        _state.value = _state.value.copy(running = true, message = "正在检查登录…")
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val service = SparkService.create(getApplication(), gateway)
                val checks = service.checkLogin(System.currentTimeMillis())
                val text = checks.joinToString("；") { check ->
                    val name = if (check.slot == 0) "账号 A" else "账号 B"
                    if (check.state.loggedIn && check.state.chatReady) {
                        name + " 正常"
                    } else {
                        name + " 需登录" + (check.state.loginHint?.let { "（" + it + "）" } ?: "")
                    }
                }
                setMessage(text.ifBlank { "没有可检查的账号" })
            } catch (e: Exception) {
                setMessage("检查失败：" + (e.message ?: e.javaClass.simpleName))
            } finally {
                running = false
                _state.value = _state.value.copy(running = false)
            }
        }
    }

    fun note(message: String) = setMessage(message)

    fun setScheduleHour(hour: Int) {
        val value = hour.coerceIn(0, 23)
        viewModelScope.launch {
            db.settingDao().put(KEY_SCHEDULE_HOUR, value.toString())
            SparkScheduler.schedule(getApplication(), value)
        }
    }

    fun setRetryEnabled(enabled: Boolean) {
        viewModelScope.launch { db.settingDao().put(KEY_RETRY_ENABLED, enabled.toString()) }
    }

    /** 切换风控模式。只写模式本身，不动用户已自定义的窗口/延迟，避免切换时静默覆盖。 */
    fun setRiskMode(mode: RiskMode) {
        viewModelScope.launch { db.settingDao().put(KEY_RISK_MODE, mode.settingValue) }
    }

    fun setLoginMethodDefault(method: com.sparkbox.webview.LoginMethod) {
        viewModelScope.launch { db.settingDao().put("login_method_default", method.name) }
    }

    fun setSparkEnabled(enabled: Boolean) {
        viewModelScope.launch { db.settingDao().put(KEY_FRIEND_ENABLED, enabled.toString()) }
    }

    fun setRandomDelayMax(seconds: Int) {
        viewModelScope.launch {
            db.settingDao().put(KEY_RANDOM_DELAY, seconds.coerceIn(0, 300).toString())
        }
    }

    fun setTemplates(templates: List<String>) {
        val clean = templates.map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch { db.settingDao().put(KEY_TEMPLATES, TemplatePersistence.encode(clean)) }
    }

    fun saveBinding(binding: Binding) {
        viewModelScope.launch { db.bindingDao().upsert(binding) }
    }

    fun saveAccount(account: Account) {
        viewModelScope.launch { db.accountDao().upsert(account) }
    }

    /** 把某账号勾选的好友整体保存：先清空该账号旧配置，再逐条写入。 */
    fun saveFriends(
        accountId: Long,
        conversations: List<DouyinDomScript.Conversation>,
        now: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            val dao = db.friendDao()
            dao.clearAccount(accountId)
            conversations.forEach { conversation ->
                dao.upsert(
                    com.sparkbox.data.Friend(
                        accountId = accountId,
                        conversationId = conversation.id,
                        name = conversation.name,
                        avatarUrl = conversation.avatar,
                        enabled = true,
                        createdAt = now
                    )
                )
            }
        }
    }

    fun setFriendEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { db.friendDao().setEnabled(id, enabled) }
    }

    fun deleteFriend(id: Long) {
        viewModelScope.launch { db.friendDao().delete(id) }
    }

    /** 读取某个账号的会话列表（绑定页用）。WebView 网关必须在主线程创建。 */
    suspend fun loadConversationsForSlot(slot: Int): List<DouyinDomScript.Conversation> {
        val account = db.accountDao().bySlot(slot) ?: return emptyList()
        val gateway = withContext(Dispatchers.Main) { obtainGateway() }
        return withContext(Dispatchers.Default) {
            try {
                val cookies = CookieCodec.parseCookieHeader(
                    cipher.decryptCookie(account.cookieCipher, account.slot)
                )
                gateway.clearSession()
                gateway.injectCookies(cookies)
                val page = gateway.loadChatPage()
                if (!page.loggedIn || !page.chatReady) emptyList() else gateway.listConversations()
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    private val cipher = AccountCipher(
        keySupplier = { KeystoreKeys.secretKey(SparkService.KEY_ALIAS, allowSlowWork = true) },
        persistent = true
    )

    private fun obtainGateway(): WebSessionGateway =
        gateway ?: WebSessionGateway(getApplication<Application>()).also { gateway = it }

    private fun setMessage(message: String) {
        _state.value = _state.value.copy(message = message)
    }

    private fun dayString(now: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))

    companion object {
        const val KEY_SCHEDULE_HOUR = "schedule_hour"
        const val KEY_TEMPLATES = "templates_json"
        const val KEY_FRIEND_ENABLED = SparkService.KEY_FRIEND_ENABLED

        /** 这三个键与 SparkService 共用，直接引用避免两处字面量漂移。 */
        const val KEY_RETRY_ENABLED = SparkService.KEY_RETRY_ENABLED
        const val KEY_RANDOM_DELAY = SparkService.KEY_RANDOM_DELAY
        const val KEY_RISK_MODE = SparkService.KEY_RISK_MODE
    }
}
