/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.search

import mozilla.components.browser.state.search.SearchEngine
import mozilla.components.browser.state.state.SearchState
import mozilla.components.browser.state.state.availableSearchEngines

/**
 * Sorts the items in the [order] chosen by the user, given as a list of ids.
 *
 * Items missing from [order], such as newly added search engines, keep their relative order and follow the ordered
 * ones. When the user has not chosen an order the list is returned untouched.
 */
internal fun <T> List<T>.sortedByUserOrder(order: List<String>, id: (T) -> String): List<T> {
    if (order.isEmpty()) return this

    val positions = order.withIndex().associate { (index, itemId) -> itemId to index }
    val (ordered, unordered) = partition { positions.containsKey(id(it)) }
    return ordered.sortedBy { positions.getValue(id(it)) } + unordered
}

/** Sorts the search engines in the [order] chosen by the user. See [sortedByUserOrder]. */
internal fun List<SearchEngine>.applyUserOrder(order: List<String>): List<SearchEngine> =
    sortedByUserOrder(order) { it.id }

/** Returns a copy of this list with the item at [fromIndex] moved to [toIndex]. */
internal fun <T> List<T>.withItemMoved(fromIndex: Int, toIndex: Int): List<T> =
    toMutableList().apply { add(toIndex, removeAt(fromIndex)) }

/**
 * Returns a copy of this order where the search engine [oldId] is replaced by [newId], which takes its place. Used when
 * a built-in search engine is edited and replaced by a custom copy.
 */
internal fun List<String>.withIdReplaced(oldId: String, newId: String): List<String> {
    val index = indexOf(oldId)
    return if (index >= 0) toMutableList().apply { set(index, newId) } else this
}

/**
 * Removes the search engines the user deleted and sorts the others in the [order] they chose.
 *
 * Built-in search engines can't really be removed: hiding one still leaves it among the available search engines. The
 * ones the user deleted are therefore left out by id.
 */
internal fun List<SearchEngine>.arrangedForUser(
    order: List<String>,
    deletedIds: Collection<String>,
): List<SearchEngine> = filterNot { it.id in deletedIds }.applyUserOrder(order)

/** The search engines that can be managed and ordered by the user, without the deleted ones and in their order. */
internal fun SearchState.manageableSearchEngines(
    order: List<String>,
    deletedIds: Collection<String>,
): List<SearchEngine> =
    (regionSearchEngines + additionalSearchEngines + availableSearchEngines + customSearchEngines).arrangedForUser(
        order,
        deletedIds,
    )
