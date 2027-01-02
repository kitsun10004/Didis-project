package com.pooks.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pooks.app.data.model.AppPreferences
import com.pooks.app.data.model.EpubTheme
import com.pooks.app.data.model.ReaderScrollMode
import com.pooks.app.data.model.ReaderSettings
import com.pooks.app.data.model.SortOrder
import com.pooks.app.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pooksDataStore: DataStore<Preferences> by preferencesDataStore(name = "pooks_prefs")

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_downloads")
        val REDUCE_ANIMATIONS = booleanPreferencesKey("reduce_animations")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val GUEST_MODE = booleanPreferencesKey("guest_mode")
        val HAS_SEEN_LOGIN = booleanPreferencesKey("has_seen_login")
        val LAST_GUTENBERG_SYNC = longPreferencesKey("last_gutenberg_sync")

        // Reader settings
        val EPUB_FONT_FAMILY = stringPreferencesKey("epub_font_family")
        val EPUB_FONT_SIZE = doublePreferencesKey("epub_font_size")
        val EPUB_LINE_HEIGHT = doublePreferencesKey("epub_line_height")
        val EPUB_MARGIN = doublePreferencesKey("epub_margin")
        val EPUB_THEME = stringPreferencesKey("epub_theme")
        val EPUB_SCROLL_MODE = stringPreferencesKey("epub_scroll_mode")
        val PDF_SCROLL_MODE = stringPreferencesKey("pdf_scroll_mode")
        val PDF_FIT_TO_WIDTH = booleanPreferencesKey("pdf_fit_to_width")
        val PDF_DIM_MODE = booleanPreferencesKey("pdf_dim_mode")
        val READER_BRIGHTNESS = floatPreferencesKey("reader_brightness")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val TTS_SPEED = floatPreferencesKey("tts_speed")
    }

    val preferences: Flow<AppPreferences> = context.pooksDataStore.data.map { prefs ->
        AppPreferences(
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { v -> ThemeMode.entries.firstOrNull { it.name == v } }
                ?: ThemeMode.SYSTEM,
            wifiOnlyDownloads = prefs[Keys.WIFI_ONLY] ?: false,
            reduceAnimations = prefs[Keys.REDUCE_ANIMATIONS] ?: false,
            sortOrder = prefs[Keys.SORT_ORDER]
                ?.let { v -> SortOrder.entries.firstOrNull { it.name == v } }
                ?: SortOrder.CUSTOM,
            guestMode = prefs[Keys.GUEST_MODE] ?: false,
            hasSeenLogin = prefs[Keys.HAS_SEEN_LOGIN] ?: false,
            lastGutenbergSyncAt = prefs[Keys.LAST_GUTENBERG_SYNC] ?: 0L,
            readerSettings = ReaderSettings(
                epubFontFamily = prefs[Keys.EPUB_FONT_FAMILY] ?: "Inter",
                epubFontSize = prefs[Keys.EPUB_FONT_SIZE] ?: 1.0,
                epubLineHeight = prefs[Keys.EPUB_LINE_HEIGHT] ?: 1.5,
                epubMargin = prefs[Keys.EPUB_MARGIN] ?: 1.0,
                epubTheme = prefs[Keys.EPUB_THEME]
                    ?.let { v -> EpubTheme.entries.firstOrNull { it.name == v } }
                    ?: EpubTheme.LIGHT,
                epubScrollMode = prefs[Keys.EPUB_SCROLL_MODE]
                    ?.let { v -> ReaderScrollMode.entries.firstOrNull { it.name == v } }
                    ?: ReaderScrollMode.CONTINUOUS,
                pdfScrollMode = prefs[Keys.PDF_SCROLL_MODE]
                    ?.let { v -> ReaderScrollMode.entries.firstOrNull { it.name == v } }
                    ?: ReaderScrollMode.CONTINUOUS,
                pdfFitToWidth = prefs[Keys.PDF_FIT_TO_WIDTH] ?: true,
                pdfDimMode = prefs[Keys.PDF_DIM_MODE] ?: false,
                brightness = prefs[Keys.READER_BRIGHTNESS] ?: -1f,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
                ttsSpeed = prefs[Keys.TTS_SPEED] ?: 1.0f
            )
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.pooksDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        context.pooksDataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun setReduceAnimations(enabled: Boolean) {
        context.pooksDataStore.edit { it[Keys.REDUCE_ANIMATIONS] = enabled }
    }

    suspend fun setSortOrder(order: SortOrder) {
        context.pooksDataStore.edit { it[Keys.SORT_ORDER] = order.name }
    }

    suspend fun setGuestMode(guest: Boolean) {
        context.pooksDataStore.edit {
            it[Keys.GUEST_MODE] = guest
            it[Keys.HAS_SEEN_LOGIN] = true
        }
    }

    suspend fun setLastGutenbergSyncAt(timestamp: Long) {
        context.pooksDataStore.edit { it[Keys.LAST_GUTENBERG_SYNC] = timestamp }
    }

    suspend fun updateReaderSettings(transform: (ReaderSettings) -> ReaderSettings) {
        context.pooksDataStore.edit { prefs ->
            val current = ReaderSettings(
                epubFontFamily = prefs[Keys.EPUB_FONT_FAMILY] ?: "Inter",
                epubFontSize = prefs[Keys.EPUB_FONT_SIZE] ?: 1.0,
                epubLineHeight = prefs[Keys.EPUB_LINE_HEIGHT] ?: 1.5,
                epubMargin = prefs[Keys.EPUB_MARGIN] ?: 1.0,
                epubTheme = prefs[Keys.EPUB_THEME]
                    ?.let { v -> EpubTheme.entries.firstOrNull { it.name == v } }
                    ?: EpubTheme.LIGHT,
                epubScrollMode = prefs[Keys.EPUB_SCROLL_MODE]
                    ?.let { v -> ReaderScrollMode.entries.firstOrNull { it.name == v } }
                    ?: ReaderScrollMode.PAGINATED,
                pdfScrollMode = prefs[Keys.PDF_SCROLL_MODE]
                    ?.let { v -> ReaderScrollMode.entries.firstOrNull { it.name == v } }
                    ?: ReaderScrollMode.PAGINATED,
                pdfFitToWidth = prefs[Keys.PDF_FIT_TO_WIDTH] ?: true,
                pdfDimMode = prefs[Keys.PDF_DIM_MODE] ?: false,
                brightness = prefs[Keys.READER_BRIGHTNESS] ?: -1f,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
                ttsSpeed = prefs[Keys.TTS_SPEED] ?: 1.0f
            )
            val next = transform(current)
            prefs[Keys.EPUB_FONT_FAMILY] = next.epubFontFamily
            prefs[Keys.EPUB_FONT_SIZE] = next.epubFontSize
            prefs[Keys.EPUB_LINE_HEIGHT] = next.epubLineHeight
            prefs[Keys.EPUB_MARGIN] = next.epubMargin
            prefs[Keys.EPUB_THEME] = next.epubTheme.name
            prefs[Keys.EPUB_SCROLL_MODE] = next.epubScrollMode.name
            prefs[Keys.PDF_SCROLL_MODE] = next.pdfScrollMode.name
            prefs[Keys.PDF_FIT_TO_WIDTH] = next.pdfFitToWidth
            prefs[Keys.PDF_DIM_MODE] = next.pdfDimMode
            prefs[Keys.READER_BRIGHTNESS] = next.brightness
            prefs[Keys.KEEP_SCREEN_ON] = next.keepScreenOn
            prefs[Keys.TTS_SPEED] = next.ttsSpeed
        }
    }
}
