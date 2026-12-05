package io.freeflix.tv.data.model

import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    val id: String,
    val name: String,
    val isKids: Boolean,
    val avatarColorHex: Long,
    val syncWithStremioCloud: Boolean
)

object DefaultProfiles {
    val PRIMARY = UserProfile(
        id = "primary",
        name = "Principal",
        isKids = false,
        avatarColorHex = 0xFFC81D3AL,
        syncWithStremioCloud = true
    )
    val SECOND = UserProfile(
        id = "profile_2",
        name = "Profil 2",
        isKids = false,
        avatarColorHex = 0xFF8B429EL,
        syncWithStremioCloud = false
    )
    val KIDS = UserProfile(
        id = "kids",
        name = "Kids",
        isKids = true,
        avatarColorHex = 0xFF1F9D8BL,
        syncWithStremioCloud = false
    )

    val AVATAR_PALETTE: List<Long> = listOf(
        0xFFC81D3AL,
        0xFF8B429EL,
        0xFF1F9D8BL,
        0xFF2D6CDFL,
        0xFFD97706L,
        0xFFE11D48L
    )

    val ALL: List<UserProfile> = listOf(PRIMARY, SECOND, KIDS)

    fun byId(id: String?): UserProfile? = ALL.firstOrNull { it.id == id }
}

@Serializable
data class ProfilePreferencesData(
    val preferredQuality: String = "UHD_4K",
    val preferredLanguage: String = "FRENCH",
    val preferredAudioMode: String = "VOSTFR",
    val autoSubtitlesFrench: Boolean = true,
    val myList: List<LibraryItem> = emptyList(),
    val watchProgress: List<LibraryItem> = emptyList()
)
