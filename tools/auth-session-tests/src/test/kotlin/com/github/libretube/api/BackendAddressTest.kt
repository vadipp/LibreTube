package com.github.libretube.api

import com.github.libretube.helpers.BackendAddress
import org.junit.Assert.*
import org.junit.Test

class BackendAddressTest {
    @Test fun domainResolvesBothServices() {
        val address = BackendAddress(" video.example.com ")
        assertEquals("video.example.com", address.domain)
        assertEquals("https://video.example.com/_piped/api/", address.api)
        assertEquals("https://video.example.com/authelia/", address.portal)
        assertEquals(address.api, BackendAddress("https://video.example.com/").api)
        assertEquals("https://video.example.com:8443/_piped/api/", BackendAddress("video.example.com:8443").api)
    }

    @Test fun rejectsInsecureUrlsAndAccidentalServicePaths() {
        listOf("", "http://video.example.com", "https://user:password@video.example.com",
            "video.example.com/_piped/api/", "video.example.com/?query=1", "video.example.com/#fragment")
            .forEach { input ->
                try { BackendAddress(input); fail("Accepted an invalid domain") }
                catch (_: IllegalArgumentException) { }
            }
    }
}
