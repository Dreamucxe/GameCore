package com.gamecore.data.plugin

/**
 * The small on-disk memo of bundled-plugin digests.
 *
 * Bundled plugins live inside the signed APK, so their bytes cannot change while the APK's version
 * code and timestamp stay the same. Hashing every section again on every launch therefore re-derives
 * a value that the installed package already fixed — and on this library that means opening more than
 * a thousand assets and reading several megabytes before the first frame settles.
 *
 * This cache remembers one digest per asset directory for exactly one APK stamp. A different version
 * code, a reinstalled APK, a missing file or a malformed line all fall back to the full scan, which
 * rewrites the cache. Manifests are still decoded and validated on every launch; only the section
 * bytes' digest is reused.
 *
 * The file lives in the app's `filesDir`, not `cacheDir`: the point of the cache is to avoid re-reading
 * the APK's assets on every launch, and `cacheDir` is evicted under storage pressure, which would quietly
 * turn every launch back into a full scan. Moving it changes durability only; the stamp check below is
 * what keeps it honest, and it is still never a trust boundary.
 *
 * It is a cache, never a trust boundary: nothing here can make a manifest valid, and a miss merely
 * costs what every launch used to cost.
 */
internal object BundledPluginDigestCache {

    /** The APK identity a cache file describes. */
    data class Stamp(val versionCode: Int, val apkMillis: Long)

    const val FILE_NAME = "bundled-plugin-digests.v1"

    private const val HEADER = "gamecore.plugin-digests.v1"
    private const val FIELD = '\t'
    private const val MAX_ENTRIES = 1_024
    private const val DIGEST_LENGTH = 64

    /**
     * Reads [text] only when it describes [stamp].
     *
     * Anything unexpected is ignored line by line rather than rejecting the whole file, so a truncated
     * write costs the entries it lost and no more. The cap keeps a damaged or replaced file from
     * turning startup into an unbounded parse.
     */
    fun parse(text: String, stamp: Stamp): Map<String, String> {
        val lines = text.lineSequence().toList()
        val header = lines.firstOrNull()?.split(FIELD) ?: return emptyMap()
        if (header.size != 3 || header[0] != HEADER) return emptyMap()
        if (header[1].toIntOrNull() != stamp.versionCode) return emptyMap()
        if (header[2].toLongOrNull() != stamp.apkMillis) return emptyMap()

        val digests = LinkedHashMap<String, String>()
        for (line in lines.drop(1)) {
            if (line.isEmpty()) continue
            if (digests.size >= MAX_ENTRIES) break
            val parts = line.split(FIELD)
            if (parts.size != 2) continue
            val directory = parts[0]
            val digest = parts[1]
            if (directory.isEmpty() || digest.length != DIGEST_LENGTH) continue
            if (!digest.all { it in '0'..'9' || it in 'a'..'f' }) continue
            digests[directory] = digest
        }
        return digests
    }

    /** Writes a deterministic file: header first, then one line per directory in name order. */
    fun format(stamp: Stamp, digests: Map<String, String>): String = buildString {
        append(HEADER).append(FIELD)
            .append(stamp.versionCode).append(FIELD)
            .append(stamp.apkMillis).append('\n')
        for ((directory, digest) in digests.toSortedMap()) {
            append(directory).append(FIELD).append(digest).append('\n')
        }
    }
}
