package com.mlw.serieustracker.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ListSearchTest {
    private fun show(name: String) = Show(key = "anilist:$name", source = Source.ANILIST, id = name, name = name, poster = "")

    private val shows = listOf(
        show("Attack on Titan"),
        show("Re:ZERO -Starting Life in Another World-"),
        show("Frieren: Beyond Journey's End"),
        show("葬送のフリーレン"),
    )

    private fun names(query: String) = filterByName(shows, query).map { it.name }

    @Test
    fun blankQueryKeepsEverything() {
        assertEquals(shows, filterByName(shows, ""))
        assertEquals(shows, filterByName(shows, "   "))
        assertEquals(shows, filterByName(shows, "?!"))
    }

    @Test
    fun matchesPartOfTheNameIgnoringCase() {
        assertEquals(listOf("Frieren: Beyond Journey's End"), names("FRIER"))
    }

    @Test
    fun everyWordMustBeInTheName() {
        assertEquals(listOf("Attack on Titan"), names("attack titan"))
        assertEquals(emptyList<String>(), names("attack frieren"))
    }

    @Test
    fun punctuationIsIgnored() {
        assertEquals(listOf("Re:ZERO -Starting Life in Another World-"), names("re zero"))
        assertEquals(listOf("Re:ZERO -Starting Life in Another World-"), names("rezero"))
        assertEquals(listOf("Frieren: Beyond Journey's End"), names("journeys"))
    }

    @Test
    fun nativeTitlesCanBeSearched() {
        assertEquals(listOf("葬送のフリーレン"), names("フリーレン"))
    }

    @Test
    fun keepsTheOriginalOrder() {
        assertEquals(listOf("Re:ZERO -Starting Life in Another World-", "Frieren: Beyond Journey's End"), names("e"))
    }
}
