package com.vozreader.ui.navigation

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vozreader.data.repository.ForumRepository
import com.vozreader.ui.screen.auth.AuthScreen
import com.vozreader.ui.screen.forum.ForumScreen
import com.vozreader.ui.screen.gallery.GalleryScreen
import com.vozreader.ui.screen.gallery.GallerySessionStore
import com.vozreader.ui.screen.home.HomeScreen
import com.vozreader.ui.screen.inbox.AlertsScreen
import com.vozreader.ui.screen.inbox.ConversationDetailScreen
import com.vozreader.ui.screen.inbox.ConversationsScreen
import com.vozreader.ui.screen.library.LibraryScreen
import com.vozreader.ui.screen.search.SearchScreen
import com.vozreader.ui.screen.settings.IgnoreListScreen
import com.vozreader.ui.screen.settings.SettingsScreen
import com.vozreader.ui.screen.thread.ThreadScreen
import com.vozreader.ui.theme.LocalVozColors
import kotlinx.coroutines.launch

object VozRoutes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val IGNORE_LIST = "ignore_list"
    const val LIBRARY = "library?tab={tab}"
    const val SEARCH = "search"
    const val AUTH = "auth"
    const val ALERTS = "alerts"
    const val CONVERSATIONS = "conversations"
    const val CONVERSATION_DETAIL = "conversation/{conversationId}?title={title}"
    const val FORUM = "forum/{forumId}?title={title}"
    const val THREAD = "thread/{threadId}?page={page}&unread={unread}&title={title}"
    const val GALLERY = "gallery?url={url}&title={title}&sessionId={sessionId}"

    fun library(initialTab: Int = 0): String = "library?tab=$initialTab"

    fun forum(forumId: Long, title: String = ""): String =
        "forum/$forumId?title=${Uri.encode(title)}"

    fun thread(
        threadId: Long,
        page: Int = 1,
        unread: Boolean = false,
        title: String = "",
    ): String = "thread/$threadId?page=$page&unread=$unread&title=${Uri.encode(title)}"

    fun gallery(
        url: String,
        title: String? = null,
        sessionId: String? = null,
    ): String =
        "gallery?url=${Uri.encode(url)}&title=${Uri.encode(title.orEmpty())}&sessionId=${Uri.encode(sessionId.orEmpty())}"

    fun conversationDetail(conversationId: Long, title: String = ""): String =
        "conversation/$conversationId?title=${Uri.encode(title)}"
}

@Composable
fun AppNavHost(
    forumRepository: ForumRepository,
    gallerySessionStore: GallerySessionStore,
    defaultForumId: Long? = null,
    defaultForumTitle: String? = null,
    pendingDeepLinkUrl: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    hasUpdateAvailable: Boolean = false,
    navController: NavHostController = rememberNavController(),
) {
    val context = LocalContext.current
    val vozColors = LocalVozColors.current
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scope = rememberCoroutineScope()
    var appliedDefaultForum by rememberSaveable { mutableStateOf(false) }

    /**
     * Safely pops the current destination only if:
     * 1. The destination invoking back is still the active RESUMED destination (prevents double-tap
     *    or tapping top-left Menu during exit transition from popping HOME off the back stack).
     * 2. There is a previous destination underneath so the NavHost back stack can never become empty.
     */
    fun safePopBack(expectedRoute: String) {
        val currentEntry = navController.currentBackStackEntry ?: return
        if (currentEntry.destination.route != expectedRoute) return
        if (!currentEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (navController.previousBackStackEntry == null) return
        navController.popBackStack()
    }

    fun safeNavigate(route: String, singleTop: Boolean = false) {
        navController.navigate(route) {
            launchSingleTop = singleTop
        }
    }

    fun navigateByDeepLinkTarget(target: DeepLinkTarget) {
        when (target) {
            is DeepLinkTarget.Thread -> {
                safeNavigate(
                    VozRoutes.thread(
                        threadId = target.threadId,
                        page = target.page,
                        unread = target.unread,
                    ),
                )
            }
            is DeepLinkTarget.Forum -> {
                safeNavigate(VozRoutes.forum(forumId = target.forumId))
            }
            is DeepLinkTarget.PostRedirect -> {
                scope.launch {
                    try {
                        val resolvedUrl = forumRepository.resolvePostUrl(target.postId)
                        val resolvedTarget = DeepLinkHandler.parse(resolvedUrl)
                        if (resolvedTarget is DeepLinkTarget.Thread) {
                            safeNavigate(
                                VozRoutes.thread(
                                    threadId = resolvedTarget.threadId,
                                    page = resolvedTarget.page,
                                    unread = resolvedTarget.unread,
                                ),
                            )
                        }
                    } catch (_: Exception) {
                        // Ignore unresolvable redirect cleanly.
                    }
                }
            }
        }
    }

    fun openUrlOrInApp(url: String) {
        val target = DeepLinkHandler.parse(url)
        if (target != null) {
            navigateByDeepLinkTarget(target)
            return
        }
        ExternalBrowserHelper.openUrl(
            context = context,
            url = url,
            toolbarColorArgb = vozColors.headerBg.toArgb(),
            isDarkTheme = isDarkTheme,
        )
    }

    // Automatically jump into the user's chosen default forum once on startup
    LaunchedEffect(defaultForumId, pendingDeepLinkUrl) {
        if (!appliedDefaultForum && defaultForumId != null && pendingDeepLinkUrl.isNullOrBlank()) {
            appliedDefaultForum = true
            safeNavigate(VozRoutes.forum(defaultForumId, defaultForumTitle.orEmpty()))
        }
    }

    LaunchedEffect(pendingDeepLinkUrl) {
        val url = pendingDeepLinkUrl ?: return@LaunchedEffect
        val target = DeepLinkHandler.parse(url)
        if (target != null) {
            appliedDefaultForum = true
            navigateByDeepLinkTarget(target)
        }
        onDeepLinkConsumed()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        NavHost(
            navController = navController,
            startDestination = VozRoutes.HOME,
            enterTransition = { fadeIn(animationSpec = tween(160)) },
            exitTransition = { fadeOut(animationSpec = tween(120)) },
            popEnterTransition = { fadeIn(animationSpec = tween(160)) },
            popExitTransition = { fadeOut(animationSpec = tween(120)) },
        ) {
            composable(VozRoutes.HOME) {
                HomeScreen(
                    onOpenForum = { forumId, title ->
                        safeNavigate(VozRoutes.forum(forumId, title))
                    },
                    onOpenThread = { threadId, title, unread, startPage ->
                        safeNavigate(
                            VozRoutes.thread(
                                threadId = threadId,
                                page = startPage,
                                unread = unread,
                                title = title,
                            ),
                        )
                    },
                    onOpenUrl = ::openUrlOrInApp,
                    onOpenSearch = {
                        safeNavigate(VozRoutes.SEARCH, singleTop = true)
                    },
                    onOpenLibrary = { tab ->
                        safeNavigate(VozRoutes.library(tab), singleTop = true)
                    },
                    onOpenAuth = {
                        safeNavigate(VozRoutes.AUTH, singleTop = true)
                    },
                    onOpenAlerts = {
                        safeNavigate(VozRoutes.ALERTS, singleTop = true)
                    },
                    onOpenConversations = {
                        safeNavigate(VozRoutes.CONVERSATIONS, singleTop = true)
                    },
                    onOpenSettings = {
                        safeNavigate(VozRoutes.SETTINGS, singleTop = true)
                    },
                    onOpenIgnoreList = {
                        safeNavigate(VozRoutes.IGNORE_LIST, singleTop = true)
                    },
                    onCheckUpdate = onCheckUpdate,
                    hasUpdateAvailable = hasUpdateAvailable,
                )
            }

            composable(VozRoutes.SEARCH) {
                SearchScreen(
                    onBack = { safePopBack(VozRoutes.SEARCH) },
                    onOpenUrl = ::openUrlOrInApp,
                )
            }

            composable(
                route = VozRoutes.LIBRARY,
                arguments = listOf(
                    navArgument("tab") {
                        type = NavType.IntType
                        defaultValue = 0
                    },
                ),
            ) { backStackEntry ->
                val tab = backStackEntry.arguments?.getInt("tab") ?: 0
                LibraryScreen(
                    initialTab = tab,
                    onBack = { safePopBack(VozRoutes.LIBRARY) },
                    onOpenThreadAtPage = { threadId, page, title ->
                        safeNavigate(VozRoutes.thread(threadId = threadId, page = page, title = title))
                    },
                )
            }

            composable(VozRoutes.IGNORE_LIST) {
                IgnoreListScreen(
                    onBack = { safePopBack(VozRoutes.IGNORE_LIST) },
                )
            }

            composable(VozRoutes.AUTH) {
                AuthScreen(
                    onBack = { safePopBack(VozRoutes.AUTH) },
                )
            }

            composable(VozRoutes.ALERTS) {
                AlertsScreen(
                    onBack = { safePopBack(VozRoutes.ALERTS) },
                    onOpenUrl = ::openUrlOrInApp,
                    onOpenAuth = { safeNavigate(VozRoutes.AUTH, singleTop = true) },
                )
            }

            composable(VozRoutes.CONVERSATIONS) {
                ConversationsScreen(
                    onBack = { safePopBack(VozRoutes.CONVERSATIONS) },
                    onOpenConversation = { id, title ->
                        safeNavigate(VozRoutes.conversationDetail(id, title))
                    },
                    onOpenAuth = { safeNavigate(VozRoutes.AUTH, singleTop = true) },
                )
            }

            composable(
                route = VozRoutes.CONVERSATION_DETAIL,
                arguments = listOf(
                    navArgument("conversationId") { type = NavType.LongType },
                    navArgument("title") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                ConversationDetailScreen(
                    onBack = { safePopBack(VozRoutes.CONVERSATION_DETAIL) },
                    onOpenImage = { url, title, items ->
                        val session = gallerySessionStore.createSession(
                            items = items,
                            selectedUrl = url,
                            selectedTitle = title,
                        )
                        safeNavigate(VozRoutes.gallery(url = url, title = title, sessionId = session.id))
                    },
                    onOpenUrl = ::openUrlOrInApp,
                )
            }

            composable(
                route = VozRoutes.FORUM,
                arguments = listOf(
                    navArgument("forumId") { type = NavType.LongType },
                    navArgument("title") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                ForumScreen(
                    onBack = { safePopBack(VozRoutes.FORUM) },
                    onOpenSubForum = { forumId, title ->
                        safeNavigate(VozRoutes.forum(forumId, title))
                    },
                    onOpenThread = { threadId, title, unread, startPage ->
                        safeNavigate(
                            VozRoutes.thread(
                                threadId = threadId,
                                page = startPage,
                                unread = unread,
                                title = title,
                            ),
                        )
                    },
                )
            }

            composable(
                route = VozRoutes.THREAD,
                arguments = listOf(
                    navArgument("threadId") { type = NavType.LongType },
                    navArgument("page") {
                        type = NavType.IntType
                        defaultValue = 1
                    },
                    navArgument("unread") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                    navArgument("title") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                ThreadScreen(
                    onBack = { safePopBack(VozRoutes.THREAD) },
                    onOpenImage = { url, title, items ->
                        val session = gallerySessionStore.createSession(
                            items = items,
                            selectedUrl = url,
                            selectedTitle = title,
                        )
                        safeNavigate(VozRoutes.gallery(url = url, title = title, sessionId = session.id))
                    },
                    onOpenUrl = ::openUrlOrInApp,
                )
            }

            composable(
                route = VozRoutes.GALLERY,
                arguments = listOf(
                    navArgument("url") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("title") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("sessionId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                GalleryScreen(
                    onBack = { safePopBack(VozRoutes.GALLERY) },
                )
            }

            composable(VozRoutes.SETTINGS) {
                SettingsScreen(
                    onBack = { safePopBack(VozRoutes.SETTINGS) },
                    onOpenIgnoreList = { safeNavigate(VozRoutes.IGNORE_LIST, singleTop = true) },
                    onOpenLibrary = { safeNavigate(VozRoutes.library(0), singleTop = true) },
                )
            }
        }
    }
}
