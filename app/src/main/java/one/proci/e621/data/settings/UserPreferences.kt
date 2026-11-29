package one.proci.e621.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import one.proci.e621.data.backup.SettingsBackup
import one.proci.e621.data.model.Rating
import one.proci.e621.data.util.GridThumbnailSize
import one.proci.e621.data.util.ImageCacheLimits
import one.proci.e621.data.util.VideoPlaybackSpeeds

private val Context.dataStore by preferencesDataStore(name = "user_settings")

/**
 * Separate store for the e6AI kill switch, on its own file so it can be excluded from Android's
 * Auto Backup / device-transfer (see res/xml/backup_rules.xml + data_extraction_rules.xml). The
 * user-facing settings export/restore ([SettingsBackup]) never touches it either. A fresh install
 * is the only thing that clears it.
 */
private val Context.e6aiLockDataStore by preferencesDataStore(name = "e6ai_lock")

class UserPreferences(context: Context, scope: CoroutineScope) {

    private val dataStore = context.applicationContext.dataStore
    private val e6aiLockStore = context.applicationContext.e6aiLockDataStore

    private object Keys {
        // e621's own credentials - kept under their original key names for backward compatibility.
        val USERNAME = stringPreferencesKey("username")
        val API_KEY = stringPreferencesKey("api_key")
        // e6AI is a separate account from e621, so it gets its own credential slot.
        val E6AI_USERNAME = stringPreferencesKey("e6ai_username")
        val E6AI_API_KEY = stringPreferencesKey("e6ai_api_key")
        val USE_E6AI = booleanPreferencesKey("use_e6ai")
        val RATING_SAFE = booleanPreferencesKey("rating_safe")
        val RATING_QUESTIONABLE = booleanPreferencesKey("rating_questionable")
        val RATING_EXPLICIT = booleanPreferencesKey("rating_explicit")
        val ADULT_MODE = booleanPreferencesKey("adult_mode_enabled")
        val BLACKLIST = stringPreferencesKey("blacklist")
        val ACCENT_COLOR = intPreferencesKey("accent_color")
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val SURFACE_STYLE = stringPreferencesKey("surface_style")
        // A distinct name from any earlier boolean "eula_accepted" key - DataStore ties a key's
        // type to its name, so reusing the old name with a new (string) type could crash reading
        // stale data written under the old type.
        val EULA_ACCEPTED_HASH = stringPreferencesKey("eula_accepted_hash")

        /** Lives in [e6aiLockStore], not [dataStore]. */
        val E6AI_PERMANENTLY_DISABLED = booleanPreferencesKey("e6ai_permanently_disabled")
        val IMAGE_CACHE_LIMIT_MB = intPreferencesKey("image_cache_limit_mb")
        val GRID_THUMBNAIL_SIZE_DP = intPreferencesKey("grid_thumbnail_size_dp")
        val VIDEO_LOOP_ENABLED = booleanPreferencesKey("video_loop_enabled")
        val VIDEO_PLAYBACK_SPEED = floatPreferencesKey("video_playback_speed")
        val VIDEO_AUTOPLAY_ENABLED = booleanPreferencesKey("video_autoplay_enabled")
        val OPEN_POSTS_EXPANDED = booleanPreferencesKey("open_posts_expanded")
        val DOWNLOAD_LOCATION_URI = stringPreferencesKey("download_location_uri")
        val LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")
        val CLOUD_BACKUP_ENABLED = booleanPreferencesKey("cloud_backup_enabled")
    }

    val settingsFlow = combine(dataStore.data, e6aiLockStore.data) { prefs, lock ->
        val ratings = buildSet {
            if (prefs[Keys.RATING_SAFE] != false) add(Rating.SAFE)
            if (prefs[Keys.RATING_QUESTIONABLE] != false) add(Rating.QUESTIONABLE)
            if (prefs[Keys.RATING_EXPLICIT] != false) add(Rating.EXPLICIT)
        }
        val e6aiDisabled = lock[Keys.E6AI_PERMANENTLY_DISABLED] == true
        UserSettings(
            useE6Ai = prefs[Keys.USE_E6AI] == true && !e6aiDisabled,
            e6aiPermanentlyDisabled = e6aiDisabled,
            e621Username = prefs[Keys.USERNAME].orEmpty(),
            e621ApiKey = prefs[Keys.API_KEY].orEmpty(),
            e6aiUsername = prefs[Keys.E6AI_USERNAME].orEmpty(),
            e6aiApiKey = prefs[Keys.E6AI_API_KEY].orEmpty(),
            enabledRatings = ratings.ifEmpty { setOf(Rating.SAFE) },
            adultModeEnabled = prefs[Keys.ADULT_MODE] == true,
            blacklist = prefs[Keys.BLACKLIST].orEmpty(),
            accentColor = prefs[Keys.ACCENT_COLOR],
            themePreference = ThemePreference.fromName(prefs[Keys.THEME_PREFERENCE]),
            surfaceStyle = DarkSurfaceStyle.fromName(prefs[Keys.SURFACE_STYLE]),
            eulaAcceptedHash = prefs[Keys.EULA_ACCEPTED_HASH],
            imageCacheLimitMb = prefs[Keys.IMAGE_CACHE_LIMIT_MB]?.let { ImageCacheLimits.clamp(it) }
                ?: ImageCacheLimits.DEFAULT_MB,
            gridThumbnailSizeDp = prefs[Keys.GRID_THUMBNAIL_SIZE_DP]?.let { GridThumbnailSize.clamp(it) }
                ?: GridThumbnailSize.DEFAULT_DP,
            videoLoopEnabled = prefs[Keys.VIDEO_LOOP_ENABLED] ?: true,
            videoPlaybackSpeed = prefs[Keys.VIDEO_PLAYBACK_SPEED]?.let { VideoPlaybackSpeeds.clamp(it) }
                ?: VideoPlaybackSpeeds.DEFAULT_SPEED,
            videoAutoplayEnabled = prefs[Keys.VIDEO_AUTOPLAY_ENABLED] ?: true,
            openPostsExpanded = prefs[Keys.OPEN_POSTS_EXPANDED] ?: false,
            downloadLocationUri = prefs[Keys.DOWNLOAD_LOCATION_URI],
            lastSeenVersionCode = prefs[Keys.LAST_SEEN_VERSION_CODE],
            cloudBackupEnabled = prefs[Keys.CLOUD_BACKUP_ENABLED] ?: true,
            isLoaded = true,
        )
    }

    /**
     * Kept in sync for OkHttp interceptors, which run on background dispatcher threads and
     * need synchronous access to the current credentials/User-Agent rather than a suspend read.
     */
    val settingsState: StateFlow<UserSettings> = settingsFlow.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = UserSettings(),
    )

    /** Saves into whichever site (e621 or e6AI) is currently active - see [UserSettings.useE6Ai]. */
    suspend fun updateAccount(username: String, apiKey: String) {
        val useE6Ai = settingsState.value.useE6Ai
        dataStore.edit { prefs ->
            if (useE6Ai) {
                prefs[Keys.E6AI_USERNAME] = username.trim()
                prefs[Keys.E6AI_API_KEY] = apiKey.trim()
            } else {
                prefs[Keys.USERNAME] = username.trim()
                prefs[Keys.API_KEY] = apiKey.trim()
            }
        }
    }

    private suspend fun e6aiPermanentlyDisabled(): Boolean =
        e6aiLockStore.data.first()[Keys.E6AI_PERMANENTLY_DISABLED] == true

    suspend fun setUseE6Ai(enabled: Boolean) {
        val allowed = enabled && !e6aiPermanentlyDisabled()
        dataStore.edit { prefs -> prefs[Keys.USE_E6AI] = allowed }
    }

    /**
     * One-way: permanently blocks e6AI on this device. Sets the lock (in its own, not-backed-up
     * store), forces the active site back to e621, wipes the e6AI credentials, and there is no
     * method to reverse it (see [UserSettings.e6aiPermanentlyDisabled]).
     */
    suspend fun permanentlyDisableE6ai() {
        e6aiLockStore.edit { it[Keys.E6AI_PERMANENTLY_DISABLED] = true }
        dataStore.edit { prefs ->
            prefs[Keys.USE_E6AI] = false
            prefs.remove(Keys.E6AI_USERNAME)
            prefs.remove(Keys.E6AI_API_KEY)
        }
    }

    suspend fun updateRatings(ratings: Set<Rating>) {
        dataStore.edit { prefs ->
            prefs[Keys.RATING_SAFE] = Rating.SAFE in ratings
            prefs[Keys.RATING_QUESTIONABLE] = Rating.QUESTIONABLE in ratings
            prefs[Keys.RATING_EXPLICIT] = Rating.EXPLICIT in ratings
        }
    }

    suspend fun setAdultModeEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.ADULT_MODE] = enabled }
    }

    suspend fun updateBlacklist(blacklist: String) {
        dataStore.edit { prefs -> prefs[Keys.BLACKLIST] = blacklist }
    }

    suspend fun updateAccentColor(color: Int?) {
        dataStore.edit { prefs ->
            if (color == null) prefs.remove(Keys.ACCENT_COLOR) else prefs[Keys.ACCENT_COLOR] = color
        }
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        dataStore.edit { prefs -> prefs[Keys.THEME_PREFERENCE] = preference.name }
    }

    suspend fun setSurfaceStyle(style: DarkSurfaceStyle) {
        dataStore.edit { prefs -> prefs[Keys.SURFACE_STYLE] = style.name }
    }

    /** Pass the hash of the EULA text just agreed to, or null to clear (un-accept). */
    suspend fun setEulaAccepted(hash: String?) {
        dataStore.edit { prefs ->
            if (hash == null) prefs.remove(Keys.EULA_ACCEPTED_HASH) else prefs[Keys.EULA_ACCEPTED_HASH] = hash
        }
    }

    suspend fun setImageCacheLimitMb(mb: Int) {
        dataStore.edit { prefs -> prefs[Keys.IMAGE_CACHE_LIMIT_MB] = ImageCacheLimits.clamp(mb) }
    }

    suspend fun setGridThumbnailSizeDp(dp: Int) {
        dataStore.edit { prefs -> prefs[Keys.GRID_THUMBNAIL_SIZE_DP] = GridThumbnailSize.clamp(dp) }
    }

    suspend fun setVideoLoopEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.VIDEO_LOOP_ENABLED] = enabled }
    }

    suspend fun setVideoPlaybackSpeed(speed: Float) {
        dataStore.edit { prefs -> prefs[Keys.VIDEO_PLAYBACK_SPEED] = VideoPlaybackSpeeds.clamp(speed) }
    }

    suspend fun setVideoAutoplayEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.VIDEO_AUTOPLAY_ENABLED] = enabled }
    }

    suspend fun setOpenPostsExpanded(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.OPEN_POSTS_EXPANDED] = enabled }
    }

    /** Pass null to reset to the default MediaStore Pictures/e621 or Movies/e621 location. */
    suspend fun setDownloadLocationUri(uri: String?) {
        dataStore.edit { prefs ->
            if (uri == null) prefs.remove(Keys.DOWNLOAD_LOCATION_URI) else prefs[Keys.DOWNLOAD_LOCATION_URI] = uri
        }
    }

    /** Pass the app's current versionCode once it's been seen (EULA gate passed) - see [UserSettings.lastSeenVersionCode]. */
    suspend fun setLastSeenVersionCode(versionCode: Int) {
        dataStore.edit { prefs -> prefs[Keys.LAST_SEEN_VERSION_CODE] = versionCode }
    }

    suspend fun setCloudBackupEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.CLOUD_BACKUP_ENABLED] = enabled }
    }

    /** Overwrites every backed-up field in one edit - see Settings > Backup & Restore. */
    suspend fun applyBackup(backup: SettingsBackup) {
        // The e6AI kill switch is deliberately not in the backup and must survive a restore -
        // never let restored data resurrect e6AI access or credentials.
        val e6aiDisabled = e6aiPermanentlyDisabled()
        dataStore.edit { prefs ->
            prefs[Keys.USE_E6AI] = backup.useE6Ai && !e6aiDisabled
            prefs[Keys.USERNAME] = backup.e621Username
            prefs[Keys.API_KEY] = backup.e621ApiKey
            if (e6aiDisabled) {
                prefs.remove(Keys.E6AI_USERNAME)
                prefs.remove(Keys.E6AI_API_KEY)
            } else {
                prefs[Keys.E6AI_USERNAME] = backup.e6aiUsername
                prefs[Keys.E6AI_API_KEY] = backup.e6aiApiKey
            }
            prefs[Keys.RATING_SAFE] = Rating.SAFE.name in backup.enabledRatings
            prefs[Keys.RATING_QUESTIONABLE] = Rating.QUESTIONABLE.name in backup.enabledRatings
            prefs[Keys.RATING_EXPLICIT] = Rating.EXPLICIT.name in backup.enabledRatings
            prefs[Keys.ADULT_MODE] = backup.adultModeEnabled
            prefs[Keys.BLACKLIST] = backup.blacklist
            if (backup.accentColor == null) prefs.remove(Keys.ACCENT_COLOR) else prefs[Keys.ACCENT_COLOR] = backup.accentColor
            prefs[Keys.THEME_PREFERENCE] = ThemePreference.fromName(backup.themePreference).name
            prefs[Keys.SURFACE_STYLE] = DarkSurfaceStyle.fromName(backup.surfaceStyle).name
            if (backup.eulaAcceptedHash == null) {
                prefs.remove(Keys.EULA_ACCEPTED_HASH)
            } else {
                prefs[Keys.EULA_ACCEPTED_HASH] = backup.eulaAcceptedHash
            }
            prefs[Keys.IMAGE_CACHE_LIMIT_MB] = ImageCacheLimits.clamp(backup.imageCacheLimitMb)
            prefs[Keys.GRID_THUMBNAIL_SIZE_DP] = GridThumbnailSize.clamp(backup.gridThumbnailSizeDp)
            prefs[Keys.VIDEO_LOOP_ENABLED] = backup.videoLoopEnabled
            prefs[Keys.VIDEO_PLAYBACK_SPEED] = VideoPlaybackSpeeds.clamp(backup.videoPlaybackSpeed)
            prefs[Keys.VIDEO_AUTOPLAY_ENABLED] = backup.videoAutoplayEnabled
            prefs[Keys.OPEN_POSTS_EXPANDED] = backup.openPostsExpanded
            if (backup.downloadLocationUri == null) {
                prefs.remove(Keys.DOWNLOAD_LOCATION_URI)
            } else {
                prefs[Keys.DOWNLOAD_LOCATION_URI] = backup.downloadLocationUri
            }
        }
    }

    /**
     * Session-only (not persisted) override to show every post regardless of the blacklist.
     * Deliberately in-memory rather than in DataStore: it's meant to be a temporary "show me
     * everything for a moment" switch, not a setting that quietly stays flipped between sessions.
     */
    private val _blacklistDisabled = MutableStateFlow(false)
    val blacklistDisabled: StateFlow<Boolean> = _blacklistDisabled.asStateFlow()

    fun setBlacklistDisabled(disabled: Boolean) {
        _blacklistDisabled.value = disabled
    }

    companion object {
        /**
         * A standalone, [Context]-only read for [one.proci.e621.data.backup.AppBackupAgent],
         * which cannot reliably reach [one.proci.e621.E621Application]'s own [UserPreferences]
         * instance - the OS can spin up a backup-only process where `applicationContext` is a
         * bare [android.app.Application], not the manifest's custom subclass, since the backup
         * agent runs before/without the app's own `Application.onCreate()`. Reads the same
         * DataStore file directly instead, fresh from disk.
         */
        suspend fun isCloudBackupEnabled(context: Context): Boolean =
            context.applicationContext.dataStore.data.map { it[Keys.CLOUD_BACKUP_ENABLED] ?: true }.first()
    }
}
