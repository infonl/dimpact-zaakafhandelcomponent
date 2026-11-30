/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.util

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import io.mockk.verify
import jakarta.enterprise.inject.Instance
import jakarta.enterprise.inject.spi.CDI
import jakarta.ws.rs.client.ClientRequestContext
import jakarta.ws.rs.client.ClientResponseContext
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.Response
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.LoggedInUserProvider.Companion.FUNCTIONEEL_GEBRUIKER
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.log.LogCapture
import nl.info.zac.notification.Action
import nl.info.zac.notification.NotificationEchoCorrelation
import java.net.URI
import java.util.logging.Level

class ZgwWriteRecordingFilterTest : BehaviorSpec({
    val filter = ZgwWriteRecordingFilter()
    val cdi = mockk<CDI<Any>>()
    val loggedInUserInstance = mockk<Instance<LoggedInUser>>()
    val correlationInstance = mockk<Instance<NotificationEchoCorrelation>>()
    val correlation = mockk<NotificationEchoCorrelation>()

    beforeSpec { mockkStatic(CDI::class) }
    afterSpec { unmockkStatic(CDI::class) }

    fun givenUser(loggedInUser: LoggedInUser) {
        every { CDI.current() } returns cdi
        every { cdi.select(LoggedInUser::class.java) } returns loggedInUserInstance
        every { loggedInUserInstance.get() } returns loggedInUser
    }

    fun givenCorrelation() {
        every { cdi.select(NotificationEchoCorrelation::class.java) } returns correlationInstance
        every { correlationInstance.get() } returns correlation
        every { correlation.recordWrite(any(), any(), any()) } just runs
    }

    fun request(method: String, uri: String) = mockk<ClientRequestContext>().also {
        every { it.method } returns method
        every { it.uri } returns URI(uri)
    }

    fun response(status: Response.Status, location: String? = null) = mockk<ClientResponseContext>().also {
        every { it.statusInfo } returns status
        every { it.getHeaderString(HttpHeaders.LOCATION) } returns location
    }

    given("a rol that a user creates through ZAC") {
        givenUser(createLoggedInUser(username = "anna"))
        givenCorrelation()

        `when`("Open Zaak answers 201 with the location of the rol") {
            filter.filter(
                request("POST", "https://openzaak.internal/zaken/api/v1/rollen"),
                response(Response.Status.CREATED, "https://openzaak.internal/zaken/api/v1/rollen/fakeRolUuid")
            )

            then("the created rol is recorded as Anna's") {
                verify {
                    correlation.recordWrite(URI("https://openzaak.internal/zaken/api/v1/rollen/fakeRolUuid"), Action.CREATE, "anna")
                }
            }
        }
    }

    given("a zaak that a user patches through ZAC") {
        givenUser(createLoggedInUser(username = "anna"))
        givenCorrelation()

        `when`("Open Zaak answers 200") {
            filter.filter(
                request("PATCH", "https://openzaak.internal/zaken/api/v1/zaken/fakeZaakUuid"),
                response(Response.Status.OK)
            )

            then("the zaak is recorded as Anna's update") {
                verify {
                    correlation.recordWrite(URI("https://openzaak.internal/zaken/api/v1/zaken/fakeZaakUuid"), Action.UPDATE, "anna")
                }
            }
        }
    }

    given("a write that fails") {

        `when`("Open Zaak answers 400") {
            filter.filter(
                request("PATCH", "https://openzaak.internal/zaken/api/v1/zaken/fakeZaakUuid"),
                response(Response.Status.BAD_REQUEST)
            )

            then("nothing is recorded") {
                verify(exactly = 0) { correlation.recordWrite(any(), any(), any()) }
            }
        }
    }

    given("a write by the functionele gebruiker") {
        givenUser(FUNCTIONEEL_GEBRUIKER)

        `when`("Open Zaak answers 200") {
            filter.filter(
                request("DELETE", "https://openzaak.internal/zaken/api/v1/rollen/fakeRolUuid"),
                response(Response.Status.NO_CONTENT)
            )

            then("nothing is recorded, so its notification keeps the functionele gebruiker") {
                verify(exactly = 0) { correlation.recordWrite(any(), any(), any()) }
            }
        }
    }

    given("a read") {
        `when`("Open Zaak answers 200") {
            filter.filter(
                mockk<ClientRequestContext>().also { every { it.method } returns "GET" },
                mockk()
            )

            then("nothing is recorded") {
                verify(exactly = 0) { correlation.recordWrite(any(), any(), any()) }
            }
        }
    }

    given("a write whose user cannot be read") {
        every { CDI.current() } returns cdi
        every { cdi.select(LoggedInUser::class.java) } returns loggedInUserInstance
        every { loggedInUserInstance.get() } throws IllegalStateException("fakeExceptionMessage")

        `when`("Open Zaak answers 200") {
            val records = LogCapture(ZgwWriteRecordingFilter::class).use { logCapture ->
                filter.filter(
                    request("PATCH", "https://openzaak.internal/zaken/api/v1/zaken/fakeZaakUuid"),
                    response(Response.Status.OK)
                )
                logCapture.records
            }

            then("a warning with the action, the resource and the exception is logged and nothing is thrown") {
                with(records.single()) {
                    level shouldBe Level.WARNING
                    message shouldBe "Could not record the write to a ZGW API for its notification"
                    mdc["action"] shouldBe "UPDATE"
                    mdc["resourceUrl"] shouldBe "https://openzaak.internal/zaken/api/v1/zaken/fakeZaakUuid"
                    thrown.shouldBeInstanceOf<IllegalStateException>()
                }
            }
        }
    }
})
