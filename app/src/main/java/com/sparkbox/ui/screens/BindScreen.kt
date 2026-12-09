package com.sparkbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkbox.data.Binding
import com.sparkbox.ui.components.SectionCard
import com.sparkbox.ui.theme.IosColors
import com.sparkbox.webview.DouyinDomScript
import kotlinx.coroutines.launch

/**
 * 双向绑定：A 选择 B 的会话，B 选择 A 的会话，保存为一条 Binding。
 */
@Composable
fun BindScreen(
    accountA: AccountRow?,
    accountB: AccountRow?,
    onLoad: suspend (Int) -> List<DouyinDomScript.Conversation>,
    onSave: (Binding) -> Unit,
    onCancel: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var conversationsA by remember { mutableStateOf<List<DouyinDomScript.Conversation>>(emptyList()) }
    var conversationsB by remember { mutableStateOf<List<DouyinDomScript.Conversation>>(emptyList()) }
    var selectedA by remember { mutableStateOf<DouyinDomScript.Conversation?>(null) }
    var selectedB by remember { mutableStateOf<DouyinDomScript.Conversation?>(null) }
    var loadingSlot by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf("") }

    fun load(slot: Int) {
        loadingSlot = slot
        error = ""
        scope.launch {
            try {
                val list = onLoad(slot)
                if (list.isEmpty()) {
                    error = "没有读到会话，请确认账号已登录并在聊天页"
                } else if (slot == 0) {
                    conversationsA = list
                } else {
                    conversationsB = list
                }
            } catch (e: Exception) {
                error = "读取失败：" + (e.message ?: "未知异常")
            } finally {
                loadingSlot = null
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) { Text("取消") }
            Text(
                "绑定双方会话",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(48.dp))
        }

        if (accountA == null || accountB == null) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("请先在首页登录账号 A 和账号 B", fontSize = 15.sp, color = Color.Gray)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onCancel) { Text("返回") }
            }
            return
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        ) {
            Text(
                "先加载 A 的会话并选择 B 的会话，再加载 B 的会话并选择 A 的会话。发送前还会二次校验会话 id。",
                Modifier.padding(vertical = 8.dp),
                fontSize = 12.sp,
                color = Color.Gray
            )

            ConversationPicker(
                title = "账号 A · " + accountA.nickname,
                conversations = conversationsA,
                selected = selectedA,
                loading = loadingSlot == 0,
                enabled = accountA.loggedIn,
                onLoad = { load(0) },
                onSelect = { selectedA = it }
            )
            ConversationPicker(
                title = "账号 B · " + accountB.nickname,
                conversations = conversationsB,
                selected = selectedB,
                loading = loadingSlot == 1,
                enabled = accountB.loggedIn,
                onLoad = { load(1) },
                onSelect = { selectedB = it }
            )

            if (error.isNotBlank()) {
                Text(error, Modifier.padding(vertical = 8.dp), fontSize = 13.sp, color = IosColors.Danger)
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "A 选择：" + (selectedA?.name ?: "未选") + "    B 选择：" + (selectedB?.name ?: "未选"),
                    Modifier.weight(1f),
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }

            Button(
                onClick = {
                    val a = selectedA ?: return@Button
                    val b = selectedB ?: return@Button
                    onSave(
                        Binding(
                            accountAId = accountA.id,
                            accountBId = accountB.id,
                            conversationIdA = a.id,
                            conversationIdB = b.id,
                            targetNameA = a.name,
                            targetNameB = b.name,
                            enabled = true,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                },
                enabled = selectedA != null && selectedB != null,
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("保存绑定", fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun ConversationPicker(
    title: String,
    conversations: List<DouyinDomScript.Conversation>,
    selected: DouyinDomScript.Conversation?,
    loading: Boolean,
    enabled: Boolean,
    onLoad: () -> Unit,
    onSelect: (DouyinDomScript.Conversation) -> Unit
) {
    SectionCard(title) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (conversations.isEmpty()) "尚未加载会话" else "共 " + conversations.size + " 个会话",
                    Modifier.weight(1f),
                    fontSize = 13.sp,
                    color = Color.Gray
                )
                TextButton(onClick = onLoad, enabled = enabled && !loading) {
                    Text(if (loading) "加载中…" else "加载会话")
                }
            }
            if (loading) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                    CircularProgressIndicator(Modifier.height(24.dp).width(24.dp))
                }
            }
            LazyColumn(Modifier.fillMaxWidth().height(180.dp)) {
                items(conversations, key = { it.id.ifBlank { it.name } }) { conversation ->
                    val isSelected = if (conversation.id.isNotBlank()) {
                        selected?.id == conversation.id
                    } else {
                        selected?.name == conversation.name
                    }
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { onSelect(conversation) }
                            .background(
                                if (isSelected) IosColors.Accent.copy(alpha = 0.10f) else Color.Transparent
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(conversation.name, Modifier.weight(1f), fontSize = 15.sp)
                        if (isSelected) {
                            Text("已选", color = IosColors.Accent, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
