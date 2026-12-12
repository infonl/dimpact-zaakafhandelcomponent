/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.container.ContainerResponseContext
import jakarta.ws.rs.core.MultivaluedHashMap

class NotificatiesConsumerApiVersionFilterTest : BehaviorSpec({
    given("a response of the notification endpoint") {
        val responseHeaders = MultivaluedHashMap<String, Any>()
        val responseContext = mockk<ContainerResponseContext> {
            every { headers } returns responseHeaders
        }

        `when`("the filter runs") {
            NotificatiesConsumerApiVersionFilter().filter(mockk<ContainerRequestContext>(), responseContext)

            then("the response has the header API-version 1.0.0 of the consumer OAS") {
                responseHeaders.getFirst("API-version") shouldBe "1.0.0"
            }
        }
    }
})
