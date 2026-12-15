package com.callme.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callme.app.data.local.ChatMessageEntity
import com.callme.app.domain.SummonStateMachine
import com.callme.app.model.ConnectionStatus
import com.callme.app.model.PeerInfo
import com.callme.app.model.UserSession
import com.callme.app.ui.theme.SummonOrange
import com.callme.app.ui.theme.WeChatGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    session: UserSession,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    connectionStatus: ConnectionStatus,
    lastError: String?,
    messages: List<ChatMessageEntity>,
    peers: List<PeerInfo>,
    summonSnapshot: SummonStateMachine.SummonSnapshot,
    onSendMessage: (String) -> Boolean,
    onSummonClick: () -> Unit,
    onAckClick: () -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onReconnect: () -> Unit,
    onLogout: () -> Unit
) {
    var showLogoutConfirm by remember { mutableStateOf(false) }

    val onlineCount = peers.count { it.online }
    val statusColor = when (connectionStatus) {
        ConnectionStatus.CONNECTED -> WeChatGreen
        ConnectionStatus.CONNECTING, ConnectionStatus.RECONNECTING -> Color(0xFFFFA726)
        ConnectionStatus.ERROR, ConnectionStatus.DISCONNECTED -> Color(0xFFE53935)
    }
    val statusLabel = when (connectionStatus) {
        ConnectionStatus.CONNECTED -> "在线 · ${onlineCount}人"
        ConnectionStatus.CONNECTING -> "连接中..."
        ConnectionStatus.RECONNECTING -> "重连中..."
        ConnectionStatus.ERROR -> "连接异常"
        ConnectionStatus.DISCONNECTED -> "未连接"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (selectedTab == 0) "群聊 (${session.nickname})" else "摇人 (${session.nickname})",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1A1A1A)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = statusLabel,
                                fontSize = 12.sp,
                                color = Color(0xFF666666)
                            )
                        }
                    }
                },
                actions = {
                    if (connectionStatus == ConnectionStatus.ERROR || connectionStatus == ConnectionStatus.DISCONNECTED) {
                        IconButton(onClick = onReconnect) {
                            Icon(Icons.Default.Refresh, contentDescription = "重连")
                        }
                    }
                    IconButton(onClick = { onToggleSound(!session.soundEnabled) }) {
                        Icon(
                            imageVector = if (session.soundEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                            contentDescription = if (session.soundEnabled) "关闭提示音" else "开启提示音"
                        )
                    }
                    IconButton(onClick = { showLogoutConfirm = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = "退出登录"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFFF7F7F7)
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFFF7F7F7)) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { onSelectTab(0) },
                    icon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "聊天") },
                    label = { Text("聊天") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { onSelectTab(1) },
                    icon = {
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = "摇人",
                            tint = if (summonSnapshot.shouldVibrate) SummonOrange else Color.Unspecified
                        )
                    },
                    label = { Text("摇人") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            if (lastError != null && connectionStatus == ConnectionStatus.ERROR) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFFEBEE))
                        .clickable { onReconnect() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "连接失败：$lastError（点此重试）",
                        color = Color(0xFFC62828),
                        fontSize = 12.sp
                    )
                }
            }

            // If user is on Chat tab while someone is summoning them, show a quick banner
            if (selectedTab == 0 && summonSnapshot.shouldVibrate) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SummonOrange)
                        .clickable { onSelectTab(1) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🔔 ${summonSnapshot.activeInitiatorName ?: "好友"} 正在摇人！点此切到「摇人」页点收到",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (selectedTab == 0) {
                ChatTab(
                    messages = messages,
                    myDeviceId = session.deviceId,
                    isConnected = connectionStatus == ConnectionStatus.CONNECTED,
                    onSendMessage = onSendMessage,
                    modifier = Modifier.weight(1f)
                )
            } else {
                SummonTab(
                    snapshot = summonSnapshot,
                    peers = peers,
                    connectionStatus = connectionStatus,
                    onSummonClick = onSummonClick,
                    onAckClick = onAckClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("退出当前群组？") },
            text = { Text("退出后将断开实时连接并停止后台保活，你可以随时使用口令重新登录。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirm = false
                        onLogout()
                    }
                ) {
                    Text("退出登录", color = Color(0xFFE53935))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}
