package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AuthPreference
import com.example.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "vaultcard_ui_prefs")

class ThemePreferencesRepository(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val authPrefKey = stringPreferencesKey("auth_preference")
    private val onboardingSeenKey = booleanPreferencesKey("has_seen_onboarding")
    private val securitySetupDoneKey = booleanPreferencesKey("has_configured_security_lock")

    val themeMode: Flow<ThemeMode> = context.themeDataStore.data.map { prefs ->
        ThemeMode.fromStored(prefs[themeKey])
    }

    val authPreference: Flow<AuthPreference> = context.themeDataStore.data.map { prefs ->
        AuthPreference.fromStored(prefs[authPrefKey])
    }

    val hasSeenOnboarding: Flow<Boolean> = context.themeDataStore.data.map { prefs ->
        prefs[onboardingSeenKey] ?: false
    }

    val hasConfiguredSecurity: Flow<Boolean> = context.themeDataStore.data.map { prefs ->
        prefs[securitySetupDoneKey] ?: false
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.themeDataStore.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }

    suspend fun setAuthPreference(preference: AuthPreference) {
        context.themeDataStore.edit { prefs ->
            prefs[authPrefKey] = preference.name
            prefs[securitySetupDoneKey] = true
        }
    }

    suspend fun markOnboardingSeen() {
        context.themeDataStore.edit { prefs ->
            prefs[onboardingSeenKey] = true
        }
    }

    suspend fun markSecurityConfigured() {
        context.themeDataStore.edit { prefs ->
            prefs[securitySetupDoneKey] = true
        }
    }
}
