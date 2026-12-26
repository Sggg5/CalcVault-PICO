package com.pico.calcvault

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.pico.calcvault.backend.AppHideController
import com.pico.calcvault.backend.BackendStatus
import com.pico.calcvault.backend.InstalledAppItem
import com.pico.calcvault.data.VaultStore
import com.pico.calcvault.service.AutoRelockService
import com.pico.calcvault.ui.ActivationGuideDialog
import com.pico.calcvault.ui.AppPickerDialog
import com.pico.calcvault.ui.CalculatorScreen
import com.pico.calcvault.ui.SettingsDialog
import com.pico.calcvault.ui.VaultScreen
import com.pico.calcvault.ui.WirelessAdbDialog
import com.pico.calcvault.ui.theme.CalcVaultTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var vaultStore: VaultStore
    private lateinit var controller: AppHideController
    private var isUnlockedState = mutableStateOf(false)
    private var showWirelessAdbState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        vaultStore = VaultStore(this)
        controller = AppHideController(this, vaultStore)

        // Pre-initialize local RSA keypair & X.509 certificate off the UI thread
        lifecycleScope.launch {
            controller.initLocalAdbEngine()
        }

        setContent {
            CalcVaultTheme {
                val scope = rememberCoroutineScope()
                val backendStatus by controller.status.collectAsState()
                val isUnlocked by isUnlockedState
                val showWirelessAdb by showWirelessAdbState

                var hasPin by remember { mutableStateOf(vaultStore.hasPin()) }
                var vaultPackages by remember { mutableStateOf(vaultStore.getVaultPackages()) }
                var tempUnlocked by remember { mutableStateOf(vaultStore.getTempUnlockedPackages()) }
                var vaultApps by remember { mutableStateOf<List<InstalledAppItem>>(emptyList()) }

                var showPicker by remember { mutableStateOf(false) }
                var showSettings by remember { mutableStateOf(false) }
                var showGuide by remember { mutableStateOf(false) }

                var pickerApps by remember { mutableStateOf<List<InstalledAppItem>>(emptyList()) }
                var pickerIncludeSystem by remember { mutableStateOf(false) }
                var pickerLoading by remember { mutableStateOf(false) }

                var isBusy by remember { mutableStateOf(false) }
                var statusMessage by remember { mutableStateOf<String?>(null) }
                var adbFeedback by remember { mutableStateOf<String?>(null) }

                fun showTempMessage(msg: String) {
                    statusMessage = msg
                    scope.launch {
                        delay(3500)
                        if (statusMessage == msg) statusMessage = null
                    }
                }

                suspend fun reloadVaultApps() {
                    vaultPackages = vaultStore.getVaultPackages()
                    tempUnlocked = vaultStore.getTempUnlockedPackages()
                    vaultApps = controller.loadVaultApps(vaultPackages)
                }

                suspend fun reloadPickerApps(includeSys: Boolean) {
                    pickerLoading = true
                    pickerApps = controller.loadInstalledApps(includeSystem = includeSys)
                    pickerLoading = false
                }

                LaunchedEffect(isUnlocked) {
                    if (isUnlocked) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        val status = controller.refreshStatus()
                        reloadVaultApps()
                        if (vaultStore.hasPairedWirelessAdb &&
                            status != BackendStatus.DEVICE_OWNER_READY &&
                            status != BackendStatus.WIRELESS_ADB_READY &&
                            status != BackendStatus.SHIZUKU_READY
                        ) {
                            val res = controller.tryAutoConnectWirelessAdb(timeoutMs = 3500L)
                            if (res.success) {
                                showTempMessage(res.message)
                            }
                        }
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        showPicker = false
                        showSettings = false
                        showGuide = false
                        showWirelessAdbState.value = false
                    }
                }

                if (!isUnlocked) {
                    CalculatorScreen(
                        hasPin = hasPin,
                        onSetupPin = { pin ->
                            vaultStore.setPin(pin)
                            hasPin = true
                        },
                        verifyPin = { vaultStore.verifyPin(it) },
                        onUnlockVault = { isUnlockedState.value = true }
                    )
                } else {
                    VaultScreen(
                        backendStatus = backendStatus,
                        vaultApps = vaultApps,
                        tempUnlockedPackages = tempUnlocked,
                        isBusy = isBusy,
                        statusMessage = statusMessage,
                        onOpenWirelessAdb = {
                            adbFeedback = null
                            showWirelessAdbState.value = true
                        },
                        onRequestShizukuPermission = { controller.requestShizukuPermission() },
                        onRefreshStatus = {
                            controller.refreshStatus()
                            scope.launch { reloadVaultApps() }
                        },
                        onOpenPicker = {
                            showPicker = true
                            scope.launch { reloadPickerApps(pickerIncludeSystem) }
                        },
                        onOpenSettings = { showSettings = true },
                        onLockNow = {
                            scope.launch {
                                isBusy = true
                                val count = controller.rehideAllTemporary()
                                isBusy = false
                                if (count > 0) {
                                    AutoRelockService.stop(this@MainActivity)
                                }
                                isUnlockedState.value = false
                            }
                        },
                        onLaunchApp = { app ->
                            scope.launch {
                                isBusy = true
                                val res = controller.unhideAndLaunch(this@MainActivity, app.packageName)
                                isBusy = false
                                showTempMessage(res.message)
                                reloadVaultApps()
                            }
                        },
                        onHideApp = { app ->
                            scope.launch {
                                isBusy = true
                                val res = controller.hideApp(app.packageName)
                                isBusy = false
                                showTempMessage(res.message)
                                reloadVaultApps()
                            }
                        },
                        onRemoveApp = { app ->
                            scope.launch {
                                isBusy = true
                                val res = controller.restoreAndRemoveFromVault(app.packageName)
                                isBusy = false
                                showTempMessage(if (res.success) "已恢复并移出私密空间" else res.message)
                                reloadVaultApps()
                            }
                        }
                    )

                    if (showPicker) {
                        AppPickerDialog(
                            apps = pickerApps,
                            vaultPackages = vaultPackages,
                            includeSystem = pickerIncludeSystem,
                            isLoading = pickerLoading,
                            onToggleIncludeSystem = { inc ->
                                pickerIncludeSystem = inc
                                scope.launch { reloadPickerApps(inc) }
                            },
                            onHideAndAdd = { app ->
                                scope.launch {
                                    isBusy = true
                                    val res = controller.hideApp(app.packageName)
                                    if (res.success) {
                                        vaultStore.addVaultPackage(app.packageName)
                                    }
                                    isBusy = false
                                    showTempMessage(if (res.success) "已隐藏「${app.label}」" else res.message)
                                    reloadVaultApps()
                                    reloadPickerApps(pickerIncludeSystem)
                                }
                            },
                            onDismiss = { showPicker = false }
                        )
                    }

                    if (showSettings) {
                        SettingsDialog(
                            backendStatus = backendStatus,
                            autoRehideOnExit = vaultStore.autoRehideOnExit,
                            autoRehideOnScreenOff = vaultStore.autoRehideOnScreenOff,
                            rehideDelaySeconds = vaultStore.rehideDelaySeconds,
                            onToggleAutoRehideOnExit = { vaultStore.autoRehideOnExit = it },
                            onToggleAutoRehideOnScreenOff = { vaultStore.autoRehideOnScreenOff = it },
                            onChangeRehideDelay = { vaultStore.rehideDelaySeconds = it },
                            onChangePin = { pin ->
                                runCatching { vaultStore.setPin(pin) }.isSuccess
                            },
                            onOpenWirelessAdb = {
                                adbFeedback = null
                                showWirelessAdbState.value = true
                            },
                            onOpenGuide = { showGuide = true },
                            onRestoreAllApps = {
                                scope.launch {
                                    isBusy = true
                                    val (ok, fail) = controller.restoreAllVaultApps()
                                    isBusy = false
                                    AutoRelockService.stop(this@MainActivity)
                                    showTempMessage("已恢复 $ok 个应用" + if (fail > 0) "，失败 $fail 个" else "")
                                    reloadVaultApps()
                                }
                            },
                            onDismiss = { showSettings = false }
                        )
                    }

                    if (showGuide) {
                        ActivationGuideDialog(
                            onOpenWirelessAdb = {
                                adbFeedback = null
                                showWirelessAdbState.value = true
                            },
                            onRequestShizukuPermission = { controller.requestShizukuPermission() },
                            onDismiss = { showGuide = false }
                        )
                    }

                    if (showWirelessAdb) {
                        WirelessAdbDialog(
                            hasPairedBefore = vaultStore.hasPairedWirelessAdb,
                            isBusy = isBusy,
                            feedbackMessage = adbFeedback,
                            onAutoConnect = { fbHost, fbPort ->
                                scope.launch {
                                    isBusy = true
                                    adbFeedback = "正在连接…"
                                    val res = controller.tryAutoConnectWirelessAdb(
                                        timeoutMs = 5000L,
                                        fallbackConnectHost = fbHost,
                                        fallbackConnectPort = fbPort
                                    )
                                    isBusy = false
                                    adbFeedback = res.message
                                    if (res.success) {
                                        showTempMessage(res.message)
                                        delay(500)
                                        showWirelessAdbState.value = false
                                    }
                                }
                            },
                            onPairAndConnect = { host, port, code, fbHost, fbPort ->
                                scope.launch {
                                    isBusy = true
                                    adbFeedback = "正在配对并连接…"
                                    val res = controller.pairWirelessAdb(
                                        host = host,
                                        port = port,
                                        code = code,
                                        fallbackConnectHost = fbHost,
                                        fallbackConnectPort = fbPort
                                    )
                                    isBusy = false
                                    adbFeedback = res.message
                                    if (res.success && controller.refreshStatus() == BackendStatus.WIRELESS_ADB_READY) {
                                        showTempMessage(res.message)
                                        delay(500)
                                        showWirelessAdbState.value = false
                                    }
                                }
                            },
                            onManualConnect = { host, port ->
                                scope.launch {
                                    isBusy = true
                                    adbFeedback = "正在连接到 $host:$port …"
                                    val res = controller.connectWirelessAdb(host, port)
                                    isBusy = false
                                    adbFeedback = res.message
                                    if (res.success) {
                                        showTempMessage(res.message)
                                        delay(500)
                                        showWirelessAdbState.value = false
                                    }
                                }
                            },
                            onRefreshConnection = { controller.refreshStatus() },
                            onPairedConnected = {
                                showTempMessage("内置无线调试已连接")
                                showWirelessAdbState.value = false
                            },
                            onRequestShizukuPermission = { controller.requestShizukuPermission() },
                            onDismiss = { showWirelessAdbState.value = false }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        controller.refreshStatus()
    }

    override fun onStop() {
        super.onStop()
        // Auto-lock back to Calculator whenever leaving the window,
        // except while Shizuku's permission dialog or the Wireless ADB pairing dialog is active
        // (so PICO multi-window users can open System Settings side-by-side to read the pairing code).
        if (!controller.awaitingPermissionDialog && !showWirelessAdbState.value) {
            isUnlockedState.value = false
        }
    }

    override fun onDestroy() {
        controller.release()
        super.onDestroy()
    }
}
