/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.search

import android.graphics.Bitmap
import io.mockk.mockk
import mozilla.components.browser.state.search.SearchEngine
import mozilla.components.browser.state.state.SearchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SearchEnginesOrderTest {
    private val icon: Bitmap = mockk()

    private fun engine(id: String, type: SearchEngine.Type = SearchEngine.Type.BUNDLED) =
        SearchEngine(id = id, name = id, icon = icon, type = type)

    @Test
    fun `GIVEN no saved order THEN the list is untouched`() {
        val items = listOf("a", "b", "c")

        assertSame(items, items.sortedByUserOrder(emptyList()) { it })
    }

    @Test
    fun `GIVEN a saved order THEN the items follow it`() {
        val items = listOf("a", "b", "c")

        assertEquals(listOf("c", "a", "b"), items.sortedByUserOrder(listOf("c", "a", "b")) { it })
    }

    @Test
    fun `GIVEN items missing from the order THEN they follow the ordered ones in their original order`() {
        val items = listOf("new1", "a", "b", "new2")

        assertEquals(listOf("b", "a", "new1", "new2"), items.sortedByUserOrder(listOf("b", "a")) { it })
    }

    @Test
    fun `GIVEN ids in the order that are no longer there THEN they are ignored`() {
        val items = listOf("a", "b")

        assertEquals(listOf("b", "a"), items.sortedByUserOrder(listOf("deleted", "b", "a")) { it })
    }

    @Test
    fun `WHEN an item is moved down THEN the ones in between move up`() {
        assertEquals(listOf("b", "c", "a", "d"), listOf("a", "b", "c", "d").withItemMoved(0, 2))
    }

    @Test
    fun `WHEN an item is moved up THEN the ones in between move down`() {
        assertEquals(listOf("d", "a", "b", "c"), listOf("a", "b", "c", "d").withItemMoved(3, 0))
    }

    @Test
    fun `WHEN an edited search engine gets a new id THEN the copy takes its place`() {
        assertEquals(listOf("a", "copy", "c"), listOf("a", "b", "c").withIdReplaced("b", "copy"))
    }

    @Test
    fun `WHEN the replaced id is not in the order THEN the order is untouched`() {
        val order = listOf("a", "b")

        assertSame(order, order.withIdReplaced("x", "copy"))
    }

    @Test
    fun `GIVEN search engines of every kind THEN the default one is included and all follow the user order`() {
        val google = engine("google")
        val ddg = engine("ddg")
        val wikipedia = engine("wikipedia", SearchEngine.Type.BUNDLED_ADDITIONAL)
        val custom = engine("custom", SearchEngine.Type.CUSTOM)
        val state =
            SearchState(
                regionSearchEngines = listOf(google, ddg),
                additionalSearchEngines = listOf(wikipedia),
                customSearchEngines = listOf(custom),
                regionDefaultSearchEngineId = "ddg",
            )

        assertEquals(listOf(google, ddg, wikipedia, custom), state.manageableSearchEngines(emptyList(), emptyList()))
        assertEquals(
            listOf(custom, ddg, google, wikipedia),
            state.manageableSearchEngines(listOf("custom", "ddg", "google"), emptyList()),
        )
    }

    @Test
    fun `GIVEN deleted search engines THEN they are left out even when still available`() {
        val google = engine("google")
        val bing = engine("bing")
        val reddit = engine("reddit", SearchEngine.Type.BUNDLED_ADDITIONAL)
        val state =
            SearchState(
                regionSearchEngines = listOf(google),
                hiddenSearchEngines = listOf(bing),
                additionalAvailableSearchEngines = listOf(reddit),
            )

        assertEquals(listOf(reddit, google, bing), state.manageableSearchEngines(listOf("reddit"), emptyList()))
        assertEquals(listOf(google), state.manageableSearchEngines(listOf("bing", "google"), listOf("bing", "reddit")))
    }

    @Test
    fun `GIVEN the search menu engines THEN the deleted ones are left out and the others follow the user order`() {
        val engines = listOf(engine("a"), engine("b"), engine("c"), engine("bookmarks", SearchEngine.Type.APPLICATION))

        assertEquals(
            listOf("c", "a", "bookmarks"),
            engines.arrangedForUser(order = listOf("c", "a"), deletedIds = listOf("b")).map { it.id },
        )
    }
}
