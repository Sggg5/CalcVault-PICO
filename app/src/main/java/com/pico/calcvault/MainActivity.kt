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
import com.pico.calcvault.backend.AppHideController
import com.pico.calcvault.backend.InstalledAppItem
import com.pico.calcvault.data.VaultStore
import com.pico.calcvault.service.AutoRelockService
import com.pico.calcvault.ui.AdbGuideDialog
import com.pico.calcvault.ui.AppPickerDialog
import com.pico.calcvault.ui.CalculatorScreen
import com.pico.calcvault.ui.SettingsDialog
import com.pico.calcvault.ui.VaultScreen
import com.pico.calcvault.ui.theme.CalcVaultTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var vaultStore: VaultStore
    private lateinit var controller: AppHideController
    private var isUnlockedState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        vaultStore = VaultStore(this)
        controller = AppHideController(this, vaultStore)

        setContent {
            CalcVaultTheme {
                val scope = rememberCoroutineScope()
                val backendStatus by controller.status.collectAsState()
                val isUnlocked by isUnlockedState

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
                        controller.refreshStatus()
                        reloadVaultApps()
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        showPicker = false
                        showSettings = false
                        showGuide = false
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
                        onOpenAdbGuide = { showGuide = true },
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
                            onOpenAdbGuide = { showGuide = true },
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
                        AdbGuideDialog(
                            onRequestShizukuPermission = { controller.requestShizukuPermission() },
                            onDismiss = { showGuide = false }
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
        if (!controller.awaitingPermissionDialog) {
            isUnlockedState.value = false
        }
    }

    override fun onDestroy() {
        controller.release()
        super.onDestroy()
    }
}
