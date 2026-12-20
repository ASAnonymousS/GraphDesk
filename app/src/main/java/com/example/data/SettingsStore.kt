package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AppSettings
import com.example.core.model.CanvasBgStyle
import com.example.core.model.GridPattern
import com.example.core.model.StylusTool
import com.example.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.graphDeskDataStore: DataStore<Preferences> by preferencesDataStore(name = "graphdesk_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val CANVAS_BG = stringPreferencesKey("canvas_bg")
        val GRID_PATTERN = stringPreferencesKey("grid_pattern")
        val GRID_SIZE = floatPreferencesKey("grid_size")
        val SNAP_TO_GRID = booleanPreferencesKey("snap_to_grid")
        val SMART_GUIDES = booleanPreferencesKey("smart_guides")
        val DEFAULT_COMPRESSED = booleanPreferencesKey("default_compressed")
        val DEFAULT_EXPORT_SCALE = intPreferencesKey("default_export_scale")
        val SHAPE_LIB_WHITE_BG = booleanPreferencesKey("shape_lib_white_bg")
        val STYLUS_MODE_ENABLED = booleanPreferencesKey("stylus_mode_enabled")
        val STYLUS_TOOL = stringPreferencesKey("stylus_tool")
        val PINNED_LIBS = stringSetPreferencesKey("pinned_libs")
        val DRIVE_CONNECTED = booleanPreferencesKey("drive_connected")
        val DRIVE_EMAIL = stringPreferencesKey("drive_email")
        val DRIVE_TOKEN = stringPreferencesKey("drive_token")
        val DRIVE_AUTO_SYNC = booleanPreferencesKey("drive_auto_sync")
        val DRIVE_LAST_SYNC = longPreferencesKey("drive_last_sync")
    }

    private val defaultPinned = AppSettings().pinnedLibraryIds

    val settingsFlow: Flow<AppSettings> = context.graphDeskDataStore.data.map { prefs ->
        AppSettings(
            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            canvasBgStyle = runCatching { CanvasBgStyle.valueOf(prefs[Keys.CANVAS_BG] ?: "ADAPTIVE") }.getOrDefault(CanvasBgStyle.ADAPTIVE),
            gridPattern = runCatching { GridPattern.valueOf(prefs[Keys.GRID_PATTERN] ?: "DOTS") }.getOrDefault(GridPattern.DOTS),
            gridSize = prefs[Keys.GRID_SIZE] ?: 20f,
            snapToGrid = prefs[Keys.SNAP_TO_GRID] ?: true,
            smartGuides = prefs[Keys.SMART_GUIDES] ?: true,
            defaultCompressed = prefs[Keys.DEFAULT_COMPRESSED] ?: false,
            defaultExportScale = prefs[Keys.DEFAULT_EXPORT_SCALE] ?: 2,
            shapeLibraryWhiteBg = prefs[Keys.SHAPE_LIB_WHITE_BG] ?: false,
            stylusModeEnabled = prefs[Keys.STYLUS_MODE_ENABLED] ?: false,
            stylusTool = runCatching { StylusTool.valueOf(prefs[Keys.STYLUS_TOOL] ?: "SELECT") }.getOrDefault(StylusTool.SELECT),
            pinnedLibraryIds = prefs[Keys.PINNED_LIBS] ?: defaultPinned,
            driveConnected = prefs[Keys.DRIVE_CONNECTED] ?: false,
            driveAccountEmail = prefs[Keys.DRIVE_EMAIL] ?: "",
            driveAccessToken = prefs[Keys.DRIVE_TOKEN] ?: "",
            driveAutoSync = prefs[Keys.DRIVE_AUTO_SYNC] ?: false,
            driveLastSyncAt = prefs[Keys.DRIVE_LAST_SYNC] ?: 0L,
        )
    }

    suspend fun updateTheme(mode: ThemeMode) = context.graphDeskDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun updateDynamicColor(enabled: Boolean) = context.graphDeskDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    suspend fun updateCanvasBg(style: CanvasBgStyle) = context.graphDeskDataStore.edit { it[Keys.CANVAS_BG] = style.name }
    suspend fun updateGridPattern(pattern: GridPattern) = context.graphDeskDataStore.edit { it[Keys.GRID_PATTERN] = pattern.name }
    suspend fun updateGridSize(size: Float) = context.graphDeskDataStore.edit { it[Keys.GRID_SIZE] = size.coerceIn(4f, 100f) }
    suspend fun updateSnap(enabled: Boolean) = context.graphDeskDataStore.edit { it[Keys.SNAP_TO_GRID] = enabled }
    suspend fun updateSmartGuides(enabled: Boolean) = context.graphDeskDataStore.edit { it[Keys.SMART_GUIDES] = enabled }
    suspend fun updateDefaultCompressed(enabled: Boolean) = context.graphDeskDataStore.edit { it[Keys.DEFAULT_COMPRESSED] = enabled }
    suspend fun updateExportScale(scale: Int) = context.graphDeskDataStore.edit { it[Keys.DEFAULT_EXPORT_SCALE] = scale.coerceIn(1, 3) }
    suspend fun updateShapeLibraryWhiteBg(enabled: Boolean) = context.graphDeskDataStore.edit { it[Keys.SHAPE_LIB_WHITE_BG] = enabled }
    suspend fun updateStylusMode(enabled: Boolean) = context.graphDeskDataStore.edit { it[Keys.STYLUS_MODE_ENABLED] = enabled }
    suspend fun updateStylusTool(tool: StylusTool) = context.graphDeskDataStore.edit { it[Keys.STYLUS_TOOL] = tool.name }

    suspend fun togglePinnedLibrary(libraryId: String) = context.graphDeskDataStore.edit { prefs ->
        val current = (prefs[Keys.PINNED_LIBS] ?: defaultPinned).toMutableSet()
        if (current.contains(libraryId)) {
            if (current.size > 1) current.remove(libraryId)
        } else {
            current.add(libraryId)
        }
        prefs[Keys.PINNED_LIBS] = current
    }

    suspend fun setDriveAccount(email: String, accessToken: String = "") = context.graphDeskDataStore.edit { prefs ->
        prefs[Keys.DRIVE_CONNECTED] = email.isNotBlank()
        prefs[Keys.DRIVE_EMAIL] = email
        if (accessToken.isNotBlank()) prefs[Keys.DRIVE_TOKEN] = accessToken
        prefs[Keys.DRIVE_LAST_SYNC] = System.currentTimeMillis()
    }

    suspend fun updateDriveAutoSync(enabled: Boolean) = context.graphDeskDataStore.edit { it[Keys.DRIVE_AUTO_SYNC] = enabled }
    suspend fun markDriveSyncedNow() = context.graphDeskDataStore.edit { it[Keys.DRIVE_LAST_SYNC] = System.currentTimeMillis() }

    suspend fun disconnectDrive() = context.graphDeskDataStore.edit { prefs ->
        prefs[Keys.DRIVE_CONNECTED] = false
        prefs[Keys.DRIVE_EMAIL] = ""
        prefs[Keys.DRIVE_TOKEN] = ""
        prefs[Keys.DRIVE_AUTO_SYNC] = false
    }
}
