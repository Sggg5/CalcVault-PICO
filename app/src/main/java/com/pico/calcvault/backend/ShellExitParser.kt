package com.pico.calcvault.backend

object ShellExitParser {
    private const val MARKER = "__EXIT:"

    /**
     * Extracts the trailing `__EXIT:<code>` marker appended to a shell command.
     * Returns (exitCode, cleanedOutput). If marker is missing, returns (-1, raw.trim()).
     */
    fun parse(raw: String): Pair<Int, String> {
        val idx = raw.lastIndexOf(MARKER)
        if (idx < 0) return -1 to raw.trim()
        val after = raw.substring(idx + MARKER.length).trim()
        val codeToken = after.lineSequence().firstOrNull()?.trim() ?: ""
        val code = codeToken.toIntOrNull() ?: -1
        val cleaned = raw.substring(0, idx).trimEnd()
        return code to cleaned
    }
}
