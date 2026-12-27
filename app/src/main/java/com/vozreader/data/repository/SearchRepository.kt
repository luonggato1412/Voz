package com.vozreader.data.repository

import com.vozreader.data.network.VozClient
import com.vozreader.data.parser.SearchParser
import com.vozreader.domain.error.VozException
import com.vozreader.domain.model.SearchResultPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

interface SearchRepository {
    suspend fun search(
        keywords: String = "",
        author: String = "",
        userId: Long? = null,
        forumId: Long? = null,
        titleOnly: Boolean = false,
        pageUrl: String? = null,
    ): SearchResultPage
}

@Singleton
class DefaultSearchRepository @Inject constructor(
    private val vozClient: VozClient,
    private val searchParser: SearchParser,
    private val authRepository: AuthRepository,
) : SearchRepository {

    override suspend fun search(
        keywords: String,
        author: String,
        userId: Long?,
        forumId: Long?,
        titleOnly: Boolean,
        pageUrl: String?,
    ): SearchResultPage {
        val response = when {
            !pageUrl.isNullOrBlank() -> vozClient.get(pageUrl)

            keywords.isBlank() && userId != null -> {
                vozClient.get("/search/member?user_id=$userId&content=post")
            }

            keywords.isBlank() && author.isNotBlank() -> {
                val encodedUser = URLEncoder.encode(author.trim(), Charsets.UTF_8.name())
                vozClient.get("/search/member?content=post&username=$encodedUser")
            }

            else -> {
                val cleanKeywords = keywords.trim()
                val cleanAuthor = author.trim()
                if (cleanKeywords.isEmpty() && cleanAuthor.isEmpty()) {
                    throw VozException.ForumError(listOf("Vui lòng nhập từ khóa hoặc tên thành viên để tìm kiếm"))
                }
                val token = authRepository.requireCsrfToken()
                val fields = linkedMapOf<String, String>()
                if (cleanKeywords.isNotEmpty()) {
                    fields["keywords"] = cleanKeywords
                }
                if (cleanAuthor.isNotEmpty()) {
                    fields["c[users]"] = cleanAuthor
                }
                if (forumId != null && forumId > 0) {
                    fields["c[nodes][]"] = forumId.toString()
                    fields["c[child_nodes]"] = "1"
                }
                if (titleOnly) {
                    fields["c[title_only]"] = "1"
                }
                fields["order"] = "date"
                fields["search_type"] = "post"

                vozClient.postForm(
                    pathOrUrl = "/search/search",
                    formFields = fields,
                    ajaxJson = false,
                    xfToken = token,
                    requestUri = "/search/",
                )
            }
        }

        if (response.statusCode !in 200..299) {
            throw VozException.ForumError(
                errors = listOf("Tìm kiếm thất bại (HTTP ${response.statusCode})"),
                statusCode = response.statusCode,
            )
        }

        val parsed = withContext(Dispatchers.Default) {
            searchParser.parse(response.body, finalUrl = response.finalUrl)
        }
        authRepository.updateFromPageMeta(parsed.meta)
        return parsed
    }
}
