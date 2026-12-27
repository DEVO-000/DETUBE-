package com.nothingtube.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nothingtube.app.data.DpiReportSender
import com.nothingtube.app.data.NothingHaptics
import com.nothingtube.app.ui.theme.NothingColors
import kotlinx.coroutines.launch

@Composable
fun SupportFormCard(
    primaryFg: Color,
    secondaryFg: Color,
    isLight: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val categories = remember { listOf("Баг / Ошибка", "Обход DPI", "Идея", "Вопрос") }
    var selectedCat by remember { mutableStateOf(categories.first()) }
    var contactInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }
    var attachDiag by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var resultText by remember { mutableStateOf<String?>(null) }
    var isSuccess by remember { mutableStateOf(false) }
    val fieldBg = if (isLight) Color(0xFFF3F4F8) else Color(0xFF1A1D26)

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(16.dp)
    ) {
        Text(
            text = "Написать в поддержку",
            color = primaryFg,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp
        )
        Text(
            text = "Сообщение придёт напрямую разработчику в Telegram. Укажи свой @username, если нужен ответ.",
            color = secondaryFg,
            fontSize = 12.5.sp,
            lineHeight = 18.sp
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            categories.forEach { cat ->
                val active = selectedCat == cat
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) NothingColors.Red else fieldBg)
                        .border(0.8.dp, if (active) NothingColors.Red else NothingColors.Border, CircleShape)
                        .clickable {
                            NothingHaptics.tick()
                            selectedCat = cat
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = cat,
                        color = if (active) Color.White else primaryFg,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 12.sp
                    )
                }
            }
        }

        OutlinedTextField(
            value = contactInput,
            onValueChange = { contactInput = it },
            placeholder = { Text("Ваш @username в Telegram (необязательно)", color = secondaryFg, fontSize = 12.5.sp) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = fieldBg,
                unfocusedContainerColor = fieldBg,
                focusedBorderColor = NothingColors.Red,
                unfocusedBorderColor = NothingColors.Border,
                focusedTextColor = primaryFg,
                unfocusedTextColor = primaryFg,
                cursorColor = NothingColors.Red
            ),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = messageInput,
            onValueChange = {
                messageInput = it
                resultText = null
            },
            placeholder = { Text("Опишите проблему, ошибку или идею...", color = secondaryFg, fontSize = 13.sp) },
            minLines = 4,
            maxLines = 7,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = fieldBg,
                unfocusedContainerColor = fieldBg,
                focusedBorderColor = NothingColors.Red,
                unfocusedBorderColor = NothingColors.Border,
                focusedTextColor = primaryFg,
                unfocusedTextColor = primaryFg,
                cursorColor = NothingColors.Red
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(fieldBg)
                .border(0.75.dp, NothingColors.Border, RoundedCornerShape(14.dp))
                .clickable { attachDiag = !attachDiag }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text("Прикрепить данные устройства", color = primaryFg, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                Text("Модель, Android, тип сети и последние логи (без аккаунта)", color = secondaryFg, fontSize = 11.sp)
            }
            Switch(
                checked = attachDiag,
                onCheckedChange = { attachDiag = it },
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = NothingColors.Red)
            )
        }

        if (!resultText.isNullOrBlank()) {
            Text(
                text = resultText ?: "",
                color = if (isSuccess) Color(0xFF30D158) else NothingColors.Red,
                fontWeight = FontWeight.Medium,
                fontSize = 12.5.sp
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(if (!sending && messageInput.trim().length >= 3) NothingColors.Red else fieldBg)
                .clickable(enabled = !sending && messageInput.trim().length >= 3) {
                    sending = true
                    resultText = null
                    NothingHaptics.tap()
                    scope.launch {
                        val res = DpiReportSender.sendSupportMessage(
                            context = context,
                            category = selectedCat,
                            userContact = contactInput,
                            message = messageInput,
                            includeDiagnostics = attachDiag
                        )
                        res.onSuccess { msg ->
                            isSuccess = true
                            resultText = msg
                            messageInput = ""
                            NothingHaptics.confirm()
                        }.onFailure { err ->
                            isSuccess = false
                            resultText = err.message ?: "Не удалось отправить сообщение"
                        }
                        sending = false
                    }
                }
                .padding(vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (sending) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                } else {
                    Icon(Icons.Rounded.Send, contentDescription = null, tint = if (messageInput.trim().length >= 3) Color.White else secondaryFg, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (sending) "Отправка..." else "Отправить в Telegram",
                    color = if (sending || messageInput.trim().length >= 3) Color.White else secondaryFg,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp
                )
            }
        }
    }
}
