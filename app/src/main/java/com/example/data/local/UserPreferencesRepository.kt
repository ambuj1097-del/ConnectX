package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "connectx_user_prefs")

data class UserProfileState(
    val isAuthenticated: Boolean = false,
    val displayName: String = "",
    val phoneNumber: String = "",
    val about: String = "Hey there! I am using ConnectX.",
    val avatarUri: String? = null,
    val themeMode: ThemeMode = ThemeMode.DARK
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val IS_AUTHENTICATED = booleanPreferencesKey("is_authenticated")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val PHONE_NUMBER = stringPreferencesKey("phone_number")
        val ABOUT = stringPreferencesKey("about")
        val AVATAR_URI = stringPreferencesKey("avatar_uri")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val userProfile: Flow<UserProfileState> = context.dataStore.data.map { prefs ->
        val themeRaw = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        val themeMode = enumValues<ThemeMode>().firstOrNull { it.name == themeRaw } ?: ThemeMode.DARK
        UserProfileState(
            isAuthenticated = prefs[Keys.IS_AUTHENTICATED] ?: false,
            displayName = prefs[Keys.DISPLAY_NAME] ?: "",
            phoneNumber = prefs[Keys.PHONE_NUMBER] ?: "",
            about = prefs[Keys.ABOUT] ?: "Hey there! I am using ConnectX.",
            avatarUri = prefs[Keys.AVATAR_URI],
            themeMode = themeMode
        )
    }

    suspend fun completeSignIn(displayName: String, phoneNumber: String, avatarUri: String?) {
        context.dataStore.edit { prefs ->
            prefs[Keys.IS_AUTHENTICATED] = true
            prefs[Keys.DISPLAY_NAME] = displayName.trim()
            prefs[Keys.PHONE_NUMBER] = phoneNumber.trim()
            if (!avatarUri.isNullOrBlank()) {
                prefs[Keys.AVATAR_URI] = avatarUri
            }
        }
    }

    suspend fun updateProfile(displayName: String, about: String, avatarUri: String?) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = displayName.trim()
            prefs[Keys.ABOUT] = about.trim()
            if (avatarUri != null) {
                prefs[Keys.AVATAR_URI] = avatarUri
            } else {
                prefs.remove(Keys.AVATAR_URI)
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun logout() {
        context.dataStore.edit { prefs ->
            prefs[Keys.IS_AUTHENTICATED] = false
        }
    }
}
