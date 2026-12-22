package com.github.libretube.helpers

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Common-domain deployment: derive both services without asking for internal paths. */
class BackendAddress(input: String) {
    private val url = (if (input.trim().contains("://")) input.trim() else "https://${input.trim()}")
        .toHttpUrlOrNull() ?: throw IllegalArgumentException("Enter a valid server domain.")
    init {
        require(url.isHttps && url.username.isEmpty() && url.password.isEmpty() &&
            url.query == null && url.fragment == null && url.encodedPath == "/") {
            "Enter only the server domain, using HTTPS without a path."
        }
    }
    val domain: String = url.toString().removePrefix("https://").trimEnd('/')
    val api: String = url.resolve("/_piped/api/")!!.toString()
    val portal: String = url.resolve("/authelia/")!!.toString()
}
