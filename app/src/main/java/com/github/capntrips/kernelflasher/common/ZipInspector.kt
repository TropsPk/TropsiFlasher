package com.github.capntrips.kernelflasher.common

import android.content.Context
import android.net.Uri
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.security.MessageDigest
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/** A problem found in a zip. [args] go into the matching string resource. */
enum class ZipProblem { Invalid, NoScript, UnsafePath, Duplicate, TooMany }

/**
 * What we learned about a zip before flashing it. [problems] are hard stops (the zip is broken or
 * unsafe); the device mismatch is only a warning, because AnyKernel runs its own device check.
 */
data class ZipReview(
    val sizeBytes: Long,
    val sha256: String,
    val kernelString: String?,
    val deviceNames: List<String>,
    val deviceCheck: Boolean,
    val deviceMismatch: Boolean,
    val yourDevice: String,
    val problems: List<Pair<ZipProblem, String>>
) {
    val isBlocked: Boolean get() = problems.isNotEmpty()
}

object ZipInspector {
    private const val MAX_ENTRIES = 10_000
    private const val MAX_SCRIPT_BYTES = 1 shl 20
    private const val MAX_REPORTED = 3

    private val kernelStringRegex = Regex("""(?m)^\s*kernel\.string\s*=\s*(.*)$""")
    private val deviceNameRegex = Regex("""(?m)^\s*device\.name\d+\s*=\s*(.*)$""")
    private val deviceCheckRegex = Regex("""(?m)^\s*do\.devicecheck\s*=\s*(\d+)""")

    /**
     * Reads the zip twice from [uri]: once for its size and SHA-256, once entry by entry to check the
     * names and read anykernel.sh. Nothing is extracted to disk. With [expectAnykernel] false (for
     * example a recovery zip) the script is not required.
     */
    suspend fun inspect(context: Context, uri: Uri, expectAnykernel: Boolean): ZipReview =
        withContext(Dispatchers.IO) {
            val problems = ArrayList<Pair<ZipProblem, String>>()
            var size = 0L
            var sha = ""
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        digest.update(buffer, 0, n)
                        size += n
                    }
                }
                sha = digest.digest().joinToString("") { "%02x".format(it) }
            } catch (e: Exception) {
                problems.add(ZipProblem.Invalid to "")
            }

            var script: String? = null
            // Older AnyKernel zips keep kernel.string and the device list in a "props" file next to the script.
            var props: String? = null
            var count = 0
            var unsafeReported = 0
            var duplicateReported = 0
            val seen = HashSet<String>()
            if (problems.isEmpty()) {
                try {
                    val stream = context.contentResolver.openInputStream(uri)
                    if (stream == null) {
                        problems.add(ZipProblem.Invalid to "")
                    } else {
                        ZipInputStream(BufferedInputStream(stream)).use { zip ->
                            while (true) {
                                val entry = zip.nextEntry ?: break
                                count++
                                if (count > MAX_ENTRIES) {
                                    problems.add(ZipProblem.TooMany to "")
                                    break
                                }
                                val name = entry.name
                                val unsafe = name.startsWith("/") || name.contains('\\') ||
                                    name.split('/').any { it == ".." }
                                if (unsafe && unsafeReported < MAX_REPORTED) {
                                    unsafeReported++
                                    problems.add(ZipProblem.UnsafePath to name)
                                }
                                if (!seen.add(name) && duplicateReported < MAX_REPORTED) {
                                    duplicateReported++
                                    problems.add(ZipProblem.Duplicate to name)
                                }
                                if (name == "anykernel.sh" && !entry.isDirectory) {
                                    script = readLimited(zip)
                                } else if (name == "props" && !entry.isDirectory) {
                                    props = readLimited(zip)
                                }
                                zip.closeEntry()
                            }
                        }
                        if (count == 0) problems.add(ZipProblem.Invalid to "")
                    }
                } catch (e: ZipException) {
                    problems.add(ZipProblem.Invalid to "")
                } catch (e: Exception) {
                    problems.add(ZipProblem.Invalid to "")
                }
            }
            if (problems.isEmpty() && expectAnykernel && script == null) {
                problems.add(ZipProblem.NoScript to "")
            }

            val text = script.orEmpty() + "\n" + props.orEmpty()
            val kernel = kernelStringRegex.find(text)?.groupValues?.get(1)?.let { cleanValue(it) }?.ifEmpty { null }
            val names = deviceNameRegex.findAll(text)
                .map { cleanValue(it.groupValues[1]) }
                .filter { it.isNotEmpty() }
                .toList()
            val check = deviceCheckRegex.find(text)?.groupValues?.get(1) == "1"

            // AnyKernel compares against these two properties.
            val deviceProps = try {
                Shell.cmd("getprop ro.product.device", "getprop ro.build.product").exec().out
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
            } catch (e: Exception) {
                emptyList()
            }
            val mismatch = check && names.isNotEmpty() && deviceProps.isNotEmpty() &&
                names.none { n -> deviceProps.any { it.equals(n, ignoreCase = true) } }

            ZipReview(
                sizeBytes = size,
                sha256 = sha,
                kernelString = kernel,
                deviceNames = names,
                deviceCheck = check,
                deviceMismatch = mismatch,
                yourDevice = deviceProps.firstOrNull().orEmpty(),
                problems = problems
            )
        }

    private fun readLimited(stream: ZipInputStream): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (total < MAX_SCRIPT_BYTES) {
            val n = stream.read(buffer, 0, minOf(buffer.size, MAX_SCRIPT_BYTES - total))
            if (n < 0) break
            out.write(buffer, 0, n)
            total += n
        }
        return out.toString(Charsets.UTF_8.name())
    }

    /** Strips quotes and a trailing comment from a shell assignment value. */
    private fun cleanValue(raw: String): String {
        val v = raw.trim()
        if (v.isEmpty()) return ""
        val quote = v.first()
        if (quote == '\'' || quote == '"') {
            val end = v.indexOf(quote, 1)
            return if (end > 0) v.substring(1, end).trim() else v.substring(1).trim()
        }
        val hash = v.indexOf(" #")
        return (if (hash >= 0) v.substring(0, hash) else v).trim()
    }
}
