package com.pico.calcvault.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

class VaultStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasPin(): Boolean {
        return !prefs.getString(KEY_PIN_HASH, null).isNullOrEmpty() &&
            !prefs.getString(KEY_PIN_SALT, null).isNullOrEmpty()
    }

    fun setPin(pin: String) {
        val clean = pin.trim()
        require(clean.length in 4..8 && clean.all { it.isDigit() }) {
            "PIN must be 4-8 digits"
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = sha256Base64(salt, clean)
        prefs.edit()
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, hash)
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val saltB64 = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val expectedHash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = runCatching { Base64.decode(saltB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val actualHash = sha256Base64(salt, pin.trim())
        return MessageDigest.isEqual(actualHash.toByteArray(), expectedHash.toByteArray())
    }

    fun getVaultPackages(): Set<String> {
        return prefs.getStringSet(KEY_VAULT_PACKAGES, emptySet())?.toSet() ?: emptySet()
    }

    fun addVaultPackage(packageName: String) {
        val next = getVaultPackages().toMutableSet().apply { add(packageName) }
        prefs.edit().putStringSet(KEY_VAULT_PACKAGES, next).apply()
    }

    fun removeVaultPackage(packageName: String) {
        val next = getVaultPackages().toMutableSet().apply { remove(packageName) }
        prefs.edit().putStringSet(KEY_VAULT_PACKAGES, next).apply()
        removeTempUnlocked(packageName)
    }

    fun getTempUnlockedPackages(): Set<String> {
        return prefs.getStringSet(KEY_TEMP_UNLOCKED, emptySet())?.toSet() ?: emptySet()
    }

    fun addTempUnlocked(packageName: String, nowMs: Long = System.currentTimeMillis()) {
        val next = getTempUnlockedPackages().toMutableSet().apply { add(packageName) }
        prefs.edit()
            .putStringSet(KEY_TEMP_UNLOCKED, next)
            .putLong(KEY_UNLOCK_TIME_PREFIX + packageName, nowMs)
            .apply()
    }

    fun removeTempUnlocked(packageName: String) {
        val next = getTempUnlockedPackages().toMutableSet().apply { remove(packageName) }
        prefs.edit()
            .putStringSet(KEY_TEMP_UNLOCKED, next)
            .remove(KEY_UNLOCK_TIME_PREFIX + packageName)
            .apply()
    }

    fun clearTempUnlocked() {
        val current = getTempUnlockedPackages()
        val editor = prefs.edit().putStringSet(KEY_TEMP_UNLOCKED, emptySet())
        for (pkg in current) {
            editor.remove(KEY_UNLOCK_TIME_PREFIX + pkg)
        }
        editor.apply()
    }

    fun getUnlockTimestamp(packageName: String): Long {
        return prefs.getLong(KEY_UNLOCK_TIME_PREFIX + packageName, 0L)
    }

    var autoRehideOnExit: Boolean
        get() = prefs.getBoolean(KEY_AUTO_REHIDE_EXIT, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_REHIDE_EXIT, value).apply()

    var autoRehideOnScreenOff: Boolean
        get() = prefs.getBoolean(KEY_AUTO_REHIDE_SCREEN_OFF, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_REHIDE_SCREEN_OFF, value).apply()

    var rehideDelaySeconds: Int
        get() = prefs.getInt(KEY_REHIDE_DELAY_SEC, 6).coerceIn(3, 60)
        set(value) = prefs.edit().putInt(KEY_REHIDE_DELAY_SEC, value.coerceIn(3, 60)).apply()

    var hasPairedWirelessAdb: Boolean
        get() = prefs.getBoolean(KEY_WIRELESS_ADB_PAIRED, false)
        set(value) = prefs.edit().putBoolean(KEY_WIRELESS_ADB_PAIRED, value).apply()

    private fun sha256Base64(salt: ByteArray, secret: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(secret.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(md.digest(), Base64.NO_WRAP)
    }

    companion object {
        private const val PREFS_NAME = "calc_engine_prefs"
        private const val KEY_PIN_SALT = "k_salt"
        private const val KEY_PIN_HASH = "k_hash"
        private const val KEY_VAULT_PACKAGES = "k_vault_pkgs"
        private const val KEY_TEMP_UNLOCKED = "k_temp_unlocked"
        private const val KEY_UNLOCK_TIME_PREFIX = "k_unlock_ts_"
        private const val KEY_AUTO_REHIDE_EXIT = "k_auto_rehide_exit"
        private const val KEY_AUTO_REHIDE_SCREEN_OFF = "k_auto_rehide_screen_off"
        private const val KEY_REHIDE_DELAY_SEC = "k_rehide_delay_sec"
        private const val KEY_WIRELESS_ADB_PAIRED = "k_wireless_adb_paired"
    }
}
