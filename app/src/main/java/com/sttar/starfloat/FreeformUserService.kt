package com.sttar.starfloat

import java.util.concurrent.TimeUnit

/**
 * Runs inside the Shizuku UserService process (shell/ADB identity when Shizuku
 * was started with Wireless debugging). Only receives a launch component
 * selected from the device's installed launcher activities.
 */
class FreeformUserService : IFreeformService.Stub() {

    override fun launchInFreeform(componentName: String): Boolean {
        if (!COMPONENT_PATTERN.matches(componentName)) return false

        return try {
            val command = "am start --windowingMode 5 -n ${shellQuote(componentName)}"
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()

            if (!process.waitFor(6, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return false
            }

            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.exitValue() == 0 &&
                output.contains("Starting:", ignoreCase = true) &&
                !output.contains("Error:", ignoreCase = true) &&
                !output.contains("Exception", ignoreCase = true)
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Reserved transaction used by Shizuku when the UserService is removed.
     */
    override fun destroy() {
        System.exit(0)
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"

    companion object {
        private val COMPONENT_PATTERN =
            Regex("^[A-Za-z0-9_.$]+/[A-Za-z0-9_.$]+$")
    }
}
