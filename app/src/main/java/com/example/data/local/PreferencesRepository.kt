package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettingsState
import com.example.model.CreatorProfile
import com.example.model.ExportResolution
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "jarvis_studio_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
        val LOW_MEM_MODE = booleanPreferencesKey("low_mem_mode")
        val BEAT_SNAP = booleanPreferencesKey("beat_snap")
        val DEFAULT_RES = stringPreferencesKey("default_res")
        val DEFAULT_FPS = intPreferencesKey("default_fps")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val PROFILE_HANDLE = stringPreferencesKey("profile_handle")
        val PROFILE_SIGNED_IN = booleanPreferencesKey("profile_signed_in")
        val PRO_PREVIEW = booleanPreferencesKey("pro_preview")
    }

    val settingsFlow: Flow<AppSettingsState> = context.jarvisDataStore.data.map { prefs ->
        AppSettingsState(
            autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true,
            lowMemorySafeMode = prefs[Keys.LOW_MEM_MODE] ?: false,
            beatSnapEnabled = prefs[Keys.BEAT_SNAP] ?: true,
            defaultResolution = ExportResolution.fromId(prefs[Keys.DEFAULT_RES] ?: "1080p"),
            defaultFps = prefs[Keys.DEFAULT_FPS] ?: 30,
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false
        )
    }

    val profileFlow: Flow<CreatorProfile> = context.jarvisDataStore.data.map { prefs ->
        CreatorProfile(
            displayName = prefs[Keys.PROFILE_NAME] ?: "Local Creator",
            handle = prefs[Keys.PROFILE_HANDLE] ?: "@jarvis_editor",
            isSignedInLocally = prefs[Keys.PROFILE_SIGNED_IN] ?: true,
            isProPreviewEnabled = prefs[Keys.PRO_PREVIEW] ?: false
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.jarvisDataStore.edit { it[Keys.ONBOARDING_DONE] = completed }
    }

    suspend fun setAutoSave(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun setLowMemoryMode(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.LOW_MEM_MODE] = enabled }
    }

    suspend fun setBeatSnap(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.BEAT_SNAP] = enabled }
    }

    suspend fun setDefaultResolution(resolution: ExportResolution) {
        context.jarvisDataStore.edit { it[Keys.DEFAULT_RES] = resolution.id }
    }

    suspend fun setDefaultFps(fps: Int) {
        context.jarvisDataStore.edit { it[Keys.DEFAULT_FPS] = fps }
    }

    suspend fun saveLocalProfile(displayName: String, handle: String) {
        context.jarvisDataStore.edit {
            it[Keys.PROFILE_NAME] = displayName.trim().ifBlank { "Local Creator" }
            val normalizedHandle = handle.trim().ifBlank { "@jarvis_editor" }
            it[Keys.PROFILE_HANDLE] = if (normalizedHandle.startsWith("@")) normalizedHandle else "@$normalizedHandle"
            it[Keys.PROFILE_SIGNED_IN] = true
        }
    }

    suspend fun signOutLocalProfile() {
        context.jarvisDataStore.edit {
            it[Keys.PROFILE_SIGNED_IN] = false
        }
    }

    suspend fun setProPreview(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.PRO_PREVIEW] = enabled }
    }
}
