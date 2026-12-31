/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.schabi.newpipe.local.recommendation

import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage
import org.schabi.newpipe.extractor.ListInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Wraps a page of recommendations, so that it can be shown like any other list. */
class RecommendationsInfo(
    serviceId: Int,
    name: String,
    page: InfoItemsPage<StreamInfoItem>
) : ListInfo<StreamInfoItem>(
    serviceId,
    ListLinkHandler("", "", "recommendations", emptyList(), ""),
    name
) {
    init {
        relatedItems = page.items
        nextPage = page.nextPage
    }
}
