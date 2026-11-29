package com.mlw.serieustracker.ui

import com.mlw.serieustracker.data.Show
import com.mlw.serieustracker.data.ShowInfo
import com.mlw.serieustracker.data.Source
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchOpeningTest {

    private val show = Show(key = "al154587", source = Source.ANILIST, id = "154587", name = "Frieren", poster = "")

    @Test
    fun testANewResultIsFollowedBeforeItIsOpened() {
        assertEquals(OpenStep.FOLLOW_THEN_OPEN, openStep(null))
    }

    @Test
    fun testAFollowedShowWithoutEpisodesIsDownloadedBeforeItIsOpened() {
        assertEquals(OpenStep.DOWNLOAD_THEN_OPEN, openStep(show))
    }

    @Test
    fun testAFollowedShowWithEpisodesIsOpenedAtOnce() {
        assertEquals(OpenStep.OPEN, openStep(show.copy(info = ShowInfo(ended = false, episodes = emptyList()))))
    }
}
