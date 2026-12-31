package org.schabi.newpipe.local.recommendation

import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

class RecommendationEngineTest {
    private val now = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)

    private fun watched(url: String, uploader: String, daysAgo: Long, count: Long = 1): WatchedStream {
        return WatchedStream(url, uploader, now.minusDays(daysAgo), count)
    }

    private fun item(url: String, uploader: String = url): StreamInfoItem {
        return StreamInfoItem(0, url, url, StreamType.VIDEO_STREAM)
            .apply { uploaderName = uploader }
    }

    @Test
    fun `recent streams come before old ones`() {
        val history = listOf(watched("old", "a", 90), watched("new", "b", 0))
        repeat(20) { seed ->
            assertEquals("new", RecommendationEngine.sortSources(history, now, seed).first().url)
        }
    }

    @Test
    fun `one channel does not take all of the first places`() {
        val history = (1..10).map { watched("a$it", "a", 0) } + watched("b", "b", 3)
        repeat(20) { seed ->
            val first = RecommendationEngine.sortSources(history, now, seed).take(4)
            assertTrue(first.any { it.uploader == "b" })
        }
    }

    @Test
    fun `order depends only on the seed`() {
        val history = (1..20).map { watched("v$it", "c$it", 0) }
        val order = RecommendationEngine.sortSources(history, now, 1)
        assertEquals(order, RecommendationEngine.sortSources(history.reversed(), now, 1))
        assertNotEquals(order, RecommendationEngine.sortSources(history, now, 2))
    }

    @Test
    fun `streams related to more sources come first`() {
        val ranked = RecommendationEngine.rank(
            listOf(listOf(item("x"), item("both")), listOf(item("y"), item("both"))),
            emptySet()
        )
        assertEquals(listOf("both", "x", "y"), ranked.map { it.url })
    }

    @Test
    fun `excluded streams are left out and channels are limited`() {
        val related = (1..10).map { item("v$it", "same") } + item("watched", "other")
        val ranked = RecommendationEngine.rank(listOf(related), setOf("watched"))
        assertEquals(listOf("v1", "v2", "v3"), ranked.map { it.url })
    }
}
