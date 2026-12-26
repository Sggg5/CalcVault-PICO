package com.pico.calcvault.backend

/**
 * Parses `dumpsys activity activities` output across Android 10-16 and PICO OS 6.x
 * spatial multi-window setups (where com.picoxr.launcher remains resumed simultaneously).
 */
object ActivityDumpParser {
    private val RESUMED_LINE_MARKERS = listOf(
        "topResumedActivity=",
        "mResumedActivity:",
        "ResumedActivity:"
    )

    fun isPackageResumedInDump(dumpOutput: String, packageName: String): Boolean {
        if (dumpOutput.isBlank() || packageName.isBlank()) return false
        val targetToken = " $packageName/"
        val lines = dumpOutput.lineSequence()
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (RESUMED_LINE_MARKERS.any { line.contains(it) } && line.contains(targetToken)) {
                return true
            }
        }
        return false
    }
}
