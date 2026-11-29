package com.mlw.serieustracker.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * A JSON report of one import, for troubleshooting: every entry that could not be read and why, every name that was
 * not found with the best search results as candidates, and every name that was found. It is meant to be shared with
 * a person or an AI assistant that fixes the import file. See docs/FILE_FORMAT.md, "Import report".
 */
object ImportReport {
    const val VERSION = 1

    fun write(
        parsed: ParsedList,
        lookups: List<NameLookup>,
        result: ImportResult,
        appVersion: String,
        createdAt: Instant,
    ): String {
        val notFound = lookups.filter { it.match == null }
        val found = lookups.filter { it.match != null }
        val root = JSONObject()
            .put("app", "SerieusTracker")
            .put("report", "import")
            .put("reportVersion", VERSION)
            .put("appVersion", appVersion)
            .put("createdAt", createdAt.truncatedTo(ChronoUnit.SECONDS).toString())
            .put(
                "summary",
                JSONObject()
                    .put("entries", parsed.shows.size + parsed.skipped)
                    .put("added", result.added)
                    .put("marked", result.marked)
                    .put("skipped", parsed.skipped)
                    .put("lookedUp", lookups.size)
                    .put("found", found.size)
                    .put("notFound", notFound.size),
            )
            .put("notFound", JSONArray(notFound.map { it.toNotFoundJson() }))
            .put("skipped", JSONArray(parsed.skippedEntries.map { it.toJson() }))
            .put("found", JSONArray(found.map { it.toFoundJson() }))
        // Android's JSON writer escapes "/" as "\/", which is valid but ugly in titles like "Fate/Zero".
        return root.toString(2).replace("\\/", "/") + "\n"
    }

    private fun NameLookup.toNotFoundJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("source", source.fileName)
        .apply { error?.let { put("error", it.message ?: it.javaClass.simpleName) } }
        .put("candidates", JSONArray(candidates.map { it.toCandidateJson() }))

    private fun NameLookup.toFoundJson(): JSONObject {
        val result = requireNotNull(match)
        return JSONObject()
            .put("name", name)
            .put("source", source.fileName)
            .put("id", result.id)
            .put("title", result.name)
    }

    private fun SearchResult.toCandidateJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", name)
        .apply {
            if (subtitle.isNotEmpty()) put("subtitle", subtitle)
            titles?.let { variants ->
                if (variants.english.isNotEmpty()) put("english", variants.english)
                if (variants.romaji.isNotEmpty()) put("romaji", variants.romaji)
                if (variants.native.isNotEmpty()) put("native", variants.native)
                if (variants.synonyms.isNotEmpty()) put("synonyms", JSONArray(variants.synonyms))
            }
        }

    private fun SkippedEntry.toJson(): JSONObject = JSONObject()
        .put("index", index)
        .put("reason", reason.code)
        .put("entry", entry ?: JSONObject.NULL)

    /** The source as it is written in an import file. */
    private val Source.fileName: String get() = name.lowercase()
}
