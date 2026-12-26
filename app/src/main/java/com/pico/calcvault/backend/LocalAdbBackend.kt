package com.pico.calcvault.backend

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbPairingRequiredException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import android.sun.security.x509.AlgorithmId
import android.sun.security.x509.CertificateAlgorithmId
import android.sun.security.x509.CertificateExtensions
import android.sun.security.x509.CertificateIssuerName
import android.sun.security.x509.CertificateSerialNumber
import android.sun.security.x509.CertificateSubjectName
import android.sun.security.x509.CertificateValidity
import android.sun.security.x509.CertificateVersion
import android.sun.security.x509.CertificateX509Key
import android.sun.security.x509.KeyIdentifier
import android.sun.security.x509.PrivateKeyUsageExtension
import android.sun.security.x509.SubjectKeyIdentifierExtension
import android.sun.security.x509.X500Name
import android.sun.security.x509.X509CertImpl
import android.sun.security.x509.X509CertInfo
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

class CalcVaultAdbManager private constructor(context: Context) : AbsAdbConnectionManager() {
    private val keyFile = File(context.filesDir, "adb_private.key")
    private val certFile = File(context.filesDir, "adb_cert.der")

    private val privateKey: PrivateKey
    private val certificate: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        val loaded = loadExistingKeyAndCert()
        if (loaded != null) {
            privateKey = loaded.first
            certificate = loaded.second
            Log.d(TAG, "Loaded existing ADB keypair and certificate")
        } else {
            val generated = generateAndPersistKeyAndCert()
            privateKey = generated.first
            certificate = generated.second
            Log.d(TAG, "Generated new 10-year ADB keypair and certificate")
        }
    }

    override fun getPrivateKey(): PrivateKey = privateKey

    override fun getCertificate(): Certificate = certificate

    override fun getDeviceName(): String = "Calculator"

    private fun loadExistingKeyAndCert(): Pair<PrivateKey, Certificate>? {
        return runCatching {
            if (!keyFile.exists() || !certFile.exists()) return null
            val keyBytes = keyFile.readBytes()
            val certBytes = certFile.readBytes()
            if (keyBytes.isEmpty() || certBytes.isEmpty()) return null
            val keyFactory = KeyFactory.getInstance("RSA")
            val pk = keyFactory.generatePrivate(PKCS8EncodedKeySpec(keyBytes))
            val cf = CertificateFactory.getInstance("X.509")
            val cert = cf.generateCertificate(certBytes.inputStream())
            pk to cert
        }.getOrNull()
    }

    private fun generateAndPersistKeyAndCert(): Pair<PrivateKey, Certificate> {
        val keyPairGenerator = KeyPairGenerator.getInstance("RSA")
        keyPairGenerator.initialize(2048, SecureRandom())
        val keyPair = keyPairGenerator.generateKeyPair()
        val publicKey = keyPair.public
        val pk = keyPair.private

        val subject = "CN=Calculator"
        val algorithmName = "SHA256withRSA"
        val notBefore = Date(System.currentTimeMillis() - 60_000L)
        val tenYearsMs = 10L * 365L * 24L * 60L * 60L * 1000L
        val notAfter = Date(System.currentTimeMillis() + tenYearsMs)

        val extensions = CertificateExtensions().apply {
            set(
                "SubjectKeyIdentifier",
                SubjectKeyIdentifierExtension(KeyIdentifier(publicKey).identifier)
            )
            set("PrivateKeyUsage", PrivateKeyUsageExtension(notBefore, notAfter))
        }

        val x500Name = X500Name(subject)
        val serial = SecureRandom().nextInt() and Int.MAX_VALUE
        val info = X509CertInfo().apply {
            set("version", CertificateVersion(CertificateVersion.V3))
            set("serialNumber", CertificateSerialNumber(serial))
            set("algorithmID", CertificateAlgorithmId(AlgorithmId.get(algorithmName)))
            set("subject", CertificateSubjectName(x500Name))
            set("key", CertificateX509Key(publicKey))
            set("validity", CertificateValidity(notBefore, notAfter))
            set("issuer", CertificateIssuerName(x500Name))
            set("extensions", extensions)
        }

        val certImpl = X509CertImpl(info)
        certImpl.sign(pk, algorithmName)

        runCatching {
            keyFile.writeBytes(pk.encoded)
            certFile.writeBytes(certImpl.encoded)
        }.onFailure {
            Log.w(TAG, "Failed to persist ADB keypair: ${it.message}")
        }

        return pk to certImpl
    }

    companion object {
        private const val TAG = "CalcVault"

        @Volatile
        private var instance: CalcVaultAdbManager? = null

        fun getInstance(context: Context): CalcVaultAdbManager {
            return instance ?: synchronized(this) {
                instance ?: CalcVaultAdbManager(context.applicationContext).also { instance = it }
            }
        }
    }
}

class LocalAdbBackend(context: Context) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    private fun getManager(): CalcVaultAdbManager = CalcVaultAdbManager.getInstance(appContext)

    /**
     * Triggers lazy RSA keypair/certificate initialization (safe to call on IO thread at startup).
     */
    suspend fun ensureInitialized(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            getManager()
            true
        }.onFailure {
            Log.e(TAG, "LocalAdbBackend initialization failed", it)
        }.getOrDefault(false)
    }

    fun isConnected(): Boolean {
        return runCatching { getManager().isConnected }.getOrDefault(false)
    }

    suspend fun pair(
        host: String,
        port: Int,
        pairingCode: String,
        fallbackConnectHost: String? = null,
        fallbackConnectPort: Int? = null
    ): OpResult =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val cleanHost = host.trim().ifEmpty { "127.0.0.1" }
                val cleanCode = pairingCode.trim()
                if (port !in 1..65535) {
                    return@withLock OpResult(false, "配对端口无效")
                }
                if (cleanCode.length != 6 || !cleanCode.all { it.isDigit() }) {
                    return@withLock OpResult(false, "请输入 6 位数字配对码")
                }

                var paired = false
                var lastErr: Throwable? = null
                val hostsToTry = if (cleanHost == "127.0.0.1") {
                    listOf("127.0.0.1")
                } else {
                    listOf(cleanHost, "127.0.0.1")
                }
                for (targetHost in hostsToTry) {
                    try {
                        paired = getManager().pair(targetHost, port, cleanCode)
                        if (paired) {
                            Log.d(TAG, "ADB paired with $targetHost:$port")
                            break
                        }
                    } catch (t: Throwable) {
                        lastErr = t
                        Log.w(TAG, "ADB pair attempt failed ($targetHost:$port): ${t.message}")
                    }
                }

                if (!paired) {
                    val msg = friendlyErrorMessage(lastErr, "配对未成功，请确认配对弹窗仍在打开且配对码正确")
                    return@withLock OpResult(false, msg)
                }

                // Immediately attempt to connect via mDNS autoConnect
                val connectRes = autoConnectUnlocked(timeoutMs = 5000L)
                if (connectRes.success) {
                    return@withLock OpResult(true, "配对并连接成功")
                }

                // Fallback to already-discovered connect endpoint if provided
                if (fallbackConnectPort != null && fallbackConnectPort in 1..65535) {
                    val fbHost = fallbackConnectHost?.trim().orEmpty().ifEmpty { "127.0.0.1" }
                    val fbRes = connectUnlocked(fbHost, fallbackConnectPort)
                    if (fbRes.success) {
                        return@withLock OpResult(true, "配对并连接成功")
                    }
                }

                OpResult(true, "配对成功，请点击「立即连接」")
            }
        }

    suspend fun autoConnect(
        timeoutMs: Long = 4500L,
        fallbackConnectHost: String? = null,
        fallbackConnectPort: Int? = null
    ): OpResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val res = autoConnectUnlocked(timeoutMs)
            if (res.success) return@withLock res
            if (fallbackConnectPort != null && fallbackConnectPort in 1..65535) {
                val fbHost = fallbackConnectHost?.trim().orEmpty().ifEmpty { "127.0.0.1" }
                val fbRes = connectUnlocked(fbHost, fallbackConnectPort)
                if (fbRes.success) return@withLock fbRes
                return@withLock fbRes
            }
            res
        }
    }

    private fun autoConnectUnlocked(timeoutMs: Long): OpResult {
        return runCatching {
            ensureWirelessDebuggingEnabledIfPermitted()
            val mgr = getManager()
            if (mgr.isConnected) return OpResult(true, "已连接")
            val ok = mgr.autoConnect(appContext, timeoutMs)
            if (ok && verifyShellUid(mgr)) {
                grantWriteSecureSettingsIfNeeded(mgr)
                Log.d(TAG, "ADB autoConnect succeeded")
                OpResult(true, "内置无线调试已连接")
            } else {
                OpResult(false, "未发现无线调试端口，请确认已开启「无线调试」")
            }
        }.getOrElse {
            Log.w(TAG, "ADB autoConnect failed: ${it.message}")
            OpResult(false, friendlyErrorMessage(it, "请确认已配对并开启「无线调试」"))
        }
    }

    suspend fun connect(host: String, port: Int): OpResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            connectUnlocked(host, port)
        }
    }

    private fun connectUnlocked(host: String, port: Int): OpResult {
        val cleanHost = host.trim().ifEmpty { "127.0.0.1" }
        if (port !in 1..65535) {
            return OpResult(false, "连接端口无效")
        }
        return runCatching {
            val mgr = getManager()
            val ok = mgr.connect(cleanHost, port)
            if (ok && verifyShellUid(mgr)) {
                grantWriteSecureSettingsIfNeeded(mgr)
                Log.d(TAG, "ADB connect succeeded: $cleanHost:$port")
                OpResult(true, "内置无线调试已连接")
            } else {
                OpResult(false, "连接失败，请确认端口正确且已完成配对")
            }
        }.getOrElse {
            Log.w(TAG, "ADB connect failed", it)
            OpResult(false, friendlyErrorMessage(it, "连接失败，请确认已完成配对"))
        }
    }

    private fun friendlyErrorMessage(error: Throwable?, fallback: String): String {
        if (error == null) return fallback
        val msg = error.message.orEmpty()
        return when {
            error is AdbPairingRequiredException ||
                msg.contains("pairing is required", ignoreCase = true) ||
                msg.contains("CERTIFICATE_UNKNOWN", ignoreCase = true) ->
                "尚未配对，请先输入 6 位配对码完成配对"
            msg.contains("Connection refused", ignoreCase = true) ->
                "连接被拒绝，请确认系统「无线调试」开关已打开"
            msg.contains("timeout", ignoreCase = true) || msg.contains("timed out", ignoreCase = true) ->
                "连接超时，请确认配对弹窗仍处于打开状态"
            msg.isNotBlank() -> msg
            else -> fallback
        }
    }

    suspend fun execShell(command: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val mgr = runCatching { getManager() }.getOrElse {
                return@withLock -1 to (it.message ?: "ADB init failed")
            }
            if (!mgr.isConnected) {
                val reconnect = autoConnectUnlocked(timeoutMs = 3500L)
                if (!reconnect.success) {
                    return@withLock -1 to reconnect.message
                }
            }
            execShellUnlocked(mgr, command)
        }
    }

    private fun hasWriteSecureSettings(): Boolean {
        return appContext.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun ensureWirelessDebuggingEnabledIfPermitted() {
        if (!hasWriteSecureSettings()) return
        val enabled = runCatching {
            Settings.Global.getInt(appContext.contentResolver, "adb_wifi_enabled", 0) == 1
        }.getOrDefault(false)
        if (!enabled) {
            val wrote = runCatching {
                Settings.Global.putInt(appContext.contentResolver, "adb_wifi_enabled", 1)
            }.getOrDefault(false)
            if (wrote) {
                Log.d(TAG, "Auto-enabled adb_wifi_enabled via WRITE_SECURE_SETTINGS")
                runCatching { Thread.sleep(1500L) }
            }
        }
    }

    private fun grantWriteSecureSettingsIfNeeded(mgr: CalcVaultAdbManager) {
        if (hasWriteSecureSettings()) return
        val pkg = appContext.packageName
        val (code, out) = execShellUnlocked(mgr, "pm grant $pkg ${Manifest.permission.WRITE_SECURE_SETTINGS}")
        if (code == 0) {
            Log.d(TAG, "Granted WRITE_SECURE_SETTINGS for hands-free reconnect")
        } else {
            Log.w(TAG, "Unable to grant WRITE_SECURE_SETTINGS: $out")
        }
    }

    private fun verifyShellUid(mgr: CalcVaultAdbManager): Boolean {
        val (code, out) = execShellUnlocked(mgr, "id -u")
        val uid = out.trim()
        return code == 0 && (uid == "2000" || uid == "0")
    }

    private fun execShellUnlocked(mgr: CalcVaultAdbManager, command: String): Pair<Int, String> {
        return runCatching {
            val stream = mgr.openStream("shell:$command; echo __EXIT:$?")
            stream.use { s ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                s.openInputStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                }
                ShellExitParser.parse(out.toString(Charsets.UTF_8.name()))
            }
        }.getOrElse {
            Log.w(TAG, "execShell failed for [$command]: ${it.message}")
            -1 to (it.message ?: "shell exec error")
        }
    }

    suspend fun hidePackage(packageName: String): OpResult {
        val guardError = SafetyGuard.checkCanHide(packageName)
        if (guardError != null) return OpResult(false, guardError)
        execShell("am force-stop $packageName")
        val (code, out) = execShell("pm disable-user --user 0 $packageName")
        return if (code == 0) {
            OpResult(true, "已隐藏")
        } else {
            OpResult(false, out.ifBlank { "隐藏失败 (exit=$code)" })
        }
    }

    suspend fun unhidePackage(packageName: String): OpResult {
        if (!SafetyGuard.isValidPackageName(packageName)) {
            return OpResult(false, "无效的包名: $packageName")
        }
        val (code, out) = execShell("pm enable --user 0 $packageName")
        return if (code == 0) {
            OpResult(true, "已恢复")
        } else {
            OpResult(false, out.ifBlank { "恢复失败 (exit=$code)" })
        }
    }

    suspend fun isPackageResumed(packageName: String): Boolean? {
        if (!SafetyGuard.isValidPackageName(packageName)) return null
        if (!isConnected()) return null
        val (code, out) = execShell("dumpsys activity activities")
        if (code != 0) return null
        return ActivityDumpParser.isPackageResumedInDump(out, packageName)
    }

    fun disconnect() {
        runCatching { getManager().disconnect() }
    }

    companion object {
        private const val TAG = "CalcVault"
    }
}
