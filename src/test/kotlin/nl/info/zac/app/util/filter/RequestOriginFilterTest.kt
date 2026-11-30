/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.util.filter

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import jakarta.ws.rs.container.ContainerRequestContext
import nl.info.zac.event.RequestOrigin

class RequestOriginFilterTest : BehaviorSpec({
    given("a REST request with a tab id in the X-ZAC-Client-Id header") {
        val requestOrigin = RequestOrigin()
        val context = mockk<ContainerRequestContext>()
        every { context.getHeaderString("X-ZAC-Client-Id") } returns "6a7d5c7e-2f43-4f8e-9d0a-3c1b2e4f5a6b"

        `when`("the request is filtered") {
            RequestOriginFilter(requestOrigin).filter(context)

            then("the request origin holds the tab id") {
                requestOrigin.tabId shouldBe "6a7d5c7e-2f43-4f8e-9d0a-3c1b2e4f5a6b"
            }
        }
    }

    given("a REST request with a header value that is not a UUID") {
        val requestOrigin = RequestOrigin()
        val context = mockk<ContainerRequestContext>()
        every { context.getHeaderString("X-ZAC-Client-Id") } returns "not-a-tab"

        `when`("the request is filtered") {
            RequestOriginFilter(requestOrigin).filter(context)

            then("the request origin holds no tab id") {
                requestOrigin.tabId.shouldBeNull()
            }
        }
    }

    given("a REST request without the header, such as a notification from Open Notificaties") {
        val requestOrigin = RequestOrigin()
        val context = mockk<ContainerRequestContext>()
        every { context.getHeaderString("X-ZAC-Client-Id") } returns null

        `when`("the request is filtered") {
            RequestOriginFilter(requestOrigin).filter(context)

            then("the request origin holds no tab id") {
                requestOrigin.tabId.shouldBeNull()
            }
        }
    }
})
