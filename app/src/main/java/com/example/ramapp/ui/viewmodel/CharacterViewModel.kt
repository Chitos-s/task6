package com.example.ramapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import retrofit2.HttpException
import javax.inject.Inject
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class CharacterViewModel @Inject constructor(
    private val getCharactersUseCase: GetCharactersUseCase,
    private val getCharacterDetailUseCase: GetCharacterDetailUseCase,
    private val storageService: CharacterStorageService,
    private val filterStateService: FilterStateService
) : ViewModel() {

    private val _selectedFilters = MutableStateFlow(CharacterFilters())
    val selectedFilters = _selectedFilters.asStateFlow()

    private val _currentPage = MutableStateFlow(1)

    private val _refreshTrigger = MutableSharedFlow<Unit>(replay = 0, extraBufferCapacity = 1)

    private val _totalPages = MutableStateFlow(1)
    private val _detailState = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    private val refreshEvents = _refreshTrigger.onStart { emit(Unit) }

    private val apiResults: Flow<Pair<List<Character>, PaginationInfo>> = 
        combine(
            _selectedFilters,
            _currentPage,
            refreshEvents
        ) { filters, page, _ ->
            Pair(filters, page)
        }
        .debounce(300)
        .distinctUntilChanged()
        .flatMapLatest { (filters, page) ->
            try {
                val (items, pagination) = getCharactersUseCase(page, filters)

                storageService.saveCharacters(items, filters, page)
                storageService.clearExpiredData()

                _totalPages.value = pagination.totalPages.coerceAtLeast(1)

                viewModelScope.launch {
                    filterStateService.saveFilterState(
                        filters,
                        page,
                        pagination.totalPages.coerceAtLeast(1)
                    )
                }

                flowOf(Pair(items, pagination))
            } catch (e: HttpException) {
                if (e.code() == 404) {
                    _totalPages.value = 1
                    flowOf(Pair(
                        emptyList(),
                        PaginationInfo(
                            currentPage = page,
                            totalPages = 1,
                            hasNext = false,
                            hasPrev = false
                        )
                    ))
                } else {
                    throw e
                }
            }
        }
        .catch {
            try {
                val filters = _selectedFilters.value
                val page = _currentPage.value
                val storedItems = storageService.getCharactersForPage(filters, page)
                if (storedItems.isNotEmpty()) {
                    emit(Pair(
                        storedItems,
                        PaginationInfo(
                            currentPage = page,
                            totalPages = _totalPages.value,
                            hasNext = page < _totalPages.value,
                            hasPrev = page > 1
                        )
                    ))
                } else {
                    emit(Pair(emptyList(), PaginationInfo(page, 1, false, false)))
                }
            } catch (e: Exception) {
                emit(Pair(emptyList(), PaginationInfo(_currentPage.value, 1, false, false)))
            }
        }

    val listState: Flow<ListUiState> = combine(
        apiResults,
        _totalPages
    ) { apiResult, _ ->
        val (items, pagination) = apiResult

        val contentState: ListUiState = if (items.isEmpty()) {
            ListUiState.Content(emptyList(), pagination)
        } else {
            ListUiState.Content(items, pagination)
        }

        contentState
    }
    .catch { exception ->
        emit(ListUiState.Error("Ошибка: ${exception.message ?: "Неизвестная ошибка"}"))
    }
    .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ListUiState.Loading
    )

    val detailState: Flow<DetailUiState> = _detailState.asStateFlow()

    init {
        restoreState()
    }

    private fun restoreState() {
        viewModelScope.launch {
            val savedState = filterStateService.getFilterState()
            if (savedState != null) {
                _selectedFilters.value = savedState.filters
                _currentPage.value = savedState.page
                _totalPages.value = savedState.totalPages.coerceAtLeast(1)
            }
        }
    }

    fun applyFilters(filters: CharacterFilters) {
        _selectedFilters.value = filters
        _currentPage.value = 1
    }

    fun nextPage() {
        val targetPage = (_currentPage.value + 1).coerceAtMost(_totalPages.value)
        _currentPage.value = targetPage
    }

    fun prevPage() {
        if (_currentPage.value > 1) {
            _currentPage.value = _currentPage.value - 1
        }
    }

    fun setPage(page: Int) {
        _currentPage.value = page
    }

    fun retryCurrentPage() {
        viewModelScope.launch {
            _refreshTrigger.emit(Unit)
        }
    }

    fun loadCharacter(id: Int) {
        _detailState.value = DetailUiState.Loading
        viewModelScope.launch {
            try {
                val character = getCharacterDetailUseCase(id)
                _detailState.value = DetailUiState.Content(character)
                storageService.saveCharacter(character, _selectedFilters.value, _currentPage.value)
            } catch (e: Exception) {
                val storedCharacter = storageService.getStoredCharacterById(id)
                if (storedCharacter != null) {
                    _detailState.value = DetailUiState.Content(storedCharacter)
                } else {
                    _detailState.value = DetailUiState.Error("Ошибка загрузки. Попробуйте еще раз.")
                }
            }
        }
    }
}
