package com.example.ramapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ramapp.data.preferences.PreferencesManager
import com.example.ramapp.data.service.CharacterStorageService
import com.example.ramapp.data.service.FilterStateService
import com.example.ramapp.domain.model.Character
import com.example.ramapp.domain.model.CharacterFilters
import com.example.ramapp.domain.model.PaginationInfo
import com.example.ramapp.domain.usecase.GetCharacterDetailUseCase
import com.example.ramapp.domain.usecase.GetCharactersUseCase
import com.example.ramapp.ui.state.DetailUiState
import com.example.ramapp.ui.state.ListUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import retrofit2.HttpException

private const val LIST_ERROR_MESSAGE = "Failed to load the list. Please try again."
private const val DETAIL_ERROR_MESSAGE = "Failed to load details. Please try again."

private data class ListRequest(
    val filters: CharacterFilters,
    val page: Int,
    val showOnlyCached: Boolean
)

private data class CachedPageSnapshot(
    val items: List<Character>,
    val totalPages: Int
)

private sealed interface RemoteLoadState {
    data object Idle : RemoteLoadState
    data object Loading : RemoteLoadState
    data class Success(val totalPages: Int) : RemoteLoadState
    data object Empty : RemoteLoadState
    data class Error(val message: String) : RemoteLoadState
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class CharacterViewModel @Inject constructor(
    private val getCharactersUseCase: GetCharactersUseCase,
    private val getCharacterDetailUseCase: GetCharacterDetailUseCase,
    private val storageService: CharacterStorageService,
    private val filterStateService: FilterStateService,
    private val preferencesManager: PreferencesManager
) : ViewModel() {

    private val _selectedFilters = MutableStateFlow(CharacterFilters())
    val selectedFilters: StateFlow<CharacterFilters> = _selectedFilters.asStateFlow()
    private val _nameQuery = MutableStateFlow("")
    private val _speciesQuery = MutableStateFlow("")
    private val _typeQuery = MutableStateFlow("")

    val nameQuery: StateFlow<String> = _nameQuery.asStateFlow()
    val speciesQuery: StateFlow<String> = _speciesQuery.asStateFlow()
    val typeQuery: StateFlow<String> = _typeQuery.asStateFlow()

    private val _currentPage = MutableStateFlow(1)
    private val _totalPages = MutableStateFlow(1)
    private val _detailState = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    private val _refreshTrigger = MutableSharedFlow<Unit>(replay = 0, extraBufferCapacity = 1)

    val showOnlyCached: StateFlow<Boolean> = preferencesManager.showOnlyCachedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val debouncedTextFilters = combine(
        _nameQuery,
        _speciesQuery,
        _typeQuery
    ) { name, species, type ->
        CharacterFilters(
            name = normalizeQuery(name),
            species = normalizeQuery(species),
            type = normalizeQuery(type)
        )
    }
        .debounce(300)
        .distinctUntilChanged()

    private val stateDrivenRequests = combine(
        _selectedFilters,
        debouncedTextFilters,
        _currentPage,
        showOnlyCached
    ) { filters, textFilters, page, cacheOnly ->
        ListRequest(
            filters = filters.copy(
                name = textFilters.name,
                species = textFilters.species,
                type = textFilters.type
            ),
            page = page,
            showOnlyCached = cacheOnly
        )
    }
        .distinctUntilChanged()

    private val refreshRequests = _refreshTrigger.map {
        ListRequest(
            filters = currentEffectiveFilters(),
            page = _currentPage.value,
            showOnlyCached = showOnlyCached.value
        )
    }

    val listState: StateFlow<ListUiState> = merge(
        stateDrivenRequests,
        refreshRequests
    )
        .flatMapLatest { request ->
            val normalizedFilters = normalizeFilters(request.filters)
            val cachedSnapshotFlow = if (request.showOnlyCached) {
                combine(
                    storageService.observeLocallyFilteredCharactersForPage(normalizedFilters, request.page),
                    storageService.observeLocallyFilteredPageCount(normalizedFilters)
                ) { items, totalPages ->
                    CachedPageSnapshot(items = items, totalPages = totalPages)
                }
            } else {
                combine(
                    storageService.observeCharactersForPage(normalizedFilters, request.page),
                    storageService.observeMaxStoredPage(normalizedFilters)
                ) { items, totalPages ->
                    CachedPageSnapshot(items = items, totalPages = totalPages)
                }
            }

            val remoteFlow: Flow<RemoteLoadState> = if (request.showOnlyCached) {
                flowOf(RemoteLoadState.Idle)
            } else {
                flow {
                    emit(RemoteLoadState.Loading)
                    emit(fetchRemoteState(request.page, normalizedFilters))
                }
            }

            combine(cachedSnapshotFlow, remoteFlow) { cachedSnapshot, remoteState ->
                if (request.showOnlyCached) {
                    buildCachedState(request.page, normalizedFilters, cachedSnapshot)
                } else {
                    buildOnlineState(request.page, normalizedFilters, cachedSnapshot, remoteState)
                }
            }
        }
        .catch { exception ->
            if (exception is CancellationException) throw exception
            emit(ListUiState.Error(LIST_ERROR_MESSAGE))
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            ListUiState.Loading
        )

    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

    init {
        restoreState()
    }

    private fun restoreState() {
        viewModelScope.launch {
            val savedState = filterStateService.getFilterState()
            if (savedState != null) {
                val normalizedFilters = normalizeFilters(savedState.filters)
                _selectedFilters.value = normalizedFilters
                _nameQuery.value = normalizedFilters.name.orEmpty()
                _speciesQuery.value = normalizedFilters.species.orEmpty()
                _typeQuery.value = normalizedFilters.type.orEmpty()
                _currentPage.value = savedState.page.coerceAtLeast(1)
                _totalPages.value = savedState.totalPages.coerceAtLeast(1)
            }
        }
    }

    fun applyFilters(filters: CharacterFilters) {
        val normalizedFilters = normalizeFilters(filters)
        _selectedFilters.value = normalizedFilters
        _nameQuery.value = normalizedFilters.name.orEmpty()
        _speciesQuery.value = normalizedFilters.species.orEmpty()
        _typeQuery.value = normalizedFilters.type.orEmpty()
        _currentPage.value = 1
    }

    fun resetTextFilters() {
        _nameQuery.value = ""
        _speciesQuery.value = ""
        _typeQuery.value = ""
        _selectedFilters.value = _selectedFilters.value.copy(
            name = null,
            species = null,
            type = null
        )
        _currentPage.value = 1
    }

    fun updateNameQuery(value: String) {
        _nameQuery.value = value
        _selectedFilters.value = _selectedFilters.value.copy(name = normalizeQuery(value))
        _currentPage.value = 1
    }

    fun updateSpeciesQuery(value: String) {
        _speciesQuery.value = value
        _selectedFilters.value = _selectedFilters.value.copy(species = normalizeQuery(value))
        _currentPage.value = 1
    }

    fun updateTypeQuery(value: String) {
        _typeQuery.value = value
        _selectedFilters.value = _selectedFilters.value.copy(type = normalizeQuery(value))
        _currentPage.value = 1
    }

    fun nextPage() {
        _currentPage.value = (_currentPage.value + 1).coerceAtMost(_totalPages.value)
    }

    fun prevPage() {
        if (_currentPage.value > 1) {
            _currentPage.value = _currentPage.value - 1
        }
    }

    fun retryCurrentPage() {
        _refreshTrigger.tryEmit(Unit)
    }

    fun setShowOnlyCached(show: Boolean) {
        viewModelScope.launch {
            preferencesManager.setShowOnlyCached(show)
        }
    }

    fun loadCharacter(id: Int) {
        _detailState.value = DetailUiState.Loading
        viewModelScope.launch {
            try {
                val character = getCharacterDetailUseCase(id)
                _detailState.value = DetailUiState.Content(character)
                storageService.saveCharacter(character, currentEffectiveFilters(), _currentPage.value)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                val storedCharacter = storageService.getStoredCharacterById(id)
                if (storedCharacter != null) {
                    _detailState.value = DetailUiState.Content(storedCharacter)
                } else {
                    _detailState.value = DetailUiState.Error(DETAIL_ERROR_MESSAGE)
                }
            }
        }
    }

    private suspend fun fetchRemoteState(page: Int, filters: CharacterFilters): RemoteLoadState {
        return try {
            val (items, pagination) = getCharactersUseCase(page, filters)
            val totalPages = pagination.totalPages.coerceAtLeast(1)
            _totalPages.value = totalPages
            storageService.saveCharacters(items, filters, page)
            filterStateService.saveFilterState(filters, page, totalPages)

            if (items.isEmpty()) {
                RemoteLoadState.Empty
            } else {
                RemoteLoadState.Success(totalPages)
            }
        } catch (exception: HttpException) {
            if (exception.code() == 404) {
                _totalPages.value = 1
                filterStateService.saveFilterState(filters, 1, 1)
                RemoteLoadState.Empty
            } else {
                RemoteLoadState.Error(LIST_ERROR_MESSAGE)
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            RemoteLoadState.Error(LIST_ERROR_MESSAGE)
        }
    }

    private suspend fun buildCachedState(
        requestedPage: Int,
        filters: CharacterFilters,
        cachedSnapshot: CachedPageSnapshot
    ): ListUiState {
        val cachedTotalPages = cachedSnapshot.totalPages

        if (cachedTotalPages > 0 && requestedPage > cachedTotalPages) {
            updateCurrentPage(cachedTotalPages)
            filterStateService.saveFilterState(filters, cachedTotalPages, cachedTotalPages)
            return ListUiState.Loading
        }

        val resolvedTotalPages = cachedTotalPages.coerceAtLeast(1)
        _totalPages.value = resolvedTotalPages
        filterStateService.saveFilterState(filters, requestedPage, resolvedTotalPages)

        return if (cachedSnapshot.items.isEmpty()) {
            ListUiState.Empty
        } else {
            ListUiState.Content(
                items = cachedSnapshot.items,
                pagination = createPaginationInfo(requestedPage, resolvedTotalPages)
            )
        }
    }

    private suspend fun buildOnlineState(
        requestedPage: Int,
        filters: CharacterFilters,
        cachedSnapshot: CachedPageSnapshot,
        remoteState: RemoteLoadState
    ): ListUiState {
        return when (remoteState) {
            RemoteLoadState.Idle,
            RemoteLoadState.Loading -> {
                if (cachedSnapshot.items.isNotEmpty()) {
                    val resolvedTotalPages = maxOf(
                        cachedSnapshot.totalPages,
                        _totalPages.value,
                        requestedPage,
                        1
                    )
                    _totalPages.value = resolvedTotalPages
                    filterStateService.saveFilterState(filters, requestedPage, resolvedTotalPages)
                    ListUiState.Content(
                        items = cachedSnapshot.items,
                        pagination = createPaginationInfo(requestedPage, resolvedTotalPages)
                    )
                } else {
                    ListUiState.Loading
                }
            }

            RemoteLoadState.Empty -> {
                _totalPages.value = 1
                ListUiState.Empty
            }

            is RemoteLoadState.Success -> {
                val resolvedTotalPages = maxOf(remoteState.totalPages, cachedSnapshot.totalPages, 1)
                _totalPages.value = resolvedTotalPages
                filterStateService.saveFilterState(filters, requestedPage, resolvedTotalPages)

                if (cachedSnapshot.items.isEmpty()) {
                    ListUiState.Loading
                } else {
                    ListUiState.Content(
                        items = cachedSnapshot.items,
                        pagination = createPaginationInfo(requestedPage, resolvedTotalPages)
                    )
                }
            }

            is RemoteLoadState.Error -> {
                if (cachedSnapshot.totalPages > 0 && requestedPage > cachedSnapshot.totalPages) {
                    updateCurrentPage(cachedSnapshot.totalPages)
                    filterStateService.saveFilterState(
                        filters,
                        cachedSnapshot.totalPages,
                        cachedSnapshot.totalPages
                    )
                    ListUiState.Loading
                } else if (cachedSnapshot.items.isNotEmpty()) {
                    val resolvedTotalPages = cachedSnapshot.totalPages.coerceAtLeast(1)
                    _totalPages.value = resolvedTotalPages
                    filterStateService.saveFilterState(filters, requestedPage, resolvedTotalPages)
                    ListUiState.Content(
                        items = cachedSnapshot.items,
                        pagination = createPaginationInfo(requestedPage, resolvedTotalPages)
                    )
                } else {
                    _totalPages.value = 1
                    ListUiState.Error(remoteState.message)
                }
            }
        }
    }

    private fun createPaginationInfo(page: Int, totalPages: Int): PaginationInfo {
        return PaginationInfo(
            currentPage = page,
            totalPages = totalPages,
            hasNext = page < totalPages,
            hasPrev = page > 1
        )
    }

    private fun updateCurrentPage(page: Int) {
        if (_currentPage.value != page) {
            _currentPage.value = page
        }
    }

    private fun currentEffectiveFilters(): CharacterFilters {
        return _selectedFilters.value.copy(
            name = normalizeQuery(_nameQuery.value),
            species = normalizeQuery(_speciesQuery.value),
            type = normalizeQuery(_typeQuery.value)
        )
    }

    private fun normalizeFilters(filters: CharacterFilters): CharacterFilters {
        return CharacterFilters(
            name = normalizeQuery(filters.name),
            status = normalizeQuery(filters.status),
            species = normalizeQuery(filters.species),
            type = normalizeQuery(filters.type),
            gender = normalizeQuery(filters.gender)
        )
    }

    private fun normalizeQuery(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }
}
