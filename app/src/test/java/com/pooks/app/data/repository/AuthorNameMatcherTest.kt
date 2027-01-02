package com.pooks.app.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthorNameMatcherTest {
    @Test
    fun matchesSurnameFirstAndGivenNameFirst() {
        assertTrue(AuthorNameMatcher.matches("John Smith", "Smith, John"))
    }

    @Test
    fun matchesInitials() {
        assertTrue(AuthorNameMatcher.matches("J. R. R. Tolkien", "Tolkien, J. R. R."))
        assertTrue(AuthorNameMatcher.matches("J Tolkien", "John Ronald Reuel Tolkien"))
    }

    @Test
    fun ignoresPunctuationAndDiacritics() {
        assertTrue(AuthorNameMatcher.matches("Gabriel Garcia Marquez", "García Márquez, Gabriel"))
    }

    @Test
    fun doesNotMatchOnlySharedPartialWords() {
        assertFalse(AuthorNameMatcher.matches("John Smith", "John Smithson"))
    }
}
