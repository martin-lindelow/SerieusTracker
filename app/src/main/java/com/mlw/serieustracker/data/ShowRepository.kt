package com.mlw.serieustracker.data

import com.mlw.serieustracker.network.AniListApi
import com.mlw.serieustracker.network.AuthExpiredException
import com.mlw.serieustracker.network.PlexApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

sealed interface HistoryProgress {
    data object ConnectingToServer : HistoryProgress
    data class Fetching(val server: String) : HistoryProgress
    data class Matching(val done: Int, val total: Int) : HistoryProgress
    data class LoadingShows(val count: Int) : HistoryProgress
}

/**
 * How one name from an import file was looked up: the result it matched (null if none), the first search results
 * as candidates, and the error if the search failed.
 */
class NameLookup(
    val source: Source,
    val name: String,
    val match: SearchResult?,
    val candidates: List<SearchResult>,
    val error: Throwable?,
)

/**
 * The entries of an import file with ids filled in where possible, every name lookup, and the first lookup error.
 */
class Resolution(val shows: List<ListedShow>, val lookups: List<NameLookup>, val error: Throwable?) {
    val unmatched: List<String> get() = lookups.filter { it.match == null }.map { it.name }
}

data class HistoryResult(val server: String, val added: Int, val marked: Int, val unmatched: List<String>)

/** Which shows a refresh fetches. Dropped shows are only fetched while they have no data at all. */
enum class RefreshScope {
    /** At start, after an import or a sign-in: shows without data or older than six hours, except finished ones. */
    STALE,

    /** Pull to refresh: every show, except finished ones. */
    ACTIVE,

    /** Refresh all shows in Settings: every show, finished ones too. */
    ALL,
}

/**
 * The shows a refresh with [scope] fetches. A show without data is always fetched, so it gets a title and a poster.
 * Otherwise dropped shows are skipped, and so are finished shows (AniList status FINISHED or CANCELLED) unless
 * [scope] is [RefreshScope.ALL]: their episodes no longer change, and skipping them keeps AniList's rate limit for
 * the rest.
 */
fun showsToRefresh(shows: Collection<Show>, scope: RefreshScope, now: Long, staleMs: Long): List<Show> = shows.filter {
    val info = it.info
    when {
        info == null -> true
        it.dropped -> false
        info.ended && scope != RefreshScope.ALL -> false
        scope == RefreshScope.STALE -> now - it.updatedAt > staleMs
        else -> true
    }
}

/** Combines the local [Library] with the remote metadata providers. */
class ShowRepository(val library: Library, private val plex: PlexApi) {

    suspend fun search(source: Source, text: String): List<SearchResult> = when (source) {
        Source.ANILIST -> AniListApi.search(text)
        Source.PLEX -> plex.search(text)
    }

    /**
     * Finds the id of every entry that only has a name, by searching its source for a title that matches exactly
     * (ignoring case and punctuation; see [findTitleMatch]). Anime match on any AniList title variant. Entries that
     * already have an id are passed through untouched.
     */
    suspend fun resolve(items: List<ListedShow>, onProgress: (done: Int, total: Int) -> Unit): Resolution {
        val total = items.count { it.id == null }
        var done = 0
        var error: Throwable? = null
        val lookups = mutableListOf<NameLookup>()
        val found = mutableMapOf<Pair<Source, String>, NameLookup>()
        val shows = items.mapNotNull { item ->
            if (item.id != null) return@mapNotNull item
            onProgress(++done, total)
            val cached = found.getOrPut(item.source to normalizeTitle(item.name)) {
                try {
                    val results = search(item.source, item.name)
                    NameLookup(item.source, item.name, findTitleMatch(results, item.name), results.take(CANDIDATES), null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (error == null) error = e
                    NameLookup(item.source, item.name, null, emptyList(), e)
                }
            }
            val lookup = NameLookup(item.source, item.name, cached.match, cached.candidates, cached.error)
            lookups += lookup
            lookup.match?.let { item.copy(id = it.id, name = it.name) }
        }
        return Resolution(shows, lookups, error)
    }

    /** Follows [result]. Does nothing if the show is already followed. */
    fun follow(result: SearchResult) = library.update { it.plusFollowed(result) }

    /** Fetches fresh metadata for one show. The user's seen markers are never touched. */
    suspend fun refresh(key: String) {
        val show = library.shows.value[key] ?: return
        val remote = when (show.source) {
            Source.ANILIST -> AniListApi.fetch(show.id)
            Source.PLEX -> plex.fetch(show.id)
        }
        library.modify(key) {
            it.copy(
                name = remote.name.ifEmpty { it.name },
                poster = remote.poster.ifEmpty { it.poster },
                info = remote.info,
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    /** Refreshes the shows that [scope] selects, see [showsToRefresh]. Returns the most relevant error, if any. */
    suspend fun refreshAll(scope: RefreshScope): Throwable? = coroutineScope {
        val due = showsToRefresh(library.shows.value.values, scope, System.currentTimeMillis(), STALE_MS)
        val gate = Semaphore(PARALLEL_REFRESHES)
        val errors = due.map { show ->
            async { gate.withPermit { runCatching { refresh(show.key) }.exceptionOrNull() } }
        }.awaitAll().filterNotNull()
        errors.firstOrNull { it is AuthExpiredException } ?: errors.firstOrNull()
    }

    /** A watched Plex show matched to a library entry. AniList entries only cover season 1. */
    private class Match(val watched: PlexApi.WatchedShow, val key: String, val seasonOneOnly: Boolean)

    /**
     * Reads watched episodes from the Plex server, adds missing shows and marks episodes as seen.
     * A show is matched on Plex first; if Plex does not know it, AniList is tried as a fallback for anime,
     * matching on any AniList title variant.
     */
    suspend fun importHistory(onProgress: (HistoryProgress) -> Unit): HistoryResult {
        onProgress(HistoryProgress.ConnectingToServer)
        val server = plex.connectToServer()
        onProgress(HistoryProgress.Fetching(server.name))
        val watched = plex.watchedEpisodes(server)

        val matches = mutableListOf<Match>()
        val unmatched = mutableListOf<String>()
        val created = mutableListOf<String>()
        watched.forEachIndexed { index, item ->
            onProgress(HistoryProgress.Matching(index + 1, watched.size))
            val plexId = PLEX_SHOW_GUID.find(item.guid)?.groupValues?.get(1)
                ?: runCatching { plex.search(item.title).firstOrNull { it.name.equals(item.title, ignoreCase = true) }?.id }.getOrNull()
            val anime = if (plexId == null) {
                runCatching { findTitleMatch(AniListApi.search(item.title), item.title) }.getOrNull()
            } else {
                null
            }
            val source = if (plexId != null) Source.PLEX else if (anime != null) Source.ANILIST else null
            val id = plexId ?: anime?.id
            if (source == null || id == null) {
                unmatched += item.title
                return@forEachIndexed
            }
            val current = library.shows.value
            val existing = current[source.prefix + id]
                ?: current.values.firstOrNull { it.source == source && it.name.equals(item.title, ignoreCase = true) }
            val key = if (existing != null) {
                existing.key
            } else {
                val show = Show(source.prefix + id, source, id, anime?.name ?: item.title, anime?.poster.orEmpty())
                library.update { map -> map + (show.key to show) }
                created += show.key
                show.key
            }
            matches += Match(item, key, seasonOneOnly = source == Source.ANILIST)
        }

        if (created.isNotEmpty()) {
            onProgress(HistoryProgress.LoadingShows(created.size))
            val gate = Semaphore(PARALLEL_REFRESHES)
            coroutineScope {
                created.map { key -> async { gate.withPermit { runCatching { refresh(key) } } } }.awaitAll()
            }
        }

        var marked = 0
        for (match in matches) {
            val show = library.shows.value[match.key] ?: continue
            val known = show.info?.episodes?.map { it.seenKey }?.toSet()
            val episodes = if (match.seasonOneOnly) match.watched.episodes.filter { it.first == 1 } else match.watched.episodes
            val additions = episodes.map { (season, number) -> episodeKey(season, number) }
                .filter { (known == null || it in known) && it !in show.seen }
                .toSet()
            val watchedAt = match.watched.lastWatched
            if (additions.isEmpty() && watchedAt <= show.lastWatched) continue
            library.modify(match.key) { it.copy(seen = it.seen + additions, lastWatched = maxOf(it.lastWatched, watchedAt)) }
            marked += additions.size
        }
        return HistoryResult(server.name, created.size, marked, unmatched)
    }

    private companion object {
        const val STALE_MS = 6 * 60 * 60 * 1000L
        const val PARALLEL_REFRESHES = 3
        /** How many search results an import report lists for a name that was not found. */
        const val CANDIDATES = 3
        val PLEX_SHOW_GUID = Regex("^plex://show/([0-9a-f]+)")
    }
}
