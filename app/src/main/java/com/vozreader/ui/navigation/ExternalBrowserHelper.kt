package com.vozreader.ui.navigation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import com.vozreader.data.network.VozEndpoints
import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.Post

/**
 * Opens external HTTP/HTTPS links inside Chrome Custom Tabs styled with the app's VOZ Navy
 * toolbar so readers can open articles (e.g. Điểm báo) without losing their place in the thread.
 * Falls back cleanly to the default ACTION_VIEW handler when Custom Tabs is unavailable or for
 * non-HTTP schemes.
 */
object ExternalBrowserHelper {

    fun openUrl(
        context: Context,
        url: String,
        toolbarColorArgb: Int,
        isDarkTheme: Boolean,
    ) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return

        val uri = try {
            Uri.parse(trimmed)
        } catch (_: Exception) {
            return
        }

        val scheme = uri.scheme?.lowercase()
        if (scheme == "http" || scheme == "https") {
            try {
                val colorSchemeParams = CustomTabColorSchemeParams.Builder()
                    .setToolbarColor(toolbarColorArgb)
                    .build()

                val customTabsIntent = CustomTabsIntent.Builder()
                    .setDefaultColorSchemeParams(colorSchemeParams)
                    .setColorScheme(
                        if (isDarkTheme) {
                            CustomTabsIntent.COLOR_SCHEME_DARK
                        } else {
                            CustomTabsIntent.COLOR_SCHEME_LIGHT
                        },
                    )
                    .setShowTitle(true)
                    .setShareState(CustomTabsIntent.SHARE_STATE_ON)
                    .setUrlBarHidingEnabled(true)
                    .build()

                customTabsIntent.launchUrl(context, uri)
                return
            } catch (_: Exception) {
                // Fall back to standard ACTION_VIEW below.
            }
        }

        try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            // Ignore unresolvable URIs cleanly.
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun shareText(context: Context, text: String, chooserTitle: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
        } catch (_: Exception) {
            // Ignore when no share target exists.
        }
    }
}

/**
 * Pure URL & text formatting utilities for copying and sharing threads and posts.
 */
object VozShareHelper {

    fun buildThreadUrl(threadId: Long, page: Int = 1): String {
        val base = "${VozEndpoints.BASE_URL}/t/$threadId/"
        return if (page > 1) "${base}page-$page" else base
    }

    fun buildPostUrl(postId: Long): String = "${VozEndpoints.BASE_URL}/p/$postId/"

    fun buildThreadShareText(title: String, threadId: Long, page: Int = 1): String {
        val url = buildThreadUrl(threadId = threadId, page = page)
        val cleanTitle = title.trim()
        return if (cleanTitle.isNotEmpty()) "$cleanTitle\n$url" else url
    }

    fun buildPostShareText(post: Post, threadTitle: String? = null): String {
        val url = buildPostUrl(post.id)
        val header = buildString {
            val cleanTitle = threadTitle?.trim().orEmpty()
            if (cleanTitle.isNotEmpty()) {
                append(cleanTitle)
                append(" — ")
            }
            append(post.author.username)
            post.numberInThread?.let { append(" (#$it)") }
        }
        val snippet = extractPlainText(post.contentBlocks, includeQuotes = false)
            .replace(Regex("\\s+"), " ")
            .trim()
            .let { if (it.length > 180) it.take(177) + "..." else it }

        return buildString {
            append(header)
            if (snippet.isNotEmpty()) {
                append("\n")
                append(snippet)
            }
            append("\n")
            append(url)
        }
    }

    fun extractPlainText(
        blocks: List<BbCodeBlock>,
        includeQuotes: Boolean = false,
    ): String {
        val parts = ArrayList<String>()
        collectPlainText(blocks, includeQuotes, parts)
        return parts.joinToString("\n\n").trim()
    }

    private fun collectPlainText(
        blocks: List<BbCodeBlock>,
        includeQuotes: Boolean,
        output: MutableList<String>,
    ) {
        blocks.forEach { block ->
            when (block) {
                is BbCodeBlock.TextBlock -> {
                    val text = block.plainText().trim()
                    if (text.isNotEmpty()) output.add(text)
                }

                is BbCodeBlock.QuoteBlock -> {
                    if (includeQuotes) {
                        val nested = extractPlainText(block.blocks, includeQuotes = true)
                        if (nested.isNotEmpty()) {
                            val prefix = block.author?.takeIf { it.isNotBlank() }?.let { "$it viết:\n" }.orEmpty()
                            output.add("> $prefix$nested".replace("\n", "\n> "))
                        }
                    }
                }

                is BbCodeBlock.SpoilerBlock -> {
                    val nested = extractPlainText(block.blocks, includeQuotes = includeQuotes)
                    if (nested.isNotEmpty()) {
                        val title = block.title?.takeIf { it.isNotBlank() } ?: "Spoiler"
                        output.add("[$title]\n$nested")
                    }
                }

                is BbCodeBlock.CodeBlock -> {
                    val code = block.code.trim()
                    if (code.isNotEmpty()) output.add(code)
                }

                is BbCodeBlock.ListBlock -> {
                    val lines = block.items.mapIndexedNotNull { idx, itemBlocks ->
                        val itemText = extractPlainText(itemBlocks, includeQuotes = includeQuotes)
                            .replace("\n", " ")
                            .trim()
                        if (itemText.isEmpty()) {
                            null
                        } else if (block.ordered) {
                            "${idx + 1}. $itemText"
                        } else {
                            "• $itemText"
                        }
                    }
                    if (lines.isNotEmpty()) output.add(lines.joinToString("\n"))
                }

                is BbCodeBlock.LinkCardBlock -> {
                    val label = block.title?.takeIf { it.isNotBlank() }
                    output.add(if (label != null) "$label (${block.url})" else block.url)
                }

                is BbCodeBlock.YouTubeEmbedBlock -> output.add(block.url)
                is BbCodeBlock.ImgurEmbedBlock -> output.add(block.url)
                is BbCodeBlock.VideoBlock -> output.add(block.url)
                is BbCodeBlock.ImageBlock -> Unit
                BbCodeBlock.HorizontalRuleBlock -> Unit
            }
        }
    }
}
