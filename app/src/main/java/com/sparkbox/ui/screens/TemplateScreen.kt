package com.sparkbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkbox.domain.SparkService

@Composable
fun TemplateScreen(
    initial: List<String>,
    onSave: (List<String>) -> Unit,
    onCancel: () -> Unit
) {
    var items by remember(initial) {
        mutableStateOf(initial.ifEmpty { SparkService.DEFAULT_TEMPLATES })
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) { Text("取消") }
            Text(
                "消息模板",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
            TextButton(onClick = { onSave(items) }) { Text("保存") }
        }
        Text(
            "每天从模板中随机选一条。可用变量：{date} 日期、{days} 天数、{nickname} 对方昵称、{time} 时间。每条最多 50 字。",
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            fontSize = 12.sp,
            color = Color.Gray
        )
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)
        ) {
            itemsIndexed(items) { index, value ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { newValue ->
                            items = items.toMutableList().also { it[index] = newValue }
                        },
                        label = { Text("模板 " + (index + 1)) },
                        modifier = Modifier.weight(1f),
                        maxLines = 3
                    )
                    TextButton(onClick = {
                        items = items.toMutableList().also { it.removeAt(index) }
                    }) {
                        Text("删除")
                    }
                }
            }
        }
        TextButton(
            onClick = { items = items + "" },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Text("新增一条")
        }
        Spacer(Modifier.padding(bottom = 16.dp))
    }
}
