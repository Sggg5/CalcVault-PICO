package com.pico.calcvault.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.calcvault.backend.BackendStatus
import com.pico.calcvault.backend.InstalledAppItem
import com.pico.calcvault.ui.theme.AccentAmber
import com.pico.calcvault.ui.theme.AccentDanger
import com.pico.calcvault.ui.theme.AccentPrimary
import com.pico.calcvault.ui.theme.AccentTeal
import com.pico.calcvault.ui.theme.BgPrimary
import com.pico.calcvault.ui.theme.BgSurface
import com.pico.calcvault.ui.theme.BgSurfaceElevated
import com.pico.calcvault.ui.theme.BorderSubtle
import com.pico.calcvault.ui.theme.TextPrimary
import com.pico.calcvault.ui.theme.TextSecondary

@Composable
fun VaultScreen(
    backendStatus: BackendStatus,
    vaultApps: List<InstalledAppItem>,
    tempUnlockedPackages: Set<String>,
    isBusy: Boolean,
    statusMessage: String?,
    onOpenWirelessAdb: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onRefreshStatus: () -> Unit,
    onOpenPicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onLockNow: () -> Unit,
    onLaunchApp: (InstalledAppItem) -> Unit,
    onHideApp: (InstalledAppItem) -> Unit,
    onRemoveApp: (InstalledAppItem) -> Unit
) {
    val isReady = backendStatus == BackendStatus.DEVICE_OWNER_READY ||
        backendStatus == BackendStatus.WIRELESS_ADB_READY ||
        backendStatus == BackendStatus.SHIZUKU_READY

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPrimary)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimal top header (3 clean controls)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(BgSurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(20.dp))
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(AccentPrimary.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = Color(0xFF9FB2FF)
                    )
                }
                Column {
                    Text(
                        text = "私密空间",
                        color = TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    BackendStatusBadge(
                        status = backendStatus,
                        onAction = {
                            when (backendStatus) {
                                BackendStatus.SHIZUKU_PERMISSION_REQUIRED -> onRequestShizukuPermission()
                                BackendStatus.NOT_ACTIVATED -> onOpenWirelessAdb()
                                else -> onRefreshStatus()
                            }
                        }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenPicker,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("添加")
                }

                OutlinedButton(
                    onClick = onLockNow,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("锁定")
                }

                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "设置", tint = TextSecondary)
                }
            }
        }

        // Single calm activation row when backend is not ready
        if (!isReady) {
            BackendActionBanner(
                status = backendStatus,
                onOpenWirelessAdb = onOpenWirelessAdb,
                onAuthorizeShizuku = onRequestShizukuPermission,
                onRefresh = onRefreshStatus
            )
        }

        // Inline toast / feedback bar
        if (statusMessage != null || isBusy) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BgSurfaceElevated)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = AccentPrimary
                    )
                }
                Text(
                    text = statusMessage ?: "处理中…",
                    color = TextPrimary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // Vault App Grid or Empty State
        if (vaultApps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(BgSurface)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Apps,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(52.dp)
                    )
                    Text(
                        text = "还没有隐藏任何应用",
                        color = TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "点击「添加」即可把 VR 或 2D 应用从资源库隐藏",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onOpenPicker,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("添加应用")
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 250.dp),
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(vaultApps, key = { it.packageName }) { app ->
                    VaultAppCard(
                        app = app,
                        isTempUnlocked = app.packageName in tempUnlockedPackages,
                        onLaunch = { onLaunchApp(app) },
                        onHide = { onHideApp(app) },
                        onRemove = { onRemoveApp(app) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BackendStatusBadge(status: BackendStatus, onAction: () -> Unit) {
    val (label, color) = when (status) {
        BackendStatus.DEVICE_OWNER_READY -> "Device Owner 已就绪" to AccentTeal
        BackendStatus.WIRELESS_ADB_READY -> "无线调试已连接" to AccentTeal
        BackendStatus.SHIZUKU_READY -> "Shizuku 已连接" to AccentTeal
        BackendStatus.CONNECTING -> "正在连接…" to AccentAmber
        BackendStatus.SHIZUKU_PERMISSION_REQUIRED -> "等待 Shizuku 授权" to AccentAmber
        BackendStatus.NOT_ACTIVATED -> "未激活权限" to AccentDanger
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onAction() }
            .padding(top = 2.dp, end = 6.dp, bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun BackendActionBanner(
    status: BackendStatus,
    onOpenWirelessAdb: () -> Unit,
    onAuthorizeShizuku: () -> Unit,
    onRefresh: () -> Unit
) {
    val message: String
    val actionLabel: String
    val onAction: () -> Unit

    when (status) {
        BackendStatus.SHIZUKU_PERMISSION_REQUIRED -> {
            message = "检测到 Shizuku 正在运行，授权后即可隐藏应用"
            actionLabel = "授权 Shizuku"
            onAction = onAuthorizeShizuku
        }
        BackendStatus.CONNECTING -> {
            message = "正在连接隐藏服务…"
            actionLabel = "刷新"
            onAction = onRefresh
        }
        else -> {
            message = "先完成一次无线调试配对即可隐藏任意应用（免装第三方软件）"
            actionLabel = "激活权限"
            onAction = onOpenWirelessAdb
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AccentAmber.copy(alpha = 0.11f))
            .border(1.dp, AccentAmber.copy(alpha = 0.32f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = message,
            color = TextPrimary.copy(alpha = 0.9f),
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Button(
            onClick = onAction,
            colors = ButtonDefaults.buttonColors(containerColor = AccentAmber, contentColor = Color(0xFF1A1405)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(actionLabel, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun VaultAppCard(
    app: InstalledAppItem,
    isTempUnlocked: Boolean,
    onLaunch: () -> Unit,
    onHide: () -> Unit,
    onRemove: () -> Unit
) {
    val iconBitmap = rememberAppIconBitmap(app.icon)
    val stateLabel = when {
        app.isHidden -> "已隐藏"
        isTempUnlocked -> "临时解锁中"
        else -> "当前可见"
    }
    val stateColor = when {
        app.isHidden -> AccentTeal
        isTempUnlocked -> AccentAmber
        else -> TextSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(BgSurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = app.label,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(BgSurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Apps, contentDescription = null, tint = TextSecondary)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Surface(
                    color = stateColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = stateLabel,
                        color = stateColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onLaunch,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("启动")
            }

            if (!app.isHidden) {
                OutlinedButton(
                    onClick = onHide,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Outlined.VisibilityOff, contentDescription = "隐藏", modifier = Modifier.size(18.dp))
                }
            }

            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "移出私密空间",
                    tint = TextSecondary
                )
            }
        }
    }
}
