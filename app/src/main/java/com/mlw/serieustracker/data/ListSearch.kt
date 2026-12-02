package com.mlw.serieustracker.data

/**
 * The shows whose name contains every word of [query], ignoring case and punctuation, in their original order.
 * "attack titan" finds "Attack on Titan" and "re zero" finds "Re:ZERO". A query without letters or digits keeps all.
 */
fun filterByName(shows: List<Show>, query: String): List<Show> {
    val words = query.split(Regex("\\s+")).map(::normalizeTitle).filter { it.isNotEmpty() }
    if (words.isEmpty()) return shows
    return shows.filter { show ->
        val name = normalizeTitle(show.name)
        words.all { it in name }
    }
}
