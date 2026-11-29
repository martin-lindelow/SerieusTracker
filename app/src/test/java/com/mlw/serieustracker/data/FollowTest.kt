package com.mlw.serieustracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FollowTest {

    private val result = SearchResult(
        source = Source.ANILIST,
        id = "154587",
        name = "Frieren: Beyond Journey's End",
        poster = "https://example.com/frieren.jpg",
        subtitle = "2023 · TV",
    )

    @Test
    fun testFollowingANewResultAddsAShowWithoutProgress() {
        val followed = emptyMap<String, Show>().plusFollowed(result)

        val show = followed.getValue("al154587")
        assertEquals(Source.ANILIST, show.source)
        assertEquals("154587", show.id)
        assertEquals("Frieren: Beyond Journey's End", show.name)
        assertEquals("https://example.com/frieren.jpg", show.poster)
        assertEquals(emptySet<String>(), show.seen)
    }

    @Test
    fun testFollowingAnAlreadyFollowedResultKeepsTheExistingShow() {
        val existing = Show(
            key = "al154587",
            source = Source.ANILIST,
            id = "154587",
            name = "Sousou no Frieren",
            poster = "",
            seen = setOf("1x1", "1x2"),
            dropped = true,
            lastWatched = 1000L,
        )
        val current = mapOf(existing.key to existing)

        val followed = current.plusFollowed(result)

        assertSame(current, followed)
        assertEquals(existing, followed.getValue("al154587"))
    }

    @Test
    fun testFollowingKeepsOtherShows() {
        val other = Show(key = "px5d9c", source = Source.PLEX, id = "5d9c", name = "Severance", poster = "")

        val followed = mapOf(other.key to other).plusFollowed(result)

        assertEquals(setOf("px5d9c", "al154587"), followed.keys)
        assertEquals(other, followed.getValue("px5d9c"))
    }
}
