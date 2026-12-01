/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.util

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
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
import nl.info.zac.authentication.LoggedInUserProvider
import nl.info.zac.authentication.LoggedInUserProvider.Companion.PRODUCTAANVRAAG_GEBRUIKER
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.authentication.runAsLoggedInUser
import nl.info.zac.authentication.runAsSystemUser
import nl.info.zac.log.LogCapture
import nl.info.zac.notification.Action
import nl.info.zac.notification.NotificationEchoCorrelation
import java.net.URI
import java.util.logging.Level

class ZgwWriteRecordingFilterTest : BehaviorSpec({
    val filter = ZgwWriteRecordingFilter()
    val cdi = mockk<CDI<Any>>()
    val correlationInstance = mockk<Instance<NotificationEchoCorrelation>>()
    val correlation = mockk<NotificationEchoCorrelation>()
    val fakeLoggedInUser = createLoggedInUser(username = "fakeUsername")

    beforeSpec { mockkStatic(CDI::class) }
    afterSpec { unmockkStatic(CDI::class) }

    fun givenRecording() {
        every { CDI.current() } returns cdi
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
        givenRecording()

        `when`("Open Zaak answers 201 with the location of the rol") {
            runAsLoggedInUser(fakeLoggedInUser) {
                filter.filter(
                    request("POST", "https://openzaak.example.com/zaken/api/v1/rollen"),
                    response(Response.Status.CREATED, "https://openzaak.example.com/zaken/api/v1/rollen/fakeRolUuid")
                )
            }

            then("the created rol is recorded as the user's") {
                verify {
                    correlation.recordWrite(
                        URI("https://openzaak.example.com/zaken/api/v1/rollen/fakeRolUuid"),
                        Action.CREATE,
                        "fakeUsername"
                    )
                }
            }
        }
    }

    given("a zaak that a user patches through ZAC") {
        givenRecording()

        `when`("Open Zaak answers 200") {
            runAsLoggedInUser(fakeLoggedInUser) {
                filter.filter(
                    request("PATCH", "https://openzaak.example.com/zaken/api/v1/zaken/fakeZaakUuid"),
                    response(Response.Status.OK)
                )
            }

            then("the zaak is recorded as the user's update") {
                verify {
                    correlation.recordWrite(
                        URI("https://openzaak.example.com/zaken/api/v1/zaken/fakeZaakUuid"),
                        Action.UPDATE,
                        "fakeUsername"
                    )
                }
            }
        }
    }

    given("a write that fails") {
        `when`("Open Zaak answers 400") {
            runAsLoggedInUser(fakeLoggedInUser) {
                filter.filter(
                    request("PATCH", "https://openzaak.example.com/zaken/api/v1/zaken/fakeZaakUuid"),
                    response(Response.Status.BAD_REQUEST)
                )
            }

            then("nothing is recorded") {
                verify(exactly = 0) { CDI.current() }
            }
        }
    }

    given("a write of system work") {
        `when`("Open Zaak answers 204") {
            runAsSystemUser {
                filter.filter(
                    request("DELETE", "https://openzaak.example.com/zaken/api/v1/rollen/fakeRolUuid"),
                    response(Response.Status.NO_CONTENT)
                )
            }

            then("nothing is recorded, so its notification keeps the functionele gebruiker") {
                verify(exactly = 0) { CDI.current() }
            }
        }
    }

    given("a write for a productaanvraag") {
        `when`("Open Zaak answers 201") {
            runAsLoggedInUser(PRODUCTAANVRAAG_GEBRUIKER) {
                filter.filter(
                    request("POST", "https://openzaak.example.com/zaken/api/v1/zaken"),
                    response(Response.Status.CREATED, "https://openzaak.example.com/zaken/api/v1/zaken/fakeZaakUuid")
                )
            }

            then("nothing is recorded, so its notification keeps the functionele gebruiker") {
                verify(exactly = 0) { CDI.current() }
            }
        }
    }

    given("a write of background work without a user or a request") {
        `when`("Open Zaak answers 200") {
            val records = LogCapture(LoggedInUserProvider::class).use { logCapture ->
                filter.filter(
                    request("PATCH", "https://openzaak.example.com/zaken/api/v1/zaken/fakeZaakUuid"),
                    response(Response.Status.OK)
                )
                logCapture.records
            }

            then("nothing is recorded and no fallback to the functionele gebruiker is logged") {
                verify(exactly = 0) { CDI.current() }
                records.shouldBeEmpty()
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
                verify(exactly = 0) { CDI.current() }
            }
        }
    }

    given("a write of a user whose recording is unavailable") {
        `when`("Open Zaak answers 200") {
            every { CDI.current() } throws IllegalStateException("fakeExceptionMessage")
            val records = LogCapture(ZgwWriteRecordingFilter::class).use { logCapture ->
                runAsLoggedInUser(fakeLoggedInUser) {
                    filter.filter(
                        request("PATCH", "https://openzaak.example.com/zaken/api/v1/zaken/fakeZaakUuid"),
                        response(Response.Status.OK)
                    )
                }
                logCapture.records
            }

            then("a warning with the action, the resource and the exception is logged and nothing is thrown") {
                with(records.single()) {
                    level shouldBe Level.WARNING
                    message shouldBe "Could not record the write to a ZGW API for its notification"
                    mdc["action"] shouldBe "UPDATE"
                    mdc["resourceUrl"] shouldBe "https://openzaak.example.com/zaken/api/v1/zaken/fakeZaakUuid"
                    thrown.shouldBeInstanceOf<IllegalStateException>()
                }
            }
        }
    }
})
