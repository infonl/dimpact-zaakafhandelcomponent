/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest.client

import io.github.oshai.kotlinlogging.KotlinLogging
import nl.info.zac.itest.config.ItestConfiguration.HTTP_READ_TIMEOUT_SECONDS
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_EXTERNAL_PORT
import nl.info.zac.itest.config.TestUser
import okhttp3.Dispatcher
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.net.URI
import java.util.concurrent.TimeUnit

private const val MAX_OPEN_SCREEN_EVENT_STREAMS = 64

@Suppress("TooManyFunctions")
class ItestHttpClient {
    private val logger = KotlinLogging.logger {}
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .readTimeout(HTTP_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    // A stream is quiet for up to the 30 seconds between two heartbeats, and holds its call until the spec ends,
    // so more streams stay open at once than the default dispatcher allows per host.
    private val streamHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .readTimeout(0, TimeUnit.SECONDS)
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = MAX_OPEN_SCREEN_EVENT_STREAMS })
        .build()

    /**
     * Opens a new screen event stream on the given [url] for the given [listener].
     * The [testUser] is authenticated in Keycloak before the stream is opened, and logged out from Keycloak
     * afterwards; the stream keeps the HTTP session that ZAC created for it.
     */
    fun connectNewScreenEventStream(
        url: String,
        listener: EventSourceListener,
        testUser: TestUser
    ): EventSource {
        val tokens = authenticate(testUser)
        logger.info { "Opening new screen event stream on: '$url'" }
        val request = Request.Builder()
            .headers(cloneHeadersWithAuthorization(buildHeaders(acceptType = null), url, tokens.first))
            .header("Accept", "text/event-stream")
            .url(url)
            .build()
        val eventSource = EventSources.createFactory(streamHttpClient).newEventSource(request, listener)
        logout(testUser, tokens.second)
        return eventSource
    }

    /**
     * Performs a DELETE request on the given URL with optional headers.
     * If a [testUser] is provided, the user will be authenticated in Keycloak before the request is performed,
     * and will be logged out from Keycloak afterwards.
     *
     * @param url The URL to perform the DELETE request on.
     * @param headers Optional headers to include in the request. Defaults to standard headers.
     * @param testUser Optional [TestUser] to authenticate to Keycloak before performing the request.
     * If provided, the user will be logged out afterwards.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performDeleteRequest(
        url: String,
        headers: Headers = buildHeaders(),
        testUser: TestUser? = null
    ): ResponseContent {
        val tokens = testUser?.let(::authenticate)
        logger.info { "Performing DELETE request on: '$url'" }
        val request = Request.Builder()
            .headers(
                tokens?.let {
                    cloneHeadersWithAuthorization(
                        headers = headers,
                        url = url,
                        accessToken = tokens.first
                    )
                } ?: run {
                    headers
                }
            )
            .url(url)
            .delete()
            .build()
        val responseContent = okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            ResponseContent(it.body.bytes(), it.headers, it.code)
        }
        tokens?.let { logout(testUser, it.second) }
        return responseContent
    }

    /**
     * Performs a DELETE request with a JSON body on the given URL with optional headers.
     * If a [testUser] is provided, the user will be authenticated in Keycloak before the request is performed,
     * and will be logged out from Keycloak afterwards.
     *
     * @param url The URL to perform the DELETE request on.
     * @param headers Optional headers to include in the request. Defaults to standard headers.
     * @param requestBodyAsString The JSON body of the DELETE request as a string.
     * @param testUser Optional [TestUser] to authenticate to Keycloak before performing the request.
     * If provided, the user will be logged out afterwards.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performDeleteRequest(
        url: String,
        headers: Headers = buildHeaders(),
        requestBodyAsString: String,
        testUser: TestUser? = null
    ): ResponseContent {
        val tokens = testUser?.let(::authenticate)
        logger.info { "Performing DELETE request on: '$url'" }
        val request = Request.Builder()
            .headers(
                tokens?.let {
                    cloneHeadersWithAuthorization(
                        headers = headers,
                        url = url,
                        accessToken = tokens.first
                    )
                } ?: run {
                    headers
                }
            )
            .url(url)
            .delete(requestBodyAsString.toRequestBody(MediaType.APPLICATION_JSON.toMediaType()))
            .build()
        val responseContent = okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            ResponseContent(it.body.bytes(), it.headers, it.code)
        }
        tokens?.let { logout(testUser, it.second) }
        return responseContent
    }

    /**
     * Performs a GET request on the given URL with optional headers.
     * If a [testUser] is provided, the user will be authenticated in Keycloak before the request is performed,
     * and will be logged out from Keycloak afterwards.
     *
     * @param url The URL to perform the GET request on.
     * @param headers Optional headers to include in the request. Defaults to standard headers.
     * @param testUser Optional [TestUser] to authenticate to Keycloak before performing the request.
     * If provided, the user will be logged out afterwards.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performGetRequest(
        url: String,
        headers: Headers = buildHeaders(acceptType = null),
        testUser: TestUser? = null
    ): ResponseContent {
        val tokens = testUser?.let(::authenticate)
        logger.info { "Performing GET request on: '$url'" }
        val request = Request.Builder()
            .headers(
                tokens?.let {
                    cloneHeadersWithAuthorization(
                        headers = headers,
                        url = url,
                        accessToken = tokens.first
                    )
                } ?: run {
                    headers
                }
            )
            .url(url)
            .get()
            .build()
        val responseContent = okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            ResponseContent(it.body.bytes(), it.headers, it.code)
        }
        tokens?.let { logout(testUser, it.second) }
        return responseContent
    }

    /**
     * Performs a HEAD request on the given URL with optional headers.
     *
     * @param url The URL to perform the HEAD request on.
     * @param headers Optional headers to include in the request. Defaults to standard headers.
     * @return The HTTP status code of the response.
     */
    fun performHeadRequest(
        url: String,
        headers: Headers = buildHeaders(acceptType = null)
    ): Int {
        logger.info { "Performing HEAD request on: '$url'" }
        val request = Request.Builder()
            .headers(headers)
            .url(url)
            .head()
            .build()
        return okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            it.code
        }
    }

    /**
     * Performs a request with an arbitrary HTTP method (e.g. a WebDAV method such as `PROPFIND` or `LOCK`)
     * on the given URL with optional headers and request body.
     *
     * @param method The HTTP method to use.
     * @param url The URL to perform the request on.
     * @param headers Optional headers to include in the request. Defaults to no headers.
     * @param requestBody Optional body of the request.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performRequest(
        method: String,
        url: String,
        headers: Headers = Headers.headersOf(),
        requestBody: RequestBody? = null
    ): ResponseContent {
        logger.info { "Performing $method request on: '$url'" }
        val request = Request.Builder()
            .headers(headers)
            .url(url)
            .method(method, requestBody)
            .build()
        return okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            ResponseContent(it.body.bytes(), it.headers, it.code)
        }
    }

    /**
     * Performs a POST request on the given URL with optional headers and request body.
     * If a [testUser] is provided, the user will be authenticated in Keycloak before the request is performed,
     * and will be logged out from Keycloak afterwards.
     *
     * @param url The URL to perform the POST request on.
     * @param headers Optional headers to include in the request. Defaults to standard headers.
     * @param requestBody The body of the POST request.
     * @param testUser Optional [TestUser] to authenticate to Keycloak before performing the request.
     * If provided, the user will be logged out afterwards.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performPostRequest(
        url: String,
        headers: Headers = buildHeaders(),
        requestBody: RequestBody,
        testUser: TestUser? = null
    ): ResponseContent {
        val tokens = testUser?.let(::authenticate)
        logger.info { "Performing POST request on: '$url'" }
        val request = Request.Builder()
            .headers(
                tokens?.let {
                    cloneHeadersWithAuthorization(headers, url, tokens.first)
                } ?: run {
                    headers
                }
            )
            .url(url)
            .post(requestBody)
            .build()
        val responseContent = okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            ResponseContent(it.body.bytes(), it.headers, it.code)
        }
        tokens?.let { logout(testUser, it.second) }
        return responseContent
    }

    /**
     * Performs a POST request with a JSON body on the given URL with optional headers.
     * If a [testUser] is provided, the user will be authenticated in Keycloak before the request is performed,
     * and will be logged out from Keycloak afterwards.
     *
     * @param url The URL to perform the POST request on.
     * @param headers Optional headers to include in the request. Defaults to standard headers.
     * @param requestBodyAsString The JSON body of the POST request as a string.
     * @param testUser Optional [TestUser] to authenticate to Keycloak before performing the request.
     * If provided, the user will be logged out afterwards.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performJSONPostRequest(
        url: String,
        headers: Headers = buildHeaders(),
        requestBodyAsString: String,
        testUser: TestUser? = null
    ) = performPostRequest(
        url = url,
        headers = headers,
        requestBody = requestBodyAsString.toRequestBody(MediaType.APPLICATION_JSON.toMediaType()),
        testUser = testUser
    )

    /**
     * Performs a PATCH request with a JSON body on the given URL with optional headers.
     * If a [testUser] is provided, the user will be authenticated in Keycloak before the request is performed,
     * and will be logged out from Keycloak afterwards.
     *
     * @param url The URL to perform the PATCH request on.
     * @param headers Optional headers to include in the request. Defaults to standard headers.
     * @param requestBodyAsString The JSON body of the PATCH request as a string.
     * @param testUser Optional [TestUser] to authenticate to Keycloak before performing the request.
     * If provided, the user will be logged out afterwards.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performPatchRequest(
        url: String,
        headers: Headers = buildHeaders(),
        requestBodyAsString: String,
        testUser: TestUser? = null
    ): ResponseContent {
        val tokens = testUser?.let(::authenticate)
        logger.info { "Performing PATCH request on: '$url'" }
        val request = Request.Builder()
            .headers(
                tokens?.let {
                    cloneHeadersWithAuthorization(headers, url, tokens.first)
                } ?: run {
                    headers
                }
            )
            .url(url)
            .patch(requestBodyAsString.toRequestBody(MediaType.APPLICATION_JSON.toMediaType()))
            .build()
        val responseContent = okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            ResponseContent(it.body.bytes(), it.headers, it.code)
        }
        tokens?.let { logout(testUser, it.second) }
        return responseContent
    }

    /**
     * Performs a PUT request with a JSON body on the given URL with optional headers.
     * If a [testUser] is provided, the user will be authenticated in Keycloak before the request is performed,
     * and will be logged out from Keycloak afterwards.
     *
     * @param url The URL to perform the PUT request on.
     * @param headers Optional headers to include in the request. Defaults to standard headers.
     * @param requestBodyAsString The JSON body of the PUT request as a string.
     * @param testUser Optional [TestUser] to authenticate to Keycloak before performing the request.
     * If provided, the user will be logged out afterwards.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performPutRequest(
        url: String,
        headers: Headers = buildHeaders(),
        requestBodyAsString: String,
        testUser: TestUser? = null
    ): ResponseContent {
        val tokens = testUser?.let(::authenticate)
        logger.info { "Performing PUT request on: '$url'" }
        val request = Request.Builder()
            .headers(
                tokens?.let {
                    cloneHeadersWithAuthorization(headers, url, tokens.first)
                } ?: run {
                    headers
                }
            ).url(url)
            .put(requestBodyAsString.toRequestBody(MediaType.APPLICATION_JSON.toMediaType()))
            .build()
        val responseContent = okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            ResponseContent(it.body.bytes(), it.headers, it.code)
        }
        tokens?.let { logout(testUser, it.second) }
        return responseContent
    }

    /**
     * Performs a PUT request with a binary body on the given URL with optional headers.
     * If a [testUser] is provided, the user will be authenticated in Keycloak before the request is performed,
     * and will be logged out from Keycloak afterwards.
     *
     * @param url The URL to perform the PUT request on.
     * @param headers Optional headers to include in the request. Defaults to standard headers.
     * @param requestBody The binary body of the PUT request.
     * @param testUser Optional [TestUser] to authenticate to Keycloak before performing the request.
     * If provided, the user will be logged out afterwards.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performPutRequest(
        url: String,
        headers: Headers = buildHeaders(),
        requestBody: RequestBody,
        testUser: TestUser? = null
    ): ResponseContent {
        val tokens = testUser?.let(::authenticate)
        logger.info { "Performing PUT request on: '$url'" }
        val request = Request.Builder()
            .headers(
                tokens?.let {
                    cloneHeadersWithAuthorization(headers, url, tokens.first)
                } ?: run {
                    headers
                }
            ).url(url)
            .put(requestBody)
            .build()
        val responseContent = okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            ResponseContent(it.body.bytes(), it.headers, it.code)
        }
        tokens?.let { logout(testUser, it.second) }
        return responseContent
    }

    /**
     * Performs a ZGW API GET request on the given URL with optional headers.
     *
     * @param url The URL to perform the GET request on.
     * @param headers Optional headers to include in the request. Defaults to standard headers for ZGW API requests.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performZgwApiGetRequest(
        url: String,
        headers: Headers = buildHeaders(acceptType = null)
    ): ResponseContent {
        logger.info { "Performing GET request on: '$url'" }
        val request = Request.Builder()
            .headers(
                cloneHeadersWithAuthorization(
                    headers = headers,
                    url = url
                )
            )
            .url(url)
            .get()
            .build()
        val responseContent = okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            ResponseContent(it.body.bytes(), it.headers, it.code)
        }
        return responseContent
    }

    /**
     * Performs a ZGW API POST request on the given URL with optional headers.
     *
     * @param url The URL to perform the POST request on.
     * @param requestBodyAsString The JSON body of the POST request as a string.
     * @param headers Optional headers to include in the request. Defaults to standard headers for ZGW API requests.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performZgwApiPostRequest(
        url: String,
        requestBodyAsString: String,
        headers: Headers = buildHeaders()
    ): ResponseContent {
        logger.info { "Performing POST request on: '$url'" }
        val request = Request.Builder()
            .headers(
                cloneHeadersWithAuthorization(
                    headers = headers,
                    url = url
                )
            )
            .url(url)
            .post(requestBodyAsString.toRequestBody(MediaType.APPLICATION_JSON.toMediaType()))
            .build()
        return okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            ResponseContent(it.body.bytes(), it.headers, it.code)
        }
    }

    /**
     * Performs a ZGW API DELETE request on the given URL with optional headers.
     *
     * @param url The URL to perform the DELETE request on.
     * @param headers Optional headers to include in the request. Defaults to standard headers for ZGW API requests.
     * @return A [ResponseContent] containing the response body, headers, and status code.
     */
    fun performZgwApiDeleteRequest(
        url: String,
        headers: Headers = buildHeaders()
    ): ResponseContent {
        logger.info { "Performing DELETE request on: '$url'" }
        val request = Request.Builder()
            .headers(
                cloneHeadersWithAuthorization(
                    headers = headers,
                    url = url
                )
            )
            .url(url)
            .delete()
            .build()
        return okHttpClient.newCall(request).execute().use {
            logger.info { "Received response with status code: '${it.code}'" }
            ResponseContent(it.body.bytes(), it.headers, it.code)
        }
    }

    private fun cloneHeadersWithAuthorization(headers: Headers, url: String): Headers =
        headers.newBuilder().add(Header.AUTHORIZATION.name, generateBearerToken(url)).build()

    private fun cloneHeadersWithAuthorization(headers: Headers, url: String, accessToken: String): Headers =
        headers.newBuilder().add(Header.AUTHORIZATION.name, generateBearerToken(url, accessToken)).build()

    private fun generateBearerToken(url: String, accessToken: String? = null) = "Bearer " + if (URI(url).port == OPEN_ZAAK_EXTERNAL_PORT) {
        generateOpenZaakJwtToken()
    } else {
        accessToken
    }
}
