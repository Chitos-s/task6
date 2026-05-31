package com.example.ramapp.ui.viewmodel

import com.example.ramapp.data.service.CatalogRequest
import com.example.ramapp.domain.model.CharacterFilters
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@OptIn(FlowPreview::class)
internal fun buildStateDrivenCatalogRequests(
    selectedFilters: Flow<CharacterFilters>,
    currentPage: Flow<Int>,
    showOnlyCached: Flow<Boolean>,
    debounceMs: Long = 300L
): Flow<CatalogRequest> {
    val chipFilters = selectedFilters
        .map { filters ->
            CharacterFilters(
                status = normalizeQuery(filters.status),
                gender = normalizeQuery(filters.gender)
            )
        }
        .distinctUntilChanged()

    val debouncedTextFilters = selectedFilters
        .map { filters ->
            CharacterFilters(
                name = normalizeQuery(filters.name),
                species = normalizeQuery(filters.species),
                type = normalizeQuery(filters.type)
            )
        }
        .distinctUntilChanged()
        .debounce(debounceMs)

    return combine(
        chipFilters,
        debouncedTextFilters,
        currentPage,
        showOnlyCached
    ) { chips, text, page, cacheOnly ->
        CatalogRequest(
            filters = CharacterFilters(
                name = text.name,
                status = chips.status,
                species = text.species,
                type = text.type,
                gender = chips.gender
            ),
            page = page,
            showOnlyCached = cacheOnly
        )
    }.distinctUntilChanged()
}

internal fun normalizeFilters(filters: CharacterFilters): CharacterFilters {
    return CharacterFilters(
        name = normalizeQuery(filters.name),
        status = normalizeQuery(filters.status),
        species = normalizeQuery(filters.species),
        type = normalizeQuery(filters.type),
        gender = normalizeQuery(filters.gender)
    )
}

internal fun normalizeQuery(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }
