package com.vozreader.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vozreader.data.parser.XenForoUrlResolver
import com.vozreader.ui.screen.auth.AuthScreen
import com.vozreader.ui.screen.forum.ForumScreen
import com.vozreader.ui.screen.gallery.GalleryScreen
import com.vozreader.ui.screen.home.HomeScreen
import com.vozreader.ui.screen.inbox.AlertsScreen
import com.vozreader.ui.screen.inbox.ConversationDetailScreen
import com.vozreader.ui.screen.inbox.ConversationsScreen
import com.vozreader.ui.screen.settings.SettingsScreen
import com.vozreader.ui.screen.thread.ThreadScreen

object VozRoutes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val AUTH = "auth"
    const val ALERTS = "alerts"
    const val CONVERSATIONS = "conversations"
    const val CONVERSATION_DETAIL = "conversation/{conversationId}?title={title}"
    const val FORUM = "forum/{forumId}?title={title}"
    const val THREAD = "thread/{threadId}?page={page}&unread={unread}&title={title}"
    const val GALLERY = "gallery?url={url}&title={title}"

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
    navController: NavHostController = rememberNavController(),
) {
    val uriHandler = LocalUriHandler.current

    fun openUrlOrInApp(url: String) {
        val isVozHost = url.contains("://voz.vn/", ignoreCase = true) ||
            url.equals("https://voz.vn", ignoreCase = true)
        if (isVozHost) {
            XenForoUrlResolver.extractThreadId(url)?.let { threadId ->
                val page = XenForoUrlResolver.extractPageNumber(url) ?: 1
                val unread = url.contains("/unread", ignoreCase = true)
                navController.navigate(VozRoutes.thread(threadId = threadId, page = page, unread = unread))
                return
            }
            XenForoUrlResolver.extractForumId(url)?.let { forumId ->
                navController.navigate(VozRoutes.forum(forumId = forumId))
                return
            }
        }
        try {
            uriHandler.openUri(url)
        } catch (_: Exception) {
            // Ignore malformed or unhandled URIs cleanly.
        }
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
            )
        }
    }
}
