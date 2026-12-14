package com.sparkbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkbox.webview.LoginMethod

/** 从底部弹出的登录方式选择：扫码 / 账号 / Cookie 导入。 */
@Composable
fun LoginMethodPicker(
    slot: Int,
    preferred: LoginMethod? = null,
    onSelect: (LoginMethod) -> Unit,
    onCancel: () -> Unit
) {
    val label = if (slot == 0) "A" else "B"
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable { onCancel() }
    ) {
        Column(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                .background(
                    MaterialTheme.colorScheme.surface,
                    RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                )
                .padding(20.dp)
        ) {
            Text("选择登录方式", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("账号 " + label, fontSize = 13.sp, color = Color.Gray)
            Spacer(Modifier.height(8.dp))
            (listOfNotNull(preferred) + LoginMethod.values().filter { it != preferred })
                .forEach { method ->
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect(method) }
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(method.label + if (method == preferred) "  · 上次使用" else "", fontSize = 16.sp)
                        Text(method.detail, fontSize = 12.sp, color = Color.Gray)
                    }
                    Text("›", fontSize = 22.sp, color = Color.Gray)
                }
                HorizontalDivider(color = Color(0x22888888))
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                Text("取消")
            }
        }
    }
}
