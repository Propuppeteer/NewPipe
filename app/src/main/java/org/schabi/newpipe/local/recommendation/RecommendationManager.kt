/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.schabi.newpipe.local.recommendation

import android.content.Context
import android.util.Log
import io.reactivex.rxjava3.core.Single
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.local.history.HistoryRecordManager
import org.schabi.newpipe.util.ExtractorHelper

/**
 * Recommends streams based on the watch history. Everything is computed on the device: the only
 * requests made are those for the pages of streams that were already watched.
 */
class RecommendationManager(context: Context) {
    private val historyManager = HistoryRecordManager(context)
    private val cacheDir = context.cacheDir

    /**
     * @param forceLoad whether to ignore the saved recommendations and to choose new ones
     */
    fun loadFirstPage(serviceId: Int, forceLoad: Boolean): Single<InfoItemsPage<StreamInfoItem>> {
        return getHistory(serviceId).flatMap { history ->
            val cacheFile = File(cacheDir, "recommendations_$serviceId")
            if (history.isEmpty()) {
                // do not keep what was derived from a history that has been deleted
                cacheFile.delete()
                return@flatMap Single.just(InfoItemsPage.emptyPage<StreamInfoItem>())
            }

            val saved = if (forceLoad) null else readCache(cacheFile, history)
            if (saved != null) {
                Single.just(saved)
            } else {
                loadPage(serviceId, history, Random.nextInt(), 0, emptySet())
                    .doOnSuccess { writeCache(cacheFile, it) }
            }
        }
    }

    fun loadNextPage(
        serviceId: Int,
        page: Page,
        shownUrls: Set<String>
    ): Single<InfoItemsPage<StreamInfoItem>> {
        val (seed, offset) = page.id.split(PAGE_SEPARATOR).map { it.toInt() }
        return getHistory(serviceId).flatMap { loadPage(serviceId, it, seed, offset, shownUrls) }
    }

    private fun getHistory(serviceId: Int): Single<List<WatchedStream>> {
        return historyManager.getStreamStatistics().firstOrError().map { entries ->
            entries.filter { it.streamEntity.serviceId == serviceId }.map {
                WatchedStream(
                    it.streamEntity.url,
                    it.streamEntity.uploader,
                    it.latestAccessDate,
                    it.watchCount
                )
            }
        }
    }

    private fun loadPage(
        serviceId: Int,
        history: List<WatchedStream>,
        seed: Int,
        offset: Int,
        shownUrls: Set<String>
    ): Single<InfoItemsPage<StreamInfoItem>> {
        val now = OffsetDateTime.now(ZoneOffset.UTC)
        val sources = RecommendationEngine.sortSources(history, now, seed).take(MAX_SOURCES)
        val batch = sources.drop(offset).take(SOURCES_PER_PAGE)
        if (batch.isEmpty()) {
            return Single.just(InfoItemsPage.emptyPage())
        }

        val nextOffset = offset + batch.size
        val nextPage = if (nextOffset < sources.size) {
            Page(PAGE_URL, "$seed$PAGE_SEPARATOR$nextOffset")
        } else {
            null
        }
        val excludedUrls = shownUrls + history.map { it.url }

        // One request after the other, since services might block clients that send too many
        return Single.concat(batch.map { getRelatedStreams(serviceId, it.url) })
            .toList()
            .flatMap { results ->
                if (results.all { it.isFailure }) {
                    return@flatMap Single.error(results.first().exceptionOrNull()!!)
                }

                val items = RecommendationEngine.rank(results.mapNotNull { it.getOrNull() }, excludedUrls)
                if (items.isEmpty() && nextPage != null) {
                    loadPage(serviceId, history, seed, nextOffset, shownUrls)
                } else {
                    Single.just(InfoItemsPage(items, nextPage, emptyList()))
                }
            }
    }

    /** Never fails, since e.g. a watched stream might have been deleted in the meantime. */
    private fun getRelatedStreams(serviceId: Int, url: String): Single<Result<List<StreamInfoItem>>> {
        return ExtractorHelper.getStreamInfo(serviceId, url, false)
            .map { Result.success(it.relatedItems.filterIsInstance<StreamInfoItem>()) }
            .onErrorReturn { Result.failure(it) }
    }

    private fun readCache(file: File, history: List<WatchedStream>): InfoItemsPage<StreamInfoItem>? {
        val age = System.currentTimeMillis() - file.lastModified()
        if (!file.exists() || age !in 0..CACHE_DURATION_MILLIS) {
            return null
        }

        return try {
            val saved = ObjectInputStream(file.inputStream().buffered()).use { it.readObject() }
            val watchedUrls = history.mapTo(HashSet()) { it.url }
            (saved as SavedPage).let { page ->
                val items = page.items.filter { it.url !in watchedUrls }
                val nextPage = page.nextPageId?.let { Page(PAGE_URL, it) }
                if (items.isEmpty()) null else InfoItemsPage(items, nextPage, emptyList())
            }
        } catch (e: Exception) {
            // e.g. saved by another version of the app
            Log.w(TAG, "Could not read saved recommendations", e)
            null
        }
    }

    private fun writeCache(file: File, page: InfoItemsPage<StreamInfoItem>) {
        try {
            ObjectOutputStream(file.outputStream().buffered()).use {
                it.writeObject(SavedPage(ArrayList(page.items), page.nextPage?.id))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not save recommendations", e)
            file.delete()
        }
    }

    private class SavedPage(
        val items: ArrayList<StreamInfoItem>,
        val nextPageId: String?
    ) : Serializable {
        companion object {
            private const val serialVersionUID = 1L
        }
    }

    companion object {
        private const val TAG = "RecommendationManager"
        private const val PAGE_URL = "recommendations"
        private const val PAGE_SEPARATOR = ":"
        private const val SOURCES_PER_PAGE = 4
        private const val MAX_SOURCES = 40
        private val CACHE_DURATION_MILLIS = TimeUnit.HOURS.toMillis(3)
    }
}
