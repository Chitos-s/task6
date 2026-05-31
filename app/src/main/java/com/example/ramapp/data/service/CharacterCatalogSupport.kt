package com.example.ramapp.data.service

import com.example.ramapp.domain.model.Character
import com.example.ramapp.domain.model.CharacterFilters
import com.example.ramapp.domain.model.PaginationInfo
import com.example.ramapp.ui.state.ListUiState

internal data class CachedPageSnapshot(
    val items: List<Character>,
    val totalPages: Int
)

internal sealed interface RemoteLoadState {
    data object Idle : RemoteLoadState
    data object Loading : RemoteLoadState
    data object Empty : RemoteLoadState
    data class Success(
        val items: List<Character>,
        val totalPages: Int
    ) : RemoteLoadState

    data class Error(val message: String) : RemoteLoadState
}

internal fun buildCachedRender(
    requestedPage: Int,
    cachedSnapshot: CachedPageSnapshot
): CatalogRender {
    val cachedTotalPages = cachedSnapshot.totalPages
    if (cachedTotalPages > 0 && requestedPage > cachedTotalPages) {
        return CatalogRender(
            uiState = ListUiState.Loading,
            totalPages = cachedTotalPages,
            correctedPage = cachedTotalPages
        )
    }

    val resolvedTotalPages = cachedTotalPages.coerceAtLeast(1)
    val uiState = if (cachedSnapshot.items.isEmpty()) {
        ListUiState.Empty
    } else {
        ListUiState.Content(
            items = cachedSnapshot.items,
            pagination = createPaginationInfo(requestedPage, resolvedTotalPages)
        )
    }

    return CatalogRender(
        uiState = uiState,
        totalPages = resolvedTotalPages
    )
}

internal fun buildOnlineRender(
    requestedPage: Int,
    cachedSnapshot: CachedPageSnapshot,
    remoteState: RemoteLoadState
): CatalogRender {
    return when (remoteState) {
        RemoteLoadState.Idle,
        RemoteLoadState.Loading -> {
            if (cachedSnapshot.items.isNotEmpty()) {
                val resolvedTotalPages = maxOf(cachedSnapshot.totalPages, requestedPage, 1)
                CatalogRender(
                    uiState = ListUiState.Content(
                        items = cachedSnapshot.items,
                        pagination = createPaginationInfo(requestedPage, resolvedTotalPages)
                    ),
                    totalPages = resolvedTotalPages
                )
            } else {
                CatalogRender(
                    uiState = ListUiState.Loading,
                    totalPages = maxOf(cachedSnapshot.totalPages, 1)
                )
            }
        }

        RemoteLoadState.Empty -> CatalogRender(
            uiState = ListUiState.Empty,
            totalPages = 1
        )

        is RemoteLoadState.Success -> {
            val resolvedTotalPages = maxOf(remoteState.totalPages, cachedSnapshot.totalPages, 1)
            CatalogRender(
                uiState = ListUiState.Content(
                    items = remoteState.items,
                    pagination = createPaginationInfo(requestedPage, resolvedTotalPages)
                ),
                totalPages = resolvedTotalPages
            )
        }

        is RemoteLoadState.Error -> {
            if (cachedSnapshot.totalPages > 0 && requestedPage > cachedSnapshot.totalPages) {
                CatalogRender(
                    uiState = ListUiState.Loading,
                    totalPages = cachedSnapshot.totalPages,
                    correctedPage = cachedSnapshot.totalPages,
                    statusMessage = remoteState.message
                )
            } else if (cachedSnapshot.items.isNotEmpty()) {
                val resolvedTotalPages = cachedSnapshot.totalPages.coerceAtLeast(1)
                CatalogRender(
                    uiState = ListUiState.Content(
                        items = cachedSnapshot.items,
                        pagination = createPaginationInfo(requestedPage, resolvedTotalPages)
                    ),
                    totalPages = resolvedTotalPages,
                    statusMessage = remoteState.message
                )
            } else {
                CatalogRender(
                    uiState = ListUiState.Error(remoteState.message),
                    totalPages = 1,
                    statusMessage = remoteState.message
                )
            }
        }
    }
}

internal fun createPaginationInfo(page: Int, totalPages: Int): PaginationInfo {
    return PaginationInfo(
        currentPage = page,
        totalPages = totalPages,
        hasNext = page < totalPages,
        hasPrev = page > 1
    )
}

internal fun normalizeCatalogFilters(filters: CharacterFilters): CharacterFilters {
    return CharacterFilters(
        name = normalizeCatalogQuery(filters.name),
        status = normalizeCatalogQuery(filters.status),
        species = normalizeCatalogQuery(filters.species),
        type = normalizeCatalogQuery(filters.type),
        gender = normalizeCatalogQuery(filters.gender)
    )
}

private fun normalizeCatalogQuery(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }
