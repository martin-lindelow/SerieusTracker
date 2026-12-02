package com.mlw.serieustracker.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DocLinksTest {
    @Test
    fun releaseBuildLinksToItsOwnTag() {
        assertEquals(
            "https://github.com/martin-lindelow/SerieusTracker/blob/v0.4.0/docs/FILE_FORMAT.md",
            docUrl("docs/FILE_FORMAT.md", "0.4.0", debug = false),
        )
    }

    @Test
    fun debugBuildLinksToMaster() {
        assertEquals(
            "https://github.com/martin-lindelow/SerieusTracker/blob/master/docs/FILE_FORMAT.md",
            docUrl("docs/FILE_FORMAT.md", "0.4.0", debug = true),
        )
    }
}
