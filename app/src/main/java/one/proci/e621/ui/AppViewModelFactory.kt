package one.proci.e621.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import one.proci.e621.E621Application
import one.proci.e621.ui.screens.collections.LocalCollectionContentViewModel
import one.proci.e621.ui.screens.collections.LocalCollectionsViewModel
import one.proci.e621.ui.screens.dashboard.DashboardViewModel
import one.proci.e621.ui.screens.favorites.FavoritesAnalysisViewModel
import one.proci.e621.ui.screens.favorites.FavoritesViewModel
import one.proci.e621.ui.screens.feedback.UserFeedbackViewModel
import one.proci.e621.ui.screens.forum.ForumTopicViewModel
import one.proci.e621.ui.screens.forum.ForumViewModel
import one.proci.e621.ui.screens.grid.PostGridViewModel
import one.proci.e621.ui.screens.messages.MessagesViewModel
import one.proci.e621.ui.screens.pool.PoolViewModel
import one.proci.e621.ui.screens.popular.PopularViewModel
import one.proci.e621.ui.screens.profile.ProfileViewModel
import one.proci.e621.ui.screens.sets.PostSetContentViewModel
import one.proci.e621.ui.screens.sets.PostSetsViewModel
import one.proci.e621.ui.screens.savedsearches.SavedSearchesViewModel
import one.proci.e621.ui.screens.settings.SettingsViewModel
import one.proci.e621.ui.screens.wiki.WikiViewModel
import one.proci.e621.ui.screens.usercomments.UserCommentsViewModel

class AppViewModelFactory(private val app: E621Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(PostGridViewModel::class.java) ->
            PostGridViewModel(app.postRepository, app.userPreferences, app.postActionsRepository, app.usageStatsStore, seenPosts = app.seenPostsStore) as T
        modelClass.isAssignableFrom(FavoritesViewModel::class.java) ->
            FavoritesViewModel(app.postRepository, app.userPreferences, app.postActionsRepository) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
            SettingsViewModel(app.userPreferences, app.userRepository, app.updateCheckRepository, app.postRepository) as T
        modelClass.isAssignableFrom(MessagesViewModel::class.java) ->
            MessagesViewModel(app.messagesRepository, app.userPreferences) as T
        modelClass.isAssignableFrom(ForumViewModel::class.java) ->
            ForumViewModel(app.forumRepository) as T
        modelClass.isAssignableFrom(SavedSearchesViewModel::class.java) ->
            SavedSearchesViewModel(app.savedSearchStore) as T
        modelClass.isAssignableFrom(NotificationsViewModel::class.java) ->
            NotificationsViewModel(app.userRepository, app.userPreferences) as T
        modelClass.isAssignableFrom(PostSetsViewModel::class.java) ->
            PostSetsViewModel(app.postSetRepository, app.userPreferences) as T
        modelClass.isAssignableFrom(PopularViewModel::class.java) ->
            PopularViewModel(app.popularRepository, app.userPreferences, app.postActionsRepository) as T
        modelClass.isAssignableFrom(LocalCollectionsViewModel::class.java) ->
            LocalCollectionsViewModel(app.localCollectionStore) as T
        modelClass.isAssignableFrom(WikiViewModel::class.java) ->
            WikiViewModel(app.wikiRepository) as T
        modelClass.isAssignableFrom(one.proci.e621.ui.screens.recovered.RecoveredViewModel::class.java) ->
            one.proci.e621.ui.screens.recovered.RecoveredViewModel(app.postRepository, app.userPreferences, app.postActionsRepository) as T
        modelClass.isAssignableFrom(DashboardViewModel::class.java) ->
            DashboardViewModel(app.usageStatsStore) as T
        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }

    /**
     * Each search results screen is its own back-stack entry with its own [PostGridViewModel]
     * instance (rather than one shared/hoisted instance), so that navigating back to an earlier
     * search shows exactly what was there when you left it - like a browser history entry -
     * instead of every "grid" screen on the stack reflecting the same live/mutable state.
     */
    fun searchViewModelFactory(initialQuery: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                PostGridViewModel(app.postRepository, app.userPreferences, app.postActionsRepository, app.usageStatsStore, initialQuery, app.seenPostsStore) as T
        }

    /** Same per-back-stack-entry idea as [searchViewModelFactory], for a single forum topic's posts. */
    fun forumTopicViewModelFactory(topicId: Long, initialTitle: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ForumTopicViewModel(topicId, initialTitle, app.forumRepository, app.userPreferences) as T
        }

    /** Same per-back-stack-entry idea as [searchViewModelFactory], for one pool's fixed post list. */
    fun poolViewModelFactory(poolId: Long): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                PoolViewModel(poolId, app.poolRepository, app.userPreferences, app.postActionsRepository) as T
        }

    /** Same per-back-stack-entry idea as [searchViewModelFactory], for one on-device collection's posts. */
    fun localCollectionContentViewModelFactory(collectionId: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                LocalCollectionContentViewModel(collectionId, app.localCollectionStore, app.postRepository, app.userPreferences) as T
        }

    /** Same per-back-stack-entry idea as [searchViewModelFactory], for one post set's fixed post list. */
    fun postSetContentViewModelFactory(setId: Long): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                PostSetContentViewModel(setId, app.postSetRepository, app.userPreferences, app.postActionsRepository) as T
        }

    /** One explore session per back-stack entry; blank [seed] opens the user's own sky. */
    fun exploreViewModelFactory(seed: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                one.proci.e621.ui.screens.explore.ExploreViewModel(
                    initialSeed = seed.ifBlank { null },
                    tags = app.tagGraphRepository,
                    posts = app.postRepository,
                    suggestions = app.tagSuggestionRepository,
                    settings = app.userPreferences.settingsState,
                ) as T
        }

    /** Progressive `fav:<username>` breakdown - see [FavoritesAnalysisViewModel]. */
    fun favoritesAnalysisViewModelFactory(username: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                FavoritesAnalysisViewModel(username, app.postRepository) as T
        }

    /** Same per-back-stack-entry idea as [searchViewModelFactory], for one artist's page. */
    fun artistViewModelFactory(name: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                one.proci.e621.ui.screens.artist.ArtistViewModel(name, app.wikiRepository) as T
        }

    /** Same per-back-stack-entry idea as [searchViewModelFactory]; null [userId] means "the signed-in user's own profile." */
    fun profileViewModelFactory(userId: Long?): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ProfileViewModel(userId, app.userRepository) as T
        }

    /** Same per-back-stack-entry idea as [searchViewModelFactory], for a viewed user's feedback ("records"). */
    fun userFeedbackViewModelFactory(userId: Long, username: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                UserFeedbackViewModel(userId, username, app.userRepository) as T
        }

    /** Same per-back-stack-entry idea as [searchViewModelFactory], for a viewed user's comments. */
    fun userCommentsViewModelFactory(userId: Long, username: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                UserCommentsViewModel(userId, username, app.postActionsRepository) as T
        }
}
