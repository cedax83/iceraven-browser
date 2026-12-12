/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.search

import android.graphics.Bitmap
import android.graphics.Color
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import mozilla.components.browser.state.search.DefaultSearchEngineProvider
import mozilla.components.browser.state.search.SearchEngine
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.SearchState
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.compose.base.annotation.FlexibleWindowPreview
import mozilla.components.compose.base.button.IconButton
import mozilla.components.compose.base.menu.DropdownMenu
import mozilla.components.compose.base.menu.MenuItem
import mozilla.components.compose.base.menu.MenuItem.FixedItem.Level
import mozilla.components.compose.base.text.Text
import mozilla.components.compose.base.theme.PreviewThemeProvider
import mozilla.components.compose.base.theme.Theme
import mozilla.components.lib.state.ext.observeAsComposableState
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R
import org.mozilla.fenix.compose.settings.SettingsSectionHeader
import org.mozilla.fenix.tabstray.browser.compose.ReorderableDragItemContainer
import org.mozilla.fenix.tabstray.browser.compose.createListReorderState
import org.mozilla.fenix.tabstray.browser.compose.detectListPressAndDrag
import org.mozilla.fenix.theme.FirefoxTheme

/**
 * Top-level UI for search shortcuts settings.
 *
 * Every search engine, the default one included, can be dragged to a new position after a long press. The order is the
 * one of the search engines menu in the address bar.
 *
 * @param categoryTitle is used for displaying a title above the search shortcut list.
 * @param store [BrowserStore] used to listen for changes to [SearchState].
 * @param userOrder The ids of the search engines in the order chosen by the user, empty if they never chose one.
 * @param deletedIds The ids of the built-in search engines the user deleted.
 * @param onCheckboxClicked Invoked when the user clicks on the checkbox of a search engine item.
 * @param onEditEngineClicked Invoked when the user clicks on the edit item of the three dot menu.
 * @param onDeleteEngineClicked Invoked when the user clicks on the delete item of the three dot menu.
 * @param onAddEngineClicked Invoked when the user clicks on the add search engine button.
 * @param onOrderChanged Invoked with the ids of all the search engines each time one of them is moved.
 * @param onRestoreHiddenEnginesClicked Invoked when the user asks to bring back the deleted built-in search engines.
 */
@Suppress("LongParameterList")
@Composable
fun SearchEngineShortcuts(
    categoryTitle: String,
    store: BrowserStore,
    userOrder: List<String>,
    deletedIds: List<String>,
    onCheckboxClicked: (SearchEngine, Boolean) -> Unit,
    onEditEngineClicked: (SearchEngine) -> Unit,
    onDeleteEngineClicked: (SearchEngine) -> Unit,
    onAddEngineClicked: () -> Unit,
    onOrderChanged: (List<String>) -> Unit = {},
    onRestoreHiddenEnginesClicked: () -> Unit = {},
) {
    val searchState = store.observeAsComposableState { it.search }.value
    val defaultSearchEngineId = DefaultSearchEngineProvider(store).getDefaultSearchEngine()?.id
    val searchEngines = searchState.manageableSearchEngines(userOrder, deletedIds)
    val disabledShortcutsIds = searchState.disabledSearchEngineIds

    // Follows the finger while dragging, before the new order comes back through userOrder.
    val displayedEngines = remember { mutableStateOf(searchEngines) }
    LaunchedEffect(searchEngines) { displayedEngines.value = searchEngines }
    val currentOnOrderChanged by rememberUpdatedState(onOrderChanged)
    val moveEngine: (Int, Int) -> Unit = { fromIndex, toIndex ->
        val engines = displayedEngines.value
        if (fromIndex != toIndex && fromIndex in engines.indices && toIndex in engines.indices) {
            displayedEngines.value = engines.withItemMoved(fromIndex, toIndex)
            currentOnOrderChanged(displayedEngines.value.map { it.id })
        }
    }

    val listState = rememberLazyListState()
    val reorderState =
        createListReorderState(
            listState = listState,
            onMove = { from, to ->
                val engines = displayedEngines.value
                moveEngine(engines.indexOfFirst { it.id == from.key }, engines.indexOfFirst { it.id == to.key })
            },
            ignoredItems = listOf(TITLE_ITEM_KEY, RESTORE_ITEM_KEY, ADD_ITEM_KEY),
        )

    Surface {
        LazyColumn(
            modifier =
                Modifier.fillMaxSize()
                    .detectListPressAndDrag(
                        listState = listState,
                        reorderState = reorderState,
                        shouldLongPressToDrag = true,
                    ),
            state = listState,
        ) {
            item(key = TITLE_ITEM_KEY) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))

                    Title(title = categoryTitle)

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            val engines = displayedEngines.value
            itemsIndexed(
                items = engines,
                key = { _, engine -> engine.id },
            ) { index, engine ->
                ReorderableDragItemContainer(
                    state = reorderState,
                    key = engine.id,
                    // The title takes the first slot of the list.
                    position = index + 1,
                ) {
                    SearchItem(
                        engine = engine,
                        name = engine.name,
                        isEnabled = !disabledShortcutsIds.contains(engine.id),
                        canBeDeleted = engine.id != defaultSearchEngineId,
                        canMoveUp = index > 0,
                        canMoveDown = index < engines.lastIndex,
                        onCheckboxClicked = onCheckboxClicked,
                        onEditEngineClicked = onEditEngineClicked,
                        onDeleteEngineClicked = onDeleteEngineClicked,
                        onMoveClicked = { offset -> moveEngine(index, index + offset) },
                    )
                }
            }

            if (deletedIds.isNotEmpty() || searchState.hiddenSearchEngines.isNotEmpty()) {
                item(key = RESTORE_ITEM_KEY) {
                    TextButtonRow(
                        iconRes = iconsR.drawable.mozac_ic_arrow_counter_clockwise_24,
                        text = stringResource(id = R.string.search_engine_restore_hidden),
                        onClick = onRestoreHiddenEnginesClicked,
                    )
                }
            }

            item(key = ADD_ITEM_KEY) {
                AddEngineButton(onAddEngineClicked = onAddEngineClicked)
            }
        }
    }
}

private const val TITLE_ITEM_KEY = "title"
private const val RESTORE_ITEM_KEY = "restore_hidden_engines"
private const val ADD_ITEM_KEY = "add_engine"

/** Test tag to allow automated tests to access search engine shortcut ui elements. */
internal object SearchEngineShortcutsTestTag {
    private const val SHORTCUTS_LIST = "search_engine_shortcuts_list"

    /**
     * The checkbox for [engineName]. The surrounding Row carries no semantics, so every checkbox and name in the list
     * are siblings of one another and a tag is the only way to tell them apart.
     */
    fun checkbox(engineName: String) = "$SHORTCUTS_LIST.checkbox.$engineName"
}

@Composable
private fun Title(title: String) {
    SettingsSectionHeader(
        text = title,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Suppress("LongParameterList")
@Composable
private fun SearchItem(
    engine: SearchEngine,
    name: String,
    isEnabled: Boolean,
    canBeDeleted: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onCheckboxClicked: (SearchEngine, Boolean) -> Unit,
    onEditEngineClicked: (SearchEngine) -> Unit,
    onDeleteEngineClicked: (SearchEngine) -> Unit,
    onMoveClicked: (Int) -> Unit,
) {
    val isMenuExpanded: MutableState<Boolean> = remember { mutableStateOf(false) }
    val moveUpLabel = stringResource(R.string.custom_accessibility_action_reorder_search_engine_up)
    val moveDownLabel = stringResource(R.string.custom_accessibility_action_reorder_search_engine_down)
    val currentOnMoveClicked by rememberUpdatedState(onMoveClicked)
    val moveActions =
        remember(canMoveUp, canMoveDown, moveUpLabel, moveDownLabel) {
            listOfNotNull(
                CustomAccessibilityAction(label = moveUpLabel) {
                        currentOnMoveClicked(-1)
                        true
                    }
                    .takeIf { canMoveUp },
                CustomAccessibilityAction(label = moveDownLabel) {
                        currentOnMoveClicked(1)
                        true
                    }
                    .takeIf { canMoveDown },
            )
        }

    Row(
        modifier =
            Modifier.defaultMinSize(minHeight = 56.dp).padding(start = 4.dp).semantics { customActions = moveActions }
    ) {
        Checkbox(
            modifier = Modifier.align(Alignment.CenterVertically).testTag(SearchEngineShortcutsTestTag.checkbox(name)),
            checked = isEnabled,
            onCheckedChange = { onCheckboxClicked.invoke(engine, it) },
        )

        Spacer(modifier = Modifier.width(20.dp))

        Image(
            modifier = Modifier.align(Alignment.CenterVertically).size(24.dp),
            bitmap = engine.icon.asImageBitmap(),
            contentDescription =
                stringResource(
                    id = R.string.search_engine_icon_content_description_1,
                    engine.name,
                ),
        )

        Spacer(modifier = Modifier.width(16.dp))

        Text(
            text = name,
            modifier = Modifier.align(Alignment.CenterVertically).padding(vertical = 8.dp).weight(1f),
            style = FirefoxTheme.typography.body1,
        )

        // Built-in search engines can be edited and deleted too: editing one replaces it with a custom copy, deleting
        // one hides it until the deleted search engines are restored. Only the default search engine can't be deleted.
        if (engine.type != SearchEngine.Type.APPLICATION) {
            Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                IconButton(
                    onClick = {
                        isMenuExpanded.value = true
                    },
                    contentDescription = stringResource(id = R.string.content_description_menu),
                ) {
                    Icon(
                        painter = painterResource(id = iconsR.drawable.mozac_ic_more_vertical_round_24),
                        contentDescription = null,
                    )

                    DropdownMenu(
                        menuItems =
                            listOfNotNull(
                                MenuItem.TextItem(
                                    text = Text.Resource(R.string.search_engine_edit),
                                    level = Level.Critical,
                                    onClick = { onEditEngineClicked(engine) },
                                ),
                                MenuItem.TextItem(
                                        text = Text.Resource(R.string.search_engine_delete),
                                        level = Level.Critical,
                                        onClick = { onDeleteEngineClicked(engine) },
                                    )
                                    .takeIf { canBeDeleted },
                            ),
                        expanded = isMenuExpanded.value,
                        modifier = Modifier,
                        offset = DpOffset(x = 0.dp, y = (-24).dp),
                        onDismissRequest = { isMenuExpanded.value = false },
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.width(16.dp))
        }
    }
}

@Composable
private fun AddEngineButton(onAddEngineClicked: () -> Unit) {
    TextButtonRow(
        iconRes = iconsR.drawable.mozac_ic_plus_24,
        text = stringResource(id = R.string.search_engine_add_custom_search_engine_title),
        iconContentDescription =
            stringResource(id = R.string.search_engine_add_custom_search_engine_button_content_description),
        onClick = onAddEngineClicked,
    )
}

@Composable
private fun TextButtonRow(
    @DrawableRes iconRes: Int,
    text: String,
    onClick: () -> Unit,
    iconContentDescription: String? = null,
) {
    Row(modifier = Modifier.defaultMinSize(minHeight = 56.dp).padding(start = 4.dp).clickable { onClick() }) {
        Spacer(modifier = Modifier.width(68.dp))

        Icon(
            modifier = Modifier.size(24.dp).align(Alignment.CenterVertically),
            painter = painterResource(id = iconRes),
            contentDescription = iconContentDescription,
        )

        Spacer(modifier = Modifier.width(16.dp))

        Text(
            modifier = Modifier.align(Alignment.CenterVertically).padding(vertical = 8.dp).weight(1f),
            text = text,
            style = FirefoxTheme.typography.body1,
        )

        Spacer(modifier = Modifier.width(16.dp))
    }
}

private fun generateFakeEnginesList(): List<SearchEngine> {
    return listOf(
        generateFakeEngines("1", "Google"),
        generateFakeEngines("2", "Bing"),
        generateFakeEngines("3", "Bing"),
        generateFakeEngines("4", "DuckDuckGo"),
        generateFakeEngines("5", "Qwant"),
        generateFakeEngines("6", "eBay"),
        generateFakeEngines("7", "Reddit"),
        generateFakeEngines("8", "YouTube"),
        generateFakeEngines("9", "Yandex", SearchEngine.Type.CUSTOM),
    )
}

private fun generateFakeEngines(
    id: String,
    name: String,
    type: SearchEngine.Type = SearchEngine.Type.BUNDLED,
): SearchEngine {
    return SearchEngine(
        id = id,
        name = name,
        icon =
            createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.BLUE)
            },
        type = type,
        isGeneral = true,
    )
}

@FlexibleWindowPreview
@Composable
private fun SearchEngineShortcutsPreview(@PreviewParameter(PreviewThemeProvider::class) theme: Theme) {
    FirefoxTheme(theme) {
        SearchEngineShortcuts(
            categoryTitle = stringResource(id = R.string.preferences_category_engines_in_search_menu),
            store =
                BrowserStore(
                    initialState =
                        BrowserState(
                            search =
                                SearchState(
                                    regionSearchEngines = generateFakeEnginesList(),
                                    disabledSearchEngineIds = listOf("7", "8"),
                                    regionDefaultSearchEngineId = "1",
                                )
                        )
                ),
            userOrder = emptyList(),
            deletedIds = emptyList(),
            onCheckboxClicked = { _, _ -> },
            onEditEngineClicked = {},
            onDeleteEngineClicked = {},
            onAddEngineClicked = {},
        )
    }
}
