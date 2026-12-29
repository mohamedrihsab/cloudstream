package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.ui.settings.extensions.BulkRepoImportParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BulkRepoImportParserTest {

    @Test
    fun parsesNormalizesDeduplicatesAndSeparatesInvalidEntries() {
        val input = """
            https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json
            https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json
            cloudstreamrepo://github.com/phisher98/cloudstream-extensions-phisher/blob/builds/repo.json
            https://cs.repo/?raw.githubusercontent.com/SaurabhKaperwan/CSX/builds/CS.json
            megarepo
            not a valid url!
        """.trimIndent()

        val parsed = BulkRepoImportParser.parse(input)
        assertEquals(
            listOf(
                "https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json",
                "https://raw.githubusercontent.com/phisher98/cloudstream-extensions-phisher/builds/repo.json",
                "https://raw.githubusercontent.com/SaurabhKaperwan/CSX/builds/CS.json",
                "megarepo",
            ),
            parsed.validUrls,
        )
        assertEquals(listOf("not a valid url!"), parsed.invalidEntries)
    }

    @Test
    fun rejectsEmptyAndMalformedUrls() {
        assertNull(BulkRepoImportParser.normalizeCandidate(""))
        assertNull(BulkRepoImportParser.normalizeCandidate("cloudstreamrepo://"))
        assertNull(BulkRepoImportParser.normalizeCandidate("https://localhost/repo.json"))
    }
}
