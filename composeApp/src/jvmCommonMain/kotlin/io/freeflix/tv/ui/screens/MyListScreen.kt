package io.freeflix.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.ui.components.PosterCard
import io.freeflix.tv.ui.theme.FreeFlixColors

@Composable
fun MyListScreen(
    items: List<LibraryItem>,
    isCompact: Boolean,
    onOpenDetail: (MetaPreview) -> Unit
) {
    val horizontalPad = if (isCompact) 18.dp else 48.dp
    val posterWidth = if (isCompact) 118.dp else 152.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FreeFlixColors.Background)
            .padding(top = if (isCompact) 58.dp else 88.dp)
    ) {
        Text(
            text = "Ma liste",
            color = FreeFlixColors.TextPrimary,
            fontSize = if (isCompact) 22.sp else 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = horizontalPad, vertical = 12.dp)
        )

        if (items.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Votre liste est vide. Ajoutez des films ou séries depuis leur fiche.",
                    color = FreeFlixColors.TextSecondary,
                    fontSize = 16.sp
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = posterWidth),
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { "grid_${it.id}" }) { item ->
                    PosterCard(
                        title = item.name,
                        posterUrl = item.poster ?: item.background,
                        subtitle = if (item.type == "series") "Série" else "Film",
                        cardWidth = posterWidth,
                        onClick = {
                            onOpenDetail(
                                MetaPreview(
                                    id = item.id,
                                    type = item.type,
                                    name = item.name,
                                    poster = item.poster,
                                    background = item.background,
                                    logo = item.logo
                                )
                            )
                        }
                    )
                }
            }
        }
    }
}
