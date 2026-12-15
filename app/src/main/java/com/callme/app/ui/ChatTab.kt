package com.callme.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callme.app.data.local.ChatMessageEntity
import com.callme.app.model.MessageKind
import com.callme.app.ui.theme.AvatarPalette
import com.callme.app.ui.theme.WeChatBg
import com.callme.app.ui.theme.WeChatBubbleGreen
import com.callme.app.ui.theme.WeChatGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatTab(
    messages: List<ChatMessageEntity>,
    myDeviceId: String,
    isConnected: Boolean,
    onSendMessage: (String) -> Boolean,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    var hasScrolledInitially by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            if (!hasScrolledInitially) {
                listState.scrollToItem(messages.size - 1)
                hasScrolledInitially = true
            } else {
                listState.animateScrollToItem(messages.size - 1)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WeChatBg)
            .imePadding()
    ) {
        if (messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "还没有消息，发句话和群友打个招呼吧",
                    color = Color(0xFF888888),
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(messages, key = { it.msgId }) { msg ->
                    when (msg.kind) {
                        MessageKind.SYSTEM_SUMMON.name -> SystemEventPill(
                            text = "🔔 ${msg.text}  ${timeFormatter.format(Date(msg.timestamp))}",
                            bgColor = Color(0xFFFFEDE6),
                            textColor = Color(0xFFD84315)
                        )
                        MessageKind.SYSTEM_ACK.name -> SystemEventPill(
                            text = "✅ ${msg.text}  ${timeFormatter.format(Date(msg.timestamp))}",
                            bgColor = Color(0xFFE3F7EA),
                            textColor = Color(0xFF068A45)
                        )
                        else -> ChatBubbleRow(
                            message = msg,
                            isSelf = msg.senderId == myDeviceId,
                            timeText = timeFormatter.format(Date(msg.timestamp))
                        )
                    }
                }
            }
        }

        // WeChat-style bottom composer bar
        Surface(
            color = Color(0xFFF7F7F7),
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                TextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = if (isConnected) "发消息..." else "连接中，恢复后可发消息...",
                            fontSize = 15.sp,
                            color = Color(0xFF999999)
                        )
                    },
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (isConnected && inputText.isNotBlank() && onSendMessage(inputText)) {
                                inputText = ""
                            }
                        }
                    ),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = {
                        if (isConnected && inputText.isNotBlank() && onSendMessage(inputText)) {
                            inputText = ""
                        }
                    },
                    enabled = isConnected && inputText.isNotBlank(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WeChatGreen,
                        disabledContainerColor = Color(0xFFD8D8D8),
                        contentColor = Color.White,
                        disabledContentColor = Color(0xFF999999)
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("发送", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun SystemEventPill(
    text: String,
    bgColor: Color,
    textColor: Color
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(bgColor)
                .padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun ChatBubbleRow(
    message: ChatMessageEntity,
    isSelf: Boolean,
    timeText: String
) {
    val avatarColor = AvatarPalette[message.avatarColor.mod(AvatarPalette.size)]
    val initial = message.senderName.firstOrNull()?.toString()?.uppercase() ?: "?"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isSelf) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isSelf) {
            AvatarBox(initial = initial, color = avatarColor)
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(
            horizontalAlignment = if (isSelf) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 270.dp)
        ) {
            if (!isSelf) {
                Text(
                    text = message.senderName,
                    fontSize = 12.sp,
                    color = Color(0xFF666666),
                    modifier = Modifier.padding(start = 2.dp, bottom = 3.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(
                    topStart = if (isSelf) 12.dp else 4.dp,
                    topEnd = if (isSelf) 4.dp else 12.dp,
                    bottomStart = 12.dp,
                    bottomEnd = 12.dp
                ),
                color = if (isSelf) WeChatBubbleGreen else Color.White,
                shadowElevation = 0.5.dp
            ) {
                Text(
                    text = message.text,
                    fontSize = 16.sp,
                    color = Color(0xFF1A1A1A),
                    lineHeight = 22.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }

            Text(
                text = timeText,
                fontSize = 10.sp,
                color = Color(0xFF999999),
                modifier = Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp)
            )
        }

        if (isSelf) {
            Spacer(modifier = Modifier.width(8.dp))
            AvatarBox(initial = initial, color = avatarColor)
        }
    }
}

@Composable
private fun AvatarBox(initial: String, color: Color) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
