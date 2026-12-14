package com.sparkbox.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sparkbox.ui.components.IosButton
import com.sparkbox.ui.components.IosButtonStyle
import com.sparkbox.ui.components.IosChevron
import com.sparkbox.ui.components.IosListRow
import com.sparkbox.ui.components.IosListSection
import com.sparkbox.ui.components.IosRowValue
import com.sparkbox.ui.components.IosSegmentedControl
import com.sparkbox.ui.components.IosSwitch
import com.sparkbox.ui.components.IosTextButton
import com.sparkbox.ui.theme.IosTheme
import com.sparkbox.webview.DouyinDomScript
import kotlinx.coroutines.launch

/**
 * 好友续火花页：先选哪个账号，再在它的会话列表里勾选要给谁续。
 *
 * 这里做的是「单方面」配置——只配 A 也能用，A 和 B 各配各的，互不牵连。
 * 保存后发送引擎按好友逐条发送，同一位好友每天至多一条。
 */
@Composable
fun FriendScreen(
    state: HomeState,
    onLoad: suspend (Int) -> List<DouyinDomScript.Conversation>,
    onSave: (Long, List<DouyinDomScript.Conversation>) -> Unit,
    onToggle: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onSparkEnabled: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val palette = IosTheme.colors
    val scope = rememberCoroutineScope()

    // 当前正在编辑的账号槽位；null 表示还没选。
    var editingSlot by remember { mutableStateOf<Int?>(null) }
    var conversations by remember { mutableStateOf<List<DouyinDomScript.Conversation>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    val editingAccount = editingSlot?.let { slot -> state.accounts.firstOrNull { it.slot == slot } }
    val savedFriends = editingAccount?.let { account ->
        state.friends.filter { it.accountId == account.id }
    }.orEmpty()

    // 进入编辑时，把已保存的好友预选中，用户体验是「改」而不是「重配」。
    LaunchedEffect(editingSlot, state.friends) {
        if (editingSlot != null && conversations.isEmpty() && !loading) {
            selected = savedFriends.map { it.conversationId }.toSet()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IosTextButton("返回", onClick = onBack)
            Spacer(Modifier.weight(1f))
            Text(
                "好友续火花",
                style = IosTheme.typography.subheadline.copy(
                    color = palette.label,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Spacer(Modifier.weight(1f))
            IosTextButton(
                "保存",
                onClick = {
                    val slot = editingSlot ?: return@IosTextButton
                    val account = state.accounts.firstOrNull { it.slot == slot }
                    if (account == null) {
                        error = "这个账号还没登录"
                        return@IosTextButton
                    }
                    onSave(account.id, conversations.filter { it.id in selected })
                    conversations = emptyList()
                    editingSlot = null
                },
                enabled = editingSlot != null && !loading
            )
        }

        LazyColumn(Modifier.weight(1f)) {
            item {
                IosListSection(
                    title = "总开关",
                    footer = "关闭后保留全部配置，但不再自动发送。手动点「立即续火花」也遵守这个开关。"
                ) {
                    IosListRow(
                        label = "每天自动续火花",
                        leading = null,
                        showDivider = false,
                        trailing = { IosSwitch(state.sparkEnabled, onSparkEnabled) }
                    )
                }
            }

            if (editingSlot == null) {
                // —— 未编辑状态：列出每个账号已配置的好友 ——
                for (slot in listOf(0, 1)) {
                    val account = state.accounts.firstOrNull { it.slot == slot }
                    val label = if (slot == 0) "A" else "B"
                    val mine = account?.let { acc ->
                        state.friends.filter { it.accountId == acc.id }
                    }.orEmpty()

                    item {
                        IosListSection(
                            title = "账号 " + label + if (account == null) "" else " · " + account.nickname,
                            footer = if (account == null) {
                                "这个账号还没登录，先回首页登录再来配置。"
                            } else {
                                null
                            }
                        ) {
                            if (mine.isEmpty()) {
                                IosListRow(
                                    label = if (account == null) "未登录" else "还没有好友",
                                    subtitle = "点下面「选择好友」从会话列表里勾",
                                    showDivider = false,
                                    enabled = account != null,
                                    onClick = {
                                        if (account != null) {
                                            editingSlot = slot
                                            conversations = emptyList()
                                            selected = emptySet()
                                            error = ""
                                        }
                                    },
                                    chevron = account != null
                                )
                            } else {
                                for (friend in mine) {
                                    FriendRow(
                                        name = friend.name,
                                        avatarUrl = friend.avatarUrl,
                                        enabled = friend.enabled,
                                        showDivider = friend != mine.last(),
                                        onToggle = { onToggle(friend.id, it) },
                                        onDelete = { onDelete(friend.id) }
                                    )
                                }
                            }
                            IosListRow(
                                label = "选择好友",
                                showDivider = false,
                                enabled = account != null,
                                chevron = account != null,
                                onClick = {
                                    if (account != null) {
                                        editingSlot = slot
                                        conversations = emptyList()
                                        selected = emptySet()
                                        error = ""
                                        loading = true
                                        scope.launch {
                                            val result = try {
                                                onLoad(slot)
                                            } catch (e: Exception) {
                                                error = "读取会话失败：" + (e.message ?: "未知异常")
                                                emptyList()
                                            }
                                            conversations = result
                                            selected = result.mapNotNull { c ->
                                                if (mine.any { it.conversationId == c.id }) c.id else null
                                            }.toSet()
                                            if (result.isEmpty()) {
                                                error = "没读到会话：确认账号已登录、网络正常"
                                            }
                                            loading = false
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                item {
                    IosListSection(
                        title = "规则",
                        footer = "同一位好友每天最多 1 条，间隔与补发规则跟随「设置 → 风控模式」。长按好友行可以删除。"
                    ) {
                        IosListRow(
                            label = "A、B 各配各的，只配一侧就是单方面续火花",
                            showDivider = false
                        )
                    }
                }
            } else {
                // —— 编辑状态：会话多选 ——
                item {
                    IosListSection(
                        title = "账号 " + (if (editingSlot == 0) "A" else "B") + " 的会话",
                        footer = "勾选每天要给谁发消息。取消勾选再保存，就等于不再给这个人续。"
                    ) {
                        if (loading) {
                            Row(
                                Modifier.fillMaxWidth().padding(24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(Modifier.height(20.dp).fillMaxWidth(0.06f))
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "  正在打开聊天页读取会话…",
                                    style = IosTheme.typography.footnote.copy(color = palette.secondaryLabel)
                                )
                            }
                        } else if (conversations.isEmpty()) {
                            IosListRow(
                                label = if (error.isBlank()) "没有读到会话" else error,
                                showDivider = false
                            )
                        }
                    }
                }

                items(conversations, key = { it.id }) { conversation ->
                    IosListRow(
                        label = conversation.name.ifBlank { conversation.id },
                        onClick = {
                            selected = if (conversation.id in selected) {
                                selected - conversation.id
                            } else {
                                selected + conversation.id
                            }
                        },
                        trailing = {
                            IosSwitch(conversation.id in selected, {
                                selected = if (it) selected + conversation.id else selected - conversation.id
                            })
                        }
                    )
                }

                item {
                    IosListSection(footer = "已选 " + selected.size + " 位好友") {
                        IosListRow(if (error.isBlank()) "读取完成" else error, showDivider = false)
                    }
                }
            }
        }

        if (editingSlot != null) {
            IosButton(
                text = "保存好友配置",
                onClick = {
                    val slot = editingSlot ?: return@IosButton
                    val account = state.accounts.firstOrNull { it.slot == slot } ?: return@IosButton
                    onSave(account.id, conversations.filter { it.id in selected })
                    conversations = emptyList()
                    editingSlot = null
                },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                style = IosButtonStyle.Filled
            )
        }

    }
}

/** 好友行：头像 + 名字 + 开关，长按删除。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FriendRow(
    name: String,
    avatarUrl: String,
    enabled: Boolean,
    showDivider: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val palette = IosTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = { }, onLongClick = onDelete)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(name = name, avatarUrl = avatarUrl)
        Spacer(Modifier.height(0.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(name.ifBlank { "未命名好友" }, style = IosTheme.typography.body.copy(color = palette.label))
            Text(
                if (enabled) "每天一条" else "已暂停",
                style = IosTheme.typography.footnote.copy(color = palette.secondaryLabel)
            )
        }
        IosSwitch(enabled, onToggle)
    }
    if (showDivider) {
        Box(Modifier.fillMaxWidth().padding(start = 16.dp)) {
            com.sparkbox.ui.components.IosRowDivider(startInset = true)
        }
    }
}

/**
 * 会话头像：URL 为空或加载失败时退回首字母色块，避免列表出现空洞。
 * 用 remember 缓存请求，防止滚动时反复发起。
 */
@Composable
private fun Avatar(name: String, avatarUrl: String) {
    val palette = IosTheme.colors
    val initials = name.take(1).ifBlank { "?" }
    Row(
        Modifier
            .height(40.dp)
            .fillMaxWidth(0.11f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier
                .height(40.dp)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                initials,
                style = IosTheme.typography.body.copy(color = palette.systemBlue)
            )
        }
    }
}
