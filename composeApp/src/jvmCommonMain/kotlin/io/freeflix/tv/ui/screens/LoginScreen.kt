package io.freeflix.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.freeflix.tv.ui.LoginUiState
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.theme.FreeFlixColors

@Composable
fun LoginScreen(
    state: LoginUiState,
    isCompact: Boolean,
    onStartLinkFlow: () -> Unit,
    onStopLinkFlow: () -> Unit,
    onEmailLogin: (String, String) -> Unit
) {
    // On mobile phone, start with Email login by default; on TV/Desktop, start with QR/Code
    var showEmailMode by remember(isCompact) { mutableStateOf(isCompact) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    LaunchedEffect(showEmailMode) {
        if (!showEmailMode) {
            onStartLinkFlow()
        } else {
            onStopLinkFlow()
        }
    }

    DisposableEffect(Unit) {
        onDispose { onStopLinkFlow() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF280B10), FreeFlixColors.Background),
                    radius = 1200f
                )
            )
            .padding(horizontal = if (isCompact) 20.dp else 64.dp, vertical = if (isCompact) 28.dp else 48.dp)
    ) {
        if (isCompact) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(12.dp))
                LoginBrandSection(
                    isCompact = true,
                    showEmailMode = showEmailMode,
                    onToggleMode = { showEmailMode = !showEmailMode }
                )
                LoginCardSection(
                    state = state,
                    showEmailMode = showEmailMode,
                    email = email,
                    password = password,
                    onEmailChange = { email = it },
                    onPasswordChange = { password = it },
                    onStartLinkFlow = onStartLinkFlow,
                    onEmailLogin = { onEmailLogin(email, password) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LoginBrandSection(
                    isCompact = false,
                    showEmailMode = showEmailMode,
                    onToggleMode = { showEmailMode = !showEmailMode },
                    modifier = Modifier.weight(1f)
                )
                LoginCardSection(
                    state = state,
                    showEmailMode = showEmailMode,
                    email = email,
                    password = password,
                    onEmailChange = { email = it },
                    onPasswordChange = { password = it },
                    onStartLinkFlow = onStartLinkFlow,
                    onEmailLogin = { onEmailLogin(email, password) },
                    modifier = Modifier.weight(0.95f)
                )
            }
        }
    }
}

@Composable
private fun LoginBrandSection(
    isCompact: Boolean,
    showEmailMode: Boolean,
    onToggleMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
    ) {
        Text(
            text = "VELVET",
            color = FreeFlixColors.VelvetGold,
            fontSize = if (isCompact) 34.sp else 44.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 5.sp
        )
        Text(
            text = "Votre cinéma Stremio, simple et rapide.",
            color = FreeFlixColors.TextPrimary,
            fontSize = if (isCompact) 22.sp else 26.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = if (isCompact) 28.sp else 34.sp
        )
        Text(
            text = "Connectez votre compte Stremio pour retrouver vos addons Debrid, votre bibliothèque et reprendre vos films & séries en 1 clic.",
            color = FreeFlixColors.TextSecondary,
            fontSize = if (isCompact) 14.sp else 16.sp,
            lineHeight = if (isCompact) 20.sp else 23.sp
        )

        if (!showEmailMode) {
            Spacer(modifier = Modifier.height(4.dp))
            StepRow("1", "Ouvrez link.stremio.com sur votre téléphone ou PC")
            StepRow("2", "Connectez-vous à votre compte Stremio si besoin")
            StepRow("3", "Scannez le QR code ou entrez le code affiché")
        }

        Spacer(modifier = Modifier.height(6.dp))

        FreeFlixButton(
            onClick = onToggleMode,
            containerColor = Color.White.copy(alpha = 0.14f),
            focusedContainerColor = Color.White,
            contentColor = Color.White,
            focusedContentColor = Color.Black
        ) {
            Text(
                text = if (showEmailMode) "Utiliser le QR code / code rapide" else "Connexion par email & mot de passe",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun LoginCardSection(
    state: LoginUiState,
    showEmailMode: Boolean,
    email: String,
    password: String,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onStartLinkFlow: () -> Unit,
    onEmailLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(FreeFlixColors.Surface)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!showEmailMode) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (state.isLoadingCode) {
                    CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                    Text(
                        text = "Génération du code de liaison…",
                        color = FreeFlixColors.TextSecondary,
                        fontSize = 15.sp
                    )
                } else if (state.linkCode != null) {
                    Box(
                        modifier = Modifier
                            .size(180.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = state.linkCode.qrcode,
                            contentDescription = "QR code de connexion Stremio",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Text(
                        text = state.linkCode.code.toCharArray().joinToString("  "),
                        color = FreeFlixColors.TextPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 4.sp
                    )

                    Text(
                        text = state.linkCode.link.ifBlank { "https://link.stremio.com" },
                        color = FreeFlixColors.TextSecondary,
                        fontSize = 14.sp
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = FreeFlixColors.NetflixRed,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "En attente de validation…",
                            color = FreeFlixColors.TextMuted,
                            fontSize = 13.sp
                        )
                    }
                }

                state.errorMessage?.let { err ->
                    Text(
                        text = err,
                        color = Color(0xFFFF6B6B),
                        fontSize = 14.sp
                    )
                }

                FreeFlixButton(
                    onClick = onStartLinkFlow,
                    containerColor = FreeFlixColors.NetflixRed,
                    focusedContainerColor = FreeFlixColors.NetflixRedBright,
                    contentColor = Color.White,
                    focusedContentColor = Color.White
                ) {
                    Text(
                        text = "Nouveau code",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Connexion Stremio",
                    color = FreeFlixColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = onEmailChange,
                    label = { Text("Email Stremio") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    colors = textFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    label = { Text("Mot de passe") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    colors = textFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                state.errorMessage?.let { err ->
                    Text(
                        text = err,
                        color = Color(0xFFFF6B6B),
                        fontSize = 14.sp
                    )
                }

                FreeFlixButton(
                    onClick = onEmailLogin,
                    enabled = !state.isLoggingIn,
                    containerColor = FreeFlixColors.NetflixRed,
                    focusedContainerColor = FreeFlixColors.NetflixRedBright,
                    contentColor = Color.White,
                    focusedContentColor = Color.White,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (state.isLoggingIn) "Connexion…" else "Se connecter",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StepRow(number: String, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(50))
                .background(FreeFlixColors.NetflixRed),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = text,
            color = FreeFlixColors.TextSecondary,
            fontSize = 14.sp
        )
    }
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = FreeFlixColors.NetflixRed,
    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
    focusedLabelColor = FreeFlixColors.NetflixRed,
    unfocusedLabelColor = FreeFlixColors.TextSecondary,
    cursorColor = FreeFlixColors.NetflixRed
)
