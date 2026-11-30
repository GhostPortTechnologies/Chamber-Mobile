package com.ghostporttechnologies.chamber.data

import com.ghostporttechnologies.chamber.BuildConfig
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserAgentTest {

    @Test fun everyRequestNamesTheApp() {
        val sent = mutableListOf<Request>()
        // The app's own client, with one more step at the end that records what would go out and answers without a network.
        // The live-events stream builds its client the same way (http.newBuilder()), so it keeps the app's name too.
        val client = ChamberApi { null }.http.newBuilder().addInterceptor { chain ->
            sent += chain.request()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(204).message("No Content")
                .body(ByteArray(0).toResponseBody(null)).build()
        }.build()
        client.newCall(Request.Builder().url("$CHAMBER_ORIGIN/api/rooms").build()).execute().close()
        client.newCall(Request.Builder().url("$CHAMBER_ORIGIN/api/rooms").header("User-Agent", "okhttp/4.12.0").build()).execute().close()

        val name = "Chamber-Android/" + BuildConfig.VERSION_NAME
        assertEquals(listOf(name, name), sent.map { it.header("User-Agent") })
        // Only the app's name and version: no spaces, so no phone model or Android version can be in it.
        assertTrue(ChamberApi.USER_AGENT, Regex("Chamber-Android/[0-9A-Za-z.-]+").matches(ChamberApi.USER_AGENT))
    }
}
