/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.schabi.newpipe.local.recommendation

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import io.reactivex.rxjava3.core.Single
import org.schabi.newpipe.R
import org.schabi.newpipe.error.UserAction
import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.fragments.list.BaseListInfoFragment
import org.schabi.newpipe.util.ServiceHelper

/** Shows streams related to those in the watch history. */
class RecommendationFragment :
    BaseListInfoFragment<StreamInfoItem, RecommendationsInfo>(UserAction.REQUESTED_STREAM) {

    private lateinit var recommendationManager: RecommendationManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        recommendationManager = RecommendationManager(requireContext())
        name = getString(R.string.recommendations)
        url = ""
        if (serviceId < 0) {
            serviceId = ServiceHelper.getSelectedServiceId(requireContext())
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_recommendations, container, false)
    }

    override fun initListeners() {
        super.initListeners()
        val swipeRefreshLayout = requireView().findViewById<SwipeRefreshLayout>(R.id.swipe_refresh)
        swipeRefreshLayout.setOnRefreshListener {
            // the normal progress bar is shown while loading
            swipeRefreshLayout.isRefreshing = false
            reloadContent()
        }
    }

    override fun onResume() {
        super.onResume()
        val selectedServiceId = ServiceHelper.getSelectedServiceId(requireContext())
        if (serviceId != selectedServiceId) {
            serviceId = selectedServiceId
            startLoading(false)
        }
    }

    override fun loadResult(forceLoad: Boolean): Single<RecommendationsInfo> {
        val service = serviceId
        val title = name
        return recommendationManager.loadFirstPage(service, forceLoad)
            .map { RecommendationsInfo(service, title, it) }
    }

    override fun loadMoreItemsLogic(): Single<InfoItemsPage<StreamInfoItem>> {
        val page = currentNextPage ?: return Single.just(InfoItemsPage.emptyPage())
        val shownUrls = infoListAdapter.itemsList.mapTo(HashSet()) { it.url }
        return recommendationManager.loadNextPage(serviceId, page, shownUrls)
    }

    override fun showEmptyState() {
        super.showEmptyState()
        setEmptyStateMessage(R.string.recommendations_empty)
    }
}
