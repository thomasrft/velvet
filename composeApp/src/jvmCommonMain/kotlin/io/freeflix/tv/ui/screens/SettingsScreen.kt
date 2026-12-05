package io.freeflix.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
import io.freeflix.tv.data.prefs.PreferredQuality
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.data.prefs.UserSettings
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.theme.FreeFlixColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    activeProfile: UserProfile,
    settings: UserSettings,
    addonsCount: Int,
    isCompact: Boolean,
    onSetQuality: (PreferredQuality) -> Unit,
    onSetLanguage: (PreferredLanguage) -> Unit,
    onSetAudioMode: (PreferredAudioMode) -> Unit,
    onSetAutoSubsFrench: (Boolean) -> Unit,
    onSetTrailerAutoplayMode: (TrailerAutoplayMode) -> Unit,
    onSetParentalPinEnabled: (Boolean) -> Unit,
    onChangeParentalPin: (String) -> Unit,
    onSwitchProfile: () -> Unit,
    onRefreshAddons: () -> Unit,
    onLogout: () -> Unit
) {
    val effective = settings.forProfile(activeProfile)
    val horizontalPad = if (isCompact) 18.dp else 48.dp
    var showChangePinModal by remember { mutableStateOf(false) }
    var pinSavedNotice by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(FreeFlixColors.Background)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = horizontalPad,
                    end = horizontalPad,
                    top = if (isCompact) 66.dp else 94.dp,
                    bottom = 36.dp
                ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = "Réglages Velvet",
                color = FreeFlixColors.TextPrimary,
                fontSize = if (isCompact) 24.sp else 28.sp,
                fontWeight = FontWeight.Bold
            )

            SettingsCard(
                title = "Profil actif : ${activeProfile.name}",
                subtitle = if (activeProfile.syncWithStremioCloud) {
                    "Synchronisé avec votre bibliothèque Stremio"
                } else {
                    "Ma liste, reprises et suggestions propres à ${activeProfile.name}"
                },
                isCompact = isCompact
            ) {
                FreeFlixButton(
                    onClick = onSwitchProfile,
                    containerColor = Color.White.copy(alpha = 0.14f),
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black
                ) {
                    Text("Changer de profil", fontWeight = FontWeight.SemiBold)
                }
            }

            SettingsCard(
                title = "Qualité prioritaire · ${activeProfile.name}",
                subtitle = "Choisit automatiquement la résolution cible parmi vos flux Debrid.",
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreferredQuality.entries.forEach { quality ->
                        ChoiceButton(
                            label = quality.label,
                            selected = effective.preferredQuality == quality,
                            onClick = { onSetQuality(quality) }
                        )
                    }
                }
            }

            SettingsCard(
                title = "Langue préférée · ${activeProfile.name}",
                subtitle = "Langue cible pour l'audio, la détection de VO native et les sous-titres.",
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreferredLanguage.entries.forEach { lang ->
                        ChoiceButton(
                            label = lang.label,
                            selected = effective.preferredLanguage == lang,
                            onClick = { onSetLanguage(lang) }
                        )
                    }
                }
            }

            SettingsCard(
                title = "Mode audio · ${activeProfile.name}",
                subtitle = "Privilégie la VO avec sous-titres, la piste doublée, ou la VO pure sans sous-titres.",
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreferredAudioMode.entries.forEach { mode ->
                        ChoiceButton(
                            label = mode.label,
                            selected = effective.preferredAudioMode == mode,
                            onClick = { onSetAudioMode(mode) }
                        )
                    }
                }
            }

            SettingsCard(
                title = "Sous-titres automatiques (${effective.preferredLanguage.label}) · ${activeProfile.name}",
                subtitle = "Active les sous-titres ${effective.preferredLanguage.label} en mode VO + Sous-titres (coupés automatiquement si l'audio est déjà en ${effective.preferredLanguage.label}).",
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceButton(
                        label = "Activés",
                        selected = effective.autoSubtitlesFrench,
                        onClick = { onSetAutoSubsFrench(true) }
                    )
                    ChoiceButton(
                        label = "Désactivés",
                        selected = !effective.autoSubtitlesFrench,
                        onClick = { onSetAutoSubsFrench(false) }
                    )
                }
            }

            SettingsCard(
                title = "Bandes-annonces en autoplay",
                subtitle = "Lecture automatique en arrière-plan sur l'accueil et les fiches (Android / TV).",
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TrailerAutoplayMode.entries.forEach { mode ->
                        ChoiceButton(
                            label = mode.label,
                            selected = settings.trailerAutoplayMode == mode,
                            onClick = { onSetTrailerAutoplayMode(mode) }
                        )
                    }
                }
            }

            SettingsCard(
                title = "Contrôle parental (Mode Kids)",
                subtitle = buildString {
                    append("Code PIN à 4 chiffres demandé pour quitter le profil Kids")
                    if (pinSavedNotice) append(" · Nouveau code enregistré")
                },
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceButton(
                        label = if (settings.parentalPinEnabled) "PIN activé" else "PIN désactivé",
                        selected = settings.parentalPinEnabled,
                        onClick = { onSetParentalPinEnabled(!settings.parentalPinEnabled) }
                    )
                    FreeFlixButton(
                        onClick = {
                            pinSavedNotice = false
                            showChangePinModal = true
                        },
                        containerColor = Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black
                    ) {
                        Text("Modifier le code PIN", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            SettingsCard(
                title = "Compte Stremio synchronisé",
                subtitle = "${settings.userEmail ?: "Compte lié"} · $addonsCount addons actifs",
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FreeFlixButton(
                        onClick = onRefreshAddons,
                        containerColor = Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black
                    ) {
                        Text("Actualiser les addons", fontWeight = FontWeight.SemiBold)
                    }

                    FreeFlixButton(
                        onClick = onLogout,
                        containerColor = Color(0xFF5C151B),
                        focusedContainerColor = FreeFlixColors.NetflixRed,
                        contentColor = Color.White,
                        focusedContentColor = Color.White
                    ) {
                        Text("Se déconnecter", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Velvet · Client cinéma multiplateforme open-source (Google TV, Android & Desktop) compatible Stremio & Debrid HTTP",
                color = FreeFlixColors.TextMuted,
                fontSize = 13.sp
            )
        }

        if (showChangePinModal) {
            ParentalPinModal(
                title = "Nouveau code PIN",
                subtitle = "Entrez un nouveau code à 4 chiffres pour le profil Kids.",
                errorMessage = null,
                isCompact = isCompact,
                onCompletePin = { newPin ->
                    onChangeParentalPin(newPin)
                    pinSavedNotice = true
                    showChangePinModal = false
                },
                onDismiss = { showChangePinModal = false }
            )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String,
    isCompact: Boolean,
    content: @Composable () -> Unit
) {
    if (isCompact) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(FreeFlixColors.Surface)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    color = FreeFlixColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = FreeFlixColors.TextSecondary,
                    fontSize = 13.sp
                )
            }
            content()
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(FreeFlixColors.Surface)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    color = FreeFlixColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = FreeFlixColors.TextSecondary,
                    fontSize = 14.sp
                )
            }
            content()
        }
    }
}

@Composable
private fun ChoiceButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FreeFlixButton(
        onClick = onClick,
        containerColor = if (selected) FreeFlixColors.NetflixRed else Color.White.copy(alpha = 0.12f),
        focusedContainerColor = if (selected) FreeFlixColors.NetflixRedBright else Color.White,
        contentColor = Color.White,
        focusedContentColor = if (selected) Color.White else Color.Black
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
