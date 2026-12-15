package com.callme.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callme.app.model.UserSession
import com.callme.app.ui.theme.AvatarPalette
import com.callme.app.ui.theme.WeChatBg
import com.callme.app.ui.theme.WeChatGreen

@Composable
fun LoginScreen(
    draft: UserSession?,
    deviceId: String,
    onLogin: (UserSession) -> Unit
) {
    var passphrase by remember { mutableStateOf(draft?.roomPassphrase ?: "") }
    var nickname by remember { mutableStateOf(draft?.nickname ?: "") }
    var avatarColorIndex by remember { mutableIntStateOf(draft?.avatarColorIndex ?: 0) }
    var brokerUrl by remember { mutableStateOf(draft?.brokerUrl ?: UserSession.DEFAULT_BROKER_URL) }
    var showPassphrase by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WeChatBg)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(WeChatGreen),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(40.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Call Me · 摇人",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1A1A1A)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "无后台端到端加密群聊与一键摇人（2-10人）",
            fontSize = 13.sp,
            color = Color(0xFF666666)
        )

        Spacer(modifier = Modifier.height(28.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = {
                        passphrase = it
                        errorMsg = null
                    },
                    label = { Text("群组口令（约定同一口令进同一群）") },
                    placeholder = { Text("例如：Dorm302 / 铁子小队") },
                    singleLine = true,
                    visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassphrase = !showPassphrase }) {
                            Icon(
                                imageVector = if (showPassphrase) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "显示或隐藏口令"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = nickname,
                    onValueChange = {
                        if (it.length <= 16) {
                            nickname = it
                            errorMsg = null
                        }
                    },
                    label = { Text("个人昵称") },
                    placeholder = { Text("大家在群里看到的名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "选择头像颜色",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFF555555)
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AvatarPalette.forEachIndexed { index, color ->
                        val selected = index == avatarColorIndex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (selected) {
                                        Modifier.border(2.5.dp, Color(0xFF1A1A1A), CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { avatarColorIndex = index },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "中继服务器设置（默认免配置直连）",
                        fontSize = 13.sp,
                        color = Color(0xFF666666)
                    )
                    Icon(
                        imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = Color(0xFF666666)
                    )
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedTextField(
                            value = brokerUrl,
                            onValueChange = { brokerUrl = it },
                            label = { Text("MQTT Broker 地址") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(onClick = { brokerUrl = UserSession.DEFAULT_BROKER_URL }) {
                                Text("EMQX TLS(推荐)")
                            }
                            TextButton(onClick = { brokerUrl = UserSession.FALLBACK_TCP_BROKER_URL }) {
                                Text("EMQX TCP")
                            }
                        }
                    }
                }

                if (errorMsg != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMsg!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        val trimmedPass = passphrase.trim()
                        val trimmedNick = nickname.trim()
                        val trimmedBroker = brokerUrl.trim().ifEmpty { UserSession.DEFAULT_BROKER_URL }
                        val validBrokerScheme = trimmedBroker.startsWith("ssl://") ||
                            trimmedBroker.startsWith("tcp://") ||
                            trimmedBroker.startsWith("ws://") ||
                            trimmedBroker.startsWith("wss://")
                        when {
                            trimmedPass.length < 2 -> errorMsg = "群组口令至少需要 2 个字符"
                            trimmedNick.isEmpty() -> errorMsg = "请输入你的个人昵称"
                            !validBrokerScheme -> errorMsg = "中继地址需以 ssl://、tcp://、ws:// 或 wss:// 开头"
                            else -> onLogin(
                                UserSession(
                                    roomPassphrase = trimmedPass,
                                    nickname = trimmedNick,
                                    avatarColorIndex = avatarColorIndex,
                                    deviceId = deviceId,
                                    brokerUrl = trimmedBroker,
                                    soundEnabled = draft?.soundEnabled ?: true
                                )
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WeChatGreen)
                ) {
                    Text("进入群组", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
