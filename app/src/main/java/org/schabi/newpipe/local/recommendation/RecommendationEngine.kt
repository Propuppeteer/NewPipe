/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.schabi.newpipe.local.recommendation

import java.time.Duration
import java.time.OffsetDateTime
import kotlin.math.ln
import kotlin.math.pow
import kotlin.random.Random
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** A watched stream, whose related streams are used as recommendations. */
data class WatchedStream(
    val url: String,
    val uploader: String,
    val lastWatched: OffsetDateTime,
    val watchCount: Long
)

/** The logic that picks recommendations. It does not access the network nor the database. */
object RecommendationEngine {
    private const val HALF_LIFE_DAYS = 14.0
    private const val SAME_UPLOADER_PENALTY = 0.6
    private const val MAX_ITEMS_PER_UPLOADER = 3

    /** Makes the position in a list of related streams matter less than being in many lists. */
    private const val RANK_OFFSET = 10.0

    /**
     * Sorts the watch history by how much each stream should influence the recommendations: recent
     * and often watched streams first, without letting a single channel take over.
     *
     * @param seed changes the order slightly, so that refreshing gives different results; the same
     * seed always gives the same order
     */
    fun sortSources(
        history: List<WatchedStream>,
        now: OffsetDateTime,
        seed: Int
    ): List<WatchedStream> {
        val random = Random(seed)
        val seenPerUploader = HashMap<String, Int>()

        return history
            .sortedBy { it.url } // the jitter must not depend on the order of the database
            .map { it to score(it, now) * random.nextDouble(0.5, 1.0) }
            .sortedByDescending { it.second }
            .map { (stream, score) ->
                val seen = seenPerUploader.getOrDefault(stream.uploader, 0)
                seenPerUploader[stream.uploader] = seen + 1
                stream to score * SAME_UPLOADER_PENALTY.pow(seen)
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun score(stream: WatchedStream, now: OffsetDateTime): Double {
        val days = Duration.between(stream.lastWatched, now).toHours().coerceAtLeast(0) / 24.0
        return 0.5.pow(days / HALF_LIFE_DAYS) * (1 + ln(stream.watchCount.coerceAtLeast(1).toDouble()))
    }

    /**
     * Merges lists of related streams: streams that are related to many of the watched ones come
     * first, and each channel only gets a few places.
     *
     * @param excludedUrls streams to leave out, i.e. those already watched or already shown
     */
    fun rank(
        relatedStreams: List<List<StreamInfoItem>>,
        excludedUrls: Set<String>
    ): List<StreamInfoItem> {
        val items = LinkedHashMap<String, StreamInfoItem>()
        val scores = HashMap<String, Double>()
        relatedStreams.forEach { list ->
            list.filter { it.url !in excludedUrls }
                .distinctBy { it.url }
                .forEachIndexed { index, item ->
                    items.putIfAbsent(item.url, item)
                    scores[item.url] = (scores[item.url] ?: 0.0) + 1 / (RANK_OFFSET + index)
                }
        }

        val seenPerUploader = HashMap<String, Int>()
        return items.values
            .sortedByDescending { scores.getValue(it.url) }
            .filter { item ->
                val uploader = item.uploaderUrl ?: item.uploaderName ?: return@filter true
                val seen = seenPerUploader.getOrDefault(uploader, 0)
                seenPerUploader[uploader] = seen + 1
                seen < MAX_ITEMS_PER_UPLOADER
            }
    }
}
