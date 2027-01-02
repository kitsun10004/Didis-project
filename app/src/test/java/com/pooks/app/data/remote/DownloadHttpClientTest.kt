package com.pooks.app.data.remote

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class DownloadHttpClientTest {

    @Test
    fun downloadClientHasNoShortWholeCallDeadline() {
        val catalogueClient = OkHttpClient.Builder().build()
        val downloadClient = NetworkModule.createDownloadOkHttpClient(catalogueClient)

        assertEquals(0, downloadClient.callTimeoutMillis)
        assertEquals(TimeUnit.SECONDS.toMillis(20).toInt(), downloadClient.connectTimeoutMillis)
        assertEquals(TimeUnit.MINUTES.toMillis(2).toInt(), downloadClient.readTimeoutMillis)
        assertEquals(TimeUnit.MINUTES.toMillis(2).toInt(), downloadClient.writeTimeoutMillis)
    }
}
