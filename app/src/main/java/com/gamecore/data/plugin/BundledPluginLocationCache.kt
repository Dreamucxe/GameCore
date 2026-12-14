package com.gamecore.data.plugin

/**
 * Which asset directory holds which bundled plugin, remembered for one APK stamp.
 *
 * The fast theme path has to find the plugin whose theme is in force before the catalogue is read,
 * and the id cannot be turned into a directory by any rule: 159 of the 268 bundled packs keep ids
 * like `com.dreamucxe.gamecore.aic.art100026` in directories like
 * `aic-100026-studies-of-pierre-renoir-his-mother`. This is the map a previous full scan wrote.
 *
 * Like [BundledPluginDigestCache] it is a cache and never a trust boundary. Everything read through
 * an entry is still decoded and validated, and the manifest's own id must match the id that was
 * looked up; an entry that is stale, tampered with or absent simply finds nothing and the caller
 * falls back to the full scan. It is keyed on the same `(versionCode, APK date)` stamp, so a
 * different build is a total miss.
 *
 * It lives in `filesDir`, beside the digest cache and for the same reason: `cacheDir` is evictable,
 * and losing this file would turn every launch back into a cold start.
 */
internal object BundledPluginLocationCache {

    /** The APK identity a cache file describes. */
    data class Stamp(val versionCode: Int, val apkMillis: Long)

    const val FILE_NAME = "bundled-plugin-locations.v1"

    private const val HEADER = "gamecore.plugin-locations.v1"
    private const val FIELD = '\t'
    private const val MAX_ENTRIES = 1_024

    /** The longest a plugin id or an asset directory name may be, to bound a damaged file. */
    private const val MAX_VALUE_LENGTH = 256

    /**
     * Reads [text] only when it describes [stamp].
     *
     * As with the digest cache, a bad line costs its own entry and nothing more, so a truncated write
     * degrades to a partial map rather than an unreadable one.
     */
    fun parse(text: String, stamp: Stamp): Map<String, String> {
        val lines = text.lineSequence().toList()
        val header = lines.firstOrNull()?.split(FIELD) ?: return emptyMap()
        if (header.size != 3 || header[0] != HEADER) return emptyMap()
        if (header[1].toIntOrNull() != stamp.versionCode) return emptyMap()
        if (header[2].toLongOrNull() != stamp.apkMillis) return emptyMap()

        val locations = LinkedHashMap<String, String>()
        for (line in lines.drop(1)) {
            if (line.isEmpty()) continue
            if (locations.size >= MAX_ENTRIES) break
            val parts = line.split(FIELD)
            if (parts.size != 2) continue
            val id = parts[0]
            val directory = parts[1]
            if (id.isEmpty() || directory.isEmpty()) continue
            if (id.length > MAX_VALUE_LENGTH || directory.length > MAX_VALUE_LENGTH) continue
            // An asset directory is one path segment; anything else could not be an asset path and is
            // not something this file should be able to introduce.
            if (directory.contains('/') || directory == "." || directory == "..") continue
            locations[id] = directory
        }
        return locations
    }

    /** Writes a deterministic file: header first, then one line per id in id order. */
    fun format(stamp: Stamp, locations: Map<String, String>): String = buildString {
        append(HEADER).append(FIELD)
            .append(stamp.versionCode).append(FIELD)
            .append(stamp.apkMillis).append('\n')
        for ((id, directory) in locations.toSortedMap()) {
            append(id).append(FIELD).append(directory).append('\n')
        }
    }
}
