package com.example.ramapp.ui.viewmodel

import com.example.ramapp.domain.model.CharacterFilters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CharacterViewModelSupportTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun textSearchUsesLastValueAfterDebounce() = runTest(dispatcher) {
        val filters = MutableStateFlow(CharacterFilters())
        val page = MutableStateFlow(1)
        val cacheOnly = MutableStateFlow(false)
        val requests = buildStateDrivenCatalogRequests(filters, page, cacheOnly, debounceMs = 300)
        val events = mutableListOf<com.example.ramapp.data.service.CatalogRequest>()
        backgroundScope.launch {
            requests.take(2).toList(events)
        }

        runCurrent()
        advanceTimeBy(300)
        runCurrent()
        advanceUntilIdle()
        assertEquals(CharacterFilters(), events.first().filters)

        filters.value = CharacterFilters(name = "ri")
        runCurrent()
        advanceTimeBy(150)
        filters.value = CharacterFilters(name = "rick")
        runCurrent()
        advanceTimeBy(300)
        runCurrent()
        advanceUntilIdle()

        assertEquals("rick", events[1].filters.name)
    }

    @Test
    fun chipFilterChangeEmitsImmediately() = runTest(dispatcher) {
        val filters = MutableStateFlow(CharacterFilters())
        val page = MutableStateFlow(1)
        val cacheOnly = MutableStateFlow(false)
        val requests = buildStateDrivenCatalogRequests(filters, page, cacheOnly, debounceMs = 300)
        val events = mutableListOf<com.example.ramapp.data.service.CatalogRequest>()
        backgroundScope.launch {
            requests.take(2).toList(events)
        }

        runCurrent()
        advanceTimeBy(300)
        runCurrent()
        advanceUntilIdle()
        filters.value = CharacterFilters(status = "alive")
        runCurrent()
        advanceTimeBy(1)
        runCurrent()
        advanceUntilIdle()

        assertEquals("alive", events[1].filters.status)
    }
}
