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
    blockScreenshotsInVault: Boolean,
    onToggleAutoRehideOnExit: (Boolean) -> Unit,
    onToggleAutoRehideOnScreenOff: (Boolean) -> Unit,
    onChangeRehideDelay: (Int) -> Unit,
    onToggleBlockScreenshots: (Boolean) -> Unit,
    onChangePin: (String) -> Boolean,
    onOpenAdbGuide: () -> Unit,
    onRestoreAllApps: () -> Unit,
    onDismiss: () -> Unit
) {
    var exitEnabled by remember(autoRehideOnExit) { mutableStateOf(autoRehideOnExit) }
    var screenOffEnabled by remember(autoRehideOnScreenOff) { mutableStateOf(autoRehideOnScreenOff) }
    var delaySec by remember(rehideDelaySeconds) { mutableIntStateOf(rehideDelaySeconds) }
    var blockShotsEnabled by remember(blockScreenshotsInVault) { mutableStateOf(blockScreenshotsInVault) }

    var showPinEditor by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var pinFeedback by remember { mutableStateOf<String?>(null) }
    var confirmRestoreAll by remember { mutableStateOf(false) }

    val statusText = when (backendStatus) {
        BackendStatus.DEVICE_OWNER_READY -> "Device Owner 已激活"
        BackendStatus.SHIZUKU_READY -> "ADB 授权已就绪"
        BackendStatus.CONNECTING -> "正在连接…"
        BackendStatus.SHIZUKU_PERMISSION_REQUIRED -> "等待点击允许授权"
        BackendStatus.NOT_ACTIVATED -> "未激活"
    }
    val statusColor = when (backendStatus) {
        BackendStatus.DEVICE_OWNER_READY,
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

            // Group 1: ADB Authorization
            SettingsGroupCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ADB 授权", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(statusText, color = statusColor, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenAdbGuide()
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("授权/说明")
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
                SettingSwitchRow(
                    title = "私密空间防截屏",
                    checked = blockShotsEnabled,
                    onCheckedChange = {
                        blockShotsEnabled = it
                        onToggleBlockScreenshots(it)
                    }
                )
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
fun AdbGuideDialog(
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
                Text("ADB 激活命令", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = TextSecondary)
                }
            }

            HelpRow(
                title = "方式一（推荐，无需删账号）：ADB 启动 Shizuku",
                body = "1. 电脑连接头显后运行项目脚本：\nscripts\\start-shizuku.ps1\n" +
                    "2. 然后点击下方「立即授权」并选择「始终允许」。\n" +
                    "（注意：头显重启后重新运行一次脚本即可。）"
            )
            HelpRow(
                title = "方式二（重启永久生效，需未登录账号）",
                body = "adb shell dpm set-device-owner com.pico.calcvault/.admin.VaultDeviceAdminReceiver"
            )
            HelpRow(
                title = "忘记密码应急恢复",
                body = "adb shell pm enable --user 0 <应用包名>"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("关闭")
                }
                Spacer(Modifier.height(0.dp).padding(horizontal = 5.dp))
                Button(
                    onClick = {
                        onRequestShizukuPermission()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
                ) {
                    Text("立即授权")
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
