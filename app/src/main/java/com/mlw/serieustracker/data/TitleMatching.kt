package com.mlw.serieustracker.data

/** Lowercases [title] and drops everything that is not a letter or digit, so case and punctuation never matter. */
fun normalizeTitle(title: String): String = title.lowercase().filter { it.isLetterOrDigit() }

/**
 * Picks the search result whose title matches [name] exactly after [normalizeTitle], or null if none does.
 *
 * AniList results are compared title by title in priority order: first every result's English title, then romaji,
 * then native, then synonyms. At each level the first result in search order wins. Results without [TitleVariants]
 * (Plex) are matched on their displayed name only.
 */
fun findTitleMatch(results: List<SearchResult>, name: String): SearchResult? {
    val wanted = normalizeTitle(name)
    if (wanted.isEmpty()) return null
    val levels = results.map { it.titleLevels() }
    val depth = levels.maxOfOrNull { it.size } ?: 0
    for (level in 0 until depth) {
        val index = levels.indexOfFirst { titles -> titles.getOrNull(level).orEmpty().any { normalizeTitle(it) == wanted } }
        if (index >= 0) return results[index]
    }
    return null
}

private fun SearchResult.titleLevels(): List<List<String>> = titles?.let {
    listOf(listOf(it.english), listOf(it.romaji), listOf(it.native), it.synonyms)
} ?: listOf(listOf(name))
