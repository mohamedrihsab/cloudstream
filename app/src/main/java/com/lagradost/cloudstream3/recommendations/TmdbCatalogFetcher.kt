package com.lagradost.cloudstream3.recommendations

import com.lagradost.cloudstream3.app
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * Fetches clean, NSFW-free movie & TV metadata directly from TMDB v3 API
 * (reusing the repository's existing TMDB endpoint and key) so For You cards show
 * crisp official titles, HD posters, release years, genres, and ratings instead of noisy
 * provider release names.
 */
object TmdbCatalogFetcher {
    private const val TMDB_API_URL = "https://api.themoviedb.org/3"
    private const val TMDB_API_KEY = "e6333b32409e02a4a6eba6fb7ff866bb"
    private const val TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p/w500"
    private const val REQUEST_TIMEOUT_MS = 4_000L

    private val genreIdToName: Map<Int, String> = mapOf(
        28 to "Action",
        12 to "Adventure",
        16 to "Animation",
        35 to "Comedy",
        80 to "Crime",
        99 to "Documentary",
        18 to "Drama",
        10751 to "Family",
        14 to "Fantasy",
        36 to "History",
        27 to "Horror",
        10402 to "Music",
        9648 to "Mystery",
        10749 to "Romance",
        878 to "Sci-Fi",
        10770 to "TV Movie",
        53 to "Thriller",
        10752 to "War",
        37 to "Western",
        // TV genres
        10759 to "Action",
        10762 to "Kids",
        10763 to "News",
        10764 to "Reality",
        10765 to "Sci-Fi",
        10766 to "Drama",
        10767 to "Talk",
        10768 to "War",
    )

    private val genreNameToMovieId: Map<String, Int> = mapOf(
        "action" to 28,
        "adventure" to 12,
        "animation" to 16,
        "anime" to 16,
        "comedy" to 35,
        "crime" to 80,
        "documentary" to 99,
        "drama" to 18,
        "family" to 10751,
        "fantasy" to 14,
        "horror" to 27,
        "mystery" to 9648,
        "romance" to 10749,
        "sci-fi" to 878,
        "scifi" to 878,
        "science fiction" to 878,
        "thriller" to 53,
        "war" to 10752,
        "western" to 37,
    )

    suspend fun fetchCatalogSeeds(
        profile: ComputedTasteProfile,
        onBatch: ((List<AndroidRecommendationEngine.CandidateSeed>) -> Unit)? = null,
    ): List<AndroidRecommendationEngine.CandidateSeed> = withContext(Dispatchers.IO) {
        val urls = buildList {
            add("$TMDB_API_URL/trending/all/week?api_key=$TMDB_API_KEY&include_adult=false" to null)
            add("$TMDB_API_URL/movie/popular?api_key=$TMDB_API_KEY&include_adult=false" to "Movie")
            add("$TMDB_API_URL/tv/popular?api_key=$TMDB_API_KEY&include_adult=false" to "TvSeries")
            add("$TMDB_API_URL/movie/top_rated?api_key=$TMDB_API_KEY&include_adult=false" to "Movie")
            add("$TMDB_API_URL/discover/tv?api_key=$TMDB_API_KEY&include_adult=false&with_genres=16&sort_by=popularity.desc" to "Anime")

            // Personalize with user's top taste genres (up to 2)
            profile.topGenres.mapNotNull { g ->
                genreNameToMovieId[g.label.trim().lowercase(Locale.ROOT)]
            }.distinct().take(2).forEach { gid ->
                add("$TMDB_API_URL/discover/movie?api_key=$TMDB_API_KEY&include_adult=false&with_genres=$gid&sort_by=popularity.desc" to "Movie")
            }

            // Personalize with user's top search keywords (up to 2)
            profile.topKeywords.take(2).forEach { kw ->
                val encoded = runCatching { URLEncoder.encode(kw, "UTF-8") }.getOrNull() ?: return@forEach
                add("$TMDB_API_URL/search/multi?api_key=$TMDB_API_KEY&include_adult=false&query=$encoded" to null)
            }
        }

        val collected = LinkedHashMap<String, AndroidRecommendationEngine.CandidateSeed>()
        val lock = Any()

        supervisorScope {
            urls.map { (url, defaultType) ->
                async(Dispatchers.IO) {
                    val parsed = fetchAndParse(url, defaultType)
                    if (parsed.isEmpty()) return@async
                    val snapshot = synchronized(lock) {
                        var added = false
                        for (seed in parsed) {
                            if (seed.itemId !in collected) {
                                collected[seed.itemId] = seed
                                added = true
                            }
                        }
                        if (added && onBatch != null) collected.values.toList() else null
                    }
                    if (snapshot != null && onBatch != null) {
                        onBatch(snapshot)
                    }
                }
            }.awaitAll()
        }

        synchronized(lock) { collected.values.toList() }
    }

    private suspend fun fetchAndParse(
        url: String,
        defaultType: String?,
    ): List<AndroidRecommendationEngine.CandidateSeed> = try {
        val resp = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            app.get(url, cacheTime = 15)
        } ?: return emptyList()
        if (!resp.isSuccessful) return emptyList()
        parseTmdbResponse(resp.text, defaultType)
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        emptyList()
    }

    internal fun parseTmdbResponse(
        jsonBody: String,
        defaultType: String?,
    ): List<AndroidRecommendationEngine.CandidateSeed> {
        val out = mutableListOf<AndroidRecommendationEngine.CandidateSeed>()
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return emptyList()
        val results = root.optJSONArray("results") ?: return emptyList()
        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            if (obj.optBoolean("adult", false)) continue
            val mediaType = obj.optString("media_type").ifBlank { "" }
            if (mediaType == "person") continue

            val tmdbId = obj.optInt("id", 0)
            if (tmdbId <= 0) continue

            val title = obj.optString("title").ifBlank { obj.optString("name") }.trim()
            if (title.isEmpty()) continue

            val posterPath = obj.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
            val posterUrl = posterPath?.let { if (it.startsWith("/")) "$TMDB_IMAGE_BASE$it" else it }

            val dateStr = obj.optString("release_date").ifBlank { obj.optString("first_air_date") }
            val year = dateStr.take(4).toIntOrNull()?.takeIf { it in 1900..2100 }

            val vote = obj.optDouble("vote_average", 0.0).takeIf { !it.isNaN() && it > 0.0 }
            val lang = obj.optString("original_language", "en").lowercase(Locale.ROOT).ifBlank { "en" }

            val genres = mutableListOf<String>()
            val genreArr = obj.optJSONArray("genre_ids")
            if (genreArr != null) {
                for (g in 0 until genreArr.length()) {
                    genreIdToName[genreArr.optInt(g)]?.let { gName ->
                        if (gName !in genres) genres += gName
                    }
                }
            }

            val resolvedType = when {
                defaultType == "Anime" -> "Anime"
                mediaType == "tv" -> if (genres.contains("Animation") && lang == "ja") "Anime" else "TvSeries"
                mediaType == "movie" -> "Movie"
                defaultType != null -> defaultType
                else -> "Movie"
            }

            if (AndroidRecommendationEngine.isNsfwText(title, genres)) continue

            out += AndroidRecommendationEngine.CandidateSeed(
                itemId = "tmdb_${mediaType.ifBlank { resolvedType.lowercase(Locale.ROOT) }}_$tmdbId",
                title = title,
                url = "https://www.themoviedb.org/${if (resolvedType == "TvSeries" || resolvedType == "Anime") "tv" else "movie"}/$tmdbId",
                apiName = "TMDB",
                type = resolvedType,
                posterUrl = posterUrl,
                year = year,
                score = vote,
                language = lang,
                genres = genres,
                actors = emptyList(),
                sourceTitle = null,
                searchResponse = null,
            )
        }
        return out
    }
}
