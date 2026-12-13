/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.admin.notification

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import jakarta.ws.rs.core.Response
import nl.info.zac.app.admin.notification.model.RestMisluktNotificatieHandler
import nl.info.zac.app.admin.notification.model.RestMisluktNotificatieListParameters
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.notification.handler.ChangeEventHandlerName
import nl.info.zac.notification.inbox.FailedNotification
import nl.info.zac.notification.inbox.HandlerState
import nl.info.zac.notification.inbox.HandlerStatus
import nl.info.zac.notification.inbox.NotificationForm
import nl.info.zac.notification.inbox.NotificationProcessor
import nl.info.zac.notification.inbox.ReceivedNotification
import nl.info.zac.notification.inbox.ReceivedNotificationRepository
import nl.info.zac.notification.inbox.ReceivedNotificationStatus
import nl.info.zac.notification.inbox.ScheduleAgainOutcome
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.exception.PolicyException
import nl.info.zac.policy.output.createOverigeRechten
import java.time.ZonedDateTime

class NotificatieAdminRestServiceTest : BehaviorSpec({
    val receivedNotificationRepository = mockk<ReceivedNotificationRepository>()
    val notificationProcessor = mockk<NotificationProcessor>()
    val policyService = mockk<PolicyService>()
    val notificatieAdminRestService = NotificatieAdminRestService(
        receivedNotificationRepository = receivedNotificationRepository,
        notificationProcessor = notificationProcessor,
        policyService = policyService
    )

    given("a beheerder and a notification whose indexing handler failed for good") {
        val changeEvent = createChangeEvent()
        val failedNotification = ReceivedNotification(
            id = 42,
            changeEvent = changeEvent,
            form = NotificationForm.KLASSIEK,
            status = ReceivedNotificationStatus.MISLUKT,
            attempts = 10,
            receivedAt = ZonedDateTime.parse("2026-12-12T10:00:00Z"),
            lastAttemptAt = ZonedDateTime.parse("2026-12-12T14:30:00Z"),
            handlers = listOf(
                HandlerState(ChangeEventHandlerName.SCREEN_EVENTS, HandlerStatus.GESLAAGD, 1),
                HandlerState(
                    name = ChangeEventHandlerName.INDEXING,
                    status = HandlerStatus.MISLUKT,
                    attempts = 10,
                    lastError = "fakeExceptionClass"
                )
            )
        )
        every { policyService.readOverigeRechten() } returns createOverigeRechten(beheren = true)
        every { receivedNotificationRepository.listFailed(offset = 50, limit = 25) } returns listOf(
            FailedNotification.Readable(failedNotification)
        )
        every { receivedNotificationRepository.countFailed() } returns 51

        `when`("the third page of failed notifications is listed") {
            val result = notificatieAdminRestService.listFailed(RestMisluktNotificatieListParameters(page = 2, rows = 25))

            then("it holds the notification with only its failed handler, and the total number of failed ones") {
                result.resultCount shouldBe 51
                with(result.results.single()) {
                    id shouldBe 42
                    vorm shouldBe "KLASSIEK"
                    resourceUrl shouldBe changeEvent.resourceUrl
                    pogingen shouldBe 10
                    laatstePoging shouldBe ZonedDateTime.parse("2026-12-12T14:30:00Z")
                    mislukteHandlers shouldBe listOf(
                        RestMisluktNotificatieHandler(
                            naam = "indexing",
                            status = "MISLUKT",
                            pogingen = 10,
                            laatsteFout = "fakeExceptionClass"
                        )
                    )
                    isLeesbaar shouldBe true
                }
            }
        }
    }

    given("a beheerder and a notification that failed for good, whose row holds a handler code that ZAC no longer knows") {
        every { policyService.readOverigeRechten() } returns createOverigeRechten(beheren = true)
        every { receivedNotificationRepository.listFailed(offset = 0, limit = 25) } returns listOf(
            FailedNotification.Unreadable(
                id = 45,
                form = "KLASSIEK",
                channel = "ZAKEN",
                resource = "ZAAK",
                action = "UPDATE",
                mainResourceUrl = "https://example.com/zaken/fakeZaak",
                resourceUrl = "https://example.com/zaken/fakeZaak",
                creationDateTime = ZonedDateTime.parse("2026-12-12T10:00:00Z"),
                receivedAt = ZonedDateTime.parse("2026-12-12T10:00:01Z"),
                lastAttemptAt = ZonedDateTime.parse("2026-12-12T10:00:02Z"),
                attempts = 1,
                handlers = listOf(
                    FailedNotification.StoredHandler(
                        code = "fakeRemovedHandler",
                        status = "TE_VERWERKEN",
                        attempts = 0,
                        lastError = null
                    ),
                    FailedNotification.StoredHandler(
                        code = "indexing",
                        status = "GESLAAGD",
                        attempts = 1,
                        lastError = null
                    )
                )
            )
        )
        every { receivedNotificationRepository.countFailed() } returns 1

        `when`("the failed notifications are listed") {
            val result = notificatieAdminRestService.listFailed(RestMisluktNotificatieListParameters())

            then("it is listed as not readable, with its values as stored and every stored handler with its status") {
                with(result.results.single()) {
                    id shouldBe 45
                    isLeesbaar shouldBe false
                    kanaal shouldBe "ZAKEN"
                    pogingen shouldBe 1
                    laatstePoging shouldBe ZonedDateTime.parse("2026-12-12T10:00:02Z")
                    mislukteHandlers shouldBe listOf(
                        RestMisluktNotificatieHandler(
                            naam = "fakeRemovedHandler",
                            status = "TE_VERWERKEN",
                            pogingen = 0,
                            laatsteFout = null
                        ),
                        RestMisluktNotificatieHandler(
                            naam = "indexing",
                            status = "GESLAAGD",
                            pogingen = 1,
                            laatsteFout = null
                        )
                    )
                }
            }
        }
    }

    given("a user without the right to beheren") {
        every { policyService.readOverigeRechten() } returns createOverigeRechten(beheren = false)

        `when`("the failed notifications are listed") {
            val exception = shouldThrow<PolicyException> {
                notificatieAdminRestService.listFailed(RestMisluktNotificatieListParameters())
            }

            then("it is refused without a message and nothing is read") {
                exception.message shouldBe null
                verify(exactly = 0) { receivedNotificationRepository.listFailed(any(), any()) }
            }
        }

        `when`("a failed notification is handled again") {
            val exception = shouldThrow<PolicyException> { notificatieAdminRestService.handleFailedAgain(42) }

            then("it is refused without a message and nothing is changed") {
                exception.message shouldBe null
                verify(exactly = 0) { receivedNotificationRepository.scheduleFailedAgain(any()) }
            }
        }

        `when`("all failed notifications are handled again") {
            val exception = shouldThrow<PolicyException> { notificatieAdminRestService.handleAllFailedAgain() }

            then("it is refused without a message and nothing is changed") {
                exception.message shouldBe null
                verify(exactly = 0) { receivedNotificationRepository.scheduleAllFailedAgain() }
            }
        }
    }

    given("a beheerder and a notification that failed for good") {
        every { policyService.readOverigeRechten() } returns createOverigeRechten(beheren = true)
        every { receivedNotificationRepository.scheduleFailedAgain(42) } returns ScheduleAgainOutcome.SCHEDULED_AGAIN
        every { notificationProcessor.wakeUp() } just runs

        `when`("it is handled again") {
            val response = notificatieAdminRestService.handleFailedAgain(42)

            then("it is scheduled again, the worker is woken up and the answer is 204") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                verify(exactly = 1) { notificationProcessor.wakeUp() }
            }
        }
    }

    given("a beheerder and the id of a notification that does not exist") {
        every { policyService.readOverigeRechten() } returns createOverigeRechten(beheren = true)
        every { receivedNotificationRepository.scheduleFailedAgain(43) } returns ScheduleAgainOutcome.NOT_FOUND

        `when`("it is handled again") {
            val response = notificatieAdminRestService.handleFailedAgain(43)

            then("the answer is 404") {
                response.status shouldBe Response.Status.NOT_FOUND.statusCode
            }
        }
    }

    given("a beheerder and a notification that did not fail") {
        every { policyService.readOverigeRechten() } returns createOverigeRechten(beheren = true)
        every { receivedNotificationRepository.scheduleFailedAgain(44) } returns ScheduleAgainOutcome.NOT_FAILED

        `when`("it is handled again") {
            val response = notificatieAdminRestService.handleFailedAgain(44)

            then("the answer is 409, because it is handled already or will be") {
                response.status shouldBe Response.Status.CONFLICT.statusCode
            }
        }
    }

    given("a beheerder and a notification that failed for good and that ZAC cannot read") {
        every { policyService.readOverigeRechten() } returns createOverigeRechten(beheren = true)
        every { receivedNotificationRepository.scheduleFailedAgain(45) } returns ScheduleAgainOutcome.UNREADABLE

        `when`("it is handled again") {
            val response = notificatieAdminRestService.handleFailedAgain(45)

            then("the answer is 409, because handling it again would fail at once") {
                response.status shouldBe Response.Status.CONFLICT.statusCode
            }
        }
    }

    given("a beheerder and three notifications that failed for good") {
        every { policyService.readOverigeRechten() } returns createOverigeRechten(beheren = true)
        every { receivedNotificationRepository.scheduleAllFailedAgain() } returns 3
        every { notificationProcessor.wakeUp() } just runs

        `when`("all failed notifications are handled again") {
            val result = notificatieAdminRestService.handleAllFailedAgain()

            then("the answer holds their number and the worker is woken up") {
                result.aantal shouldBe 3
                verify(exactly = 1) { notificationProcessor.wakeUp() }
            }
        }
    }

    given("a beheerder and no failed notifications") {
        every { policyService.readOverigeRechten() } returns createOverigeRechten(beheren = true)
        every { receivedNotificationRepository.scheduleAllFailedAgain() } returns 0

        `when`("all failed notifications are handled again") {
            val result = notificatieAdminRestService.handleAllFailedAgain()

            then("the answer is 0 and the worker is not woken up") {
                result.aantal shouldBe 0
                verify(exactly = 0) { notificationProcessor.wakeUp() }
            }
        }
    }
})
