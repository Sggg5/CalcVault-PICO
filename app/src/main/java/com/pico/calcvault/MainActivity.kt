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
                var hidingPackages by remember { mutableStateOf<Set<String>>(emptySet()) }

                var isBusy by remember { mutableStateOf(false) }
                var statusMessage by remember { mutableStateOf<String?>(null) }
                var blockScreenshots by remember { mutableStateOf(vaultStore.blockScreenshotsInVault) }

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

                LaunchedEffect(isUnlocked, blockScreenshots) {
                    if (isUnlocked && blockScreenshots) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                LaunchedEffect(isUnlocked) {
                    if (isUnlocked) {
                        controller.refreshStatus()
                        reloadVaultApps()
                    } else {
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
                                val res = controller.hideApp(app.packageName)
                                if (res.success) {
                                    tempUnlocked = vaultStore.getTempUnlockedPackages()
                                    vaultApps = vaultApps.map {
                                        if (it.packageName == app.packageName) it.copy(isHidden = true) else it
                                    }
                                }
                                showTempMessage(res.message)
                            }
                        },
                        onRemoveApp = { app ->
                            scope.launch {
                                val res = controller.restoreAndRemoveFromVault(app.packageName)
                                if (res.success) {
                                    vaultPackages = vaultStore.getVaultPackages()
                                    tempUnlocked = vaultStore.getTempUnlockedPackages()
                                    vaultApps = vaultApps.filterNot { it.packageName == app.packageName }
                                }
                                showTempMessage(if (res.success) "已恢复并移出私密空间" else res.message)
                            }
                        }
                    )

                    if (showPicker) {
                        AppPickerDialog(
                            apps = pickerApps,
                            vaultPackages = vaultPackages,
                            includeSystem = pickerIncludeSystem,
                            isLoading = pickerLoading,
                            hidingPackages = hidingPackages,
                            onToggleIncludeSystem = { inc ->
                                pickerIncludeSystem = inc
                                scope.launch { reloadPickerApps(inc) }
                            },
                            onHideAndAdd = { app ->
                                scope.launch {
                                    hidingPackages = hidingPackages + app.packageName
                                    val res = controller.hideApp(app.packageName)
                                    hidingPackages = hidingPackages - app.packageName
                                    if (res.success) {
                                        vaultStore.addVaultPackage(app.packageName)
                                        vaultPackages = vaultStore.getVaultPackages()
                                        pickerApps = pickerApps.map {
                                            if (it.packageName == app.packageName) it.copy(isHidden = true) else it
                                        }
                                        vaultApps = (vaultApps.filterNot { it.packageName == app.packageName } +
                                            app.copy(isHidden = true)).sortedBy { it.label.lowercase() }
                                    } else {
                                        showTempMessage(res.message)
                                    }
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
                            blockScreenshotsInVault = blockScreenshots,
                            onToggleAutoRehideOnExit = { vaultStore.autoRehideOnExit = it },
                            onToggleAutoRehideOnScreenOff = { vaultStore.autoRehideOnScreenOff = it },
                            onChangeRehideDelay = { vaultStore.rehideDelaySeconds = it },
                            onToggleBlockScreenshots = {
                                blockScreenshots = it
                                vaultStore.blockScreenshotsInVault = it
                            },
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
