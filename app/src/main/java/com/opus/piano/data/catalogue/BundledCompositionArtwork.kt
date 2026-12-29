package com.opus.piano.data.catalogue

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Licensed rectangular artwork for individual compositions, bundled as WebP files and kept
 * entirely outside the catalogue database (exactly like [BundledPortraits]).
 *
 * Each manifest entry records attribution, source page, license and SHA-256; the image is only
 * decoded after its bytes match the recorded digest, so a corrupted or swapped asset is treated
 * as unavailable rather than displayed. Decoding is sampled to a bounded maximum side so a large
 * source file never allocates a full-size bitmap for a small catalogue row.
 *
 * The manifest lives at `catalogue/artwork/manifest.json`:
 * ```
 * {"assetVersion":1,"works":{"<workId>":{"asset":"artwork/<file>.webp","sha256":"…",
 *   "bytes":1234,"width":800,"height":450,"author":"…","credit":"…","license":"…",
 *   "licenseUrl":"…","sourceUrl":"…"}}}
 * ```
 * A missing manifest is a valid state: every composition falls back to its composer portrait and
 * then to the neutral placeholder. No artwork is generated or fabricated at runtime.
 */
class BundledCompositionArtwork(private val assets: AssetManager) {
    data class Entry(
        val workId: String,
        val title: String,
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

    /** Bounded decode cache; artwork is display-only and never part of a backup. */
    private val decoded = LruCache<String, Bitmap>(24)

    val entries: Map<String, Entry> by lazy { loadManifest() }

    /** Legacy MBID -> canonical CID mappings retained by the v3 asset manifest. */
    private val aliases: Map<String, String> by lazy { loadAliases() }

    fun entry(workId: String): Entry? = entries[workId] ?: aliases[workId]?.let { entries[it] }

    /** Decode bundled artwork after verifying its recorded SHA-256. Null means "use the fallback". */
    fun bitmap(workId: String, maxSidePx: Int = MAX_SIDE_PX): Bitmap? {
        if (workId.isBlank() || maxSidePx <= 0) return null
        val key = "$workId@$maxSidePx"
        decoded.get(key)?.let { return it }
                    val entry = entry(workId) ?: return null
        return try {
            val bytes = assets.open("catalogue/" + entry.assetPath).use { it.readBytes() }
            if (sha256(bytes) != entry.sha256) return null
            val bitmap = decodeSampled(bytes, maxSidePx) ?: return null
            decoded.put(key, bitmap)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun loadAliases(): Map<String, String> = try {
        val text = assets.open("catalogue/gould-catalogue-v3/artwork-manifest.json").bufferedReader().use { it.readText() }
        val map = JSONObject(text).optJSONObject("aliases") ?: return emptyMap()
        buildMap { for (key in map.keys()) put(key, map.getString(key)) }
    } catch (_: Exception) { emptyMap() }

    private fun loadManifest(): Map<String, Entry> = try {
        val text = assets.open("catalogue/gould-catalogue-v3/artwork-manifest.json").bufferedReader().use { it.readText() }
        val works = JSONObject(text).getJSONObject("works")
        buildMap {
            for (id in works.keys()) {
                val o = works.getJSONObject(id)
                put(
                    id,
                    Entry(
                        workId = id,
                        title = o.optString("title"),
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

    companion object {
        const val MANIFEST = "catalogue/artwork/manifest.json"
        const val MAX_SIDE_PX = 768

        internal fun decodeSampled(bytes: ByteArray, maxSidePx: Int): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSidePx) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }
    }
}
