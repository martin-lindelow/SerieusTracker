package com.mlw.serieustracker.ui

import com.mlw.serieustracker.data.Show

/** What tapping a search result has to do before the show's details can be opened. */
enum class OpenStep {
    /** The show is followed and has its episodes: open it at once. */
    OPEN,

    /** The show is followed but has no episodes yet (for example after a failed download): download, then open. */
    DOWNLOAD_THEN_OPEN,

    /** The show is not followed: follow it, download its episodes, then open it. */
    FOLLOW_THEN_OPEN,
}

/** Decides the [OpenStep] for a search result, given the followed show with the same key, if any. */
fun openStep(existing: Show?): OpenStep = when {
    existing == null -> OpenStep.FOLLOW_THEN_OPEN
    existing.info == null -> OpenStep.DOWNLOAD_THEN_OPEN
    else -> OpenStep.OPEN
}
