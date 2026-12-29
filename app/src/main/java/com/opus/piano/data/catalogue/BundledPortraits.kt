package com.opus.piano.data.catalogue

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Licensed composer portraits bundled as WebP assets, kept entirely outside the catalogue
 * database. Each entry records its attribution, source page, license and SHA-256; the image is
 * only decoded after its bytes match the recorded digest, so a corrupted or swapped asset is
 * treated as unavailable rather than displayed.
 */
class BundledPortraits(private val assets: AssetManager) {
    data class Entry(
        val composerId: String,
        val name: String,
        val assetPath: String,
        val sha256: String,
        val bytes: Long,
        val width: Int,
        val height: Int,
        val author: String,
        val credit: String,
        val license: String,
        val licenseUrl: String,
        val sourceUrl: String
    )

    private val decoded = LruCache<String, Bitmap>(48)

    val entries: Map<String, Entry> by lazy { loadManifest() }

    /** Legacy MBID -> canonical CID mappings retained by the v3 asset manifest. */
    private val aliases: Map<String, String> by lazy { loadAliases() }

    fun entry(composerId: String): Entry? = entries[composerId] ?: aliases[composerId]?.let { entries[it] }

    /** Decode a bundled avatar after verifying its recorded SHA-256. Null means placeholder. */
    fun bitmap(composerId: String, maxSide: Int = 256): Bitmap? {
        val cacheKey = "$composerId@$maxSide"
        decoded.get(cacheKey)?.let { return it }
        val entry = entry(composerId) ?: return null
        return try {
            val bytes = assets.open("catalogue/" + entry.assetPath).use { it.readBytes() }
            if (sha256(bytes) != entry.sha256) return null
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            val scale = maxOf(options.outWidth, options.outHeight).toFloat().let { if (it <= maxSide) 1f else it / maxSide }
            val inSampleSize = scale.toInt().coerceAtLeast(1).let { size ->
                var s = 1
                while (s * 2 <= size) s *= 2
                s
            }
            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
            decoded.put(cacheKey, bitmap)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun loadAliases(): Map<String, String> = try {
        val text = assets.open("catalogue/gould-catalogue-v3/portrait-manifest.json").bufferedReader().use { it.readText() }
        val map = JSONObject(text).optJSONObject("aliases") ?: return emptyMap()
        buildMap { for (key in map.keys()) put(key, map.getString(key)) }
    } catch (_: Exception) { emptyMap() }

    private fun loadManifest(): Map<String, Entry> = try {
        val text = assets.open("catalogue/gould-catalogue-v3/portrait-manifest.json").bufferedReader().use { it.readText() }
        val composers = JSONObject(text).getJSONObject("composers")
        buildMap {
            for (id in composers.keys()) {
                val o = composers.getJSONObject(id)
                put(
                    id,
                    Entry(
                        composerId = id,
                        name = o.optString("name"),
                        assetPath = o.getString("asset"),
                        sha256 = o.getString("sha256"),
                        bytes = o.getLong("bytes"),
                        width = o.getInt("width"),
                        height = o.getInt("height"),
                        author = o.optString("author"),
                        credit = o.optString("credit"),
                        license = o.getString("license"),
                        licenseUrl = o.optString("licenseUrl"),
                        sourceUrl = o.getString("sourceUrl")
                    )
                )
            }
        }
    } catch (_: Exception) {
        emptyMap()
    }

    private fun sha256(bytes: ByteArray): String = com.opus.piano.data.sha256Hex(bytes)
}
