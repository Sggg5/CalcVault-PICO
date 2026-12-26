package com.pico.calcvault.backend

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.pico.calcvault.BuildConfig
import com.pico.calcvault.IShellHideService
import com.pico.calcvault.admin.VaultDeviceAdminReceiver
import com.pico.calcvault.data.VaultStore
import com.pico.calcvault.service.AutoRelockService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

enum class BackendStatus {
    DEVICE_OWNER_READY,
    WIRELESS_ADB_READY,
    SHIZUKU_READY,
    CONNECTING,
    SHIZUKU_PERMISSION_REQUIRED,
    NOT_ACTIVATED
}

data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val isSystemApp: Boolean,
    val isHidden: Boolean,
    val isProtected: Boolean
)

data class OpResult(
    val success: Boolean,
    val message: String
)

class AppHideController(
    context: Context,
    val vaultStore: VaultStore = VaultStore(context)
) {
    private val appContext = context.applicationContext
    private val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val adminComponent = ComponentName(appContext, VaultDeviceAdminReceiver::class.java)
    private val localAdb = LocalAdbBackend(appContext)

    private val _status = MutableStateFlow(BackendStatus.NOT_ACTIVATED)
    val status: StateFlow<BackendStatus> = _status.asStateFlow()

    @Volatile
    private var shellService: IShellHideService? = null

    @Volatile
    private var isBinding = false

    @Volatile
    var awaitingPermissionDialog: Boolean = false

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(appContext, ShellHideService::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("hide_service")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            isBinding = false
            if (service != null && service.pingBinder()) {
                shellService = IShellHideService.Stub.asInterface(service)
                Log.d(TAG, "Shizuku UserService connected: ${runCatching { shellService?.ping() }.getOrNull()}")
            } else {
                shellService = null
            }
            refreshStatus()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            isBinding = false
            shellService = null
            Log.d(TAG, "Shizuku UserService disconnected")
            refreshStatus()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        Log.d(TAG, "Shizuku binder received")
        refreshStatus()
        if (!isDeviceOwner() && !localAdb.isConnected() && hasShizukuPermission()) {
            bindShizukuIfReady()
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        Log.d(TAG, "Shizuku binder dead")
        isBinding = false
        shellService = null
        refreshStatus()
    }

    private val permissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_PERMISSION_REQ_CODE) {
                awaitingPermissionDialog = false
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindShizukuIfReady()
                }
                refreshStatus()
            }
        }

    init {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionListener)
        }.onFailure {
            Log.w(TAG, "Failed to register Shizuku listeners: ${it.message}")
        }
        refreshStatus()
    }

    suspend fun initLocalAdbEngine(): Boolean = localAdb.ensureInitialized()

    fun isDeviceOwner(): Boolean {
        return runCatching { dpm.isDeviceOwnerApp(appContext.packageName) }.getOrDefault(false)
    }

    private fun isShizukuAlive(): Boolean {
        return runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    }

    private fun hasShizukuPermission(): Boolean {
        if (!isShizukuAlive()) return false
        return runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun refreshStatus(): BackendStatus {
        val next = when {
            isDeviceOwner() -> BackendStatus.DEVICE_OWNER_READY
            localAdb.isConnected() -> BackendStatus.WIRELESS_ADB_READY
            shellService?.asBinder()?.isBinderAlive == true -> BackendStatus.SHIZUKU_READY
            isBinding -> BackendStatus.CONNECTING
            isShizukuAlive() && hasShizukuPermission() -> {
                bindShizukuIfReady()
                if (isBinding) BackendStatus.CONNECTING else BackendStatus.SHIZUKU_PERMISSION_REQUIRED
            }
            isShizukuAlive() -> BackendStatus.SHIZUKU_PERMISSION_REQUIRED
            else -> BackendStatus.NOT_ACTIVATED
        }
        _status.value = next
        return next
    }

    suspend fun pairWirelessAdb(
        host: String,
        port: Int,
        code: String,
        fallbackConnectHost: String? = null,
        fallbackConnectPort: Int? = null
    ): OpResult {
        _status.value = BackendStatus.CONNECTING
        val res = localAdb.pair(host, port, code, fallbackConnectHost, fallbackConnectPort)
        if (res.success) {
            vaultStore.hasPairedWirelessAdb = true
        }
        refreshStatus()
        return res
    }

    suspend fun tryAutoConnectWirelessAdb(
        timeoutMs: Long = 4500L,
        fallbackConnectHost: String? = null,
        fallbackConnectPort: Int? = null
    ): OpResult {
        if (isDeviceOwner()) return OpResult(true, "Device Owner 已激活")
        _status.value = BackendStatus.CONNECTING
        val res = localAdb.autoConnect(timeoutMs, fallbackConnectHost, fallbackConnectPort)
        if (res.success) {
            vaultStore.hasPairedWirelessAdb = true
        }
        refreshStatus()
        return res
    }

    suspend fun connectWirelessAdb(host: String, port: Int): OpResult {
        _status.value = BackendStatus.CONNECTING
        val res = localAdb.connect(host, port)
        if (res.success) {
            vaultStore.hasPairedWirelessAdb = true
        }
        refreshStatus()
        return res
    }

    fun requestShizukuPermission() {
        if (!isShizukuAlive()) {
            refreshStatus()
            return
        }
        if (hasShizukuPermission()) {
            bindShizukuIfReady()
            refreshStatus()
            return
        }
        awaitingPermissionDialog = true
        runCatching {
            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQ_CODE)
        }.onFailure {
            awaitingPermissionDialog = false
            Log.e(TAG, "requestPermission failed", it)
            refreshStatus()
        }
    }

    fun bindShizukuIfReady() {
        if (isDeviceOwner() || localAdb.isConnected()) return
        if (!isShizukuAlive() || !hasShizukuPermission()) return
        if (shellService?.asBinder()?.isBinderAlive == true || isBinding) return
        isBinding = true
        _status.value = BackendStatus.CONNECTING
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.onFailure {
            isBinding = false
            Log.e(TAG, "bindUserService failed", it)
            refreshStatus()
        }
    }

    private suspend fun awaitShellService(timeoutMs: Long = 3000L): IShellHideService? {
        if (shellService?.asBinder()?.isBinderAlive == true) return shellService
        bindShizukuIfReady()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val svc = shellService
            if (svc?.asBinder()?.isBinderAlive == true) return svc
            delay(100)
        }
        return null
    }

    fun isAppHidden(packageName: String): Boolean {
        if (isDeviceOwner()) {
            val hidden = runCatching {
                dpm.isApplicationHidden(adminComponent, packageName)
            }.getOrDefault(false)
            if (hidden) return true
        }
        return try {
            val info = getApplicationInfoCompat(packageName)
            !info.enabled || (info.flags and ApplicationInfo.FLAG_INSTALLED) == 0
        } catch (_: PackageManager.NameNotFoundException) {
            true
        }
    }

    suspend fun hideApp(packageName: String): OpResult = withContext(Dispatchers.IO) {
        val guardError = SafetyGuard.checkCanHide(packageName)
        if (guardError != null) return@withContext OpResult(false, guardError)

        // 1. Device Owner
        if (isDeviceOwner()) {
            val ok = runCatching {
                dpm.setApplicationHidden(adminComponent, packageName, true)
            }.getOrDefault(false)
            return@withContext if (ok) {
                vaultStore.removeTempUnlocked(packageName)
                OpResult(true, "已通过 Device Owner 隐藏")
            } else {
                OpResult(false, "Device Owner 隐藏失败")
            }
        }

        // 2. Built-in Wireless ADB (if already connected, or previously paired)
        if (localAdb.isConnected() || (!isShizukuAlive() && vaultStore.hasPairedWirelessAdb)) {
            val adbRes = localAdb.hidePackage(packageName)
            refreshStatus()
            if (adbRes.success) {
                vaultStore.removeTempUnlocked(packageName)
                return@withContext adbRes
            }
            if (!isShizukuAlive()) return@withContext adbRes
        }

        // 3. Optional external Shizuku
        if (isShizukuAlive()) {
            if (!hasShizukuPermission()) {
                refreshStatus()
                return@withContext OpResult(false, "尚未授予 Shizuku 权限")
            }
            val svc = awaitShellService() ?: return@withContext OpResult(
                false,
                "Shizuku 服务连接超时，请稍后重试"
            )
            val raw = runCatching { svc.hidePackage(packageName) }.getOrElse {
                return@withContext OpResult(false, "调用异常: ${it.message}")
            }
            return@withContext if (raw.startsWith("OK:")) {
                vaultStore.removeTempUnlocked(packageName)
                OpResult(true, "已隐藏")
            } else {
                OpResult(false, raw.removePrefix("ERR:").ifBlank { "隐藏失败" })
            }
        }

        refreshStatus()
        OpResult(false, "尚未激活隐藏权限，请先完成「内置无线调试」配对或连接")
    }

    suspend fun unhideApp(packageName: String): OpResult = withContext(Dispatchers.IO) {
        // 1. Device Owner
        if (isDeviceOwner()) {
            val ok = runCatching {
                dpm.setApplicationHidden(adminComponent, packageName, false)
            }.getOrDefault(false)
            return@withContext if (ok) {
                OpResult(true, "已恢复")
            } else {
                OpResult(false, "Device Owner 恢复失败")
            }
        }

        // 2. Built-in Wireless ADB
        if (localAdb.isConnected() || (!isShizukuAlive() && vaultStore.hasPairedWirelessAdb)) {
            val adbRes = localAdb.unhidePackage(packageName)
            refreshStatus()
            if (adbRes.success) return@withContext adbRes
            if (!isShizukuAlive()) return@withContext adbRes
        }

        // 3. Optional external Shizuku
        if (isShizukuAlive()) {
            if (!hasShizukuPermission()) {
                refreshStatus()
                return@withContext OpResult(false, "尚未授予 Shizuku 权限")
            }
            val svc = awaitShellService() ?: return@withContext OpResult(
                false,
                "Shizuku 服务连接超时"
            )
            val raw = runCatching { svc.unhidePackage(packageName) }.getOrElse {
                return@withContext OpResult(false, "调用异常: ${it.message}")
            }
            return@withContext if (raw.startsWith("OK:")) {
                OpResult(true, "已恢复")
            } else {
                OpResult(false, raw.removePrefix("ERR:").ifBlank { "恢复失败" })
            }
        }

        refreshStatus()
        OpResult(false, "尚未激活隐藏权限，请先连接内置无线调试或 Shizuku")
    }

    suspend fun unhideAndLaunch(context: Context, packageName: String): OpResult {
        val unhideResult = unhideApp(packageName)
        if (!unhideResult.success) return unhideResult

        var launchIntent: Intent? = null
        repeat(20) {
            launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) return@repeat
            delay(100)
        }

        val intent = launchIntent ?: return OpResult(false, "应用已恢复，但未找到启动入口")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        vaultStore.addTempUnlocked(packageName)
        if (vaultStore.autoRehideOnExit || vaultStore.autoRehideOnScreenOff) {
            AutoRelockService.start(appContext)
        }

        return runCatching {
            context.startActivity(intent)
            OpResult(true, "已启动")
        }.getOrElse {
            OpResult(false, "启动失败: ${it.message}")
        }
    }

    suspend fun restoreAndRemoveFromVault(packageName: String): OpResult {
        val result = unhideApp(packageName)
        if (result.success) {
            vaultStore.removeVaultPackage(packageName)
        }
        return result
    }

    suspend fun rehideAllTemporary(): Int {
        val temps = vaultStore.getTempUnlockedPackages()
        var hiddenCount = 0
        for (pkg in temps) {
            val res = hideApp(pkg)
            if (res.success) hiddenCount++
        }
        return hiddenCount
    }

    suspend fun restoreAllVaultApps(): Pair<Int, Int> {
        val all = vaultStore.getVaultPackages()
        var restored = 0
        var failed = 0
        for (pkg in all) {
            val res = unhideApp(pkg)
            if (res.success) {
                vaultStore.removeTempUnlocked(pkg)
                restored++
            } else {
                failed++
            }
        }
        return restored to failed
    }

    suspend fun isPackageResumed(packageName: String): Boolean? = withContext(Dispatchers.IO) {
        if (isDeviceOwner()) return@withContext null
        if (localAdb.isConnected()) {
            return@withContext localAdb.isPackageResumed(packageName)
        }
        if (isShizukuAlive() && hasShizukuPermission()) {
            val svc = awaitShellService(timeoutMs = 1500L) ?: return@withContext null
            return@withContext runCatching { svc.isPackageResumed(packageName) }.getOrNull()
        }
        null
    }

    suspend fun loadInstalledApps(includeSystem: Boolean): List<InstalledAppItem> =
        withContext(Dispatchers.IO) {
            val pm = appContext.packageManager
            val flags = PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_UNINSTALLED_PACKAGES
            val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(flags)
            }
            apps
                .filter { info ->
                    val isInstalled = (info.flags and ApplicationInfo.FLAG_INSTALLED) != 0
                    val isHiddenByDpm = isDeviceOwner() && runCatching {
                        dpm.isApplicationHidden(adminComponent, info.packageName)
                    }.getOrDefault(false)
                    if (!isInstalled && !isHiddenByDpm) return@filter false
                    if (info.packageName == appContext.packageName) return@filter false
                    val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                        (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                    if (!includeSystem && isSystem) return@filter false
                    true
                }
                .map { info ->
                    val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                        (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                    val label = runCatching { pm.getApplicationLabel(info).toString() }
                        .getOrDefault(info.packageName)
                    val icon = runCatching { pm.getApplicationIcon(info) }.getOrNull()
                    InstalledAppItem(
                        packageName = info.packageName,
                        label = label,
                        icon = icon,
                        isSystemApp = isSystem,
                        isHidden = isAppHidden(info.packageName),
                        isProtected = SafetyGuard.isProtected(info.packageName)
                    )
                }
                .sortedWith(compareBy<InstalledAppItem> { it.isProtected }.thenBy { it.label.lowercase() })
        }

    suspend fun loadVaultApps(vaultPackages: Set<String>): List<InstalledAppItem> =
        withContext(Dispatchers.IO) {
            val pm = appContext.packageManager
            vaultPackages.map { pkg ->
                val info = runCatching { getApplicationInfoCompat(pkg) }.getOrNull()
                val label = info?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() } ?: pkg
                val icon = info?.let { runCatching { pm.getApplicationIcon(it) }.getOrNull() }
                val isSystem = info?.let {
                    (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                        (it.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                } ?: false
                InstalledAppItem(
                    packageName = pkg,
                    label = label,
                    icon = icon,
                    isSystemApp = isSystem,
                    isHidden = isAppHidden(pkg),
                    isProtected = SafetyGuard.isProtected(pkg)
                )
            }.sortedBy { it.label.lowercase() }
        }

    private fun getApplicationInfoCompat(packageName: String): ApplicationInfo {
        val pm = appContext.packageManager
        val flags = PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_UNINSTALLED_PACKAGES
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(packageName, flags)
        }
    }

    fun release() {
        runCatching {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionListener)
            if (isShizukuAlive() && shellService != null) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            }
        }
        shellService = null
    }

    companion object {
        private const val TAG = "CalcVault"
        private const val SHIZUKU_PERMISSION_REQ_CODE = 10042
    }
}
