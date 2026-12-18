/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.Response

class NotificationSecretFilterTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest
    afterEach { checkUnnecessaryStub() }

    val secret = "fakeSecret"
    val notificationSecretFilter = NotificationSecretFilter(secret = secret)
    val requestContext = mockk<ContainerRequestContext>()
    val abortResponse = slot<Response>()

    given("A request with the secret of Open Notificaties") {
        every { requestContext.getHeaderString(HttpHeaders.AUTHORIZATION) } returns secret

        `when`("the filter checks it") {
            notificationSecretFilter.filter(requestContext)

            then("the request goes on to the resource") {
                verify(exactly = 1) { requestContext.getHeaderString(HttpHeaders.AUTHORIZATION) }
                confirmVerified(requestContext)
            }
        }
    }

    listOf(
        "without the authorization header" to null,
        "with a wrong secret" to "fakeWrongSecret",
        "with the secret as a prefix of the header" to "${secret}fakeSuffix",
        "with the secret behind a scheme" to "Bearer $secret",
        "with an empty authorization header" to ""
    ).forEach { (description, authorization) ->
        given("A request $description") {
            every { requestContext.getHeaderString(HttpHeaders.AUTHORIZATION) } returns authorization
            every { requestContext.abortWith(capture(abortResponse)) } returns Unit

            `when`("the filter checks it") {
                notificationSecretFilter.filter(requestContext)

                then("it is refused with a 403 Fout, without reading the body") {
                    abortResponse.captured.status shouldBe Response.Status.FORBIDDEN.statusCode
                    abortResponse.captured.mediaType.toString() shouldBe "application/problem+json"
                    verify(exactly = 1) {
                        requestContext.getHeaderString(HttpHeaders.AUTHORIZATION)
                        requestContext.abortWith(any())
                    }
                    confirmVerified(requestContext)
                }
            }
        }
    }
})
