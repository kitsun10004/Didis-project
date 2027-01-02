package com.pooks.app.data.repository

import java.text.Normalizer
import java.util.Locale

/**
 * Locale-independent author-name matching for catalogue results.
 *
 * It tolerates punctuation, diacritics, initials and surname-first ordering
 * without treating arbitrary partial words as a match.
 */
internal object AuthorNameMatcher {
    private fun tokens(value: String): List<String> =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.isNotBlank() }

    fun matches(query: String, candidate: String): Boolean {
        val wanted = tokens(query)
        val actual = tokens(candidate)
        if (wanted.isEmpty() || actual.isEmpty()) return false

        return wanted.all { token ->
            actual.any { candidateToken ->
                candidateToken == token || (token.length == 1 && candidateToken.startsWith(token))
            }
        }
    }

    fun canonical(value: String): String = tokens(value).sorted().joinToString(" ")
}
