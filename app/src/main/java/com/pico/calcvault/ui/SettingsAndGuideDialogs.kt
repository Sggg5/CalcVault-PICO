package com.pico.calcvault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pico.calcvault.backend.BackendStatus
import com.pico.calcvault.ui.theme.AccentDanger
import com.pico.calcvault.ui.theme.AccentPrimary
import com.pico.calcvault.ui.theme.AccentTeal
import com.pico.calcvault.ui.theme.BgPrimary
import com.pico.calcvault.ui.theme.BgSurface
import com.pico.calcvault.ui.theme.BorderSubtle
import com.pico.calcvault.ui.theme.TextPrimary
import com.pico.calcvault.ui.theme.TextSecondary

@Composable
fun SettingsDialog(
    backendStatus: BackendStatus,
    autoRehideOnExit: Boolean,
    autoRehideOnScreenOff: Boolean,
    rehideDelaySeconds: Int,
    onToggleAutoRehideOnExit: (Boolean) -> Unit,
    onToggleAutoRehideOnScreenOff: (Boolean) -> Unit,
    onChangeRehideDelay: (Int) -> Unit,
    onChangePin: (String) -> Boolean,
    onOpenWirelessAdb: () -> Unit,
    onOpenGuide: () -> Unit,
    onRestoreAllApps: () -> Unit,
    onDismiss: () -> Unit
) {
    var exitEnabled by remember(autoRehideOnExit) { mutableStateOf(autoRehideOnExit) }
    var screenOffEnabled by remember(autoRehideOnScreenOff) { mutableStateOf(autoRehideOnScreenOff) }
    var delaySec by remember(rehideDelaySeconds) { mutableIntStateOf(rehideDelaySeconds) }

    var showPinEditor by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var pinFeedback by remember { mutableStateOf<String?>(null) }
    var confirmRestoreAll by remember { mutableStateOf(false) }

    val statusText = when (backendStatus) {
        BackendStatus.DEVICE_OWNER_READY -> "Device Owner 已激活"
        BackendStatus.WIRELESS_ADB_READY -> "内置无线调试已连接"
        BackendStatus.SHIZUKU_READY -> "Shizuku 已连接"
        BackendStatus.CONNECTING -> "正在连接…"
        BackendStatus.SHIZUKU_PERMISSION_REQUIRED -> "等待 Shizuku 授权"
        BackendStatus.NOT_ACTIVATED -> "未激活"
    }
    val statusColor = when (backendStatus) {
        BackendStatus.DEVICE_OWNER_READY,
        BackendStatus.WIRELESS_ADB_READY,
        BackendStatus.SHIZUKU_READY -> AccentTeal
        else -> TextSecondary
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .clip(RoundedCornerShape(24.dp))
                .background(BgSurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(24.dp))
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("设置", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = TextSecondary)
                }
            }

            // Group 1: Connection
            SettingsGroupCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("权限连接", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(statusText, color = statusColor, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenWirelessAdb()
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("管理")
                    }
                }
            }

            // Group 2: Auto-rehide
            SettingsGroupCard {
                SettingSwitchRow(
                    title = "退出应用后自动隐藏",
                    checked = exitEnabled,
                    onCheckedChange = {
                        exitEnabled = it
                        onToggleAutoRehideOnExit(it)
                    }
                )
                SettingSwitchRow(
                    title = "息屏时立即隐藏",
                    checked = screenOffEnabled,
                    onCheckedChange = {
                        screenOffEnabled = it
                        onToggleAutoRehideOnScreenOff(it)
                    }
                )
                if (exitEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("退出延迟", color = TextSecondary, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(3, 6, 15).forEach { sec ->
                                FilterChip(
                                    selected = delaySec == sec,
                                    onClick = {
                                        delaySec = sec
                                        onChangeRehideDelay(sec)
                                    },
                                    label = { Text("${sec}秒") }
                                )
                            }
                        }
                    }
                }
            }

            // Group 3: Security & Recovery
            SettingsGroupCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showPinEditor = !showPinEditor }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("修改解锁密码", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        text = if (showPinEditor) "收起" else "修改",
                        color = AccentPrimary,
                        fontSize = 13.sp
                    )
                }

                if (showPinEditor) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) newPin = it },
                            placeholder = { Text("4-8 位新数字密码") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Button(
                            onClick = {
                                if (newPin.length in 4..8 && onChangePin(newPin)) {
                                    newPin = ""
                                    pinFeedback = "密码已更新"
                                    showPinEditor = false
                                } else {
                                    pinFeedback = "请输入 4-8 位数字"
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
                        ) {
                            Text("保存")
                        }
                    }
                }
                pinFeedback?.let {
                    Text(it, color = AccentTeal, fontSize = 12.sp)
                }

                Spacer(Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("恢复所有已隐藏应用", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    if (!confirmRestoreAll) {
                        TextButton(onClick = { confirmRestoreAll = true }) {
                            Text("全部恢复", color = AccentDanger)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { confirmRestoreAll = false }) {
                                Text("取消", color = TextSecondary)
                            }
                            Button(
                                onClick = {
                                    confirmRestoreAll = false
                                    onRestoreAllApps()
                                    onDismiss()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentDanger),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("确认")
                            }
                        }
                    }
                }
            }

            // Quiet footer link for advanced / emergency recovery help
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenGuide()
                    }
                ) {
                    Text("高级帮助与应急命令", color = TextSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BgPrimary)
            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        content()
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun ActivationGuideDialog(
    onOpenWirelessAdb: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .clip(RoundedCornerShape(24.dp))
                .background(BgSurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(24.dp))
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("高级帮助", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = TextSecondary)
                }
            }

            HelpRow(
                title = "内置无线调试（推荐）",
                body = "需连接 Wi-Fi，首次在「开发者选项 → 无线调试」用 6 位配对码配对一次；头显重启后重新打开「无线调试」开关点连接即可。"
            )
            HelpRow(
                title = "外部 Shizuku / Device Owner",
                body = "若已运行 Shizuku 可直接授权；未登录账号的新设备可用电脑执行：\nadb shell dpm set-device-owner com.pico.calcvault/.admin.VaultDeviceAdminReceiver"
            )
            HelpRow(
                title = "忘记密码应急恢复",
                body = "连电脑执行即可恢复指定应用：\nadb shell pm enable --user 0 <应用包名>"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = {
                        onRequestShizukuPermission()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("授权 Shizuku")
                }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = {
                        onDismiss()
                        onOpenWirelessAdb()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
                ) {
                    Text("去配对")
                }
            }
        }
    }
}

@Composable
private fun HelpRow(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BgPrimary)
            .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(
            text = body,
            color = TextSecondary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 18.sp
        )
    }
}
