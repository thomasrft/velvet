package io.freeflix.tv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.model.DefaultProfiles
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.ui.components.BadgePill
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.FreeFlixFocusableSurface
import io.freeflix.tv.ui.theme.FreeFlixColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilePickerScreen(
    profiles: List<UserProfile>,
    isCompact: Boolean,
    onSelectProfile: (UserProfile) -> Unit,
    onAddProfile: (name: String, isKids: Boolean, avatarColorHex: Long) -> Unit = { _, _, _ -> },
    onUpdateProfile: (profileId: String, newName: String, isKids: Boolean, avatarColorHex: Long) -> Unit = { _, _, _, _ -> },
    onDeleteProfile: (profileId: String) -> Unit = {}
) {
    val firstFocusRequester = remember { FocusRequester() }
    var isManaging by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<UserProfile?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!isCompact) {
            runCatching { firstFocusRequester.requestFocus() }
        }
    }

    if (isCreatingNew || editingProfile != null || isManaging) {
        PlatformBackHandler {
            when {
                isCreatingNew -> isCreatingNew = false
                editingProfile != null -> editingProfile = null
                else -> isManaging = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF28101A), FreeFlixColors.Background),
                    radius = 1200f
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isCompact) 24.dp else 64.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 24.dp else 32.dp)
        ) {
            Text(
                text = "VELVET",
                color = FreeFlixColors.VelvetGold,
                fontSize = if (isCompact) 30.sp else 36.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 5.sp
            )

            Text(
                text = if (isManaging) "Gérer les profils" else "Qui regarde ?",
                color = FreeFlixColors.TextPrimary,
                fontSize = if (isCompact) 24.sp else 34.sp,
                fontWeight = FontWeight.Bold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 18.dp else 32.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                profiles.forEachIndexed { idx, profile ->
                    ProfileTile(
                        profile = profile,
                        isCompact = isCompact,
                        isManaging = isManaging,
                        onClick = {
                            if (isManaging) {
                                editingProfile = profile
                            } else {
                                onSelectProfile(profile)
                            }
                        },
                        modifier = if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier
                    )
                }

                if (profiles.size < 6) {
                    AddProfileTile(
                        isCompact = isCompact,
                        onClick = { isCreatingNew = true }
                    )
                }
            }

            FreeFlixButton(
                onClick = { isManaging = !isManaging },
                containerColor = Color.White.copy(alpha = 0.10f),
                focusedContainerColor = Color.White,
                contentColor = FreeFlixColors.TextSecondary,
                focusedContentColor = Color.Black,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = if (isManaging) Icons.Rounded.Check else Icons.Rounded.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isManaging) "Terminer" else "Gérer les profils",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (isCreatingNew || editingProfile != null) {
            val target = editingProfile
            ProfileEditorModal(
                existing = target,
                canDelete = target != null && !target.syncWithStremioCloud && profiles.size > 1,
                isCompact = isCompact,
                onSave = { name, isKids, colorHex ->
                    if (target == null) {
                        onAddProfile(name, isKids, colorHex)
                    } else {
                        onUpdateProfile(target.id, name, isKids, colorHex)
                    }
                    isCreatingNew = false
                    editingProfile = null
                },
                onDelete = {
                    if (target != null) {
                        onDeleteProfile(target.id)
                    }
                    editingProfile = null
                },
                onDismiss = {
                    isCreatingNew = false
                    editingProfile = null
                }
            )
        }
    }
}

@Composable
private fun ProfileTile(
    profile: UserProfile,
    isCompact: Boolean,
    isManaging: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tileSize = if (isCompact) 128.dp else 168.dp
    val avatarBg = Color(profile.avatarColorHex)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FreeFlixFocusableSurface(
            onClick = onClick,
            shape = RoundedCornerShape(20.dp),
            containerColor = avatarBg.copy(alpha = 0.24f),
            focusedContainerColor = avatarBg.copy(alpha = 0.45f),
            contentColor = Color.White,
            focusedContentColor = Color.White,
            focusScale = 1.08f,
            focusBorderWidth = 3.dp,
            modifier = modifier.size(tileSize)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                avatarBg.copy(alpha = 0.92f),
                                avatarBg.copy(alpha = 0.62f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (profile.isKids) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChildCare,
                            contentDescription = profile.name,
                            tint = Color.White,
                            modifier = Modifier.size(if (isCompact) 48.dp else 60.dp)
                        )
                        BadgePill(text = "KIDS", accent = false)
                    }
                } else {
                    Text(
                        text = profile.name.take(1).uppercase(),
                        color = Color.White,
                        fontSize = if (isCompact) 48.dp.value.sp else 62.dp.value.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                if (isManaging) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.46f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.72f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Modifier ${profile.name}",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = profile.name,
                color = FreeFlixColors.TextPrimary,
                fontSize = if (isCompact) 17.sp else 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = when {
                    profile.isKids -> "Espace protégé"
                    profile.syncWithStremioCloud -> "Compte Stremio"
                    else -> "Profil personnel"
                },
                color = FreeFlixColors.TextMuted,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun AddProfileTile(
    isCompact: Boolean,
    onClick: () -> Unit
) {
    val tileSize = if (isCompact) 128.dp else 168.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FreeFlixFocusableSurface(
            onClick = onClick,
            shape = RoundedCornerShape(20.dp),
            containerColor = Color.White.copy(alpha = 0.08f),
            focusedContainerColor = Color.White.copy(alpha = 0.22f),
            contentColor = FreeFlixColors.TextSecondary,
            focusedContentColor = Color.White,
            focusScale = 1.08f,
            focusBorderWidth = 3.dp,
            modifier = Modifier.size(tileSize)
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Ajouter un profil",
                    modifier = Modifier.size(if (isCompact) 44.dp else 54.dp)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "Ajouter",
                color = FreeFlixColors.TextSecondary,
                fontSize = if (isCompact) 17.sp else 20.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Nouveau profil",
                color = FreeFlixColors.TextMuted,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun ProfileEditorModal(
    existing: UserProfile?,
    canDelete: Boolean,
    isCompact: Boolean,
    onSave: (name: String, isKids: Boolean, avatarColorHex: Long) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var isKids by remember(existing?.id) { mutableStateOf(existing?.isKids ?: false) }
    var selectedColor by remember(existing?.id) {
        mutableStateOf(existing?.avatarColorHex ?: DefaultProfiles.AVATAR_PALETTE.first())
    }
    val allowKidsToggle = existing?.syncWithStremioCloud != true

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.86f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(if (isCompact) 340.dp else 440.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(FreeFlixColors.Surface)
                .padding(26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (existing == null) "Nouveau profil" else "Modifier « ${existing.name} »",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 24) name = it },
                label = { Text("Nom du profil") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = FreeFlixColors.NetflixRed,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                    focusedLabelColor = FreeFlixColors.NetflixRed,
                    unfocusedLabelColor = FreeFlixColors.TextSecondary,
                    cursorColor = FreeFlixColors.NetflixRed
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Couleur",
                    color = FreeFlixColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DefaultProfiles.AVATAR_PALETTE.forEach { hex ->
                        val isChosen = hex == selectedColor
                        FreeFlixFocusableSurface(
                            onClick = { selectedColor = hex },
                            shape = CircleShape,
                            containerColor = Color(hex),
                            focusedContainerColor = Color(hex),
                            contentColor = Color.White,
                            focusedContentColor = Color.White,
                            focusScale = 1.12f,
                            modifier = Modifier
                                .size(38.dp)
                                .then(
                                    if (isChosen) Modifier.border(2.5.dp, Color.White, CircleShape)
                                    else Modifier
                                )
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (isChosen) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (allowKidsToggle) {
                FreeFlixFocusableSurface(
                    onClick = { isKids = !isKids },
                    shape = RoundedCornerShape(12.dp),
                    containerColor = if (isKids) Color(0xFF1F9D8B).copy(alpha = 0.24f) else FreeFlixColors.CardSurface,
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.ChildCare, contentDescription = null, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Profil Kids", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("Filtre familial et réglages protégés", fontSize = 11.sp)
                            }
                        }
                        BadgePill(text = if (isKids) "ACTIF" else "NON", accent = isKids)
                    }
                }
            } else {
                Text(
                    text = "Ce profil principal reste synchronisé avec votre bibliothèque cloud Stremio.",
                    color = FreeFlixColors.TextMuted,
                    fontSize = 12.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FreeFlixButton(
                    onClick = onDismiss,
                    containerColor = Color.White.copy(alpha = 0.12f),
                    focusedContainerColor = Color.White,
                    contentColor = FreeFlixColors.TextSecondary,
                    focusedContentColor = Color.Black,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Annuler", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                FreeFlixButton(
                    onClick = { onSave(name, isKids, selectedColor) },
                    enabled = name.isNotBlank(),
                    containerColor = FreeFlixColors.NetflixRed,
                    focusedContainerColor = FreeFlixColors.NetflixRedBright,
                    contentColor = Color.White,
                    focusedContentColor = Color.White,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Enregistrer", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (canDelete) {
                FreeFlixButton(
                    onClick = onDelete,
                    containerColor = Color(0xFF47161E),
                    focusedContainerColor = Color(0xFFC81D3A),
                    contentColor = Color(0xFFFF9AA7),
                    focusedContentColor = Color.White,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Supprimer ce profil", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun ParentalPinModal(
    title: String,
    subtitle: String,
    errorMessage: String?,
    isCompact: Boolean = false,
    onCompletePin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    val firstKeyRequester = remember { FocusRequester() }
    var backPressed by remember { mutableStateOf(false) }

    PlatformBackHandler(enabled = true) { onDismiss() }

    LaunchedEffect(Unit) {
        if (!isCompact) {
            withFrameNanos {}
            runCatching { firstKeyRequester.requestFocus() }
        }
    }

    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            pin = ""
        }
    }

    fun appendDigit(d: String) {
        if (pin.length < 4) {
            val next = pin + d
            pin = next
            if (next.length == 4) {
                onCompletePin(next)
            }
        }
    }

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
                .width(if (isCompact) 320.dp else 390.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(FreeFlixColors.Surface)
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(FreeFlixColors.NetflixRed.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = FreeFlixColors.VelvetGold,
                    modifier = Modifier.size(24.dp)
                )
            }

            Text(
                text = title,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = subtitle,
                color = FreeFlixColors.TextSecondary,
                fontSize = 13.sp
            )

            // 4-digit PIN dots
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { index ->
                    val filled = index < pin.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(
                                if (filled) FreeFlixColors.VelvetGold
                                else Color.White.copy(alpha = 0.22f)
                            )
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    color = Color(0xFFFF6B6B),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEachIndexed { rIdx, digits ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        digits.forEachIndexed { cIdx, digit ->
                            val mod = if (rIdx == 0 && cIdx == 0) {
                                Modifier.focusRequester(firstKeyRequester)
                            } else Modifier
                            PinKeyButton(
                                label = digit,
                                onClick = { appendDigit(digit) },
                                modifier = mod.weight(1f)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FreeFlixFocusableSurface(
                        onClick = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = FreeFlixColors.CardSurface,
                        focusedContainerColor = Color.White,
                        contentColor = FreeFlixColors.TextSecondary,
                        focusedContentColor = Color.Black,
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                contentDescription = "Effacer",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    PinKeyButton(
                        label = "0",
                        onClick = { appendDigit("0") },
                        modifier = Modifier.weight(1f)
                    )

                    FreeFlixButton(
                        onClick = onDismiss,
                        containerColor = Color.White.copy(alpha = 0.10f),
                        focusedContainerColor = Color.White,
                        contentColor = FreeFlixColors.TextSecondary,
                        focusedContentColor = Color.Black,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Text("Annuler", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FreeFlixFocusableSurface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        containerColor = FreeFlixColors.CardSurface,
        focusedContainerColor = Color.White,
        contentColor = Color.White,
        focusedContentColor = Color.Black,
        modifier = modifier.height(50.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
