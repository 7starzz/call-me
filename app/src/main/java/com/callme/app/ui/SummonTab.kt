package com.callme.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callme.app.domain.SummonStateMachine
import com.callme.app.model.ConnectionStatus
import com.callme.app.model.PeerInfo
import com.callme.app.ui.theme.DisabledGrayBg
import com.callme.app.ui.theme.DisabledGrayText
import com.callme.app.ui.theme.SummonOrange
import com.callme.app.ui.theme.WeChatBg
import com.callme.app.ui.theme.WeChatGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SummonTab(
    snapshot: SummonStateMachine.SummonSnapshot,
    peers: List<PeerInfo>,
    connectionStatus: ConnectionStatus,
    onSummonClick: () -> Unit,
    onAckClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = connectionStatus == ConnectionStatus.CONNECTED
    val summonEnabled = isConnected && snapshot.canSummon
    val ackEnabled = snapshot.canAck

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WeChatBg)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Status & Online Peers Header Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                val onlineCount = peers.count { it.online }
                Text(
                    text = "群成员状态（$onlineCount/${peers.size.coerceAtLeast(1)} 在线）",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF555555)
                )
                Spacer(modifier = Modifier.height(10.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    peers.forEach { peer ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (peer.online) Color(0xFFEAF9F0) else Color(0xFFF2F2F2))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (peer.online) WeChatGreen else Color(0xFFBBBBBB))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = peer.nickname,
                                fontSize = 12.sp,
                                color = if (peer.online) Color(0xFF1A1A1A) else Color(0xFF888888)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val statusBanner = buildStatusBanner(snapshot, isConnected)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(statusBanner.bgColor)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = statusBanner.text,
                        color = statusBanner.textColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Button 1: 摇人
        val summonLabel = when {
            !isConnected -> "摇人（连接中...）"
            snapshot.isInCooldown -> "摇人 (${snapshot.cooldownRemainingSec}s)"
            snapshot.isInActiveWindow -> "摇人中 (${snapshot.activeSummonRemainingSec}s)"
            else -> "摇人"
        }

        Button(
            onClick = onSummonClick,
            enabled = summonEnabled,
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = SummonOrange,
                contentColor = Color.White,
                disabledContainerColor = DisabledGrayBg,
                disabledContentColor = DisabledGrayText
            ),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 6.dp,
                disabledElevation = 0.dp
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = summonLabel,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Button 2: 收到
        val ackLabel = when {
            snapshot.shouldVibrate -> "收到（点击停止震动）"
            else -> "收到"
        }

        Button(
            onClick = onAckClick,
            enabled = ackEnabled,
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = WeChatGreen,
                contentColor = Color.White,
                disabledContainerColor = Color(0xFFE0E0E0),
                disabledContentColor = Color(0xFF9E9E9E)
            ),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 6.dp,
                disabledElevation = 0.dp
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = ackLabel,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))
    }
}

private data class StatusBanner(
    val text: String,
    val bgColor: Color,
    val textColor: Color
)

private fun buildStatusBanner(
    snapshot: SummonStateMachine.SummonSnapshot,
    isConnected: Boolean
): StatusBanner {
    return when {
        !isConnected -> StatusBanner(
            text = "正在连接群组网络，连上后即可摇人",
            bgColor = Color(0xFFF5F5F5),
            textColor = Color(0xFF777777)
        )
        snapshot.shouldVibrate -> StatusBanner(
            text = "🔔 ${snapshot.activeInitiatorName ?: "好友"} 正在摇人！本机震动提醒中（剩余 ${snapshot.activeSummonRemainingSec}s）",
            bgColor = Color(0xFFFFEDE6),
            textColor = Color(0xFFD84315)
        )
        snapshot.isInActiveWindow && snapshot.isInCooldown -> StatusBanner(
            text = "✅ ${snapshot.firstAckByName ?: "群友"} 已点收到，全员冷却中（剩余 ${snapshot.cooldownRemainingSec}s）",
            bgColor = Color(0xFFE3F7EA),
            textColor = Color(0xFF068A45)
        )
        snapshot.isInActiveWindow -> StatusBanner(
            text = "📣 ${snapshot.activeInitiatorName ?: ""} 正在摇人中（剩余 ${snapshot.activeSummonRemainingSec}s）",
            bgColor = Color(0xFFFFF4E5),
            textColor = Color(0xFFE65100)
        )
        snapshot.isInCooldown -> StatusBanner(
            text = "⏳ ${snapshot.lastAckByName?.let { "${it} 已收到 · " } ?: ""}全员冷却中，${snapshot.cooldownRemainingSec} 秒后可再次摇人",
            bgColor = Color(0xFFF0F0F0),
            textColor = Color(0xFF555555)
        )
        else -> StatusBanner(
            text = "当前空闲 · 点击「摇人」可让其他所有成员手机震动 10 秒",
            bgColor = Color(0xFFF7F7F7),
            textColor = Color(0xFF666666)
        )
    }
}
