package com.vozreader.data.local

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class EmoticonConfigEntry(
    val code: String,
    val pack: String,
    val assetPath: String,
    val fallbackUrl: String,
)

data class EmoticonItem(
    val code: String,
    val pack: String,
    val imageModel: String,
    val isOfflineAsset: Boolean,
)

/**
 * Loads the VOZ emoticon catalog from `assets/emoticons/emoticon_map.json`.
 *
 * For each emoticon, checks whether the offline image file exists inside `assets/emoticons/`
 * and uses `file:///android_asset/emoticons/...`; otherwise automatically falls back to the
 * `voz.vn` remote URL.
 */
@Singleton
class EmoticonCatalog @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val json = Json { ignoreUnknownKeys = true }

    val emoticonsByPack: Map<String, List<EmoticonItem>> by lazy {
        loadEntries()
            .map { entry ->
                val relativePath = "emoticons/${entry.assetPath}"
                val offline = assetExists(relativePath)
                EmoticonItem(
                    code = entry.code,
                    pack = entry.pack,
                    imageModel = if (offline) {
                        "file:///android_asset/$relativePath"
                    } else {
                        entry.fallbackUrl
                    },
                    isOfflineAsset = offline,
                )
            }
            .groupBy { it.pack }
    }

    val packs: List<String>
        get() = emoticonsByPack.keys.toList()

    private fun loadEntries(): List<EmoticonConfigEntry> {
        return try {
            val raw = context.assets.open("emoticons/emoticon_map.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            json.decodeFromString<List<EmoticonConfigEntry>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun assetExists(assetPath: String): Boolean {
        return try {
            context.assets.open(assetPath).use { true }
        } catch (_: Exception) {
            false
        }
    }
}
