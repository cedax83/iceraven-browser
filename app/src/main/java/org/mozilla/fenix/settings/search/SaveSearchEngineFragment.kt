/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.search

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.launch
import mozilla.components.browser.state.search.DefaultSearchEngineProvider
import mozilla.components.browser.state.search.SearchEngine
import mozilla.components.browser.icons.IconRequest
import mozilla.components.feature.search.ext.createSearchEngine
import org.mozilla.fenix.GleanMetrics.Events
import org.mozilla.fenix.R
import org.mozilla.fenix.databinding.FragmentSaveSearchEngineBinding
import org.mozilla.fenix.e2e.SystemInsetsPaddedFragment
import org.mozilla.fenix.ext.openToBrowser
import org.mozilla.fenix.ext.requireComponents
import org.mozilla.fenix.ext.showToolbar
import org.mozilla.fenix.settings.SupportUtils

/** A [Fragment] that allows user to add a new search engine. */
@SuppressWarnings("LargeClass", "TooManyFunctions")
class SaveSearchEngineFragment : Fragment(R.layout.fragment_save_search_engine), SystemInsetsPaddedFragment {

    private val args by navArgs<SaveSearchEngineFragmentArgs>()
    // fork: built-in search engines can be edited too, see saveBuiltInEngineCopy.
    private val searchEngine by lazy {
        requireComponents.core.store.state.search.manageableSearchEngines(emptyList(), emptyList()).find { engine ->
            engine.id == args.searchEngineIdentifier
        }
    }

    private var _binding: FragmentSaveSearchEngineBinding? = null
    private val binding
        get() = _binding!!

    private val inputListener =
        object : TextWatcher {
            override fun afterTextChanged(editable: Editable) {
                val bothFieldsHaveInput =
                    binding.editEngineName.text?.isNotBlank() == true &&
                        binding.editSearchString.text?.isNotBlank() == true
                binding.saveButton.isEnabled = bothFieldsHaveInput
            }

            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int,
            ) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Events.customEngineSettingsViewed.record()

        _binding = FragmentSaveSearchEngineBinding.bind(view)

        binding.saveButton.apply {
            isEnabled = false
            setOnClickListener {
                createCustomEngine()
                Events.customEngineCreated.record()
            }
        }

        binding.editEngineName.addTextChangedListener(inputListener)
        binding.editSearchString.addTextChangedListener(inputListener)

        searchEngine?.let {
            val url = it.resultUrls[0]
            val suggestUrl = it.suggestUrl ?: ""
            binding.editEngineName.setText(it.name)
            binding.editSearchString.setText(url.toEditableUrl())
            binding.editSuggestString.setText(suggestUrl.toEditableUrl())
        }

        val learnMoreListener: (View) -> Unit = {
            findNavController().openToBrowser()
            requireComponents.useCases.fenixBrowserUseCases.loadUrlOrSearch(
                searchTermOrURL =
                    SupportUtils.getSumoURLForTopic(
                        requireContext(),
                        SupportUtils.SumoTopic.CUSTOM_SEARCH_ENGINES,
                    ),
                newTab = true,
            )
        }
        binding.customSearchEnginesLearnMoreWrapper.setOnClickListener(learnMoreListener)
        binding.customSearchSuggestionsLearnMoreWrapper.setOnClickListener(learnMoreListener)
    }

    override fun onResume() {
        super.onResume()
        if (args.searchEngineIdentifier != null) {
            showToolbar(getString(R.string.search_engine_edit_custom_search_engine_title))
        } else {
            showToolbar(getString(R.string.search_engine_add_custom_search_engine_title))
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun createCustomEngine() {
        binding.customSearchEngineNameField.error = ""
        binding.customSearchEngineSearchStringField.error = ""
        binding.customSearchEngineSuggestStringField.error = ""

        val name = binding.editEngineName.text?.toString()?.trim() ?: ""
        val searchString = binding.editSearchString.text?.toString() ?: ""
        val suggestString = binding.editSuggestString.text?.toString() ?: ""

        if (checkForErrors(name, searchString, suggestString)) {
            return
        }

        val originalEngine = searchEngine
        if (originalEngine != null && originalEngine.type != SearchEngine.Type.CUSTOM) {
            saveBuiltInEngineCopy(originalEngine, name, searchString, suggestString)
            return
        }

        viewLifecycleOwner.lifecycleScope.launch(Main) {
            val update =
                searchEngine?.copy(
                    name = name,
                    resultUrls = listOf(searchString.toSearchUrl()),
                    icon = requireComponents.core.icons.loadIcon(IconRequest(searchString)).await().bitmap,
                    suggestUrl = suggestString.toSearchUrl(),
                )
                    ?: run {
                        createSearchEngine(
                            name,
                            searchString.toSearchUrl(),
                            requireComponents.core.icons.loadIcon(IconRequest(searchString)).await().bitmap,
                            suggestUrl = suggestString.toSearchUrl(),
                            isGeneral = true,
                        )
                    }

            requireComponents.useCases.searchUseCases.addSearchEngine(update)

            findNavController().popBackStack()
        }
    }

    /**
     * Built-in search engines can't be changed, so an edited one is replaced by a custom copy: the copy takes its place
     * in the user's order and, if it was the default search engine, becomes the default. The original is deleted like
     * any built-in search engine, and comes back if the deleted search engines are restored.
     */
    private fun saveBuiltInEngineCopy(
        original: SearchEngine,
        name: String,
        searchString: String,
        suggestString: String,
    ) {
        val components = requireComponents
        val store = components.core.store
        val searchUseCases = components.useCases.searchUseCases
        val settings = components.settings

        viewLifecycleOwner.lifecycleScope.launch(Main) {
            val searchUrl = searchString.toSearchUrl()
            // Keep the built-in icon while the search engine stays on the same site.
            val icon =
                if (searchUrl.toUri().host == original.resultUrls.firstOrNull()?.toUri()?.host) {
                    original.icon
                } else {
                    components.core.icons.loadIcon(IconRequest(searchString)).await().bitmap
                }
            val copy =
                createSearchEngine(
                    name,
                    searchUrl,
                    icon,
                    suggestUrl = suggestString.toSearchUrl().takeIf { suggestString.isNotBlank() },
                    isGeneral = original.isGeneral,
                )
            val wasDefault = DefaultSearchEngineProvider(store).getDefaultSearchEngine()?.id == original.id
            // Without a saved order the copy would end up last, so the current one is saved first.
            val order =
                settings.searchEnginesUserOrder.ifEmpty {
                    store.state.search
                        .manageableSearchEngines(emptyList(), settings.deletedSearchEngineIds)
                        .map { it.id }
                }

            searchUseCases.addSearchEngine(copy)
            if (wasDefault) {
                searchUseCases.selectSearchEngine(copy)
            }
            searchUseCases.removeSearchEngine(original)
            settings.deletedSearchEngineIds = settings.deletedSearchEngineIds + original.id
            settings.searchEnginesUserOrder = order.withIdReplaced(original.id, copy.id)

            findNavController().popBackStack()
        }
    }

    private fun checkForErrors(name: String, searchString: String, suggestString: String): Boolean {
        return when {
            name.isEmpty() -> {
                binding.customSearchEngineNameField.error =
                    resources.getString(R.string.search_add_custom_engine_error_empty_name)
                true
            }
            searchString.isEmpty() -> {
                binding.customSearchEngineSearchStringField.error =
                    resources.getString(R.string.search_add_custom_engine_error_empty_search_string)
                true
            }
            !searchString.contains("%s") -> {
                binding.customSearchEngineSearchStringField.error =
                    resources.getString(R.string.search_add_custom_engine_error_missing_template)
                true
            }
            suggestString.isNotBlank() && !suggestString.contains("%s") -> {
                binding.customSearchEngineSuggestStringField.error =
                    resources.getString(R.string.search_add_custom_engine_error_missing_template)
                true
            }
            else -> false
        }
    }
}

private fun String.toEditableUrl(): String {
    return replace("{searchTerms}", "%s")
}

private fun String.toSearchUrl(): String {
    return replace("%s", "{searchTerms}")
}
