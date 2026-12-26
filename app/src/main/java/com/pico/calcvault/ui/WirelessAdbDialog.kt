package com.pico.calcvault.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pico.calcvault.backend.WirelessAdbDiscovery
import com.pico.calcvault.ui.theme.AccentAmber
import com.pico.calcvault.ui.theme.AccentPrimary
import com.pico.calcvault.ui.theme.AccentTeal
import com.pico.calcvault.ui.theme.BgPrimary
import com.pico.calcvault.ui.theme.BgSurface
import com.pico.calcvault.ui.theme.BorderSubtle
import com.pico.calcvault.ui.theme.TextPrimary
import com.pico.calcvault.ui.theme.TextSecondary

@Composable
fun WirelessAdbDialog(
    hasPairedBefore: Boolean,
    isBusy: Boolean,
    feedbackMessage: String?,
    onAutoConnect: (fallbackHost: String?, fallbackPort: Int?) -> Unit,
    onPairAndConnect: (
        host: String,
        port: Int,
        code: String,
        fallbackConnectHost: String?,
        fallbackConnectPort: Int?
    ) -> Unit,
    onManualConnect: (host: String, port: Int) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val discovery = remember(context) { WirelessAdbDiscovery(context) }
    val pairingEndpoint by discovery.pairingEndpoint.collectAsState()
    val connectEndpoint by discovery.connectEndpoint.collectAsState()

    var showPairingMode by remember(hasPairedBefore) { mutableStateOf(!hasPairedBefore) }
    var showManualPort by remember { mutableStateOf(false) }

    var pairingHost by remember { mutableStateOf("127.0.0.1") }
    var pairingPortText by remember { mutableStateOf("") }
    var pairingCode by remember { mutableStateOf("") }

    var connectHost by remember { mutableStateOf("127.0.0.1") }
    var connectPortText by remember { mutableStateOf("") }

    DisposableEffect(discovery) {
        discovery.start()
        onDispose { discovery.stop() }
    }

    LaunchedEffect(pairingEndpoint) {
        pairingEndpoint?.let { ep ->
            pairingHost = ep.host
            pairingPortText = ep.port.toString()
        }
    }

    LaunchedEffect(connectEndpoint) {
        connectEndpoint?.let { ep ->
            connectHost = ep.host
            connectPortText = ep.port.toString()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.70f)
                .clip(RoundedCornerShape(24.dp))
                .background(BgSurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(24.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Minimal header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (showPairingMode) "激活隐藏权限" else "连接无线调试",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = TextSecondary)
                }
            }

            // Feedback bar (only visible when busy or has feedback)
            if (isBusy || feedbackMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentAmber.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = AccentAmber
                        )
                    }
                    Text(
                        text = feedbackMessage ?: "处理中…",
                        color = TextPrimary,
                        fontSize = 13.sp
                    )
                }
            }

            if (showPairingMode) {
                // Step 1: Open Wireless Debugging
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(BgPrimary)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StepBadge("1")
                        Text(
                            text = "打开「无线调试」→ 点「使用配对码配对设备」",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    OutlinedButton(
                        onClick = { openWirelessDebugSettings(context) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("打开无线调试")
                    }
                }

                // Step 2: Enter 6-digit pairing code
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(BgPrimary)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StepBadge("2")
                            Text(
                                text = "输入 6 位配对码",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        if (pairingEndpoint != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = AccentTeal,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "已识别端口 ${pairingEndpoint!!.port}",
                                    color = AccentTeal,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            Text(
                                text = "等待系统配对弹窗…",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (pairingEndpoint == null || showManualPort) {
                            OutlinedTextField(
                                value = pairingPortText,
                                onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) pairingPortText = it },
                                label = { Text("配对端口") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(0.75f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                        OutlinedTextField(
                            value = pairingCode,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pairingCode = it },
                            label = { Text("6 位配对码") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Button(
                            onClick = {
                                val port = pairingPortText.toIntOrNull() ?: 0
                                onPairAndConnect(
                                    pairingHost,
                                    port,
                                    pairingCode,
                                    connectEndpoint?.host,
                                    connectEndpoint?.port
                                )
                            },
                            enabled = !isBusy && pairingPortText.isNotEmpty() && pairingCode.length == 6,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary),
                            modifier = Modifier.height(56.dp)
                        ) {
                            Text("配对并连接", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Subtle bottom links
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showManualPort) "隐藏端口框" else "手动填端口",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showManualPort = !showManualPort }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "已安装 Shizuku？直接授权",
                        color = AccentPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onDismiss()
                                onRequestShizukuPermission()
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            } else {
                // Already paired: clean one-tap reconnect mode
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(BgPrimary)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "打开系统「无线调试」开关后，点击立即连接即可恢复隐藏功能。",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { openWirelessDebugSettings(context) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Text("打开无线调试")
                        }
                        Button(
                            onClick = { onAutoConnect(connectEndpoint?.host, connectEndpoint?.port) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary),
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Text("立即连接", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (showManualPort) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = connectPortText,
                                onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) connectPortText = it },
                                label = { Text("连接端口") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedButton(
                                onClick = {
                                    val port = connectPortText.toIntOrNull() ?: 0
                                    onManualConnect(connectHost, port)
                                },
                                enabled = !isBusy && connectPortText.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(56.dp)
                            ) {
                                Text("连接")
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { showPairingMode = true; showManualPort = false }) {
                        Text("重新配对", color = TextSecondary, fontSize = 12.sp)
                    }
                    TextButton(onClick = { showManualPort = !showManualPort }) {
                        Text(
                            if (showManualPort) "收起手动端口" else "手动输入端口",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepBadge(number: String) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(AccentPrimary),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = number,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun openWirelessDebugSettings(context: Context) {
    val args = Bundle().apply {
        putString(":settings:fragment_args_key", "toggle_adb_wireless")
    }
    val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
        putExtra(":settings:show_fragment_args", args)
    }
    val opened = runCatching { context.startActivity(devIntent) }.isSuccess
    if (!opened) {
        val fallback = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }
}
