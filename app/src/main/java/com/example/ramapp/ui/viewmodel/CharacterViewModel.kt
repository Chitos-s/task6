package com.example.ramapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ramapp.data.preferences.PreferencesManager
import com.example.ramapp.data.service.CatalogRender
import com.example.ramapp.data.service.CatalogRequest
import com.example.ramapp.data.service.CharacterCatalogService
import com.example.ramapp.data.service.CharacterStorageService
import com.example.ramapp.data.service.FilterStateService
import com.example.ramapp.domain.model.CharacterFilters
import com.example.ramapp.domain.usecase.GetCharacterDetailUseCase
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val LIST_ERROR_MESSAGE = "Failed to load characters. Try again."
private const val DETAIL_ERROR_MESSAGE = "Failed to load character details. Try again."

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class CharacterViewModel @Inject constructor(
    private val getCharacterDetailUseCase: GetCharacterDetailUseCase,
    private val catalogService: CharacterCatalogService,
    private val storageService: CharacterStorageService,
    private val filterStateService: FilterStateService,
    private val preferencesManager: PreferencesManager
) : ViewModel() {

    private val _selectedFilters = MutableStateFlow(CharacterFilters())
    val selectedFilters: StateFlow<CharacterFilters> = _selectedFilters.asStateFlow()

    val nameQuery: StateFlow<String> = selectedFilters
        .map { it.name.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val speciesQuery: StateFlow<String> = selectedFilters
        .map { it.species.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val typeQuery: StateFlow<String> = selectedFilters
        .map { it.type.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private val _currentPage = MutableStateFlow(1)
    private val _totalPages = MutableStateFlow(1)
    private val _detailState = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    private val _listStatusMessage = MutableStateFlow<String?>(null)
    private val _refreshTrigger = MutableSharedFlow<Unit>(replay = 0, extraBufferCapacity = 1)

    val showOnlyCached: StateFlow<Boolean> = preferencesManager.showOnlyCachedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val listStatusMessage: StateFlow<String?> = _listStatusMessage.asStateFlow()
    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

    private val stateDrivenRequests = buildStateDrivenCatalogRequests(
        selectedFilters = _selectedFilters,
        currentPage = _currentPage,
        showOnlyCached = showOnlyCached
    )

    private val refreshRequests = _refreshTrigger.map {
        CatalogRequest(
            filters = normalizeFilters(_selectedFilters.value),
            page = _currentPage.value,
            showOnlyCached = showOnlyCached.value
        )
    }

    val listState: StateFlow<ListUiState> = merge(stateDrivenRequests, refreshRequests)
        .flatMapLatest { request ->
            catalogService.observeCatalog(request)
                .onEachRender()
        }
        .map { render -> render.uiState }
        .catch { exception ->
            if (exception is CancellationException) throw exception
            _listStatusMessage.value = LIST_ERROR_MESSAGE
            emit(ListUiState.Error(LIST_ERROR_MESSAGE))
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            ListUiState.Loading
        )

    init {
        restoreState()
    }

    fun applyFilters(filters: CharacterFilters) {
        _selectedFilters.value = normalizeFilters(filters)
        _currentPage.value = 1
    }

    fun resetTextFilters() {
        _selectedFilters.value = _selectedFilters.value.copy(
            name = null,
            species = null,
            type = null
        )
        _currentPage.value = 1
    }

    fun updateNameQuery(value: String) {
        _selectedFilters.value = _selectedFilters.value.copy(name = normalizeQuery(value))
        _currentPage.value = 1
    }

    fun updateSpeciesQuery(value: String) {
        _selectedFilters.value = _selectedFilters.value.copy(species = normalizeQuery(value))
        _currentPage.value = 1
    }

    fun updateTypeQuery(value: String) {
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
        _listStatusMessage.value = null
        _refreshTrigger.tryEmit(Unit)
    }

    fun clearListStatusMessage() {
        _listStatusMessage.value = null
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
                storageService.saveCharacter(
                    character,
                    normalizeFilters(_selectedFilters.value),
                    _currentPage.value
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                val storedCharacter = storageService.getStoredCharacterById(id)
                _detailState.value = if (storedCharacter != null) {
                    DetailUiState.Content(storedCharacter)
                } else {
                    DetailUiState.Error(DETAIL_ERROR_MESSAGE)
                }
            }
        }
    }

    private fun restoreState() {
        viewModelScope.launch {
            val savedState = filterStateService.getFilterState() ?: return@launch
            _selectedFilters.value = normalizeFilters(savedState.filters)
            _currentPage.value = savedState.page.coerceAtLeast(1)
            _totalPages.value = savedState.totalPages.coerceAtLeast(1)
        }
    }

    private fun kotlinx.coroutines.flow.Flow<CatalogRender>.onEachRender() = onEach { render ->
        _totalPages.value = render.totalPages.coerceAtLeast(1)
        _listStatusMessage.value = render.statusMessage
        render.correctedPage?.let(::updateCurrentPage)
    }

    private fun updateCurrentPage(page: Int) {
        if (_currentPage.value != page) {
            _currentPage.value = page
        }
    }
}
