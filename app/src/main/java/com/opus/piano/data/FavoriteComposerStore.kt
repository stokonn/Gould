package com.opus.piano.data

import androidx.room.withTransaction

/**
 * One-time, idempotent move of the legacy single `favoriteArtist` value into the unified
 * `favorite_composers` table. A name that matches a Gould catalogue artist is stored under its
 * canonical catalogue id; any other name becomes a `custom:` entry so it is never lost.
 */
object FavoriteComposerStore {
    suspend fun migrateLegacyFavoriteArtist(
        db: OpusDatabase,
        resolveCatalogueId: suspend (String) -> String? = { null },
    ) {
        db.withTransaction {
            val settings = db.personalDao().getSettings() ?: return@withTransaction
            val legacy = settings.favoriteArtist.trim()
            if (legacy.isEmpty()) return@withTransaction
            val resolved = runCatching { resolveCatalogueId(legacy) }.getOrNull()
            val id = resolved?.takeIf { FavoriteComposers.validId(it) } ?: FavoriteComposers.customId(legacy)
            val existing = db.journalEditsDao().allFavorites()
            val already = existing.any { it.composerId == id } || (resolved == null && existing.any {
                FavoriteComposers.isCustom(it.composerId) &&
                    FavoriteComposers.customName(it.composerId).equals(legacy, ignoreCase = true)
            })
            if (id != null && !already) {
                db.journalEditsDao().insertFavorite(FavoriteComposer(id, System.currentTimeMillis()))
            }
            // Keep the legacy column equal to nothing after migration: the unified table is now
            // the single representation. The migration is idempotent and never removes entries.
            db.personalDao().saveSettings(settings.copy(favoriteArtist = ""))
        }
    }

    suspend fun addCustom(db: OpusDatabase, name: String): String {
        val id = requireNotNull(FavoriteComposers.customId(name))
        db.journalEditsDao().insertFavorite(FavoriteComposer(id, System.currentTimeMillis()))
        return id
    }

    suspend fun remove(db: OpusDatabase, id: String) {
        db.journalEditsDao().removeFavorite(id)
    }
}
