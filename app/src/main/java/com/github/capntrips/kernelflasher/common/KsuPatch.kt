package com.github.capntrips.kernelflasher.common

/**
 * Pure helpers for the KernelSU LKM ramdisk patch (kept free of Android APIs so they can be unit tested).
 * Behaviour mirrors KernelSU's `ksud boot-patch` and Magisk's `boot_patch.sh`.
 */
object KsuPatch {
    /** `magiskboot cpio <file> test` exit-code bit meaning "ramdisk is patched by Magisk". */
    private const val CPIO_MAGISK_PATCHED = 1

    /**
     * Where the ramdisk lives after `magiskboot unpack` of vendor_boot. Order matters: the `init_boot`
     * fragment must win over the unnamed one (Magisk boot_patch.sh and ksud both do this).
     */
    private val VENDOR_RAMDISK_CANDIDATES = listOf(
        "vendor_ramdisk/init_boot.cpio",
        "vendor_ramdisk/ramdisk.cpio"
    )

    fun pickVendorRamdisk(exists: (String) -> Boolean): String? =
        VENDOR_RAMDISK_CANDIDATES.firstOrNull(exists)

    fun isMagiskPatched(cpioTestExitCode: Int): Boolean =
        (cpioTestExitCode and CPIO_MAGISK_PATCHED) != 0

    /**
     * Commands for `magiskboot cpio <ramdisk> ...`.
     * - not yet patched and `init` exists: move it to `init.real` first (ksuinit execs it afterwards)
     * - already patched: skip the move so the original init.real is kept; `add` replaces existing entries
     * - no `init` entry at all: do not try to move it (a failing `mv` aborts the whole magiskboot batch)
     */
    fun patchCommands(alreadyPatched: Boolean, hasInit: Boolean, ksuinit: String, driver: String): List<String> {
        val cmds = mutableListOf<String>()
        if (!alreadyPatched && hasInit) cmds += "mv init init.real"
        cmds += "add 0755 init $ksuinit"
        cmds += "add 0755 kernelsu.ko $driver"
        return cmds
    }

    /** Quotes each command for the shell, as magiskboot expects one argument per command. */
    fun toShellArgs(cmds: List<String>): String = cmds.joinToString(" ") { "'$it'" }
}
