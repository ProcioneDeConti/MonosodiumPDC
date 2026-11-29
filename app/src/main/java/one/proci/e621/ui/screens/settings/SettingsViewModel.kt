package one.proci.e621.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import one.proci.e621.BuildConfig
import one.proci.e621.data.backup.SettingsBackupException
import one.proci.e621.data.backup.SettingsBackupManager
import one.proci.e621.data.model.Rating
import one.proci.e621.data.repository.RateLimitInfo
import one.proci.e621.data.repository.PostRepository
import one.proci.e621.data.repository.UpdateCheckRepository
import one.proci.e621.data.repository.UpdateCheckStatus
import one.proci.e621.data.repository.UserRepository
import one.proci.e621.data.settings.ThemePreference
import one.proci.e621.data.settings.UserPreferences
import one.proci.e621.data.settings.UserSettings

/** Outcome of [SettingsViewModel.saveAccount], for the UI to report back to the user. */
sealed class AccountSaveOutcome {
    /** Credentials were blank (e.g. the user is signing out) - saved as-is, no auth check made. */
    data object Saved : AccountSaveOutcome()
    data object Authenticated : AccountSaveOutcome()
    data class AuthFailed(val message: String) : AccountSaveOutcome()
}

/** Result of the Settings blacklist tester - which blacklist lines a given post matches. */
data class BlacklistTestResult(
    val postId: Long,
    val thumbnailUrl: String?,
    val matchedLines: List<String>,
) {
    val hidden: Boolean get() = matchedLines.isNotEmpty()
}

class SettingsViewModel(
    private val userPreferences: UserPreferences,
    private val userRepository: UserRepository,
    private val updateCheckRepository: UpdateCheckRepository,
    private val postRepository: PostRepository,
) : ViewModel() {

    val settings: StateFlow<UserSettings> = userPreferences.settingsState

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _updateCheckStatus = MutableStateFlow<UpdateCheckStatus>(UpdateCheckStatus.Idle)
    val updateCheckStatus: StateFlow<UpdateCheckStatus> = _updateCheckStatus.asStateFlow()
    val rateLimitInfo: StateFlow<RateLimitInfo?> = updateCheckRepository.rateLimitInfo

    /** User-triggered only (Settings > Updates) - never called automatically, see [UpdateCheckRepository]. */
    fun checkForUpdate() {
        if (_updateCheckStatus.value is UpdateCheckStatus.Checking) return
        viewModelScope.launch {
            _updateCheckStatus.value = UpdateCheckStatus.Checking
            _updateCheckStatus.value = updateCheckRepository.check(BuildConfig.VERSION_NAME)
        }
    }

    /** Persists the given credentials, then verifies them against e621 unless they're blank (signing out). */
    suspend fun saveAccount(username: String, apiKey: String): AccountSaveOutcome {
        userPreferences.updateAccount(username, apiKey)
        if (username.isBlank() || apiKey.isBlank()) return AccountSaveOutcome.Saved
        return try {
            userRepository.fetchProfile(null)
            AccountSaveOutcome.Authenticated
        } catch (e: Exception) {
            AccountSaveOutcome.AuthFailed(e.message ?: e.toString())
        }
    }

    fun setAdultModeEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setAdultModeEnabled(enabled) }
    }

    fun setRatingEnabled(rating: Rating, enabled: Boolean) {
        val current = settings.value.enabledRatings
        val updated = if (enabled) current + rating else current - rating
        if (updated.isEmpty()) return
        viewModelScope.launch { userPreferences.updateRatings(updated) }
    }

    fun saveBlacklist(blacklist: String) {
        viewModelScope.launch { userPreferences.updateBlacklist(blacklist) }
    }

    fun setAccentColor(color: Int?) {
        viewModelScope.launch { userPreferences.updateAccentColor(color) }
    }

    fun setSurfaceStyle(style: one.proci.e621.data.settings.DarkSurfaceStyle) {
        viewModelScope.launch { userPreferences.setSurfaceStyle(style) }
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch { userPreferences.setThemePreference(preference) }
    }

    /** One-way: permanently blocks e6AI on this device (double-confirmed in the UI). */
    fun permanentlyDisableE6ai() {
        viewModelScope.launch { userPreferences.permanentlyDisableE6ai() }
    }

    fun setImageCacheLimitMb(mb: Int) {
        viewModelScope.launch { userPreferences.setImageCacheLimitMb(mb) }
    }

    fun setVideoLoopEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setVideoLoopEnabled(enabled) }
    }

    fun setVideoPlaybackSpeed(speed: Float) {
        viewModelScope.launch { userPreferences.setVideoPlaybackSpeed(speed) }
    }

    fun setVideoAutoplayEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setVideoAutoplayEnabled(enabled) }
    }

    fun setOpenPostsExpanded(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setOpenPostsExpanded(enabled) }
    }

    fun setDownloadLocationUri(uri: String?) {
        viewModelScope.launch { userPreferences.setDownloadLocationUri(uri) }
    }

    fun setCloudBackupEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setCloudBackupEnabled(enabled) }
    }

    /** Pass null/blank [password] to export unencrypted. */
    fun exportBackupJson(password: String?): String = SettingsBackupManager.export(settings.value, password)

    /** Whether the picked file needs a password before [importBackup] can read it. Throws [SettingsBackupException] if it's not a backup file at all. */
    fun isBackupEncrypted(fileContents: String): Boolean = SettingsBackupManager.isEncrypted(fileContents)

    suspend fun importBackup(fileContents: String, password: String?): Result<Unit> = runCatching {
        userPreferences.applyBackup(SettingsBackupManager.import(fileContents, password))
    }

    /** Pulls the blacklist saved on the user's e621 account and persists it locally. */
    suspend fun importBlacklistFromE621(): Result<String> {
        _isSyncing.value = true
        return try {
            val remote = userRepository.fetchRemoteBlacklist()
            userPreferences.updateBlacklist(remote)
            Result.success(remote)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isSyncing.value = false
        }
    }

    /**
     * Tests [postRef] (a post id or a /posts/<id> URL) against [blacklistText] as-typed (not
     * necessarily the saved blacklist), so the tester reflects unsaved edits.
     */
    suspend fun testBlacklist(postRef: String, blacklistText: String): Result<BlacklistTestResult> {
        val id = Regex("\\d+").find(postRef.trim())?.value?.toLongOrNull()
            ?: return Result.failure(IllegalArgumentException("Enter a post id or link"))
        return runCatching {
            val post = postRepository.fetchPosts(tags = "id:$id", limit = 1).firstOrNull()
                ?: error("Post #$id not found")
            val testSettings = settings.value.copy(blacklist = blacklistText)
            BlacklistTestResult(id, post.preview.url, testSettings.matchingBlacklistLines(post))
        }
    }

    /** Saves the given blacklist locally, then overwrites the one stored on the user's e621 account. */
    suspend fun pushBlacklistToE621(blacklist: String): Result<Unit> {
        _isSyncing.value = true
        return try {
            userPreferences.updateBlacklist(blacklist)
            userRepository.pushBlacklist(blacklist)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isSyncing.value = false
        }
    }
}
