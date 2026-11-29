package com.mlw.serieustracker.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.mlw.serieustracker.R
import java.io.File

/** Longest report that is also sent as text; longer ones only as a file, to stay below Android's intent size limit. */
private const val MAX_SHARED_TEXT = 100_000

/**
 * Opens the share sheet with an import report: as a JSON file, and as text as well when it is short enough, so it can
 * be sent to an AI app, saved, or copied.
 */
fun shareImportReport(context: Context, report: String) {
    val dir = File(context.cacheDir, "reports").apply { mkdirs() }
    val file = File(dir, "serieustracker-import-report.json").apply { writeText(report) }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".reports", file)
    val title = context.getString(R.string.import_report_title)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        if (report.length <= MAX_SHARED_TEXT) putExtra(Intent.EXTRA_TEXT, report)
        clipData = ClipData.newUri(context.contentResolver, title, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, title))
}
