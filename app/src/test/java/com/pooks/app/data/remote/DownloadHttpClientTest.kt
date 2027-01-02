package com.pooks.app.data.remote

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class DownloadHttpClientTest {

    @Test
    fun downloadClientDoesNotUseCatalogueCallDeadline() {
        val catalogueClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        val downloadClient = NetworkModule.createDownloadOkHttpClient(catalogueClient)

        assertEquals(20_000, catalogueClient.callTimeoutMillis)
        assertEquals(0, downloadClient.callTimeoutMillis)
        assertEquals(20_000, downloadClient.connectTimeoutMillis)
        assertEquals(120_000, downloadClient.readTimeoutMillis)
        assertEquals(120_000, downloadClient.writeTimeoutMillis)
    }
}
