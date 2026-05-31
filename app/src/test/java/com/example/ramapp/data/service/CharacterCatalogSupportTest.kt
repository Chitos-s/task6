package com.example.ramapp.data.service

import com.example.ramapp.domain.model.Character
import com.example.ramapp.ui.state.ListUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterCatalogSupportTest {

    @Test
    fun onlineSuccessUsesRemoteItemsImmediately() {
        val remoteItems = listOf(testCharacter(1, "Rick"))
        val render = buildOnlineRender(
            requestedPage = 1,
            cachedSnapshot = CachedPageSnapshot(items = emptyList(), totalPages = 0),
            remoteState = RemoteLoadState.Success(items = remoteItems, totalPages = 42)
        )

        val state = render.uiState as ListUiState.Content
        assertEquals(remoteItems, state.items)
        assertEquals(42, state.pagination.totalPages)
    }

    @Test
    fun remoteErrorKeepsCachedContentAndShowsStatus() {
        val cachedItems = listOf(testCharacter(2, "Morty"))
        val render = buildOnlineRender(
            requestedPage = 1,
            cachedSnapshot = CachedPageSnapshot(items = cachedItems, totalPages = 3),
            remoteState = RemoteLoadState.Error("network failed")
        )

        val state = render.uiState as ListUiState.Content
        assertEquals(cachedItems, state.items)
        assertEquals("network failed", render.statusMessage)
    }

    @Test
    fun cachedRenderReturnsEmptyWhenNoItemsExist() {
        val render = buildCachedRender(
            requestedPage = 1,
            cachedSnapshot = CachedPageSnapshot(items = emptyList(), totalPages = 0)
        )

        assertTrue(render.uiState is ListUiState.Empty)
        assertEquals(1, render.totalPages)
    }

    private fun testCharacter(id: Int, name: String) = Character(
        id = id,
        name = name,
        status = "Alive",
        species = "Human",
        type = "",
        gender = "Male",
        imageUrl = "",
        originName = "Earth",
        locationName = "Earth",
        episodeCount = 1
    )
}
