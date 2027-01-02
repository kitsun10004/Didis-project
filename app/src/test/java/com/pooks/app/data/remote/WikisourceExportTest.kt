package com.pooks.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.URI
import java.net.URLDecoder

class WikisourceExportTest {

    @Test
    fun pdfAliasUsesDirectDownloadEndpointAndA4Format() {
        val uri = URI(WikisourceExport.buildDownloadUrl("Pride and Prejudice", "pdf", "en"))

        assertEquals("ws-export-app.wmcloud.org", uri.host)
        assertEquals("https", uri.scheme)
        assertEquals(
            mapOf("format" to "pdf-a4", "lang" to "en", "page" to "Pride_and_Prejudice"),
            queryParameters(uri.rawQuery)
        )
    }

    @Test
    fun epubAliasUsesSupportedEpub3Format() {
        val uri = URI(WikisourceExport.buildDownloadUrl("The Time Machine", "epub", "en"))

        assertEquals("ws-export-app.wmcloud.org", uri.host)
        assertEquals(
            mapOf("format" to "epub-3", "lang" to "en", "page" to "The_Time_Machine"),
            queryParameters(uri.rawQuery)
        )
    }

    @Test
    fun invalidFormatIsRejectedInsteadOfCreatingAnUnusableUrl() {
        assertThrows(IllegalArgumentException::class.java) {
            WikisourceExport.buildDownloadUrl("A Book", "docx", "en")
        }
    }

    private fun queryParameters(query: String): Map<String, String> =
        query.split("&").associate { part ->
            val pair = part.split("=", limit = 2)
            URLDecoder.decode(pair[0], "UTF-8") to URLDecoder.decode(pair[1], "UTF-8")
        }
}
