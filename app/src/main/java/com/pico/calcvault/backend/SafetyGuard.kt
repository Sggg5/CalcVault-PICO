package com.pico.calcvault.backend

object SafetyGuard {
    private val BLOCKED_EXACT = setOf(
        "android",
        "com.pico.calcvault",
        "moe.shizuku.privileged.api",
        "com.android.shell",
        "com.android.systemui",
        "com.android.settings",
        "com.android.providers.settings",
        "com.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.android.inputmethod.latin",
        "com.android.webview",
        "com.google.android.webview",
        "com.picoxr.launcher",
        "com.picoxr.systemui",
        "com.picoxr.settings",
        "com.picoxr.inputmethod",
        "com.picovr.vros",
        "com.picovr.settings",
        "com.picovr.launcher",
        "com.picovr.systemui",
        "com.picovr.assistant",
        "com.picovr.store",
        "com.picovr.updatesystem",
        "com.picovr.picostreamassistant",
        "com.bytedance.pico.runtime",
        "com.pvr.seethrough",
        "com.pvr.tracking",
        "com.pvr.guardian"
    )

    private val BLOCKED_PREFIXES = listOf(
        "com.android.providers.",
        "com.android.server.",
        "com.android.internal.",
        "android.ext.",
        "com.qualcomm."
    )

    private val VALID_PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

    fun isValidPackageName(packageName: String): Boolean {
        return VALID_PACKAGE_REGEX.matches(packageName)
    }

    fun isProtected(packageName: String): Boolean {
        if (packageName in BLOCKED_EXACT) return true
        return BLOCKED_PREFIXES.any { packageName.startsWith(it) }
    }

    fun checkCanHide(packageName: String): String? {
        if (!isValidPackageName(packageName)) return "无效的包名: $packageName"
        if (isProtected(packageName)) return "系统关键应用或本应用受到保护，禁止隐藏"
        return null
    }
}
