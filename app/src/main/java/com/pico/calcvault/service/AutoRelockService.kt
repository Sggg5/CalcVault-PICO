package com.pico.calcvault.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.pico.calcvault.R
import com.pico.calcvault.backend.AppHideController
import com.pico.calcvault.data.VaultStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ceil

/**
 * Lightweight disguised foreground service that runs ONLY while one or more vault apps
 * are temporarily unlocked. Re-hides them automatically when closed or when the headset sleeps.
 */
class AutoRelockService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var vaultStore: VaultStore
    private lateinit var controller: AppHideController
    private var monitorJob: Job? = null
    private val notResumedCounts = mutableMapOf<String, Int>()
    private var receiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && vaultStore.autoRehideOnScreenOff) {
                Log.d(TAG, "Screen off detected, re-hiding temporary unlocked apps")
                scope.launch {
                    controller.rehideAllTemporary()
                    stopSelf()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        vaultStore = VaultStore(this)
        controller = AppHideController(this, vaultStore)
        ensureNotificationChannel()

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (vaultStore.getTempUnlockedPackages().isEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        startMonitorIfNeeded()
        return START_STICKY
    }

    private fun startMonitorIfNeeded() {
        if (monitorJob?.isActive == true) return
        monitorJob = scope.launch {
            while (isActive) {
                val temps = vaultStore.getTempUnlockedPackages()
                if (temps.isEmpty()) {
                    stopSelf()
                    break
                }

                if (vaultStore.autoRehideOnExit) {
                    val now = System.currentTimeMillis()
                    val requiredMisses = ceil(vaultStore.rehideDelaySeconds / (POLL_INTERVAL_MS / 1000.0))
                        .toInt()
                        .coerceAtLeast(1)

                    for (pkg in temps) {
                        val unlockTs = vaultStore.getUnlockTimestamp(pkg)
                        if (now - unlockTs < LAUNCH_GRACE_MS) {
                            notResumedCounts[pkg] = 0
                            continue
                        }
                        val resumed = controller.isPackageResumed(pkg)
                        when (resumed) {
                            true -> notResumedCounts[pkg] = 0
                            false -> {
                                val count = (notResumedCounts[pkg] ?: 0) + 1
                                notResumedCounts[pkg] = count
                                if (count >= requiredMisses) {
                                    Log.d(TAG, "Auto re-hiding $pkg after $count checks not resumed")
                                    controller.hideApp(pkg)
                                    notResumedCounts.remove(pkg)
                                }
                            }
                            null -> {
                                // Backend cannot inspect foreground state (e.g. Device Owner or Shizuku reconnecting)
                            }
                        }
                    }
                }

                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "计算器服务",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "保持计算引擎运行"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("计算器服务")
            .setContentText("计算引擎运行中")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            receiverRegistered = false
        }
        controller.release()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "CalcVault"
        private const val CHANNEL_ID = "calc_engine_channel"
        private const val NOTIFICATION_ID = 4201
        private const val POLL_INTERVAL_MS = 3000L
        private const val LAUNCH_GRACE_MS = 6000L

        fun start(context: Context) {
            val intent = Intent(context, AutoRelockService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure {
                Log.w(TAG, "Failed to start AutoRelockService: ${it.message}")
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, AutoRelockService::class.java))
            }
        }
    }
}
