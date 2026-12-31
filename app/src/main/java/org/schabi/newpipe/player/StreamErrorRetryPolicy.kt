/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.schabi.newpipe.player

import kotlin.math.abs

/**
 * Decides whether a stream that failed because of its source (e.g. an expired URL answered with
 * HTTP 403) should be loaded again with freshly extracted data, instead of being skipped.
 *
 * Retries are limited, so that a stream which is really unavailable does not reload forever. The
 * limit starts over once playback moved away from the position of the previous failure, since that
 * means that the last retry did work.
 */
class StreamErrorRetryPolicy {
    private var lastKey: String? = null
    private var lastPositionMillis = 0L
    private var retries = 0

    /**
     * @param streamKey what identifies the failed stream, e.g. its URL
     * @param positionMillis the playback position at which the stream failed
     * @return whether the stream should be loaded again
     */
    fun shouldRetry(streamKey: String, positionMillis: Long): Boolean {
        val isNewFailure = streamKey != lastKey ||
            abs(positionMillis - lastPositionMillis) > PROGRESS_THRESHOLD_MILLIS
        if (isNewFailure) {
            retries = 0
        }

        lastKey = streamKey
        lastPositionMillis = positionMillis

        if (retries >= MAX_RETRIES) {
            return false
        }
        retries++
        return true
    }

    fun reset() {
        lastKey = null
        lastPositionMillis = 0
        retries = 0
    }

    companion object {
        const val MAX_RETRIES = 2
        const val PROGRESS_THRESHOLD_MILLIS = 10_000L
    }
}
