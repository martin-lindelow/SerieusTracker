package com.mlw.serieustracker.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RefreshSelectionTest {

    private val now = 100_000_000L
    private val stale = 6 * 60 * 60 * 1000L

    private fun show(key: String, ended: Boolean? = false, dropped: Boolean = false, age: Long = 0L) = Show(
        key = key,
        source = Source.ANILIST,
        id = key,
        name = key,
        poster = "",
        info = ended?.let { ShowInfo(ended = it, episodes = emptyList()) },
        updatedAt = now - age,
        dropped = dropped,
    )

    private val shows = listOf(
        show("fresh"),
        show("old", age = stale + 1),
        show("finished", ended = true),
        show("oldFinished", ended = true, age = stale + 1),
        show("dropped", dropped = true, age = stale + 1),
        show("noData", ended = null),
        show("droppedNoData", ended = null, dropped = true),
    )

    private fun keys(scope: RefreshScope) = showsToRefresh(shows, scope, now, stale).map { it.key }

    @Test
    fun staleSkipsFreshFinishedAndDroppedShows() {
        assertEquals(listOf("old", "noData", "droppedNoData"), keys(RefreshScope.STALE))
    }

    @Test
    fun activeTakesEveryShowExceptFinishedAndDropped() {
        assertEquals(listOf("fresh", "old", "noData", "droppedNoData"), keys(RefreshScope.ACTIVE))
    }

    @Test
    fun allAlsoTakesFinishedShowsButNotDroppedOnes() {
        assertEquals(listOf("fresh", "old", "finished", "oldFinished", "noData", "droppedNoData"), keys(RefreshScope.ALL))
    }
}
