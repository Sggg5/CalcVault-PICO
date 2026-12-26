package com.pico.calcvault.backend

import android.os.Process
import com.pico.calcvault.IShellHideService
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.system.exitProcess

/**
 * Runs inside Shizuku's privileged shell process (UID 2000).
 * Keep this class free of Activity/UI Context dependencies.
 */
class ShellHideService : IShellHideService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun ping(): String {
        return "OK:${Process.myUid()}"
    }

    override fun hidePackage(packageName: String): String {
        val guardError = SafetyGuard.checkCanHide(packageName)
        if (guardError != null) return "ERR:$guardError"
        // Force stop first so the app cannot stay open in background or spatial dock
        execCommand(arrayOf("am", "force-stop", packageName))
        val disableResult = execCommand(arrayOf("pm", "disable-user", "--user", "0", packageName))
        return if (disableResult.exitCode == 0) {
            "OK:${disableResult.output.trim()}"
        } else {
            "ERR:${disableResult.output.trim().ifEmpty { "exit=${disableResult.exitCode}" }}"
        }
    }

    override fun unhidePackage(packageName: String): String {
        if (!SafetyGuard.isValidPackageName(packageName)) {
            return "ERR:无效的包名: $packageName"
        }
        val result = execCommand(arrayOf("pm", "enable", "--user", "0", packageName))
        return if (result.exitCode == 0) {
            "OK:${result.output.trim()}"
        } else {
            "ERR:${result.output.trim().ifEmpty { "exit=${result.exitCode}" }}"
        }
    }

    override fun forceStopPackage(packageName: String): String {
        if (!SafetyGuard.isValidPackageName(packageName)) {
            return "ERR:无效的包名: $packageName"
        }
        val result = execCommand(arrayOf("am", "force-stop", packageName))
        return if (result.exitCode == 0) {
            "OK"
        } else {
            "ERR:${result.output.trim().ifEmpty { "exit=${result.exitCode}" }}"
        }
    }

    override fun isPackageResumed(packageName: String): Boolean {
        if (!SafetyGuard.isValidPackageName(packageName)) return false
        val result = execCommand(arrayOf("dumpsys", "activity", "activities"))
        if (result.exitCode != 0) return false
        return ActivityDumpParser.isPackageResumedInDump(result.output, packageName)
    }

    private data class CommandResult(val exitCode: Int, val output: String)

    private fun execCommand(args: Array<String>): CommandResult {
        return try {
            val process = ProcessBuilder(*args)
                .redirectErrorStream(true)
                .start()
            val sb = StringBuilder()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    sb.append(line).append('\n')
                    line = reader.readLine()
                }
            }
            val code = process.waitFor()
            CommandResult(code, sb.toString())
        } catch (e: Exception) {
            CommandResult(-1, e.message ?: "exec failed")
        }
    }
}
