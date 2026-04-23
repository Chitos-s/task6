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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import retrofit2.HttpException

private data class ListRequest(
    val filters: CharacterFilters,
    val page: Int,
    val showOnlyCached: Boolean
)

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

    private val _currentPage = MutableStateFlow(1)
    private val _totalPages = MutableStateFlow(1)
    private val _detailState = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    private val _refreshTrigger = MutableSharedFlow<Unit>(replay = 0, extraBufferCapacity = 1)

    val showOnlyCached: StateFlow<Boolean> = preferencesManager.showOnlyCachedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val stateDrivenRequests = combine(
        _selectedFilters,
        _currentPage,
        showOnlyCached
    ) { filters, page, cacheOnly ->
        ListRequest(filters = filters, page = page, showOnlyCached = cacheOnly)
    }
        .debounce(300)
        .distinctUntilChanged()

    private val refreshRequests = _refreshTrigger.map {
        ListRequest(
            filters = _selectedFilters.value,
            page = _currentPage.value,
            showOnlyCached = showOnlyCached.value
        )
    }

    val listState: StateFlow<ListUiState> = merge(
        stateDrivenRequests,
        refreshRequests
    )
        .flatMapLatest { request ->
            flow {
                emit(loadListState(request))
            }.onStart {
                emit(ListUiState.Loading)
            }
        }
        .catch { exception ->
            if (exception is CancellationException) throw exception
            emit(ListUiState.Error("РќРµ СѓРґР°Р»РѕСЃСЊ Р·Р°РіСЂСѓР·РёС‚СЊ СЃРїРёСЃРѕРє. РџРѕРїСЂРѕР±СѓР№С‚Рµ РµС‰Рµ СЂР°Р·."))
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
                _selectedFilters.value = normalizeFilters(savedState.filters)
                _currentPage.value = savedState.page
                _totalPages.value = savedState.totalPages.coerceAtLeast(1)
            } else {
                _selectedFilters.value = CharacterFilters()
                _currentPage.value = 1
                _totalPages.value = 1
            }
        }
    }

    fun applyFilters(filters: CharacterFilters) {
        val normalizedFilters = normalizeFilters(filters)
        _selectedFilters.value = normalizedFilters
        _currentPage.value = 1
        viewModelScope.launch {
            _totalPages.value = storageService.getMaxStoredPage(normalizedFilters).coerceAtLeast(1)
            if (!hasActiveFilters(normalizedFilters)) {
                filterStateService.clearFilterState()
            }
        }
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
                storageService.saveCharacter(character, _selectedFilters.value, _currentPage.value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val storedCharacter = storageService.getStoredCharacterById(id)
                if (storedCharacter != null) {
                    _detailState.value = DetailUiState.Content(storedCharacter)
                } else {
                    _detailState.value = DetailUiState.Error(
                        "РќРµ СѓРґР°Р»РѕСЃСЊ Р·Р°РіСЂСѓР·РёС‚СЊ РґРµС‚Р°Р»Рё. РџРѕРїСЂРѕР±СѓР№С‚Рµ РµС‰Рµ СЂР°Р·."
                    )
                }
            }
        }
    }

    private suspend fun loadListState(request: ListRequest): ListUiState {
        storageService.clearExpiredData()
        val normalizedFilters = normalizeFilters(request.filters)

        if (request.showOnlyCached) {
            val cachedItems = storageService.getCharactersForPage(normalizedFilters, request.page)
            val cachedTotalPages = storageService.getMaxStoredPage(normalizedFilters).coerceAtLeast(1)
            _totalPages.value = cachedTotalPages

            return if (cachedItems.isEmpty()) {
                ListUiState.Empty
            } else {
                ListUiState.Content(
                    items = cachedItems,
                    pagination = PaginationInfo(
                        currentPage = request.page,
                        totalPages = cachedTotalPages,
                        hasNext = request.page < cachedTotalPages,
                        hasPrev = request.page > 1
                    )
                )
            }
        }

        return try {
            val (items, pagination) = getCharactersUseCase(request.page, normalizedFilters)
            val totalPages = pagination.totalPages.coerceAtLeast(1)
            _totalPages.value = totalPages
            storageService.saveCharacters(items, normalizedFilters, request.page)
            if (hasActiveFilters(normalizedFilters)) {
                filterStateService.saveFilterState(normalizedFilters, request.page, totalPages)
            } else {
                filterStateService.clearFilterState()
            }

            if (items.isEmpty()) {
                ListUiState.Empty
            } else {
                ListUiState.Content(
                    items = items,
                    pagination = pagination.copy(totalPages = totalPages)
                )
            }
        } catch (e: HttpException) {
            if (e.code() == 404) {
                _totalPages.value = 1
                ListUiState.Empty
            } else {
                buildCachedFallback(normalizedFilters, request.page)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            buildCachedFallback(normalizedFilters, request.page)
        }
    }

    private suspend fun buildCachedFallback(filters: CharacterFilters, page: Int): ListUiState {
        val storedItems = storageService.getCharactersForPage(filters, page)
        val cachedTotalPages = storageService.getMaxStoredPage(filters).coerceAtLeast(1)
        _totalPages.value = cachedTotalPages

        return if (storedItems.isNotEmpty()) {
            ListUiState.Content(
                items = storedItems,
                pagination = PaginationInfo(
                    currentPage = page,
                    totalPages = cachedTotalPages,
                    hasNext = page < cachedTotalPages,
                    hasPrev = page > 1
                )
            )
        } else {
            ListUiState.Error("РќРµ СѓРґР°Р»РѕСЃСЊ Р·Р°РіСЂСѓР·РёС‚СЊ СЃРїРёСЃРѕРє. РџРѕРїСЂРѕР±СѓР№С‚Рµ РµС‰Рµ СЂР°Р·.")
        }
    }

    private fun normalizeFilters(filters: CharacterFilters): CharacterFilters {
        fun normalize(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }

        return CharacterFilters(
            name = normalize(filters.name),
            status = normalize(filters.status),
            species = normalize(filters.species),
            type = normalize(filters.type),
            gender = normalize(filters.gender)
        )
    }

    private fun hasActiveFilters(filters: CharacterFilters): Boolean {
        return filters.name != null ||
            filters.status != null ||
            filters.species != null ||
            filters.type != null ||
            filters.gender != null
    }
}
