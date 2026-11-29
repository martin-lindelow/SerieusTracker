package com.mlw.serieustracker.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mlw.serieustracker.R
import com.mlw.serieustracker.data.HistoryProgress
import com.mlw.serieustracker.data.HistoryResult
import com.mlw.serieustracker.data.ImportReport
import com.mlw.serieustracker.data.ImportResult
import com.mlw.serieustracker.data.Library
import com.mlw.serieustracker.data.Prefs
import com.mlw.serieustracker.data.RefreshScope
import com.mlw.serieustracker.data.SearchResult
import com.mlw.serieustracker.data.Show
import com.mlw.serieustracker.data.ShowListFile
import com.mlw.serieustracker.data.ShowRepository
import com.mlw.serieustracker.data.Source
import com.mlw.serieustracker.data.episodeKey
import com.mlw.serieustracker.data.todayIso
import com.mlw.serieustracker.network.AniListApi
import com.mlw.serieustracker.network.AuthExpiredException
import com.mlw.serieustracker.network.PlexApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds

/** A short message shown in a snackbar. With [retry], the snackbar gets a Try again action that runs it. */
class AppMessage(val text: UiText, val retry: (() -> Unit)? = null)

/** Holds all app state. Screens read it and call the functions below; they never touch the data layer directly. */
class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = Prefs(application)
    private val library = Library(application)
    private val plex = PlexApi(prefs)
    private val repository = ShowRepository(library, plex)

    /** Followed shows, sorted by name. */
    /** Epoch millis until which AniList requests wait for its rate limit, or 0. Shown while importing. */
    val aniListWaitUntil: StateFlow<Long> = AniListApi.rateLimitWaitUntil

    val shows: StateFlow<List<Show>> = library.shows
        .map { map -> map.values.sortedBy { it.name.lowercase() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, library.shows.value.values.sortedBy { it.name.lowercase() })

    /** The message the snackbar shows next, on whichever screen is open. */
    var message by mutableStateOf<AppMessage?>(null); private set

    var refreshing by mutableStateOf(false); private set
    var authExpired by mutableStateOf(false); private set

    // Search
    var searchSource by mutableStateOf(Source.ANILIST); private set
    var searchQuery by mutableStateOf("")
    var searchResults by mutableStateOf<List<SearchResult>?>(null); private set
    var searching by mutableStateOf(false); private set

    /** The key of the search result that is being followed before its details are opened. */
    var openingShow by mutableStateOf<String?>(null); private set

    /** The key of a show whose details the search screen should open now. */
    var showToOpen by mutableStateOf<String?>(null); private set

    // Settings
    var plexLoggedIn by mutableStateOf(prefs.plexToken.isNotEmpty()); private set
    var serverUrl by mutableStateOf(prefs.serverUrl); private set
    var loginUrl by mutableStateOf<String?>(null); private set
    var diagnostic by mutableStateOf<UiText?>(null); private set

    // Watch history import
    var history by mutableStateOf<UiText?>(null); private set
    var historyBusy by mutableStateOf(false); private set
    var historyFailed by mutableStateOf(false); private set

    // Import of a list file
    var importBusy by mutableStateOf(false); private set
    var importStatus by mutableStateOf<UiText?>(null); private set
    var importResult by mutableStateOf<UiText?>(null); private set
    /** The JSON report of the last import, to share for troubleshooting. See [ImportReport]. */
    var importReport by mutableStateOf<String?>(null); private set

    private var loginJob: Job? = null

    init {
        refreshAll(RefreshScope.STALE)
    }

    // ---- Refreshing ------------------------------------------------------------------------

    /**
     * Refreshes the shows that [scope] selects. When [report] (the user asked for the refresh), an error
     * is shown in a snackbar; the automatic refresh at start stays quiet, for example when the device is offline.
     */
    fun refreshAll(scope: RefreshScope, report: Boolean = false) {
        if (refreshing) return
        viewModelScope.launch {
            refreshing = true
            val error = repository.refreshAll(scope)
            if (error is AuthExpiredException) authExpired = true
            if (error != null && report) message = AppMessage(error.toUiText()) { refreshAll(scope, report) }
            refreshing = false
        }
    }

    fun refreshShow(key: String) {
        viewModelScope.launch {
            guarded({ error -> message = downloadFailed(library.shows.value[key]?.name.orEmpty(), error) { refreshShow(key) } }) {
                repository.refresh(key)
            }
        }
    }

    /** Called once the snackbar has shown [shown]. A newer message is kept. */
    fun dismissMessage(shown: AppMessage) {
        if (message === shown) message = null
    }

    // ---- Search ----------------------------------------------------------------------------

    fun updateSearchSource(source: Source) {
        searchSource = source
        searchResults = null
    }

    fun search() {
        val query = searchQuery.trim()
        if (query.isEmpty()) return
        viewModelScope.launch {
            searching = true
            searchResults = guarded({ message = AppMessage(it.toUiText(), ::search) }) { repository.search(searchSource, query) }
            searching = false
        }
    }

    fun follow(result: SearchResult) {
        repository.follow(result)
        viewModelScope.launch {
            guarded({ message = downloadFailed(result.name, it) { follow(result) } }) { repository.refresh(result.key) }
        }
    }

    /**
     * Opens a search result. A followed show that has its episodes is opened at once. Otherwise the show is followed
     * (if needed), its episodes are downloaded while [openingShow] holds its key, and then it is opened. If the
     * download fails, the show stays followed, a [message] is shown and nothing is opened.
     */
    fun openResult(result: SearchResult) {
        if (openingShow != null) return
        val key = result.key
        when (openStep(library.shows.value[key])) {
            OpenStep.OPEN -> {
                showToOpen = key
                return
            }
            OpenStep.FOLLOW_THEN_OPEN -> repository.follow(result)
            OpenStep.DOWNLOAD_THEN_OPEN -> Unit
        }
        openingShow = key
        viewModelScope.launch {
            val error = runCatching { repository.refresh(key) }.exceptionOrNull()
            if (error is CancellationException) throw error
            if (error is AuthExpiredException) authExpired = true
            // Once the user has left the search screen, nothing is opened and the error is not shown either: the show
            // is followed, and tapping it again downloads its episodes.
            if (openingShow == key) {
                openingShow = null
                if (error == null) showToOpen = key else message = downloadFailed(result.name, error) { openResult(result) }
            }
        }
    }

    private fun downloadFailed(name: String, error: Throwable, retry: () -> Unit) =
        AppMessage(UiText.Join(listOf(UiText.Res(R.string.error_download_show, name), error.toUiText())), retry)

    /** Called by the search screen once it has opened [showToOpen], or when it is left. */
    fun clearShowToOpen() {
        showToOpen = null
        openingShow = null
    }

    // ---- Tracking --------------------------------------------------------------------------

    fun unfollow(key: String) = library.update { it - key }

    fun toggleEpisode(key: String, season: Int, number: Int) = library.modify(key) { show ->
        val id = episodeKey(season, number)
        if (id in show.seen) {
            show.copy(seen = show.seen - id)
        } else {
            show.copy(seen = show.seen + id, lastWatched = System.currentTimeMillis())
        }
    }

    fun setSeasonSeen(key: String, season: Int, seen: Boolean) {
        val today = todayIso()
        library.modify(key) { show ->
            val ids = show.episodes.filter { it.season == season && it.hasAired(today) }.map { it.seenKey }
            show.copy(
                seen = if (seen) show.seen + ids else show.seen - ids.toSet(),
                lastWatched = if (seen) System.currentTimeMillis() else show.lastWatched,
            )
        }
    }

    fun markNextSeen(key: String) = library.modify(key) { show ->
        show.unseenAired(todayIso()).firstOrNull()
            ?.let { show.copy(seen = show.seen + it.seenKey, lastWatched = System.currentTimeMillis()) }
            ?: show
    }

    /** Dropped shows are hidden from Upcoming and Watch Next. Resuming refreshes the show. */
    fun setDropped(key: String, dropped: Boolean) {
        library.modify(key) { it.copy(dropped = dropped) }
        if (!dropped) refreshShow(key)
    }

    // ---- Plex account ----------------------------------------------------------------------

    fun startLogin() {
        loginJob?.cancel()
        loginJob = viewModelScope.launch {
            try {
                val pin = plex.createPin()
                loginUrl = plex.authUrl(pin)
                val deadline = System.currentTimeMillis() + LOGIN_TIMEOUT_MS
                while (System.currentTimeMillis() < deadline) {
                    delay(POLL_INTERVAL_MS.milliseconds)
                    val token = try {
                        plex.pollPin(pin)
                    } catch (e: IOException) {
                        null // A flaky connection should not abort the sign-in.
                    }
                    if (token != null) {
                        prefs.plexToken = token
                        plexLoggedIn = prefs.plexToken.isNotEmpty()
                        authExpired = false
                        loginUrl = null
                        message = AppMessage(UiText.Res(R.string.notice_logged_in))
                        refreshAll(RefreshScope.ACTIVE)
                        return@launch
                    }
                }
                message = AppMessage(UiText.Res(R.string.notice_login_timeout), ::startLogin)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = AppMessage(e.toUiText(), ::startLogin)
            }
            loginUrl = null
        }
    }

    fun cancelLogin() {
        loginJob?.cancel()
        loginUrl = null
    }

    fun saveToken(token: String) {
        prefs.plexToken = token.trim()
        plexLoggedIn = prefs.plexToken.isNotEmpty()
        authExpired = false
        message = AppMessage(UiText.Res(R.string.notice_token_saved))
    }

    fun logout() {
        prefs.plexToken = ""
        plexLoggedIn = false
        message = AppMessage(UiText.Res(R.string.notice_signed_out))
    }

    fun saveServerUrl(input: String) {
        var value = input.trim().trimEnd('/')
        if (value.isNotEmpty() && !value.contains("://")) value = "https://$value"
        prefs.serverUrl = value
        serverUrl = value
        message = AppMessage(UiText.Res(if (value.isEmpty()) R.string.notice_server_cleared else R.string.notice_server_saved))
    }

    fun testPlex() {
        viewModelScope.launch {
            diagnostic = guarded({ diagnostic = it.toUiText() }) {
                UiText.Join(listOf(UiText.Res(R.string.diag_ok), UiText.Raw(plex.searchRaw("Frieren", 3).toString().take(800))))
            }
        }
    }

    // ---- Watch history (runs only when the user asks for it) ---------------------------------

    fun importHistory() {
        if (historyBusy) return
        historyBusy = true
        historyFailed = false
        history = UiText.Res(R.string.history_connecting)
        viewModelScope.launch {
            history = try {
                repository.importHistory { history = it.toUiText() }.toUiText()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is AuthExpiredException) authExpired = true
                historyFailed = true
                UiText.Join(listOf(UiText.Res(R.string.history_failed), e.toUiText()))
            }
            historyBusy = false
        }
    }

    // ---- Backup ----------------------------------------------------------------------------

    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            message = try {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri)!!.use { it.write(library.export().toByteArray()) }
                }
                AppMessage(UiText.Res(R.string.notice_exported))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppMessage(UiText.Res(R.string.notice_export_failed)) { exportTo(uri) }
            }
        }
    }

    /** Saves the report of the last import to a file the user picked. */
    fun saveImportReportTo(uri: Uri) {
        val report = importReport ?: return
        viewModelScope.launch {
            message = try {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri)!!.use { it.write(report.toByteArray()) }
                }
                AppMessage(UiText.Res(R.string.notice_import_report_saved))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppMessage(UiText.Res(R.string.notice_import_report_save_failed)) { saveImportReportTo(uri) }
            }
        }
    }

    fun importFrom(uri: Uri) {
        if (importBusy) return
        importBusy = true
        importResult = null
        importReport = null
        viewModelScope.launch {
            try {
                importResult = try {
                    val text = withContext(Dispatchers.IO) {
                        getApplication<Application>().contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                    }
                    val parsed = ShowListFile.parse(text)
                    val resolution = repository.resolve(parsed.shows) { done, total ->
                        importStatus = UiText.Res(R.string.import_looking_up, done, total)
                    }
                    val result = library.importMerge(resolution.shows, parsed.skipped, resolution.unmatched)
                    importReport = ImportReport.write(parsed, resolution.lookups, result, appVersion(), Instant.now())
                    refreshAll(RefreshScope.STALE)
                    UiText.Join(listOf(result.toUiText()) + listOfNotNull(resolution.error?.toUiText()))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = AppMessage(UiText.Res(R.string.notice_import_failed))
                    null
                }
            } finally {
                importBusy = false
                importStatus = null
            }
        }
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private fun appVersion(): String {
        val app = getApplication<Application>()
        return app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
    }

    /** Runs [block]; on failure reports the error (and flags an expired Plex login) and returns null. */
    private suspend fun <T> guarded(onError: (Throwable) -> Unit, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e is AuthExpiredException) authExpired = true
        onError(e)
        null
    }

    private companion object {
        const val LOGIN_TIMEOUT_MS = 5 * 60 * 1000L
        const val POLL_INTERVAL_MS = 2000L
    }
}

private fun HistoryProgress.toUiText(): UiText = when (this) {
    HistoryProgress.ConnectingToServer -> UiText.Res(R.string.history_connecting)
    is HistoryProgress.Fetching -> UiText.Res(R.string.history_fetching, server)
    is HistoryProgress.Matching -> UiText.Res(R.string.history_matching, done, total)
    is HistoryProgress.LoadingShows -> UiText.Res(R.string.history_loading, count)
}

private fun HistoryResult.toUiText(): UiText = UiText.Join(
    listOfNotNull(
        UiText.Res(R.string.history_done, server, added, marked),
        unmatched.takeIf { it.isNotEmpty() }?.let {
            UiText.Res(R.string.history_unmatched, it.take(8).joinToString(", ") + if (it.size > 8) "…" else "")
        },
    ),
)

private fun ImportResult.toUiText(): UiText = UiText.Join(
    listOfNotNull(
        UiText.Res(R.string.notice_imported, added, marked),
        skipped.takeIf { it > 0 }?.let { UiText.Res(R.string.notice_import_skipped, it) },
        unmatched.takeIf { it.isNotEmpty() }?.let {
            UiText.Res(R.string.notice_import_unmatched, it.take(8).joinToString(", ") + if (it.size > 8) "…" else "")
        },
    ),
)
