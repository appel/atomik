package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ntp.NtpServerOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.clockDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "atomic_clock_prefs"
)

enum class ClockFaceStyle(val id: String) {
    DIGITAL("digital"),
    ANALOG_SWISS("analog_swiss");

    companion object {
        fun fromId(id: String?): ClockFaceStyle =
            entries.firstOrNull { it.id == id } ?: DIGITAL
    }
}

data class ClockSettings(
    val clockFaceStyle: ClockFaceStyle = ClockFaceStyle.DIGITAL,
    val use24HourFormat: Boolean = true,
    val showMilliseconds: Boolean = true,
    val showUtcReference: Boolean = true,
    val keepScreenOn: Boolean = false,
    val tickSoundEnabled: Boolean = false,
    val selectedServer: NtpServerOption = NtpServerOption.AUTO
)

/**
 * Local DataStore repository for lightweight clock display and NTP server preferences.
 */
class ClockPreferencesRepository(private val context: Context) {

    private object Keys {
        val CLOCK_FACE_STYLE = stringPreferencesKey("clock_face_style")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val SHOW_MILLISECONDS = booleanPreferencesKey("show_milliseconds")
        val SHOW_UTC = booleanPreferencesKey("show_utc")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val TICK_SOUND_ENABLED = booleanPreferencesKey("tick_sound_enabled")
        val NTP_SERVER = stringPreferencesKey("ntp_server")
    }

    val settingsFlow: Flow<ClockSettings> = context.clockDataStore.data.map { prefs ->
        ClockSettings(
            clockFaceStyle = ClockFaceStyle.fromId(prefs[Keys.CLOCK_FACE_STYLE]),
            use24HourFormat = prefs[Keys.USE_24_HOUR] ?: true,
            showMilliseconds = prefs[Keys.SHOW_MILLISECONDS] ?: true,
            showUtcReference = prefs[Keys.SHOW_UTC] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
            tickSoundEnabled = prefs[Keys.TICK_SOUND_ENABLED] ?: false,
            selectedServer = NtpServerOption.fromId(prefs[Keys.NTP_SERVER])
        )
    }

    suspend fun setClockFaceStyle(style: ClockFaceStyle) {
        context.clockDataStore.edit { it[Keys.CLOCK_FACE_STYLE] = style.id }
    }

    suspend fun setUse24HourFormat(enabled: Boolean) {
        context.clockDataStore.edit { it[Keys.USE_24_HOUR] = enabled }
    }

    suspend fun setShowMilliseconds(enabled: Boolean) {
        context.clockDataStore.edit { it[Keys.SHOW_MILLISECONDS] = enabled }
    }

    suspend fun setShowUtcReference(enabled: Boolean) {
        context.clockDataStore.edit { it[Keys.SHOW_UTC] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.clockDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setTickSoundEnabled(enabled: Boolean) {
        context.clockDataStore.edit { it[Keys.TICK_SOUND_ENABLED] = enabled }
    }

    suspend fun setSelectedServer(option: NtpServerOption) {
        context.clockDataStore.edit { it[Keys.NTP_SERVER] = option.id }
    }
}
