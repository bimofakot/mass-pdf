package com.massbim.masspdf.pdf

import android.content.Context
import android.util.LruCache
import com.massbim.masspdf.R
import com.massbim.masspdf.di.DefaultDispatcherProvider
import com.massbim.masspdf.di.DispatcherProvider
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.yield

enum class PdfSearchEngineKind {
    NATIVE_ANDROID,
    PDFBOX_JVM
}

data class PdfSearchMatch(val pageIndex: Int, val matchIndexInPage: Int, val snippet: String, val query: String)

sealed class PdfSearchState {
    data object Idle : PdfSearchState()

    data class Searching(val query: String, val processedPages: Int, val totalPages: Int, val matchesFound: Int) :
        PdfSearchState()

    data class Completed(
        val query: String,
        val matches: List<PdfSearchMatch>,
        val currentMatchIndex: Int,
        val engineUsed: PdfSearchEngineKind
    ) : PdfSearchState()

    data class Error(val query: String, val message: String) : PdfSearchState()
}

class PdfTextSearchEngine(
    private val context: Context,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) {

    // Bounded UTF-16 character cache (~1.5 MB max) so repeated searches in the same PDF are instant
    private val pageTextCache = object : LruCache<String, String>(750_000) {
        override fun sizeOf(key: String, value: String): Int = value.length.coerceAtLeast(1)
    }

    private var cachedDocKey: String = ""

    fun clearCacheForDocument(docKey: String? = null) {
        if (docKey == null || docKey == cachedDocKey) {
            pageTextCache.evictAll()
            if (docKey == cachedDocKey) {
                cachedDocKey = ""
            }
        }
    }

    fun searchDocument(source: ActivePdfSource, rawQuery: String, renderEngine: PdfRenderEngine): Flow<PdfSearchState> =
        flow {
            val query = rawQuery.trim()
            if (query.isEmpty()) {
                emit(PdfSearchState.Idle)
                return@flow
            }

            if (cachedDocKey != source.docKey) {
                pageTextCache.evictAll()
                cachedDocKey = source.docKey
            }

            val totalPages = source.pageCount.coerceAtLeast(0)
            if (totalPages == 0) {
                val engine = if (source.supportsNativeSearch) {
                    PdfSearchEngineKind.NATIVE_ANDROID
                } else {
                    PdfSearchEngineKind.PDFBOX_JVM
                }
                emit(PdfSearchState.Completed(query, emptyList(), -1, engine))
                return@flow
            }

            emit(PdfSearchState.Searching(query, processedPages = 0, totalPages = totalPages, matchesFound = 0))

            if (source.supportsNativeSearch && tryEmitNativeSearch(source, query, totalPages, renderEngine)) {
                return@flow
            }

            runPdfBoxSearch(source, query, totalPages)
        }.flowOn(dispatchers.io)

    private suspend fun FlowCollector<PdfSearchState>.tryEmitNativeSearch(
        source: ActivePdfSource,
        query: String,
        totalPages: Int,
        renderEngine: PdfRenderEngine
    ): Boolean {
        val nativeResult = runNativeSearch(source, query, renderEngine) { processed, found ->
            emit(PdfSearchState.Searching(query, processed, totalPages, found))
        } ?: return false
        emit(
            PdfSearchState.Completed(
                query = query,
                matches = nativeResult,
                currentMatchIndex = if (nativeResult.isNotEmpty()) 0 else -1,
                engineUsed = PdfSearchEngineKind.NATIVE_ANDROID
            )
        )
        return true
    }

    private suspend fun FlowCollector<PdfSearchState>.runPdfBoxSearch(
        source: ActivePdfSource,
        query: String,
        totalPages: Int
    ) {
        val matches = mutableListOf<PdfSearchMatch>()
        var pdDocument: PDDocument? = null
        var stripper: PDFTextStripper? = null
        try {
            for (pageIndex in 0 until totalPages) {
                currentCoroutineContext().ensureActive()
                val cacheKey = "${source.docKey}:$pageIndex"
                val pageText = pageTextCache.get(cacheKey) ?: run {
                    if (pdDocument == null) {
                        pdDocument = PdfBoxSupport.loadPdDocument(
                            context = context,
                            localFile = source.localFile,
                            uri = source.uri,
                            password = source.password
                        )
                        stripper = PDFTextStripper().apply { sortByPosition = true }
                    }
                    extractAndCachePageText(cacheKey, pageIndex, pdDocument, stripper)
                }

                if (pageText.isNotEmpty()) {
                    matches.addAll(findMatchesInPageText(pageIndex, pageText, query))
                }
                if (pageIndex % PROGRESS_EMIT_INTERVAL == 0 || pageIndex == totalPages - 1) {
                    emit(PdfSearchState.Searching(query, pageIndex + 1, totalPages, matches.size))
                }
                yield()
            }

            emit(
                PdfSearchState.Completed(
                    query = query,
                    matches = matches,
                    currentMatchIndex = if (matches.isNotEmpty()) 0 else -1,
                    engineUsed = PdfSearchEngineKind.PDFBOX_JVM
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: OutOfMemoryError) {
            pageTextCache.evictAll()
            emit(PdfSearchState.Error(query, context.getString(R.string.error_search_oom)))
        } catch (_: Throwable) {
            emit(PdfSearchState.Error(query, context.getString(R.string.error_search_failed)))
        } finally {
            runCatching { pdDocument?.close() }
        }
    }

    private fun extractAndCachePageText(
        cacheKey: String,
        pageIndex: Int,
        pdDocument: PDDocument?,
        stripper: PDFTextStripper?
    ): String {
        val doc = pdDocument ?: return ""
        val activeStripper = stripper ?: return ""
        activeStripper.startPage = pageIndex + 1
        activeStripper.endPage = pageIndex + 1
        val extracted = normalizeWhitespace(activeStripper.getText(doc))
        pageTextCache.put(cacheKey, extracted)
        return extracted
    }

    private suspend fun runNativeSearch(
        source: ActivePdfSource,
        query: String,
        renderEngine: PdfRenderEngine,
        onProgress: suspend (processedPages: Int, matchesFound: Int) -> Unit
    ): List<PdfSearchMatch>? {
        val matches = mutableListOf<PdfSearchMatch>()
        for (pageIndex in 0 until source.pageCount) {
            currentCoroutineContext().ensureActive()
            val hit = renderEngine.searchPageNative(pageIndex, query) ?: return null

            if (hit.matchCount > 0) {
                val normalized = normalizeWhitespace(hit.pageText)
                val textMatches = if (normalized.isNotEmpty()) {
                    findMatchesInPageText(pageIndex, normalized, query)
                } else {
                    emptyList()
                }
                if (textMatches.isNotEmpty()) {
                    matches.addAll(textMatches)
                } else {
                    repeat(hit.matchCount.coerceAtMost(MAX_MATCHES_PER_PAGE)) { idx ->
                        matches.add(
                            PdfSearchMatch(
                                pageIndex = pageIndex,
                                matchIndexInPage = idx,
                                snippet = context.getString(
                                    R.string.search_match_page_fallback,
                                    pageIndex + 1
                                ),
                                query = query
                            )
                        )
                    }
                }
            }

            if (pageIndex % PROGRESS_EMIT_INTERVAL == 0 || pageIndex == source.pageCount - 1) {
                onProgress(pageIndex + 1, matches.size)
            }
            yield()
        }
        return matches
    }

    companion object {
        private const val PROGRESS_EMIT_INTERVAL = 4
        private const val SNIPPET_CONTEXT_CHARS = 42
        private const val MAX_MATCHES_PER_PAGE = 50

        internal fun normalizeWhitespace(input: String): String {
            if (input.isBlank()) return ""
            return input.replace(Regex("\\s+"), " ").trim()
        }

        internal fun findMatchesInPageText(
            pageIndex: Int,
            normalizedPageText: String,
            query: String
        ): List<PdfSearchMatch> {
            if (normalizedPageText.isEmpty() || query.isEmpty()) return emptyList()
            val results = mutableListOf<PdfSearchMatch>()
            var searchFrom = 0
            var matchInPage = 0

            while (searchFrom < normalizedPageText.length && matchInPage < MAX_MATCHES_PER_PAGE) {
                val foundAt = normalizedPageText.indexOf(query, startIndex = searchFrom, ignoreCase = true)
                if (foundAt < 0) break

                val snippetStart = (foundAt - SNIPPET_CONTEXT_CHARS).coerceAtLeast(0)
                val snippetEnd = (foundAt + query.length + SNIPPET_CONTEXT_CHARS)
                    .coerceAtMost(normalizedPageText.length)

                val prefix = if (snippetStart > 0) "…" else ""
                val suffix = if (snippetEnd < normalizedPageText.length) "…" else ""
                val snippet = prefix + normalizedPageText.substring(snippetStart, snippetEnd).trim() + suffix

                results.add(
                    PdfSearchMatch(
                        pageIndex = pageIndex,
                        matchIndexInPage = matchInPage,
                        snippet = snippet,
                        query = query
                    )
                )

                matchInPage++
                searchFrom = foundAt + query.length.coerceAtLeast(1)
            }

            return results
        }
    }
}
