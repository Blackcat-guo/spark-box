package com.sparkbox.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkbox.backup.BackupManager
import com.sparkbox.ui.components.SectionCard
import com.sparkbox.ui.theme.IosColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            try {
                val bytes = BackupManager.export(context, password.toCharArray())
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("无法写入备份文件")
                }
                message = "备份已导出：" + bytes.size + " 字节"
            } catch (e: Exception) {
                message = "导出失败：" + (e.message ?: e.javaClass.simpleName)
            } finally {
                busy = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.readBytes()
                        ?: error("无法读取备份文件")
                }
                val result = BackupManager.import(context, bytes, password.toCharArray())
                message = "导入完成：账号 " + result.accountsRestored +
                    "，绑定 " + result.bindingsRestored + "，跳过 " + result.skipped
            } catch (e: Exception) {
                message = "导入失败：" + (e.message ?: e.javaClass.simpleName)
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("返回") }
            Text(
                "加密备份",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.padding(end = 48.dp))
        }

        SectionCard("备份口令") {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("至少 6 位口令") },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            Text(
                "口令用于加密 .spark 文件，不会保存。忘记口令将无法恢复备份。备份内含账号 Cookie，请妥善保管文件。",
                Modifier.padding(horizontal = 16.dp),
                fontSize = 12.sp,
                color = Color.Gray
            )
        }

        if (message.isNotBlank()) {
            Text(
                message,
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                fontSize = 13.sp,
                color = if (message.contains("失败")) IosColors.Danger else IosColors.Success
            )
        }

        Button(
            onClick = {
                if (password.length < 6) {
                    message = "口令至少 6 位"
                } else {
                    exportLauncher.launch("sparkbox-backup.spark")
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(if (busy) "处理中…" else "导出备份", fontSize = 16.sp)
        }

        Button(
            onClick = {
                if (password.length < 6) {
                    message = "口令至少 6 位"
                } else {
                    importLauncher.launch(arrayOf("application/octet-stream", "application/zip", "*/*"))
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("导入备份", fontSize = 16.sp)
        }

        Text(
            "导入会覆盖同槽位账号与当前绑定关系；单条数据损坏会跳过并计数。",
            Modifier.padding(16.dp),
            fontSize = 12.sp,
            color = Color.Gray
        )
    }
}
