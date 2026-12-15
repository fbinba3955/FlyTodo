package com.flytodo.android.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.flytodo.android.core.model.ReminderSettings
import com.flytodo.android.core.model.ServerProfile
import com.flytodo.android.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.flyTodoDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "flytodo_preferences"
)

class UserPreferencesStore(
    private val context: Context,
    private val json: Json,
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PROFILES_JSON = stringPreferencesKey("server_profiles_json")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val REMINDER_LEAD_MINUTES = intPreferencesKey("reminder_lead_minutes")
        fun todoCursor(profileId: String) = stringPreferencesKey("todo_cursor_$profileId")
    }

    val themeMode: Flow<ThemeMode> = context.flyTodoDataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
    }

    val profiles: Flow<List<ServerProfile>> = context.flyTodoDataStore.data.map { prefs ->
        decodeProfiles(prefs[Keys.PROFILES_JSON])
    }

    val activeProfileId: Flow<String?> = context.flyTodoDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_PROFILE_ID]
    }

    val activeProfile: Flow<ServerProfile?> = context.flyTodoDataStore.data.map { prefs ->
        val list = decodeProfiles(prefs[Keys.PROFILES_JSON])
        val activeId = prefs[Keys.ACTIVE_PROFILE_ID]
        list.firstOrNull { it.profileId == activeId } ?: list.firstOrNull()
    }

    val reminderSettings: Flow<ReminderSettings> = context.flyTodoDataStore.data.map { prefs ->
        ReminderSettings(
            enabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            defaultLeadMinutes = prefs[Keys.REMINDER_LEAD_MINUTES] ?: 15,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.flyTodoDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReminderSettings(settings: ReminderSettings) {
        context.flyTodoDataStore.edit {
            it[Keys.REMINDERS_ENABLED] = settings.enabled
            it[Keys.REMINDER_LEAD_MINUTES] = settings.defaultLeadMinutes
        }
    }

    suspend fun upsertProfile(profile: ServerProfile, setActive: Boolean = true) {
        context.flyTodoDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[Keys.PROFILES_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.profileId == profile.profileId }
            if (idx >= 0) {
                current[idx] = profile
            } else {
                current.add(0, profile)
            }
            prefs[Keys.PROFILES_JSON] = json.encodeToString(current)
            if (setActive) {
                prefs[Keys.ACTIVE_PROFILE_ID] = profile.profileId
            }
        }
    }

    suspend fun setActiveProfileId(profileId: String?) {
        context.flyTodoDataStore.edit { prefs ->
            if (profileId == null) {
                prefs.remove(Keys.ACTIVE_PROFILE_ID)
            } else {
                prefs[Keys.ACTIVE_PROFILE_ID] = profileId
            }
        }
    }

    suspend fun removeProfile(profileId: String) {
        context.flyTodoDataStore.edit { prefs ->
            val updated = decodeProfiles(prefs[Keys.PROFILES_JSON]).filterNot { it.profileId == profileId }
            prefs[Keys.PROFILES_JSON] = json.encodeToString(updated)
            if (prefs[Keys.ACTIVE_PROFILE_ID] == profileId) {
                val next = updated.firstOrNull()?.profileId
                if (next != null) {
                    prefs[Keys.ACTIVE_PROFILE_ID] = next
                } else {
                    prefs.remove(Keys.ACTIVE_PROFILE_ID)
                }
            }
        }
    }

    suspend fun getTodoSyncCursor(profileId: String): String? {
        return context.flyTodoDataStore.data.first()[Keys.todoCursor(profileId)]
    }

    suspend fun setTodoSyncCursor(profileId: String, cursorIso: String?) {
        context.flyTodoDataStore.edit { prefs ->
            if (cursorIso.isNullOrBlank()) {
                prefs.remove(Keys.todoCursor(profileId))
            } else {
                prefs[Keys.todoCursor(profileId)] = cursorIso
            }
        }
    }

    suspend fun snapshotActiveProfile(): ServerProfile? = activeProfile.first()

    private fun decodeProfiles(raw: String?): List<ServerProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<ServerProfile>>(raw) }.getOrDefault(emptyList())
    }
}
