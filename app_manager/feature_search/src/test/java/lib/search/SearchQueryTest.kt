package lib.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchQueryTest {

    @Test
    fun eachWordMustBeThereAndMayGoOn() {
        assertEquals("contrato* arriendo*", SearchQuery.of("Contrato  arriendo")!!.match)
    }

    @Test
    fun accentsAndSignsDontMatter() {
        val query = SearchQuery.of("  Número: \"5\" (año) ")!!
        assertEquals(listOf("numero", "5", "ano"), query.words)
    }

    @Test
    fun nothingToSearch() {
        assertNull(SearchQuery.of("  - ; "))
    }
}
