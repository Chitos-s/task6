package com.example.ramapp.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ramapp.ui.screens.CharacterDetailScreen
import com.example.ramapp.ui.screens.CharacterGridScreen
import com.example.ramapp.ui.viewmodel.CharacterViewModel

@Composable
fun RamAppNavHost() {
    val navController = rememberNavController()
    val viewModel: CharacterViewModel = hiltViewModel()
    val listState by viewModel.listState.collectAsState(initial = com.example.ramapp.ui.state.ListUiState.Loading)
    val detailState by viewModel.detailState.collectAsState(initial = com.example.ramapp.ui.state.DetailUiState.Loading)
    val selectedFilters by viewModel.selectedFilters.collectAsState()
    val showOnlyCached by viewModel.showOnlyCached.collectAsState()
    val nameQuery by viewModel.nameQuery.collectAsState()
    val speciesQuery by viewModel.speciesQuery.collectAsState()
    val typeQuery by viewModel.typeQuery.collectAsState()

    NavHost(navController = navController, startDestination = "list") {
        composable("list") {
            CharacterGridScreen(
                listState = listState,
                selectedFilters = selectedFilters,
                nameQuery = nameQuery,
                speciesQuery = speciesQuery,
                typeQuery = typeQuery,
                onNameQueryChange = viewModel::updateNameQuery,
                onSpeciesQueryChange = viewModel::updateSpeciesQuery,
                onTypeQueryChange = viewModel::updateTypeQuery,
                onResetTextFilters = viewModel::resetTextFilters,
                onRetry = { viewModel.retryCurrentPage() },
                onCharacterClick = { id -> navController.navigate("detail/$id") },
                onApplyFilters = { filters -> viewModel.applyFilters(filters) },
                showOnlyCached = showOnlyCached,
                onShowOnlyCachedChange = { viewModel.setShowOnlyCached(it) },
                onNextPage = { viewModel.nextPage() },
                onPrevPage = { viewModel.prevPage() }
            )
        }

        composable(
            route = "detail/{id}",
            arguments = listOf(navArgument("id") { type = NavType.IntType })
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getInt("id") ?: return@composable

            LaunchedEffect(id) {
                viewModel.loadCharacter(id)
            }

            CharacterDetailScreen(
                detailState = detailState,
                onRetry = { viewModel.loadCharacter(id) },
                onBack = { navController.popBackStack() }
            )
        }
    }
}
