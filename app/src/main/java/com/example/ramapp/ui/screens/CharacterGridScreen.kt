package com.example.ramapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ramapp.domain.model.Character
import com.example.ramapp.domain.model.CharacterFilters
import com.example.ramapp.ui.state.ListUiState
import com.example.ramapp.ui.theme.BlueGray50

@Composable
fun CharacterGridScreen(
    listState: ListUiState,
    listStatusMessage: String?,
    selectedFilters: CharacterFilters,
    nameQuery: String,
    speciesQuery: String,
    typeQuery: String,
    onNameQueryChange: (String) -> Unit,
    onSpeciesQueryChange: (String) -> Unit,
    onTypeQueryChange: (String) -> Unit,
    onResetTextFilters: () -> Unit,
    onRetry: () -> Unit,
    onDismissStatusMessage: () -> Unit,
    onCharacterClick: (Int) -> Unit,
    onApplyFilters: (CharacterFilters) -> Unit,
    showOnlyCached: Boolean,
    onShowOnlyCachedChange: (Boolean) -> Unit,
    onNextPage: () -> Unit,
    onPrevPage: () -> Unit
) {
    var showAdvanced by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BlueGray50)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "Rick and Morty Characters",
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Status",
                style = MaterialTheme.typography.labelSmall
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    label = "All",
                    isSelected = selectedFilters.status == null,
                    onClick = { onApplyFilters(selectedFilters.copy(status = null)) }
                )
                FilterChip(
                    label = "Alive",
                    isSelected = selectedFilters.status == "alive",
                    onClick = { onApplyFilters(selectedFilters.copy(status = "alive")) }
                )
                FilterChip(
                    label = "Dead",
                    isSelected = selectedFilters.status == "dead",
                    onClick = { onApplyFilters(selectedFilters.copy(status = "dead")) }
                )
                FilterChip(
                    label = "Unknown",
                    isSelected = selectedFilters.status == "unknown",
                    onClick = { onApplyFilters(selectedFilters.copy(status = "unknown")) }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Gender",
                style = MaterialTheme.typography.labelSmall
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    label = "All",
                    isSelected = selectedFilters.gender == null,
                    onClick = { onApplyFilters(selectedFilters.copy(gender = null)) }
                )
                FilterChip(
                    label = "Female",
                    isSelected = selectedFilters.gender == "female",
                    onClick = { onApplyFilters(selectedFilters.copy(gender = "female")) }
                )
                FilterChip(
                    label = "Male",
                    isSelected = selectedFilters.gender == "male",
                    onClick = { onApplyFilters(selectedFilters.copy(gender = "male")) }
                )
                FilterChip(
                    label = "Genderless",
                    isSelected = selectedFilters.gender == "genderless",
                    onClick = { onApplyFilters(selectedFilters.copy(gender = "genderless")) }
                )
                FilterChip(
                    label = "Unknown",
                    isSelected = selectedFilters.gender == "unknown",
                    onClick = { onApplyFilters(selectedFilters.copy(gender = "unknown")) }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cache only",
                    style = MaterialTheme.typography.labelLarge
                )
                Switch(
                    checked = showOnlyCached,
                    onCheckedChange = onShowOnlyCachedChange
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = { showAdvanced = !showAdvanced },
                modifier = Modifier.height(32.dp),
                colors = ButtonDefaults.outlinedButtonColors()
            ) {
                Text(
                    text = if (showAdvanced) "Hide filters" else "More filters",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp
                )
            }

            if (showAdvanced) {
                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = nameQuery,
                    onValueChange = onNameQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Name") },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = speciesQuery,
                        onValueChange = onSpeciesQueryChange,
                        modifier = Modifier.fillMaxWidth(0.48f),
                        label = { Text("Species") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = typeQuery,
                        onValueChange = onTypeQueryChange,
                        modifier = Modifier.fillMaxWidth(0.48f),
                        label = { Text("Type") },
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onResetTextFilters,
                        modifier = Modifier.width(136.dp)
                    ) {
                        Text("Clear text")
                    }
                }
            }

            listStatusMessage?.let { message ->
                Spacer(modifier = Modifier.height(6.dp))
                Card {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Hide",
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = onDismissStatusMessage)
                        )
                    }
                }
            }
        }

        when (listState) {
            ListUiState.Loading -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                }
            }

            is ListUiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = listState.message, style = MaterialTheme.typography.bodyLarge)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = onRetry) {
                        Text(text = "Retry")
                    }
                }
            }

            ListUiState.Empty -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Nothing found",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            is ListUiState.Content -> {
                if (listState.items.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Nothing found",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 150.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        items(
                            items = listState.items,
                            key = { character -> character.id }
                        ) { character ->
                            CharacterCard(
                                character = character,
                                onClick = { onCharacterClick(character.id) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onPrevPage,
                        enabled = listState.pagination.hasPrev,
                        modifier = Modifier.width(112.dp)
                    ) {
                        Text("Back")
                    }
                    Text(
                        text = "${listState.pagination.currentPage} / ${listState.pagination.totalPages}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = onNextPage,
                        enabled = listState.pagination.hasNext,
                        modifier = Modifier.width(112.dp)
                    ) {
                        Text("Next")
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        colors = if (isSelected) {
            ButtonDefaults.buttonColors()
        } else {
            ButtonDefaults.outlinedButtonColors()
        },
        modifier = Modifier.height(32.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 11.sp)
    }
}

@Composable
private fun CharacterCard(
    character: Character,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardDefaults.shape)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            AsyncImage(
                model = character.imageUrl,
                contentDescription = character.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.25f)
                    .clip(MaterialTheme.shapes.medium)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = character.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${character.status} - ${character.species}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
