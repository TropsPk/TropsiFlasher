package com.github.capntrips.kernelflasher.common

object KernelUtil {
    private val versionRegex = Regex("""^(\d+)\.(\d+)""")

    /**
     * True when a kernel release string (uname -r) is 5.10 or newer, i.e. a GKI 2.0 kernel (Android 12+).
     * KernelSU LKM and mkbootfs flashing only make sense there; non-GKI devices (4.x, 5.4) build
     * KernelSU into the kernel, so those options are hidden. Unknown or unparsable strings are treated as non-GKI.
     */
    fun isGki(release: String?): Boolean {
        val match = versionRegex.find(release ?: return false) ?: return false
        val major = match.groupValues[1].toIntOrNull() ?: return false
        val minor = match.groupValues[2].toIntOrNull() ?: return false
        return major > 5 || (major == 5 && minor >= 10)
    }

    /** Evaluated once for the running kernel (Android sets os.version to uname -r). */
    val isGkiCapable: Boolean by lazy { isGki(System.getProperty("os.version")) }
}
