package com.jonas.maomovie

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.jonas.maomovie.source.PobreflixSource
import com.jonas.maomovie.source.StartFlixSource
import com.jonas.maomovie.source.TopCineSource
import kotlinx.coroutines.flow.Flow

/**
 * Normalize episode number string so "06", "6.0", "6" share the same primary key.
 */
fun normalizeEpisodeNumber(raw: String): String {
    val trimmed = raw.trim()
    val asDouble = trimmed.toDoubleOrNull() ?: return trimmed
    return if (asDouble == asDouble.toLong().toDouble()) {
        asDouble.toLong().toString()
    } else {
        asDouble.toString()
    }
}

fun normalizeVariantKey(raw: String?): String =
    raw?.trim()?.lowercase()?.ifBlank { "default" } ?: "default"

fun normalizeAnimeKey(animeUrl: String): String =
    animeUrl.trim().trimEnd('/')

/** Chave canônica de versão por fonte (mesma de Sources.defaultVersionKey, já normalizada). */
fun canonicalVariantKey(source: String, animeKey: String): String {
    val key = normalizeAnimeKey(animeKey)
    val raw = when (source) {
        PobreflixSource.name -> "pb:$key"
        StartFlixSource.name -> "sf:$key"
        TopCineSource.name -> "tc:$key"
        else -> "default"
    }
    return normalizeVariantKey(raw)
}

@Entity(tableName = "favorites", primaryKeys = ["animeUrl"])
data class FavoriteEntity(
    val animeUrl: String,
    val source: String,
    val title: String,
    val coverUrl: String? = null,
    val addedAtEpochMs: Long = System.currentTimeMillis(),
) {
    fun toModel(): Favorite = Favorite(
        source = source,
        title = title,
        animeUrl = animeUrl,
        coverUrl = coverUrl,
        addedAtEpochMs = addedAtEpochMs,
    )
}

@Entity(
    tableName = "episode_progress",
    primaryKeys = ["source", "animeKey", "episodeNumber", "variantKey"],
)
data class EpisodeProgressEntity(
    val source: String,
    val animeKey: String,
    val episodeNumber: String,
    val variantKey: String,
    val episodeUrl: String,
    val isWatched: Boolean = false,
    val lastPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "anime_progress",
    primaryKeys = ["source", "animeKey", "variantKey"],
)
data class AnimeProgressEntity(
    val source: String,
    val animeKey: String,
    val variantKey: String,
    val title: String,
    val animeUrl: String,
    val coverUrl: String? = null,
    val lastEpisodeNumber: String = "",
    val lastEpisodeUrl: String = "",
    val lastPositionMs: Long = 0L,
    val lastDurationMs: Long = 0L,
    val totalEpisodes: Int = 0,
    val isCompleted: Boolean = false,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

data class EpisodeRef(
    val episodeNumber: String,
    val episodeUrl: String,
)

@Dao
interface MaouDao {
    // ---------- Favorites (DELETE real) ----------
    @Query("SELECT * FROM favorites ORDER BY addedAtEpochMs DESC")
    fun observeFavorites(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites ORDER BY addedAtEpochMs DESC")
    suspend fun getAllFavorites(): List<FavoriteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(entity: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorites(entities: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE animeUrl = :animeUrl")
    suspend fun deleteFavoriteByUrl(animeUrl: String)

    @Query("DELETE FROM favorites")
    suspend fun clearFavorites()

    // ---------- Episode Progress ----------
    @Query("SELECT * FROM episode_progress ORDER BY updatedAtEpochMs DESC")
    fun observeAllEpisodeProgress(): Flow<List<EpisodeProgressEntity>>

    @Query("SELECT * FROM episode_progress")
    suspend fun getAllEpisodeProgress(): List<EpisodeProgressEntity>

    @Query(
        "SELECT * FROM episode_progress " +
            "WHERE source = :source AND animeKey = :animeKey AND variantKey = :variantKey",
    )
    suspend fun getEpisodesForAnime(
        source: String,
        animeKey: String,
        variantKey: String,
    ): List<EpisodeProgressEntity>

    @Query(
        "SELECT * FROM episode_progress " +
            "WHERE source = :source AND animeKey = :animeKey AND episodeNumber = :episodeNumber AND variantKey = :variantKey " +
            "LIMIT 1",
    )
    suspend fun getEpisode(
        source: String,
        animeKey: String,
        episodeNumber: String,
        variantKey: String,
    ): EpisodeProgressEntity?

    @Query(
        "SELECT COUNT(*) FROM episode_progress " +
            "WHERE source = :source AND animeKey = :animeKey AND variantKey = :variantKey AND isWatched = 1",
    )
    suspend fun countWatched(
        source: String,
        animeKey: String,
        variantKey: String,
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEpisode(entity: EpisodeProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEpisodes(entities: List<EpisodeProgressEntity>)

    @Query("DELETE FROM episode_progress")
    suspend fun clearEpisodeProgress()

    // ---------- Anime Progress ----------
    @Query("SELECT * FROM anime_progress ORDER BY updatedAtEpochMs DESC")
    fun observeAnimeProgress(): Flow<List<AnimeProgressEntity>>

    @Query("SELECT * FROM anime_progress ORDER BY updatedAtEpochMs DESC")
    suspend fun getAllAnimeProgress(): List<AnimeProgressEntity>

    @Query(
        "SELECT * FROM anime_progress " +
            "WHERE source = :source AND animeKey = :animeKey AND variantKey = :variantKey " +
            "LIMIT 1",
    )
    suspend fun getAnimeProgress(
        source: String,
        animeKey: String,
        variantKey: String,
    ): AnimeProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnimeProgress(entity: AnimeProgressEntity)

    @Query("DELETE FROM anime_progress WHERE animeUrl = :animeUrl")
    suspend fun deleteAnimeProgressByUrl(animeUrl: String)

    @Query("DELETE FROM anime_progress")
    suspend fun clearAnimeProgress()

    // ---------- Merge de linhas legadas com variantKey = "default" ----------
    // Progresso salvo pelo Continuar Assistindo usava variantKey "default", enquanto
    // a tela de detalhes usa a chave canônica da fonte — as duas viraram linhas
    // duplicadas (mesmo anime/episódio no Continuar). Esta transação funde as
    // linhas "default" na chave canônica, preservando assistido/posição mais recentes.

    @Query("SELECT * FROM episode_progress WHERE variantKey = 'default'")
    suspend fun getDefaultVariantEpisodes(): List<EpisodeProgressEntity>

    @Query("SELECT * FROM anime_progress WHERE variantKey = 'default'")
    suspend fun getDefaultVariantAnime(): List<AnimeProgressEntity>

    @Query(
        "DELETE FROM episode_progress WHERE source = :source AND animeKey = :animeKey " +
            "AND episodeNumber = :episodeNumber AND variantKey = :variantKey",
    )
    suspend fun deleteEpisodeRow(source: String, animeKey: String, episodeNumber: String, variantKey: String)

    @Query("DELETE FROM anime_progress WHERE source = :source AND animeKey = :animeKey AND variantKey = :variantKey")
    suspend fun deleteAnimeProgressRow(source: String, animeKey: String, variantKey: String)

    @Transaction
    suspend fun mergeDefaultVariants(nowMs: Long = System.currentTimeMillis()) {
        data class AnimeRef(val source: String, val animeKey: String, val canonical: String, val title: String, val coverUrl: String?, val animeUrl: String)

        val affected = linkedMapOf<String, AnimeRef>()
        fun refKey(source: String, animeKey: String, canonical: String) = "$source|$animeKey|$canonical"

        // Alvo de uma linha: "default" vira a chave canônica; qualquer outra é
        // apenas normalizada (as gravações passam por normalizeVariantKey, que faz
        // lowercase — chaves com caixa diferente, ex.: "af:...eU7..." vs
        // "af:...eu7...", são o mesmo episódio duplicado).
        fun targetVariant(source: String, animeKey: String, rawVariant: String): String {
            val base = if (rawVariant == "default") canonicalVariantKey(source, animeKey) else rawVariant
            return normalizeVariantKey(base)
        }

        for (row in getAllEpisodeProgress()) {
            val target = targetVariant(row.source, row.animeKey, row.variantKey)
            if (target == row.variantKey) continue
            val existing = getEpisode(row.source, row.animeKey, row.episodeNumber, target)
            if (existing == null) {
                upsertEpisode(row.copy(variantKey = target))
            } else {
                val winner = when {
                    row.isWatched && !existing.isWatched -> row
                    existing.isWatched && !row.isWatched -> existing
                    row.updatedAtEpochMs >= existing.updatedAtEpochMs -> row
                    else -> existing
                }
                if (winner === row) upsertEpisode(row.copy(variantKey = target))
            }
            deleteEpisodeRow(row.source, row.animeKey, row.episodeNumber, row.variantKey)
            affected[refKey(row.source, row.animeKey, target)] = AnimeRef(
                row.source, row.animeKey, target, "", null, row.animeKey,
            )
        }

        for (row in getAllAnimeProgress()) {
            val target = targetVariant(row.source, row.animeKey, row.variantKey)
            if (target == row.variantKey) continue
            if (getAnimeProgress(row.source, row.animeKey, target) == null) {
                upsertAnimeProgress(row.copy(variantKey = target))
            }
            deleteAnimeProgressRow(row.source, row.animeKey, row.variantKey)
            affected[refKey(row.source, row.animeKey, target)] = AnimeRef(
                row.source, row.animeKey, target, row.title, row.coverUrl, row.animeUrl,
            )
        }

        for (ref in affected.values) {
            val canonAnime = getAnimeProgress(ref.source, ref.animeKey, ref.canonical)
            recomputeAnimeProgress(
                source = ref.source,
                animeKey = ref.animeKey,
                animeUrl = canonAnime?.animeUrl ?: ref.animeUrl,
                variantKey = ref.canonical,
                title = canonAnime?.title?.ifBlank { ref.title } ?: ref.title,
                coverUrl = canonAnime?.coverUrl ?: ref.coverUrl,
                allEpisodes = emptyList(),
                preferredNextAfter = null,
                nowMs = nowMs,
            )
        }
    }

    // ---------- Atomic Transactions ----------

    /**
     * Marks a single episode as watched, clears any in-progress position so
     * it never conflicts as "in progress + watched", and advances the anime
     * pointer to the next pending episode (or marks the anime completed).
     */
    @Transaction
    suspend fun markEpisodeWatched(
        source: String,
        animeUrl: String,
        variantKey: String,
        title: String,
        coverUrl: String?,
        episodeNumber: String,
        episodeUrl: String,
        allEpisodes: List<EpisodeRef>,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val animeKey = normalizeAnimeKey(animeUrl)
        val normVariant = normalizeVariantKey(variantKey)
        val normEp = normalizeEpisodeNumber(episodeNumber)

        val existingEp = getEpisode(source, animeKey, normEp, normVariant)
        upsertEpisode(
            EpisodeProgressEntity(
                source = source,
                animeKey = animeKey,
                episodeNumber = normEp,
                variantKey = normVariant,
                episodeUrl = episodeUrl,
                isWatched = true,
                lastPositionMs = 0L,
                durationMs = existingEp?.durationMs ?: 0L,
                updatedAtEpochMs = nowMs,
            ),
        )
        recomputeAnimeProgress(
            source = source,
            animeKey = animeKey,
            animeUrl = animeUrl,
            variantKey = normVariant,
            title = title,
            coverUrl = coverUrl,
            allEpisodes = allEpisodes,
            preferredNextAfter = normEp,
            nowMs = nowMs,
        )
    }

    /**
     * Unmarks a single episode as watched and clears any residual positionMs.
     */
    @Transaction
    suspend fun unmarkEpisodeWatched(
        source: String,
        animeUrl: String,
        variantKey: String,
        title: String,
        coverUrl: String?,
        episodeNumber: String,
        episodeUrl: String,
        allEpisodes: List<EpisodeRef>,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val animeKey = normalizeAnimeKey(animeUrl)
        val normVariant = normalizeVariantKey(variantKey)
        val normEp = normalizeEpisodeNumber(episodeNumber)

        upsertEpisode(
            EpisodeProgressEntity(
                source = source,
                animeKey = animeKey,
                episodeNumber = normEp,
                variantKey = normVariant,
                episodeUrl = episodeUrl,
                isWatched = false,
                lastPositionMs = 0L,
                durationMs = 0L,
                updatedAtEpochMs = nowMs,
            ),
        )
        recomputeAnimeProgress(
            source = source,
            animeKey = animeKey,
            animeUrl = animeUrl,
            variantKey = normVariant,
            title = title,
            coverUrl = coverUrl,
            allEpisodes = allEpisodes,
            preferredNextAfter = null,
            nowMs = nowMs,
        )
    }

    /**
     * Atomically marks all episodes strictly BEFORE the target episode
     * (by numeric order / list order) as watched, clearing any in-progress
     * position on those previous episodes WITHOUT altering the target episode.
     */
    @Transaction
    suspend fun markPreviousEpisodesWatched(
        source: String,
        animeUrl: String,
        variantKey: String,
        title: String,
        coverUrl: String?,
        previousEpisodes: List<EpisodeRef>,
        allEpisodes: List<EpisodeRef>,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (previousEpisodes.isEmpty()) return
        val animeKey = normalizeAnimeKey(animeUrl)
        val normVariant = normalizeVariantKey(variantKey)
        val entities = previousEpisodes.map { ref ->
            val normEp = normalizeEpisodeNumber(ref.episodeNumber)
            val existing = getEpisode(source, animeKey, normEp, normVariant)
            EpisodeProgressEntity(
                source = source,
                animeKey = animeKey,
                episodeNumber = normEp,
                variantKey = normVariant,
                episodeUrl = ref.episodeUrl,
                isWatched = true,
                lastPositionMs = 0L,
                durationMs = existing?.durationMs ?: 0L,
                updatedAtEpochMs = nowMs,
            )
        }
        upsertEpisodes(entities)
        recomputeAnimeProgress(
            source = source,
            animeKey = animeKey,
            animeUrl = animeUrl,
            variantKey = normVariant,
            title = title,
            coverUrl = coverUrl,
            allEpisodes = allEpisodes,
            preferredNextAfter = null,
            nowMs = nowMs,
        )
    }

    /**
     * Saves playback position safely. Never overwrites a valid positive saved
     * position with 0 unless the episode is being completed. When reaching >= 92%
     * of a known duration or STATE_ENDED (with durationMs > 0), marks watched
     * and clears lastPositionMs automatically.
     */
    @Transaction
    suspend fun savePlaybackPosition(
        source: String,
        animeUrl: String,
        variantKey: String,
        title: String,
        coverUrl: String?,
        episodeNumber: String,
        episodeUrl: String,
        positionMs: Long,
        durationMs: Long,
        isEnded: Boolean,
        allEpisodes: List<EpisodeRef> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val animeKey = normalizeAnimeKey(animeUrl)
        val normVariant = normalizeVariantKey(variantKey)
        val normEp = normalizeEpisodeNumber(episodeNumber)
        val existing = getEpisode(source, animeKey, normEp, normVariant)
        val safeDuration = if (durationMs > 0L) durationMs else (existing?.durationMs ?: 0L)
        val completedByThreshold = safeDuration > 0L && (
            isEnded || positionMs.toDouble() / safeDuration.toDouble() >= 0.92
            )

        if (completedByThreshold) {
            upsertEpisode(
                EpisodeProgressEntity(
                    source = source,
                    animeKey = animeKey,
                    episodeNumber = normEp,
                    variantKey = normVariant,
                    episodeUrl = episodeUrl,
                    isWatched = true,
                    lastPositionMs = 0L,
                    durationMs = safeDuration,
                    updatedAtEpochMs = nowMs,
                ),
            )
            recomputeAnimeProgress(
                source = source,
                animeKey = animeKey,
                animeUrl = animeUrl,
                variantKey = normVariant,
                title = title,
                coverUrl = coverUrl,
                allEpisodes = allEpisodes,
                preferredNextAfter = normEp,
                nowMs = nowMs,
            )
            return true
        }

        val safePosition = when {
            positionMs > 0L -> positionMs
            existing != null && existing.lastPositionMs > 0L -> existing.lastPositionMs
            else -> 0L
        }
        // Opening the player alone (position == 0) must NOT mark watched or erase progress.
        if (safePosition <= 0L && existing != null) {
            return existing.isWatched
        }
        upsertEpisode(
            EpisodeProgressEntity(
                source = source,
                animeKey = animeKey,
                episodeNumber = normEp,
                variantKey = normVariant,
                episodeUrl = episodeUrl,
                isWatched = false,
                lastPositionMs = safePosition,
                durationMs = safeDuration,
                updatedAtEpochMs = nowMs,
            ),
        )
        val existingAnime = getAnimeProgress(source, animeKey, normVariant)
        val total = if (allEpisodes.isNotEmpty()) allEpisodes.size else (existingAnime?.totalEpisodes ?: 0)
        upsertAnimeProgress(
            AnimeProgressEntity(
                source = source,
                animeKey = animeKey,
                variantKey = normVariant,
                title = title.ifBlank { existingAnime?.title.orEmpty() },
                animeUrl = animeUrl,
                coverUrl = coverUrl ?: existingAnime?.coverUrl,
                lastEpisodeNumber = normEp,
                lastEpisodeUrl = episodeUrl,
                lastPositionMs = safePosition,
                lastDurationMs = safeDuration,
                totalEpisodes = total,
                isCompleted = false,
                updatedAtEpochMs = nowMs,
            ),
        )
        return false
    }

    @Transaction
    suspend fun recomputeAnimeProgress(
        source: String,
        animeKey: String,
        animeUrl: String,
        variantKey: String,
        title: String,
        coverUrl: String?,
        allEpisodes: List<EpisodeRef>,
        preferredNextAfter: String?,
        nowMs: Long,
    ) {
        val rows = getEpisodesForAnime(source, animeKey, variantKey)
        val existingAnime = getAnimeProgress(source, animeKey, variantKey)
        val watchedNumbers = rows.filter { it.isWatched }.map { it.episodeNumber }.toSet()
        val inProgress = rows.filter { !it.isWatched && it.lastPositionMs > 0L }
            .maxByOrNull { it.updatedAtEpochMs }

        val totalKnown = if (allEpisodes.isNotEmpty()) allEpisodes.size else (existingAnime?.totalEpisodes ?: 0)
        val isCompleted = totalKnown > 0 && watchedNumbers.size >= totalKnown && inProgress == null

        if (rows.isEmpty() || (watchedNumbers.isEmpty() && inProgress == null)) {
            deleteAnimeProgressByUrl(animeUrl)
            return
        }

        val nextPending = if (allEpisodes.isNotEmpty()) {
            val afterIdx = preferredNextAfter?.let { target ->
                allEpisodes.indexOfFirst { normalizeEpisodeNumber(it.episodeNumber) == target }
            } ?: -1
            if (afterIdx >= 0) {
                allEpisodes.drop(afterIdx + 1)
                    .firstOrNull { normalizeEpisodeNumber(it.episodeNumber) !in watchedNumbers }
                    ?: allEpisodes.firstOrNull { normalizeEpisodeNumber(it.episodeNumber) !in watchedNumbers }
            } else {
                allEpisodes.firstOrNull { normalizeEpisodeNumber(it.episodeNumber) !in watchedNumbers }
            }
        } else null

        val lastEpNum: String
        val lastEpUrl: String
        val lastPos: Long
        val lastDur: Long
        when {
            inProgress != null -> {
                lastEpNum = inProgress.episodeNumber
                lastEpUrl = inProgress.episodeUrl
                lastPos = inProgress.lastPositionMs
                lastDur = inProgress.durationMs
            }
            nextPending != null -> {
                lastEpNum = normalizeEpisodeNumber(nextPending.episodeNumber)
                lastEpUrl = nextPending.episodeUrl
                lastPos = 0L
                lastDur = 0L
            }
            else -> {
                val latestWatched = rows.maxByOrNull { it.updatedAtEpochMs }
                lastEpNum = latestWatched?.episodeNumber ?: existingAnime?.lastEpisodeNumber.orEmpty()
                lastEpUrl = latestWatched?.episodeUrl ?: existingAnime?.lastEpisodeUrl.orEmpty()
                lastPos = 0L
                lastDur = latestWatched?.durationMs ?: 0L
            }
        }

        upsertAnimeProgress(
            AnimeProgressEntity(
                source = source,
                animeKey = animeKey,
                variantKey = variantKey,
                title = title.ifBlank { existingAnime?.title.orEmpty() },
                animeUrl = animeUrl,
                coverUrl = coverUrl ?: existingAnime?.coverUrl,
                lastEpisodeNumber = lastEpNum,
                lastEpisodeUrl = lastEpUrl,
                lastPositionMs = lastPos,
                lastDurationMs = lastDur,
                totalEpisodes = totalKnown,
                isCompleted = isCompleted,
                updatedAtEpochMs = nowMs,
            ),
        )
    }

    @Transaction
    suspend fun replaceAllFromBackup(
        favorites: List<Favorite>,
        watching: List<WatchProgress>,
    ) {
        clearFavorites()
        clearEpisodeProgress()
        clearAnimeProgress()
        upsertFavorites(
            favorites.map { f ->
                FavoriteEntity(
                    animeUrl = f.animeUrl,
                    source = f.source,
                    title = f.title,
                    coverUrl = f.coverUrl,
                    addedAtEpochMs = f.addedAtEpochMs,
                )
            },
        )
        watching.forEach { w ->
            val animeKey = normalizeAnimeKey(w.animeUrl)
            val normEp = normalizeEpisodeNumber(w.episodeNumber)
            val variantKey = w.variantKey.ifBlank { canonicalVariantKey(w.source, animeKey) }
            upsertAnimeProgress(
                AnimeProgressEntity(
                    source = w.source,
                    animeKey = animeKey,
                    variantKey = variantKey,
                    title = w.title,
                    animeUrl = w.animeUrl,
                    coverUrl = w.coverUrl,
                    lastEpisodeNumber = normEp,
                    lastEpisodeUrl = w.episodeUrl,
                    lastPositionMs = w.positionMs,
                    lastDurationMs = w.durationMs,
                    totalEpisodes = 0,
                    isCompleted = false,
                    updatedAtEpochMs = w.updatedAtEpochMs,
                ),
            )
            val eps = mutableListOf<EpisodeProgressEntity>()
            if (w.positionMs > 0L && w.episodeUrl.isNotBlank()) {
                eps += EpisodeProgressEntity(
                    source = w.source,
                    animeKey = animeKey,
                    episodeNumber = normEp,
                    variantKey = variantKey,
                    episodeUrl = w.episodeUrl,
                    isWatched = false,
                    lastPositionMs = w.positionMs,
                    durationMs = w.durationMs,
                    updatedAtEpochMs = w.updatedAtEpochMs,
                )
            }
            w.watchedEpisodeUrls.distinct().forEachIndexed { idx, url ->
                if (url.isBlank()) return@forEachIndexed
                val epNum = Store.idFromUrl(url)?.toString() ?: "url:$idx:${url.hashCode()}"
                eps += EpisodeProgressEntity(
                    source = w.source,
                    animeKey = animeKey,
                    episodeNumber = normalizeEpisodeNumber(epNum),
                    variantKey = variantKey,
                    episodeUrl = url,
                    isWatched = true,
                    lastPositionMs = 0L,
                    durationMs = 0L,
                    updatedAtEpochMs = w.updatedAtEpochMs,
                )
            }
            if (eps.isNotEmpty()) upsertEpisodes(eps)
        }
    }
}

@Database(
    entities = [
        FavoriteEntity::class,
        EpisodeProgressEntity::class,
        AnimeProgressEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class MaouDatabase : RoomDatabase() {
    abstract fun dao(): MaouDao

    companion object {
        @Volatile
        private var INSTANCE: MaouDatabase? = null

        fun get(context: Context): MaouDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MaouDatabase::class.java,
                    "loroi.db",
                ).fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }

        /** One-time merge of legacy/non-normalized variant rows into the canonical variant key. */
        suspend fun mergeDefaultVariantsIfNeeded(context: Context) {
            val prefs = context.getSharedPreferences("maomovie_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("merged_default_variant_v2", false)) return
            get(context).dao().mergeDefaultVariants()
            prefs.edit().putBoolean("merged_default_variant_v2", true).apply()
        }

        /**
         * One-time migration from legacy JSON files (favorites.json / watching.json)
         * into Room so existing user data is preserved seamlessly.
         */
        suspend fun migrateLegacyJsonIfNeeded(context: Context) {
            val prefs = context.getSharedPreferences("maomovie_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("room_migrated_v1", false)) return
            val db = get(context)
            val dao = db.dao()
            val hasData = dao.getAllFavorites().isNotEmpty() || dao.getAllAnimeProgress().isNotEmpty()
            if (!hasData) {
                val legacyFavs = Store.loadFavorites(context)
                val legacyWatching = Store.loadWatching(context)
                if (legacyFavs.isNotEmpty() || legacyWatching.isNotEmpty()) {
                    dao.replaceAllFromBackup(legacyFavs, legacyWatching)
                }
            }
            prefs.edit().putBoolean("room_migrated_v1", true).apply()
        }
    }
}
