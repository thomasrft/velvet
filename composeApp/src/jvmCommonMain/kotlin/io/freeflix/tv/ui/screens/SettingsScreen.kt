package io.freeflix.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.api.AppUpdateState
import io.freeflix.tv.data.domain.CsvImportState
import io.freeflix.tv.data.model.DefaultProfiles
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.data.prefs.AutoFrameRateMode
import io.freeflix.tv.data.prefs.DolbyVisionPolicy
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
import io.freeflix.tv.data.prefs.PreferredQuality
import io.freeflix.tv.data.prefs.SubtitleStyleConfig
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.data.prefs.UserSettings
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    activeProfile: UserProfile,
    settings: UserSettings,
    addonsCount: Int,
    isCompact: Boolean,
    onSetQuality: (PreferredQuality) -> Unit,
    onSetLanguage: (PreferredLanguage) -> Unit = {},
    onSetAudioMode: (PreferredAudioMode) -> Unit,
    onSetHideUnavailable: (Boolean) -> Unit,
    onSetKidsHideUnavailable: (Boolean) -> Unit,
    onClearAvailabilityCache: () -> Unit,
    onSetAutoSubsFrench: (Boolean) -> Unit,
    onSetSubtitleStyle: (SubtitleStyleConfig) -> Unit,
    onSetTrailerAutoplayMode: (TrailerAutoplayMode) -> Unit = {},
    onSetDolbyVisionPolicy: (DolbyVisionPolicy) -> Unit = {},
    onSetAutoFrameRateMode: (AutoFrameRateMode) -> Unit = {},
    onSetNightModeEnabled: (Boolean) -> Unit = {},
    onSetParentalPinEnabled: (Boolean) -> Unit,
    onChangeParentalPin: (String) -> Unit,
    onSwitchProfile: () -> Unit,
    onRefreshAddons: () -> Unit,
    onLogout: () -> Unit,
    currentVersionName: String = "1.3.0",
    updateState: AppUpdateState = AppUpdateState.Idle,
    supportsInAppApkInstall: Boolean = false,
    onSetUpdateSourceUrl: (String) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    csvImportState: CsvImportState = CsvImportState.Idle,
    onImportNetflixCsv: (String) -> Unit = {},
    onCsvPickerError: (String) -> Unit = {},
    contentFocusRequester: FocusRequester = remember { FocusRequester() },
    onScrollStateChanged: (isAtTop: Boolean) -> Unit = {},
    onMoveUpToTopBar: (() -> Boolean)? = null
) {
    val effective = settings.forProfile(activeProfile)
    val horizontalPad = if (isCompact) 18.dp else 48.dp
    var showChangePinModal by remember { mutableStateOf(false) }
    var showUpdateSourceModal by remember { mutableStateOf(false) }
    var pinSavedNotice by remember { mutableStateOf(false) }
    var cacheClearedNotice by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val launchCsvPicker = rememberCsvFilePicker(
        onFileLoaded = onImportNetflixCsv,
        onError = onCsvPickerError
    )

    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value < 40 }
            .distinctUntilChanged()
            .collect { onScrollStateChanged(it) }
    }

    Box(modifier = Modifier.fillMaxSize().background(FreeFlixColors.Background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (isCompact) 58.dp else 88.dp)
                .verticalScroll(scrollState)
                .padding(
                    start = horizontalPad,
                    end = horizontalPad,
                    top = 16.dp,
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
                    focusedContentColor = Color.Black,
                    modifier = Modifier
                        .focusRequester(contentFocusRequester)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                onMoveUpToTopBar?.invoke() == true
                            } else false
                        }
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
                title = "Masquer les contenus indisponibles · ${activeProfile.name}",
                subtitle = when (effective.preferredAudioMode) {
                    PreferredAudioMode.VF ->
                        "Cache automatiquement les films et séries sans flux ${effective.preferredLanguage.label} / MULTI en 1080p+."
                    PreferredAudioMode.VOSTFR ->
                        "Cache automatiquement les films et séries sans flux 1080p+ compatibles VO + sous-titres."
                    PreferredAudioMode.ORIGINAL_ONLY ->
                        "Cache automatiquement les films et séries sans flux 1080p+ en version originale."
                },
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceButton(
                        label = "Activé",
                        selected = effective.hideUnavailableContent,
                        onClick = { onSetHideUnavailable(true) }
                    )
                    ChoiceButton(
                        label = "Désactivé",
                        selected = !effective.hideUnavailableContent,
                        onClick = { onSetHideUnavailable(false) }
                    )
                }
            }

            SettingsCard(
                title = "Sous-titres automatiques (${effective.preferredLanguage.label}) · ${activeProfile.name}",
                subtitle = "Active les sous-titres ${effective.preferredLanguage.label} en mode VO + Sous-titres (coupés si l'audio est déjà en ${effective.preferredLanguage.label}).",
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(FreeFlixColors.Surface)
                    .padding(horizontal = if (isCompact) 18.dp else 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Apparence des sous-titres · ${activeProfile.name}",
                        color = FreeFlixColors.TextPrimary,
                        fontSize = if (isCompact) 17.sp else 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Personnalisez la taille, la couleur, la lisibilité et la position (modifiable aussi en cours de lecture).",
                        color = FreeFlixColors.TextSecondary,
                        fontSize = if (isCompact) 13.sp else 14.sp
                    )
                }
                SubtitleStylePreviewStrip(style = effective.subtitleStyle)
                SubtitleStyleControls(
                    style = effective.subtitleStyle,
                    onUpdateStyle = onSetSubtitleStyle,
                    isCompact = isCompact
                )
            }

            SettingsCard(
                title = "HDR & Dolby Vision",
                subtitle = "Évite les écrans verts/violets sur les TV non compatibles Dolby Vision.",
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DolbyVisionPolicy.entries.forEach { policy ->
                        ChoiceButton(
                            label = policy.label,
                            selected = settings.dolbyVisionPolicy == policy,
                            onClick = { onSetDolbyVisionPolicy(policy) }
                        )
                    }
                }
            }

            SettingsCard(
                title = "Fréquence d'image auto (24 Hz)",
                subtitle = "Adapte la fréquence de la TV (23,976 / 24 Hz) pour supprimer les saccades.",
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AutoFrameRateMode.entries.forEach { mode ->
                        ChoiceButton(
                            label = mode.label,
                            selected = settings.autoFrameRateMode == mode,
                            onClick = { onSetAutoFrameRateMode(mode) }
                        )
                    }
                }
            }

            SettingsCard(
                title = "Mode Nuit (Voix claires)",
                subtitle = "Réhausse les dialogues et atténue les pics sonores sur Android.",
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceButton(
                        label = "Activé",
                        selected = settings.nightModeEnabled,
                        onClick = { onSetNightModeEnabled(true) }
                    )
                    ChoiceButton(
                        label = "Désactivé",
                        selected = !settings.nightModeEnabled,
                        onClick = { onSetNightModeEnabled(false) }
                    )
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

            val kidsHideUnavailable = settings.forProfile(DefaultProfiles.KIDS).hideUnavailableContent
            SettingsCard(
                title = "Filtre strict Kids (VF · 1080p+)",
                subtitle = "Masque sur le profil Kids tout contenu uniquement en anglais, non étiqueté ou en basse qualité.",
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceButton(
                        label = "Activé",
                        selected = kidsHideUnavailable,
                        onClick = { onSetKidsHideUnavailable(true) }
                    )
                    ChoiceButton(
                        label = "Désactivé",
                        selected = !kidsHideUnavailable,
                        onClick = { onSetKidsHideUnavailable(false) }
                    )
                }
            }

            SettingsCard(
                title = "Compte Stremio synchronisé",
                subtitle = buildString {
                    append("${settings.userEmail ?: "Compte lié"} · $addonsCount addons actifs")
                    if (cacheClearedNotice) append(" · Cache des sources vidé")
                },
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FreeFlixButton(
                        onClick = {
                            cacheClearedNotice = false
                            onRefreshAddons()
                        },
                        containerColor = Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black
                    ) {
                        Text("Actualiser les addons", fontWeight = FontWeight.SemiBold)
                    }

                    FreeFlixButton(
                        onClick = {
                            onClearAvailabilityCache()
                            cacheClearedNotice = true
                        },
                        containerColor = Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black
                    ) {
                        Text("Vider le cache des sources", fontWeight = FontWeight.SemiBold)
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

            val updateSubtitle = when (updateState) {
                is AppUpdateState.Idle -> {
                    if (settings.updateSourceUrl.isBlank()) {
                        "Aucune source configurée (dépôt GitHub « user/repo » ou URL update.json LAN)."
                    } else {
                        "Source : ${settings.updateSourceUrl}"
                    }
                }
                is AppUpdateState.Checking -> "Vérification des mises à jour en cours…"
                is AppUpdateState.UpToDate -> "Votre application est à jour (v$currentVersionName)."
                is AppUpdateState.Available -> buildString {
                    append("Nouvelle version v${updateState.info.versionName} disponible !")
                    updateState.info.releaseNotes?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }?.let {
                        append(" — ").append(it.take(80))
                    }
                }
                is AppUpdateState.Downloading ->
                    "Téléchargement de v${updateState.info.versionName}… ${updateState.progressPercent}%"
                is AppUpdateState.ReadyToInstall -> updateState.message
                is AppUpdateState.Error -> updateState.message
            }

            SettingsCard(
                title = "Mises à jour · v$currentVersionName",
                subtitle = updateSubtitle,
                isCompact = isCompact
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (updateState is AppUpdateState.Available || updateState is AppUpdateState.ReadyToInstall) {
                        FreeFlixButton(
                            onClick = onInstallUpdate,
                            containerColor = FreeFlixColors.NetflixRed,
                            focusedContainerColor = FreeFlixColors.NetflixRedBright,
                            contentColor = Color.White,
                            focusedContentColor = Color.White
                        ) {
                            Text(
                                text = if (supportsInAppApkInstall) "Télécharger & installer" else "Télécharger",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    val isBusy = updateState is AppUpdateState.Checking || updateState is AppUpdateState.Downloading
                    FreeFlixButton(
                        onClick = onCheckForUpdates,
                        enabled = !isBusy,
                        containerColor = Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black
                    ) {
                        Text(
                            text = if (isBusy) "En cours…" else "Vérifier maintenant",
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    FreeFlixButton(
                        onClick = { showUpdateSourceModal = true },
                        containerColor = Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black
                    ) {
                        Text("Source de MAJ", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            val syncNote = if (activeProfile.syncWithStremioCloud) {
                "Profil « ${activeProfile.name} » synchronisé via Stremio Cloud (Mac, Android et Google TV)."
            } else {
                "Profil « ${activeProfile.name} » stocké localement sur cet appareil."
            }
            val csvSubtitle = when (csvImportState) {
                is CsvImportState.Idle ->
                    "Importez « NetflixViewingHistory.csv » (Compte Netflix > Profil > Activité d'écoute). $syncNote"
                is CsvImportState.Running -> {
                    val p = csvImportState.progress
                    "Import en cours (${p.processed}/${p.total}) : ${p.currentTitle}"
                }
                is CsvImportState.Completed -> {
                    val s = csvImportState.summary
                    val syncSuffix = if (s.syncedToCloud) "Synchronisé sur Stremio Cloud." else "Enregistré localement."
                    val skippedNote = if (s.skippedTitles.isNotEmpty()) {
                        " · ${s.skippedTitles.size} non trouvé(s)"
                    } else ""
                    "Import terminé : ${s.matchedMovies} film(s), ${s.matchedSeries} série(s) (${s.markedEpisodes} épisode(s))$skippedNote. $syncSuffix"
                }
                is CsvImportState.Error -> csvImportState.message
            }

            SettingsCard(
                title = "Import historique Netflix (CSV)",
                subtitle = csvSubtitle,
                isCompact = isCompact
            ) {
                val isImporting = csvImportState is CsvImportState.Running
                FreeFlixButton(
                    onClick = launchCsvPicker,
                    enabled = !isImporting,
                    containerColor = Color.White.copy(alpha = 0.14f),
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black
                ) {
                    Text(
                        text = if (isImporting) "Importation…" else "Importer NetflixViewingHistory.csv",
                        fontWeight = FontWeight.SemiBold
                    )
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

        if (showUpdateSourceModal) {
            UpdateSourceModal(
                initialUrl = settings.updateSourceUrl,
                isCompact = isCompact,
                onSave = { nextUrl ->
                    onSetUpdateSourceUrl(nextUrl)
                    showUpdateSourceModal = false
                },
                onDismiss = { showUpdateSourceModal = false }
            )
        }
    }
}

@Composable
private fun UpdateSourceModal(
    initialUrl: String,
    isCompact: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(initialUrl) { mutableStateOf(initialUrl) }
    var backPressed by remember { mutableStateOf(false) }

    PlatformBackHandler(enabled = true) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                val isBackKey = event.key == Key.Back ||
                    event.key == Key.Escape ||
                    event.key == Key.ButtonB
                if (!isBackKey) return@onPreviewKeyEvent false
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        backPressed = true
                        true
                    }
                    KeyEventType.KeyUp -> {
                        if (backPressed) {
                            backPressed = false
                            onDismiss()
                            true
                        } else false
                    }
                    else -> false
                }
            }
            .background(Color.Black.copy(alpha = 0.86f))
            .pointerInput(Unit) { detectTapGestures(onTap = { onDismiss() }) },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(if (isCompact) 340.dp else 540.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(FreeFlixColors.Surface)
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Source de mise à jour OTA",
                color = FreeFlixColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Entrez un dépôt GitHub (ex. monpseudo/velvet) ou une URL locale/HTTP vers update.json (ex. http://192.168.1.20:8787/update.json).",
                color = FreeFlixColors.TextSecondary,
                fontSize = 13.sp
            )
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                placeholder = { Text("owner/repo ou http://192.168.x.x:8787/update.json") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave(draft) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = FreeFlixColors.NetflixRed,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                    focusedPlaceholderColor = FreeFlixColors.TextMuted,
                    unfocusedPlaceholderColor = FreeFlixColors.TextMuted,
                    cursorColor = FreeFlixColors.NetflixRed
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FreeFlixButton(
                    onClick = { onSave(draft) },
                    containerColor = FreeFlixColors.NetflixRed,
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black
                ) {
                    Text("Enregistrer", fontWeight = FontWeight.Bold)
                }
                if (draft.isNotBlank()) {
                    FreeFlixButton(
                        onClick = { onSave("") },
                        containerColor = Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black
                    ) {
                        Text("Effacer")
                    }
                }
                FreeFlixButton(
                    onClick = onDismiss,
                    containerColor = Color.White.copy(alpha = 0.14f),
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black
                ) {
                    Text("Annuler")
                }
            }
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
