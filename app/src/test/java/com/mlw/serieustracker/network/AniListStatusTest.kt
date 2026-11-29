package com.mlw.serieustracker.network

import org.junit.Assert.assertEquals
import org.junit.Test

class AniListStatusTest {

    @Test
    fun finishedAndCancelledShowsHaveEnded() {
        val ended = listOf("FINISHED", "CANCELLED", "RELEASING", "NOT_YET_RELEASED", "HIATUS", "")
            .filter { AniListApi.isEnded(it) }
        assertEquals(listOf("FINISHED", "CANCELLED"), ended)
    }
}
