package com.legumlex.client.feature.notices

import com.legumlex.client.feature.consultations.apiError
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.legumlex.client.data.api.ApiClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException

/** The contact lacks the 'notices' permission (HTTP 403): the screens hide, not error. */
const val NO_ACCESS = "Notices are not included in this account's access."

class NoticesViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = NoticesRepository(ApiClient.get(app))

    private val _state = MutableStateFlow<NoticesUiState>(NoticesUiState.Loading)
    val state: StateFlow<NoticesUiState> = _state.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _filter = MutableStateFlow(NoticeFilter.ALL)
    val filter: StateFlow<NoticeFilter> = _filter.asStateFlow()

    private val _sort = MutableStateFlow(NoticeSort.DEADLINE)
    val sort: StateFlow<NoticeSort> = _sort.asStateFlow()

    private val _grouped = MutableStateFlow(true)
    val grouped: StateFlow<Boolean> = _grouped.asStateFlow()

    /** Every notice (roots + nested responses), unfiltered — for the filter counts. */
    private val _allFlat = MutableStateFlow<List<NoticeSummary>>(emptyList())
    val allFlat: StateFlow<List<NoticeSummary>> = _allFlat.asStateFlow()

    private var all: List<NoticeSummary> = emptyList()

    init { load() }

    private var firstResume = true

    /** Coming back to the list (from a notice, a reply, or the browser) looks again. */
    fun resumed() {
        if (firstResume) { firstResume = false; return }
        refresh()
    }

    fun load() = viewModelScope.launch { _state.value = NoticesUiState.Loading; fetch() }

    fun refresh() = viewModelScope.launch {
        if (_isRefreshing.value) return@launch
        _isRefreshing.value = true; fetch(preserve = true); _isRefreshing.value = false
    }

    fun setFilter(f: NoticeFilter) { _filter.value = f; render() }
    fun setSort(s: NoticeSort) { _sort.value = s; render() }
    fun setGrouped(g: Boolean) { _grouped.value = g; render() }

    private suspend fun fetch(preserve: Boolean = false) {
        repo.loadList()
            .onSuccess {
                all = it
                _allFlat.value = it.flatMap { root -> listOf(root) + root.children }
                render()
            }
            .onFailure { e ->
                if (!(preserve && _state.value is NoticesUiState.Ready))
                    _state.value = NoticesUiState.Error(messageFor(e))
            }
    }

    private fun render() {
        // Thread-preserving filter: a thread is kept (root + its responses intact)
        // when the root OR any nested response matches — so a reply never gets
        // orphaned from its parent. "Filtered, thread kept."
        fun matches(n: NoticeSummary): Boolean = when (_filter.value) {
            NoticeFilter.ALL      -> true
            NoticeFilter.OUTBOUND -> n.direction == NoticeDirection.OUTBOUND
            NoticeFilter.INBOUND  -> n.direction == NoticeDirection.INBOUND
            NoticeFilter.ACTIVE   -> !n.isClosed
            NoticeFilter.CLOSED   -> n.isClosed
        }
        val roots = all.filter { root -> matches(root) || root.children.any(::matches) }

        val sorted = roots.sortedWith(sortComparator(_sort.value))
        val total = roots.sumOf { 1 + it.children.size }
        val threadCount = roots.size

        val sections = if (_grouped.value) {
            NoticeBand.values().mapNotNull { band ->
                val inBand = sorted.filter { bandOf(it) == band }
                if (inBand.isEmpty()) null else NoticeSection(band, inBand)
            }
        } else {
            listOf(NoticeSection(null, sorted))
        }
        _state.value = NoticesUiState.Ready(sections, total, threadCount)
    }

    /** A thread's priority band — bumped to "Needs you" if anything in it awaits the client. */
    private fun bandOf(root: NoticeSummary): NoticeBand {
        val thread = listOf(root) + root.children
        return when {
            thread.any { it.needsApproval } -> NoticeBand.NEEDS_YOU
            thread.any { !it.isClosed }     -> NoticeBand.IN_PROGRESS
            else                            -> NoticeBand.CLOSED
        }
    }

    private fun sortComparator(s: NoticeSort): Comparator<NoticeSummary> = when (s) {
        // nulls always sort last; deadline ascending, recent/amount descending.
        NoticeSort.DEADLINE -> Comparator { a, b ->
            val x = a.responseDueDate; val y = b.responseDueDate
            when { x == null && y == null -> 0; x == null -> 1; y == null -> -1; else -> x.compareTo(y) }
        }
        NoticeSort.RECENT -> Comparator { a, b ->
            val x = a.createdAt; val y = b.createdAt
            when { x == null && y == null -> 0; x == null -> 1; y == null -> -1; else -> y.compareTo(x) }
        }
        NoticeSort.AMOUNT -> Comparator { a, b ->
            val x = a.claimAmount; val y = b.claimAmount
            when { x == null && y == null -> 0; x == null -> 1; y == null -> -1; else -> y.compareTo(x) }
        }
        NoticeSort.STATUS -> compareBy { noticeStatusTitle(it) }
    }

    private fun messageFor(e: Throwable): String = when (e) {
        is HttpException -> when (e.code()) {
            401 -> "Your session has expired. Please sign in again."
            403 -> NO_ACCESS
            in 500..599 -> "A server error occurred. Please try again shortly."
            else -> "The server returned an error (${e.code()}). Please try again."
        }
        else -> "The server could not be reached. Please check your connection and try again."
    }
}

class NoticeDetailViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = NoticesRepository(ApiClient.get(app))

    private val _state = MutableStateFlow<NoticeDetailUiState>(NoticeDetailUiState.Loading)
    val state: StateFlow<NoticeDetailUiState> = _state.asStateFlow()

    private val _approving = MutableStateFlow(false)
    val approving: StateFlow<Boolean> = _approving.asStateFlow()

    /** Why telling the advocate failed; shown under the button until the next try. */
    private val _approveError = MutableStateFlow<String?>(null)
    val approveError: StateFlow<String?> = _approveError.asStateFlow()

    private var id: String? = null
    private var firstResume = true

    /** Coming back (e.g. after sending a reply) reloads quietly, keeping what is shown. */
    fun resumed() {
        if (firstResume) { firstResume = false; return }
        val nid = id ?: return
        if (_state.value !is NoticeDetailUiState.Ready) return
        viewModelScope.launch {
            repo.loadDetail(nid).onSuccess { _state.value = NoticeDetailUiState.Ready(it) }
        }
    }

    fun start(noticeId: String) {
        if (id == noticeId && _state.value is NoticeDetailUiState.Ready) return
        id = noticeId
        load()
    }

    fun load() = viewModelScope.launch {
        val nid = id ?: return@launch
        _state.value = NoticeDetailUiState.Loading
        repo.loadDetail(nid)
            .onSuccess { _state.value = NoticeDetailUiState.Ready(it) }
            .onFailure { e ->
                _state.value = NoticeDetailUiState.Error(
                    if (e is HttpException && e.code() == 403) NO_ACCESS else "This notice could not be loaded.")
            }
    }

    fun approve() = viewModelScope.launch {
        val nid = id ?: return@launch
        if (_approving.value) return@launch
        _approving.value = true
        _approveError.value = null
        repo.approve(nid)
            .onSuccess { _state.value = NoticeDetailUiState.Ready(it) }
            .onFailure { e ->
                _approveError.value = approveMessage(e)
                // REQ-112 A8: a 409 means the notice moved on (approved, withdrawn, edited): show the server's words and read it again.
                if (e is HttpException && e.code() == 409) repo.loadDetail(nid).onSuccess { _state.value = NoticeDetailUiState.Ready(it) }
            }
        _approving.value = false
    }
}

/** What the approve failure says; the server's own words for a refusal (403) and for a notice that moved on (409). */
internal fun approveMessage(e: Throwable): String = when (e) {
    is HttpException -> when (e.code()) {
        401 -> "Your session has expired. Please sign in again."
        403 -> e.apiError().message ?: NO_ACCESS
        409 -> e.apiError().message ?: "This notice is no longer awaiting your approval."
        else -> "Your response could not be sent to your advocate. Please try again shortly."
    }
    is java.io.IOException -> "Your response could not be sent. Please check your connection and try again."
    else -> e.message?.takeIf { it.isNotBlank() } ?: "Your response could not be sent. Please try again."
}
