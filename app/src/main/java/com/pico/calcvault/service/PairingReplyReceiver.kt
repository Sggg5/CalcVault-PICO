package com.pico.calcvault.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.pico.calcvault.backend.LocalAdbBackend
import com.pico.calcvault.data.VaultStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PairingReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PairingNotificationHelper.ACTION_SUBMIT_PAIRING_CODE) return
        val remoteInput = RemoteInput.getResultsFromIntent(intent) ?: return
        val code = remoteInput.getCharSequence(PairingNotificationHelper.KEY_PAIRING_CODE)
            ?.toString()
            ?.trim()
            .orEmpty()
        val host = intent.getStringExtra(PairingNotificationHelper.EXTRA_HOST) ?: "127.0.0.1"
        val port = intent.getIntExtra(PairingNotificationHelper.EXTRA_PORT, -1)

        if (port !in 1..65535 || code.length != 6 || !code.all { it.isDigit() }) {
            PairingNotificationHelper.showPairingResultNotification(
                context,
                false,
                "请输入 6 位纯数字配对码"
            )
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val res = LocalAdbBackend(appContext).pair(host, port, code)
                if (res.success) {
                    VaultStore(appContext).hasPairedWirelessAdb = true
                }
                PairingNotificationHelper.showPairingResultNotification(
                    appContext,
                    res.success,
                    res.message
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
