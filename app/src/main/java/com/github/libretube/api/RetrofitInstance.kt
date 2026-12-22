package com.github.libretube.api

import com.github.libretube.BuildConfig
import com.github.libretube.api.ltsync.LibreTubeSyncServerApi
import com.github.libretube.constants.PreferenceKeys
import com.github.libretube.helpers.PreferenceHelper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

typealias HeadersAccessor = () -> Map<String, String>

object RetrofitInstance {
    const val PIPED_API_URL = "https://pipedapi.kavin.rocks"
    private const val LIBRETUBE_SYNC_SERVER_URL = "https://sync.libretube.dev"

    val pipedAuthUrl
        get() = PreferenceHelper.getString(
            PreferenceKeys.AUTH_INSTANCE,
            "https://unconfigured.invalid/"
        )

    val libretubeSyncServerUrl
        get() = PreferenceHelper.getString(
            PreferenceKeys.LIBRETUBE_SYNC_SERVER_URL,
            LIBRETUBE_SYNC_SERVER_URL
        )

    val apiLazyMgr = resettableManager()
    val kotlinxConverterFactory = JsonHelper.json
        .asConverterFactory("application/json".toMediaType())

    val pipedAuthApi by resettableLazy(apiLazyMgr) {
        buildRetrofitInstance<PipedAuthApi>(
            pipedAuthUrl,
            headersAccessor = { mapOf("Authorization" to PreferenceHelper.getToken()) }
        )
    }

    val libretubeSyncServerApi by resettableLazy(apiLazyMgr) {
        buildRetrofitInstance<LibreTubeSyncServerApi>(
            libretubeSyncServerUrl,
            headersAccessor = { mapOf("Authorization" to PreferenceHelper.getToken()) }
        )
    }

    // the url provided here isn't actually used anywhere in the external api
    val externalApi = buildRetrofitInstance<ExternalApi>(PIPED_API_URL)

    /**
     * Build a new [OkHttpClient] with logging support.
     *
     * @param headersAccessor Method that returns a list of headers to inject into each request. Can
     * e.g. be used for injecting authorization tokens to the client.
     */
    fun buildClient(headersAccessor: HeadersAccessor = { mapOf() }): OkHttpClient {
        val httpClient = OkHttpClient().newBuilder()
            .cookieJar(AutheliaAuth.session)
            .addInterceptor(AutheliaAuth.session.retryInterceptor)
            .addNetworkInterceptor(AutheliaAuth.session)

        // add provided headers to all requests
        httpClient.addInterceptor { interceptorChain ->
            val request = interceptorChain.request()
                .newBuilder()
            for ((key, value) in headersAccessor()) {
                request.addHeader(key, value)
            }

            interceptorChain.proceed(request.build())
        }

        if (BuildConfig.DEBUG) {
            val loggingInterceptor = HttpLoggingInterceptor().apply {
                // Login payloads and account/session tokens must never appear in debug logs.
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Authorization")
                redactHeader("Cookie")
                redactHeader("Set-Cookie")
            }

            httpClient.addInterceptor { chain ->
                // Piped's feed authenticates in its query string, which BASIC logs would expose.
                if (chain.request().url.queryParameter("authToken") != null) {
                    chain.proceed(chain.request())
                } else loggingInterceptor.intercept(chain)
            }
        }

        return httpClient.build()
    }

    inline fun <reified T : Any> buildRetrofitInstance(
        apiUrl: String,
        noinline headersAccessor: HeadersAccessor =  { mapOf() }
    ): T = Retrofit.Builder()
        .baseUrl(apiUrl)
        .client(buildClient(headersAccessor))
        .addConverterFactory(kotlinxConverterFactory)
        .build()
        .create<T>()
}
