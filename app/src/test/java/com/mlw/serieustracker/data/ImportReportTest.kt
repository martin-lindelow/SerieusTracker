package com.mlw.serieustracker.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class ImportReportTest {

    private val frieren = SearchResult(
        source = Source.ANILIST,
        id = "154587",
        name = "Frieren: Beyond Journey's End",
        poster = "",
        subtitle = "2023 · TV",
        titles = TitleVariants(
            english = "Frieren: Beyond Journey's End",
            romaji = "Sousou no Frieren",
            native = "葬送のフリーレン",
            synonyms = listOf("Frieren at the Funeral"),
        ),
    )
    private val frieren2 = frieren.copy(id = "182255", name = "Frieren: Beyond Journey's End Season 2", titles = null)

    private val parsed = ShowListFile.parse(
        """
        [
          {"name": "Sousou no Frieren", "source": "anilist"},
          {"name": "Frieren Season 2", "source": "anilist", "seen": "1-3"},
          {"name": "Severance", "source": "plex"},
          {"name": "No source", "id": 2},
          "text"
        ]
        """.trimIndent(),
    )

    private val lookups = listOf(
        NameLookup(Source.ANILIST, "Sousou no Frieren", frieren, listOf(frieren), null),
        NameLookup(Source.ANILIST, "Frieren Season 2", null, listOf(frieren2, frieren), null),
        NameLookup(Source.PLEX, "Severance", null, emptyList(), IOException("Not signed in to Plex")),
    )

    private fun report(): JSONObject = JSONObject(
        ImportReport.write(parsed, lookups, ImportResult(1, 0, 2, listOf("Frieren Season 2", "Severance")), "0.3.0", Instant.parse("2026-11-29T12:00:00.123Z")),
    )

    @Test
    fun headerAndSummary() {
        val report = report()
        assertEquals("SerieusTracker", report.getString("app"))
        assertEquals("import", report.getString("report"))
        assertEquals(1, report.getInt("reportVersion"))
        assertEquals("0.3.0", report.getString("appVersion"))
        assertEquals("2026-11-29T12:00:00Z", report.getString("createdAt"))
        val summary = report.getJSONObject("summary")
        assertEquals(5, summary.getInt("entries"))
        assertEquals(1, summary.getInt("added"))
        assertEquals(0, summary.getInt("marked"))
        assertEquals(2, summary.getInt("skipped"))
        assertEquals(3, summary.getInt("lookedUp"))
        assertEquals(1, summary.getInt("found"))
        assertEquals(2, summary.getInt("notFound"))
    }

    @Test
    fun notFoundNamesListCandidatesWithAllTitles() {
        val notFound = report().getJSONArray("notFound")
        assertEquals(2, notFound.length())
        val season2 = notFound.getJSONObject(0)
        assertEquals("Frieren Season 2", season2.getString("name"))
        assertEquals("anilist", season2.getString("source"))
        assertFalse(season2.has("error"))
        val candidates = season2.getJSONArray("candidates")
        assertEquals("182255", candidates.getJSONObject(0).getString("id"))
        assertFalse(candidates.getJSONObject(0).has("romaji"))
        val first = candidates.getJSONObject(1)
        assertEquals("Frieren: Beyond Journey's End", first.getString("title"))
        assertEquals("2023 · TV", first.getString("subtitle"))
        assertEquals("Sousou no Frieren", first.getString("romaji"))
        assertEquals("葬送のフリーレン", first.getString("native"))
        assertEquals("Frieren at the Funeral", first.getJSONArray("synonyms").getString(0))
    }

    @Test
    fun failedLookupsCarryTheError() {
        val severance = report().getJSONArray("notFound").getJSONObject(1)
        assertEquals("plex", severance.getString("source"))
        assertEquals("Not signed in to Plex", severance.getString("error"))
        assertEquals(0, severance.getJSONArray("candidates").length())
    }

    @Test
    fun skippedEntriesAreCopiedWithTheirReason() {
        val skipped = report().getJSONArray("skipped")
        val noSource = skipped.getJSONObject(0)
        assertEquals(3, noSource.getInt("index"))
        assertEquals("unknown_source", noSource.getString("reason"))
        assertEquals("No source", noSource.getJSONObject("entry").getString("name"))
        val text = skipped.getJSONObject(1)
        assertEquals("not_an_object", text.getString("reason"))
        assertEquals("text", text.getString("entry"))
    }

    @Test
    fun foundNamesShowWhatTheyMatched() {
        val found = report().getJSONArray("found").getJSONObject(0)
        assertEquals("Sousou no Frieren", found.getString("name"))
        assertEquals("154587", found.getString("id"))
        assertEquals("Frieren: Beyond Journey's End", found.getString("title"))
    }

    @Test
    fun slashesAreNotEscaped() {
        val fate = frieren.copy(id = "10087", name = "Fate/Zero", titles = null)
        val text = ImportReport.write(
            ShowListFile.parse("""[{"name": "Fate/Zero", "source": "anilist"}]"""),
            listOf(NameLookup(Source.ANILIST, "Fate/Zero", fate, listOf(fate), null)),
            ImportResult(1, 0, 0, emptyList()),
            "0.3.0",
            Instant.EPOCH,
        )
        assertTrue(text.contains("\"Fate/Zero\""))
        assertEquals("Fate/Zero", JSONObject(text).getJSONArray("found").getJSONObject(0).getString("title"))
    }
}
