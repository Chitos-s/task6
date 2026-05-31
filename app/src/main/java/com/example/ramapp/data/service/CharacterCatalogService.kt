package com.example.ramapp.data.service

import com.example.ramapp.data.repository.CharacterRepository
import com.example.ramapp.domain.model.CharacterFilters
import com.example.ramapp.ui.state.ListUiState
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import retrofit2.HttpException

private const val LIST_ERROR_MESSAGE = "Failed to load characters. Try again."

data class CatalogRequest(
    val filters: CharacterFilters,
    val page: Int,
    val showOnlyCached: Boolean
)

data class CatalogRender(
    val uiState: ListUiState,
    val totalPages: Int,
    val correctedPage: Int? = null,
    val statusMessage: String? = null
)

class CharacterCatalogService @Inject constructor(
    private val repository: CharacterRepository,
    private val storageService: CharacterStorageService,
    private val filterStateService: FilterStateService
) {

    fun observeCatalog(request: CatalogRequest): Flow<CatalogRender> {
        val normalizedFilters = normalizeCatalogFilters(request.filters)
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

        return combine(cachedSnapshotFlow, remoteFlow) { cachedSnapshot, remoteState ->
            if (request.showOnlyCached) {
                buildCachedRender(request.page, cachedSnapshot)
            } else {
                buildOnlineRender(request.page, cachedSnapshot, remoteState)
            }
        }.onEach { render ->
            filterStateService.saveFilterState(
                filters = normalizedFilters,
                page = render.correctedPage ?: request.page,
                totalPages = render.totalPages
            )
        }
    }

    private suspend fun fetchRemoteState(page: Int, filters: CharacterFilters): RemoteLoadState {
        return try {
            val (items, pagination) = repository.getCharacters(page, filters)
            val totalPages = pagination.totalPages.coerceAtLeast(1)
            storageService.saveCharacters(items, filters, page)
            if (items.isEmpty()) {
                RemoteLoadState.Empty
            } else {
                RemoteLoadState.Success(items = items, totalPages = totalPages)
            }
        } catch (exception: HttpException) {
            if (exception.code() == 404) {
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
}
