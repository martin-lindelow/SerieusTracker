package com.mlw.serieustracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class TitleMatchingTest {

    private fun anime(
        id: String,
        english: String = "",
        romaji: String = "",
        native: String = "",
        synonyms: List<String> = emptyList(),
    ) = SearchResult(
        source = Source.ANILIST,
        id = id,
        name = english.ifEmpty { romaji },
        poster = "",
        subtitle = "",
        titles = TitleVariants(english, romaji, native, synonyms),
    )

    private val frieren = anime(
        id = "154587",
        english = "Frieren: Beyond Journey's End",
        romaji = "Sousou no Frieren",
        native = "葬送のフリーレン",
        synonyms = listOf("Frieren at the Funeral", "Frieren"),
    )

    private val other = anime(id = "1", english = "Some Other Show", romaji = "Betsu no Bangumi")

    @Test
    fun matchesEnglishTitleIgnoringCaseAndPunctuation() {
        assertSame(frieren, findTitleMatch(listOf(other, frieren), "frieren - beyond journeys end"))
    }

    @Test
    fun matchesRomajiTitle() {
        assertSame(frieren, findTitleMatch(listOf(other, frieren), "Sousou no Frieren"))
    }

    @Test
    fun matchesNativeTitle() {
        assertSame(frieren, findTitleMatch(listOf(other, frieren), "葬送のフリーレン"))
    }

    @Test
    fun nativeTitlesKeepJapaneseCharactersWhenNormalized() {
        assertEquals("葬送のフリーレン", normalizeTitle("葬送の・フリーレン！"))
    }

    @Test
    fun matchesSynonym() {
        assertSame(frieren, findTitleMatch(listOf(other, frieren), "Frieren at the Funeral"))
    }

    @Test
    fun higherPriorityTitleWinsOverEarlierResult() {
        // The first result only matches on a synonym, the second on its English title.
        val synonymHit = anime(id = "2", english = "Frieren Recap", synonyms = listOf("Frieren"))
        val englishHit = anime(id = "3", english = "Frieren", romaji = "Frieren Gekijouban")
        assertSame(englishHit, findTitleMatch(listOf(synonymHit, englishHit), "Frieren"))

        val nativeHit = anime(id = "4", english = "Movie", native = "Sousou no Frieren")
        assertSame(frieren, findTitleMatch(listOf(nativeHit, frieren), "Sousou no Frieren"))
    }

    @Test
    fun firstResultWinsWhenTwoMatchAtTheSameLevel() {
        val first = anime(id = "5", romaji = "Frieren")
        val second = anime(id = "6", romaji = "Frieren")
        assertSame(first, findTitleMatch(listOf(first, second), "Frieren"))
    }

    @Test
    fun returnsNullWhenNothingMatchesExactly() {
        assertNull(findTitleMatch(listOf(other, frieren), "Sousou no Frieren 2"))
        assertNull(findTitleMatch(listOf(other, frieren), "Frieren Beyond"))
        assertNull(findTitleMatch(emptyList(), "Frieren"))
        assertNull(findTitleMatch(listOf(anime(id = "7", romaji = "!!!")), "?"))
    }

    @Test
    fun matchedShowKeepsItsDisplayName() {
        val match = findTitleMatch(listOf(frieren), "Sousou no Frieren")!!
        assertEquals("Frieren: Beyond Journey's End", match.name)
        assertEquals("Frieren: Beyond Journey's End", mapOf<String, Show>().plusFollowed(match).getValue("al154587").name)
    }

    @Test
    fun resultsWithoutVariantsMatchOnTheirNameOnly() {
        val plex = SearchResult(Source.PLEX, "5d9c", "Severance", "", "2022")
        assertSame(plex, findTitleMatch(listOf(plex), "severance"))
        assertNull(findTitleMatch(listOf(plex), "Severance 2"))
    }
}
