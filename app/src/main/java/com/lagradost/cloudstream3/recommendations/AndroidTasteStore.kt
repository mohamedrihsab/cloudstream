package com.lagradost.cloudstream3.recommendations

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.exp
import kotlin.math.ln

const val PREF_FOR_YOU_PAUSE_LEARNING = "for_you_pause_learning"
const val PREF_INCOGNITO_SEARCH = "incognito_search_enabled"

@Serializable
data class GenreSignal(
    val name: String,
    val weight: Double = 0.0,
    val interactions: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class ActorSignal(
    val name: String,
    val weight: Double = 0.0,
    val appearances: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class LanguageSignal(
    val code: String,
    val weight: Double = 0.0,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class DecadeSignal(
    val decade: Int,
    val weight: Double = 0.0,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class CachedRecommendationCandidate(
    val id: String,
    val title: String,
    val url: String,
    val apiName: String,
    val type: String,
    val posterUrl: String? = null,
    val year: Int? = null,
    val score: Double? = null,
    val language: String = "en",
    val genres: List<String> = emptyList(),
    val actors: List<String> = emptyList(),
    val sourceTitle: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class TasteProfileSnapshot(
    val genreWeights: Map<String, GenreSignal> = emptyMap(),
    val actorWeights: Map<String, ActorSignal> = emptyMap(),
    val languageWeights: Map<String, LanguageSignal> = emptyMap(),
    val decadeWeights: Map<Int, DecadeSignal> = emptyMap(),
    val cachedRelated: List<CachedRecommendationCandidate> = emptyList(),
    val mutedGenres: Set<String> = emptySet(),
    val mutedActors: Set<String> = emptySet(),
    val mutedLanguages: Set<String> = emptySet(),
    val dismissedIds: Set<String> = emptySet(),
    val totalPlayEvents: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

class AndroidTasteStore(private val file: File) {
    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val _snapshot = MutableStateFlow(loadInitial())
    val snapshot: StateFlow<TasteProfileSnapshot> = _snapshot.asStateFlow()

    private fun loadInitial(): TasteProfileSnapshot {
        if (!file.isFile) return TasteProfileSnapshot()
        return runCatching {
            json.decodeFromString<TasteProfileSnapshot>(file.readText())
        }.getOrDefault(TasteProfileSnapshot())
    }

    private fun mutate(transform: (TasteProfileSnapshot) -> TasteProfileSnapshot) {
        synchronized(lock) {
            val next = transform(_snapshot.value)
            _snapshot.update { next }
            persistLocked(next)
        }
    }

    private fun persistLocked(next: TasteProfileSnapshot) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(next))
            if (!tmp.renameTo(file)) {
                file.writeText(json.encodeToString(next))
                tmp.delete()
            }
        }
    }

    fun recordLoadMetadata(
        apiName: String,
        url: String,
        language: String,
        response: LoadResponse,
        paused: Boolean,
    ) {
        if (paused) return
        // Never learn or cache NSFW metadata into the on-device For You profile.
        if (response.type == TvType.NSFW || AndroidRecommendationEngine.isNsfwText(response.name, response.tags.orEmpty())) {
            return
        }
        val now = System.currentTimeMillis()
        val genres = response.tags.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12)
        val actors = response.actors.orEmpty().map { it.actor.name.trim() }.filter { it.isNotEmpty() }.distinct().take(12)
        val lang = language.trim().lowercase().ifBlank { "en" }
        val decade = response.year?.takeIf { it in 1920..2100 }?.let { (it / 10) * 10 }

        val related = response.recommendations.orEmpty()
            .filter { it.type != TvType.NSFW && !AndroidRecommendationEngine.isNsfwText(it.name, emptyList()) }
            .take(24)
            .map { rec ->
                CachedRecommendationCandidate(
                    id = candidateId(rec),
                    title = rec.name,
                    url = rec.url,
                    apiName = rec.apiName,
                    type = rec.type?.name ?: "Movie",
                    posterUrl = rec.posterUrl,
                    year = null,
                    score = rec.score?.toDouble(10),
                    language = lang,
                    genres = genres.take(4),
                    actors = actors.take(3),
                    sourceTitle = response.name,
                    updatedAtMs = now,
                )
            }

        mutate { current ->
            val nextGenres = current.genreWeights.toMutableMap()
            for (g in genres) {
                val key = g.lowercase()
                val prev = nextGenres[key]
                nextGenres[key] = GenreSignal(
                    name = prev?.name ?: g,
                    weight = (decayedWeight(prev?.weight ?: 0.0, prev?.updatedAtMs ?: now, now) + 0.6).coerceAtMost(40.0),
                    interactions = (prev?.interactions ?: 0) + 1,
                    updatedAtMs = now,
                )
            }

            val nextActors = current.actorWeights.toMutableMap()
            for ((idx, actor) in actors.take(6).withIndex()) {
                val key = actor.lowercase()
                val prev = nextActors[key]
                val boost = if (idx < 3) 0.55 else 0.25
                nextActors[key] = ActorSignal(
                    name = prev?.name ?: actor,
                    weight = (decayedWeight(prev?.weight ?: 0.0, prev?.updatedAtMs ?: now, now) + boost).coerceAtMost(35.0),
                    appearances = (prev?.appearances ?: 0) + 1,
                    updatedAtMs = now,
                )
            }

            val nextLangs = current.languageWeights.toMutableMap()
            val prevLang = nextLangs[lang]
            nextLangs[lang] = LanguageSignal(
                code = lang,
                weight = (decayedWeight(prevLang?.weight ?: 0.0, prevLang?.updatedAtMs ?: now, now) + 0.5).coerceAtMost(35.0),
                updatedAtMs = now,
            )

            val nextDecades = current.decadeWeights.toMutableMap()
            if (decade != null) {
                val prevDecade = nextDecades[decade]
                nextDecades[decade] = DecadeSignal(
                    decade = decade,
                    weight = (decayedWeight(prevDecade?.weight ?: 0.0, prevDecade?.updatedAtMs ?: now, now) + 0.45).coerceAtMost(30.0),
                    updatedAtMs = now,
                )
            }

            current.copy(
                genreWeights = nextGenres,
                actorWeights = nextActors,
                languageWeights = nextLangs,
                decadeWeights = nextDecades,
                cachedRelated = mergeRelated(current.cachedRelated, related),
                updatedAtMs = now,
            )
        }
    }

    fun recordPlaybackEngagement(
        apiName: String,
        language: String,
        positionSeconds: Long,
        durationSeconds: Long,
        paused: Boolean,
        isNsfw: Boolean = false,
    ) {
        if (paused || isNsfw) return
        val now = System.currentTimeMillis()
        val lang = language.trim().lowercase().ifBlank { "en" }
        val ratio = if (durationSeconds > 0L) {
            (positionSeconds.toDouble() / durationSeconds.toDouble()).coerceIn(0.0, 1.0)
        } else 0.5
        val engagementBoost = when {
            ratio >= 0.7 -> 1.3
            ratio >= 0.3 -> 0.85
            else -> 0.4
        }

        mutate { current ->
            val nextLangs = current.languageWeights.toMutableMap()
            val prevLang = nextLangs[lang]
            nextLangs[lang] = LanguageSignal(
                code = lang,
                weight = (decayedWeight(prevLang?.weight ?: 0.0, prevLang?.updatedAtMs ?: now, now) + engagementBoost).coerceAtMost(35.0),
                updatedAtMs = now,
            )
            current.copy(
                languageWeights = nextLangs,
                totalPlayEvents = current.totalPlayEvents + 1,
                updatedAtMs = now,
            )
        }
    }

    fun dismissCandidate(itemId: String) {
        mutate { current ->
            val updated = (current.dismissedIds + itemId).toList().takeLast(MAX_DISMISSED_IDS).toSet()
            current.copy(dismissedIds = updated, updatedAtMs = System.currentTimeMillis())
        }
    }

    fun restoreCandidate(itemId: String) {
        mutate { current ->
            if (itemId !in current.dismissedIds) current
            else current.copy(dismissedIds = current.dismissedIds - itemId, updatedAtMs = System.currentTimeMillis())
        }
    }

    fun toggleMutedGenre(genre: String) {
        val key = genre.trim().lowercase()
        if (key.isEmpty()) return
        mutate { current ->
            val next = if (key in current.mutedGenres) current.mutedGenres - key else current.mutedGenres + key
            current.copy(mutedGenres = next, updatedAtMs = System.currentTimeMillis())
        }
    }

    fun toggleMutedActor(actor: String) {
        val key = actor.trim().lowercase()
        if (key.isEmpty()) return
        mutate { current ->
            val next = if (key in current.mutedActors) current.mutedActors - key else current.mutedActors + key
            current.copy(mutedActors = next, updatedAtMs = System.currentTimeMillis())
        }
    }

    fun toggleMutedLanguage(language: String) {
        val key = language.trim().lowercase()
        if (key.isEmpty()) return
        mutate { current ->
            val next = if (key in current.mutedLanguages) current.mutedLanguages - key else current.mutedLanguages + key
            current.copy(mutedLanguages = next, updatedAtMs = System.currentTimeMillis())
        }
    }

    fun clearAll() {
        mutate { TasteProfileSnapshot() }
    }

    private fun mergeRelated(
        existing: List<CachedRecommendationCandidate>,
        incoming: List<CachedRecommendationCandidate>,
    ): List<CachedRecommendationCandidate> {
        if (incoming.isEmpty()) return existing
        val byId = LinkedHashMap<String, CachedRecommendationCandidate>()
        for (item in incoming) byId[item.id] = item
        for (item in existing) {
            if (item.id !in byId) byId[item.id] = item
        }
        return byId.values.take(MAX_CACHED_RELATED)
    }

    companion object {
        private const val HALF_LIFE_DAYS = 30.0
        const val MAX_CACHED_RELATED = 300
        const val MAX_DISMISSED_IDS = 500
        private val LN_2 = ln(2.0)
        private val instanceRef = AtomicReference<AndroidTasteStore?>(null)

        private val _learningPausedFlow = MutableStateFlow(false)
        val learningPausedFlow: StateFlow<Boolean> = _learningPausedFlow.asStateFlow()

        private val _incognitoSearchFlow = MutableStateFlow(false)
        val incognitoSearchFlow: StateFlow<Boolean> = _incognitoSearchFlow.asStateFlow()

        @Volatile
        private var prefsInitialized = false

        private fun ensurePrefsSynced(context: Context): SharedPreferences {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
            if (!prefsInitialized) {
                prefsInitialized = true
                _learningPausedFlow.update { prefs.getBoolean(PREF_FOR_YOU_PAUSE_LEARNING, false) }
                _incognitoSearchFlow.update { prefs.getBoolean(PREF_INCOGNITO_SEARCH, false) }
            }
            return prefs
        }

        fun getInstance(context: Context): AndroidTasteStore {
            ensurePrefsSynced(context)
            instanceRef.get()?.let { return it }
            val store = AndroidTasteStore(File(context.applicationContext.filesDir, "taste_profile.json"))
            return if (instanceRef.compareAndSet(null, store)) store else instanceRef.get()!!
        }

        fun isLearningPaused(context: Context): Boolean =
            ensurePrefsSynced(context).getBoolean(PREF_FOR_YOU_PAUSE_LEARNING, false)

        fun setLearningPaused(context: Context, paused: Boolean) {
            ensurePrefsSynced(context).edit()
                .putBoolean(PREF_FOR_YOU_PAUSE_LEARNING, paused)
                .apply()
            _learningPausedFlow.update { paused }
        }

        fun isIncognitoSearch(context: Context): Boolean =
            ensurePrefsSynced(context).getBoolean(PREF_INCOGNITO_SEARCH, false)

        fun setIncognitoSearch(context: Context, incognito: Boolean) {
            ensurePrefsSynced(context).edit()
                .putBoolean(PREF_INCOGNITO_SEARCH, incognito)
                .apply()
            _incognitoSearchFlow.update { incognito }
        }

        fun candidateId(item: SearchResponse): String = "${item.apiName}::${item.url}"

        fun decayedWeight(weight: Double, updatedAtMs: Long, nowMs: Long): Double {
            if (weight <= 0.0) return 0.0
            val ageDays = ((nowMs - updatedAtMs).coerceAtLeast(0L)) / 86_400_000.0
            return weight * exp(-LN_2 * ageDays / HALF_LIFE_DAYS)
        }
    }
}
