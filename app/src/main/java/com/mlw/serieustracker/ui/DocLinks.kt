package com.mlw.serieustracker.ui

import com.mlw.serieustracker.BuildConfig

private const val REPOSITORY_URL = "https://github.com/martin-lindelow/SerieusTracker"

/**
 * A link to a document in the repository as it was when this version was released, so that it describes the app the
 * user has installed. Debug builds can be ahead of every tag, so they link to master instead.
 */
internal fun docUrl(path: String, versionName: String, debug: Boolean): String =
    "$REPOSITORY_URL/blob/${if (debug) "master" else "v$versionName"}/$path"

/** The import and export file format, for the installed version. */
internal fun fileFormatUrl(): String = docUrl("docs/FILE_FORMAT.md", BuildConfig.VERSION_NAME, BuildConfig.DEBUG)
