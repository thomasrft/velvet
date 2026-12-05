package io.freeflix.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.ui.SearchUiState
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.PosterCard
import io.freeflix.tv.ui.theme.FreeFlixColors

@Composable
fun SearchScreen(
    state: SearchUiState,
    isCompact: Boolean,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenDetail: (MetaPreview) -> Unit
) {
    val horizontalPad = if (isCompact) 18.dp else 48.dp
    val posterWidth = if (isCompact) 124.dp else 152.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FreeFlixColors.Background)
            .padding(top = if (isCompact) 58.dp else 88.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = { Text("Rechercher un film ou une série…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = FreeFlixColors.NetflixRed,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                    focusedPlaceholderColor = FreeFlixColors.TextMuted,
                    unfocusedPlaceholderColor = FreeFlixColors.TextMuted,
                    cursorColor = FreeFlixColors.NetflixRed
                ),
                modifier = Modifier.weight(1f)
            )

            FreeFlixButton(
                onClick = onSearch,
                containerColor = FreeFlixColors.NetflixRed,
                focusedContainerColor = FreeFlixColors.NetflixRedBright,
                contentColor = Color.White,
                focusedContentColor = Color.White
            ) {
                Icon(imageVector = Icons.Rounded.Search, contentDescription = "Rechercher")
                if (!isCompact) {
                    Text(
                        text = "Rechercher",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }

        when {
            state.isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                }
            }

            state.hasSearched && state.movies.isEmpty() && state.series.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aucun résultat pour « ${state.query} ».",
                        color = FreeFlixColors.TextSecondary,
                        fontSize = 17.sp
                    )
                }
            }

            !state.hasSearched -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tapez un titre ci-dessus pour explorer vos catalogues Stremio.",
                        color = FreeFlixColors.TextMuted,
                        fontSize = 15.sp
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 36.dp)
                ) {
                    if (state.movies.isNotEmpty()) {
                        item(key = "search_movies") {
                            RowSectionHeader("Films", isCompact = isCompact)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                            ) {
                                items(state.movies, key = { "sm_${it.id}" }) { item ->
                                    PosterCard(
                                        title = item.name,
                                        posterUrl = item.bestPosterUrl,
                                        subtitle = item.releaseInfo,
                                        cardWidth = posterWidth,
                                        onClick = { onOpenDetail(item) }
                                    )
                                }
                            }
                        }
                    }

                    if (state.series.isNotEmpty()) {
                        item(key = "search_series") {
                            RowSectionHeader("Séries", isCompact = isCompact)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                            ) {
                                items(state.series, key = { "ss_${it.id}" }) { item ->
                                    PosterCard(
                                        title = item.name,
                                        posterUrl = item.bestPosterUrl,
                                        subtitle = item.releaseInfo,
                                        cardWidth = posterWidth,
                                        onClick = { onOpenDetail(item) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
