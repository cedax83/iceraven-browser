/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.search

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import androidx.navigation.fragment.findNavController
import mozilla.components.browser.state.search.SearchEngine
import mozilla.components.support.ktx.android.view.hideKeyboard
import org.mozilla.fenix.R
import org.mozilla.fenix.e2e.SystemInsetsPaddedFragment
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.ext.requireComponents
import org.mozilla.fenix.ext.showToolbar
import org.mozilla.fenix.theme.FirefoxTheme

/** A [Fragment] that allows user to select what search engine shortcuts will be visible in the quick search menu. */
class SearchShortcutsFragment : Fragment(), SystemInsetsPaddedFragment {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ) = content {
        FirefoxTheme {
            val settings = requireComponents.settings
            var userOrder by remember { mutableStateOf(settings.searchEnginesUserOrder) }
            var deletedIds by remember { mutableStateOf(settings.deletedSearchEngineIds) }

            SearchEngineShortcuts(
                getString(R.string.preferences_category_engines_in_search_menu),
                requireComponents.core.store,
                userOrder = userOrder,
                deletedIds = deletedIds,
                onEditEngineClicked = {
                    navigateToSaveEngineFragment(it)
                },
                onCheckboxClicked = { engine, isEnabled ->
                    requireContext()
                        .components
                        .useCases
                        .searchUseCases
                        .updateDisabledSearchEngineIds(
                            engine.id,
                            isEnabled,
                        )
                },
                onDeleteEngineClicked = { engine ->
                    requireContext().components.useCases.searchUseCases.removeSearchEngine(engine)
                    // fork: a built-in search engine stays among the available ones once removed, so it is
                    // also left out by id until the deleted search engines are restored.
                    if (engine.type != SearchEngine.Type.CUSTOM) {
                        deletedIds = deletedIds + engine.id
                        settings.deletedSearchEngineIds = deletedIds
                    }
                },
                onAddEngineClicked = {
                    navigateToSaveEngineFragment()
                },
                onOrderChanged = { order ->
                    settings.searchEnginesUserOrder = order
                    userOrder = order
                },
                onRestoreHiddenEnginesClicked = {
                    requireComponents.useCases.searchUseCases.restoreHiddenSearchEngines()
                    deletedIds = emptyList()
                    settings.deletedSearchEngineIds = deletedIds
                },
            )
        }
    }

    private fun navigateToSaveEngineFragment(engine: SearchEngine? = null) {
        val directions =
            SearchShortcutsFragmentDirections.actionSearchShortcutsFragmentToSaveSearchEngineFragment(engine?.id)

        findNavController().navigate(directions)
    }

    override fun onResume() {
        super.onResume()
        view?.hideKeyboard()
        showToolbar(getString(R.string.preferences_manage_search_shortcuts_2))
    }
}
