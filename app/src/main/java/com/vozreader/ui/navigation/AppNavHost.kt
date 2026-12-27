package com.vozreader.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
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
import com.vozreader.ui.screen.home.HomeScreen
import com.vozreader.ui.screen.inbox.AlertsScreen
import com.vozreader.ui.screen.inbox.ConversationDetailScreen
import com.vozreader.ui.screen.inbox.ConversationsScreen
import com.vozreader.ui.screen.library.LibraryScreen
import com.vozreader.ui.screen.search.SearchScreen
import com.vozreader.ui.screen.settings.IgnoreListScreen
import com.vozreader.ui.screen.settings.SettingsScreen
import com.vozreader.ui.screen.thread.ThreadScreen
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
    const val GALLERY = "gallery?url={url}&title={title}"

    fun library(initialTab: Int = 0): String = "library?tab=$initialTab"

    fun forum(forumId: Long, title: String = ""): String =
        "forum/$forumId?title=${Uri.encode(title)}"

    fun thread(
        threadId: Long,
        page: Int = 1,
        unread: Boolean = false,
        title: String = "",
    ): String = "thread/$threadId?page=$page&unread=$unread&title=${Uri.encode(title)}"

    fun gallery(url: String, title: String? = null): String =
        "gallery?url=${Uri.encode(url)}&title=${Uri.encode(title.orEmpty())}"

    fun conversationDetail(conversationId: Long, title: String = ""): String =
        "conversation/$conversationId?title=${Uri.encode(title)}"
}

@Composable
fun AppNavHost(
    forumRepository: ForumRepository,
    defaultForumId: Long? = null,
    defaultForumTitle: String? = null,
    pendingDeepLinkUrl: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    hasUpdateAvailable: Boolean = false,
    navController: NavHostController = rememberNavController(),
) {
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var appliedDefaultForum by rememberSaveable { mutableStateOf(false) }

    fun navigateByDeepLinkTarget(target: DeepLinkTarget) {
        when (target) {
            is DeepLinkTarget.Thread -> {
                navController.navigate(
                    VozRoutes.thread(
                        threadId = target.threadId,
                        page = target.page,
                        unread = target.unread,
                    ),
                )
            }
            is DeepLinkTarget.Forum -> {
                navController.navigate(VozRoutes.forum(forumId = target.forumId))
            }
            is DeepLinkTarget.PostRedirect -> {
                scope.launch {
                    try {
                        val resolvedUrl = forumRepository.resolvePostUrl(target.postId)
                        val resolvedTarget = DeepLinkHandler.parse(resolvedUrl)
                        if (resolvedTarget is DeepLinkTarget.Thread) {
                            navController.navigate(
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
        try {
            uriHandler.openUri(url)
        } catch (_: Exception) {
            // Ignore malformed or unhandled URIs cleanly.
        }
    }

    // Automatically jump into the user's chosen default forum once on startup
    LaunchedEffect(defaultForumId, pendingDeepLinkUrl) {
        if (!appliedDefaultForum && defaultForumId != null && pendingDeepLinkUrl.isNullOrBlank()) {
            appliedDefaultForum = true
            navController.navigate(VozRoutes.forum(defaultForumId, defaultForumTitle.orEmpty()))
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

    NavHost(
        navController = navController,
        startDestination = VozRoutes.HOME,
    ) {
        composable(VozRoutes.HOME) {
            HomeScreen(
                onOpenForum = { forumId, title ->
                    navController.navigate(VozRoutes.forum(forumId, title))
                },
                onOpenThread = { threadId, title, unread ->
                    navController.navigate(VozRoutes.thread(threadId = threadId, unread = unread, title = title))
                },
                onOpenUrl = ::openUrlOrInApp,
                onOpenSearch = {
                    navController.navigate(VozRoutes.SEARCH)
                },
                onOpenLibrary = { tab ->
                    navController.navigate(VozRoutes.library(tab))
                },
                onOpenAuth = {
                    navController.navigate(VozRoutes.AUTH)
                },
                onOpenAlerts = {
                    navController.navigate(VozRoutes.ALERTS)
                },
                onOpenConversations = {
                    navController.navigate(VozRoutes.CONVERSATIONS)
                },
                onOpenSettings = {
                    navController.navigate(VozRoutes.SETTINGS)
                },
                onOpenIgnoreList = {
                    navController.navigate(VozRoutes.IGNORE_LIST)
                },
                onCheckUpdate = onCheckUpdate,
                hasUpdateAvailable = hasUpdateAvailable,
            )
        }

        composable(VozRoutes.SEARCH) {
            SearchScreen(
                onBack = { navController.popBackStack() },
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
                onBack = { navController.popBackStack() },
                onOpenThreadAtPage = { threadId, page, title ->
                    navController.navigate(VozRoutes.thread(threadId = threadId, page = page, title = title))
                },
            )
        }

        composable(VozRoutes.IGNORE_LIST) {
            IgnoreListScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(VozRoutes.AUTH) {
            AuthScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(VozRoutes.ALERTS) {
            AlertsScreen(
                onBack = { navController.popBackStack() },
                onOpenUrl = ::openUrlOrInApp,
                onOpenAuth = { navController.navigate(VozRoutes.AUTH) },
            )
        }

        composable(VozRoutes.CONVERSATIONS) {
            ConversationsScreen(
                onBack = { navController.popBackStack() },
                onOpenConversation = { id, title ->
                    navController.navigate(VozRoutes.conversationDetail(id, title))
                },
                onOpenAuth = { navController.navigate(VozRoutes.AUTH) },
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
                onBack = { navController.popBackStack() },
                onOpenImage = { url, title ->
                    navController.navigate(VozRoutes.gallery(url, title))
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
                onBack = { navController.popBackStack() },
                onOpenSubForum = { forumId, title ->
                    navController.navigate(VozRoutes.forum(forumId, title))
                },
                onOpenThread = { threadId, title, unread ->
                    navController.navigate(VozRoutes.thread(threadId = threadId, unread = unread, title = title))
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
                onBack = { navController.popBackStack() },
                onOpenImage = { url, title ->
                    navController.navigate(VozRoutes.gallery(url, title))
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
            ),
        ) {
            GalleryScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(VozRoutes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenIgnoreList = { navController.navigate(VozRoutes.IGNORE_LIST) },
                onOpenLibrary = { navController.navigate(VozRoutes.library(0)) },
            )
        }
    }
}
