/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.Response
import nl.info.zac.notification.handler.ChangeEventHandler
import nl.info.zac.notification.handler.ChangeEventHandlers
import nl.info.zac.notification.inbox.InMemoryReceivedNotificationRepository
import nl.info.zac.notification.inbox.NotificationForm
import nl.info.zac.notification.inbox.NotificationProcessor
import nl.info.zac.notification.inbox.ReceivedNotificationStatus
import nl.info.zac.notification.intake.ZGW_API_BASE_URL
import nl.info.zac.notification.intake.createCloudEventReader
import java.util.UUID

private const val SECRET = "fakeSecret"

class NotificationReceiverTwinTest : BehaviorSpec({
    fun classicHeaders() = mockk<HttpHeaders> {
        every { getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET
        every { getHeaderString(HttpHeaders.CONTENT_TYPE) } returns "application/json"
        every { getHeaderString("ce-specversion") } returns null
    }
    fun cloudEventHeaders() = mockk<HttpHeaders> {
        every { getHeaderString(HttpHeaders.AUTHORIZATION) } returns SECRET
        every { getHeaderString(HttpHeaders.CONTENT_TYPE) } returns "application/cloudevents+json"
    }

    fun receiver(repository: InMemoryReceivedNotificationRepository): NotificationReceiver {
        val handler = mockk<ChangeEventHandler>(relaxed = true)
        val changeEventHandlers = mockk<ChangeEventHandlers> {
            every { applyingTo(any()) } returns listOf(handler)
        }
        return NotificationReceiver(
            changeEventHandlers = changeEventHandlers,
            receivedNotificationRepository = repository,
            notificationProcessor = mockk<NotificationProcessor>(relaxed = true),
            cloudEventReader = createCloudEventReader(),
            secret = SECRET
        )
    }

    fun zaakUrl(zaakUuid: UUID) = "${ZGW_API_BASE_URL}zaken/api/v1/zaken/$zaakUuid"

    fun classicZaakUpdate(zaakUuid: UUID, aanmaakdatum: String) = """
        {
            "kanaal": "zaken",
            "hoofdObject": "${zaakUrl(zaakUuid)}",
            "resource": "zaak",
            "resourceUrl": "${zaakUrl(zaakUuid)}",
            "actie": "update",
            "aanmaakdatum": "$aanmaakdatum"
        }
    """.trimIndent()

    fun cloudEventZaakUpdate(zaakUuid: UUID, id: String, time: String) = """
        {
            "specversion": "1.0",
            "id": "$id",
            "source": "urn:nld:oin:00000000000000000000:systeem:fakeOpenNotificaties",
            "type": "nl.overheid.zaken.zaak.update",
            "subject": "$zaakUuid",
            "time": "$time",
            "data": { "hoofdObject": "${zaakUrl(zaakUuid)}" }
        }
    """.trimIndent()

    fun InMemoryReceivedNotificationRepository.statusPerForm() =
        notifications.map { it.form to it.status }

    given("a classic notification of a zaak update and later its CloudEvent twin") {
        val repository = InMemoryReceivedNotificationRepository()
        val zaakUuid = UUID.randomUUID()

        `when`("both are received") {
            val classicResponse = receiver(repository).notificatieReceive(
                classicHeaders(),
                classicZaakUpdate(zaakUuid, "2026-12-12T10:00:00.123456Z")
            )
            val cloudEventResponse = receiver(repository).notificatieReceive(
                cloudEventHeaders(),
                cloudEventZaakUpdate(zaakUuid, "fakeEventId", "2026-12-12T10:00:00Z")
            )

            then("both are acknowledged, the classic notification is handled and the CloudEvent is its twin") {
                classicResponse.status shouldBe Response.Status.NO_CONTENT.statusCode
                cloudEventResponse.status shouldBe Response.Status.NO_CONTENT.statusCode
                repository.statusPerForm() shouldBe listOf(
                    NotificationForm.KLASSIEK to ReceivedNotificationStatus.TE_VERWERKEN,
                    NotificationForm.CLOUDEVENT to ReceivedNotificationStatus.TWEELING
                )
                repository.twinOf(2) shouldBe 1
                repository.notifications[1].handlers shouldBe emptyList()
            }
        }
    }

    given("a CloudEvent of a zaak update and later its classic twin") {
        val repository = InMemoryReceivedNotificationRepository()
        val zaakUuid = UUID.randomUUID()

        `when`("both are received") {
            receiver(repository).notificatieReceive(
                cloudEventHeaders(),
                cloudEventZaakUpdate(zaakUuid, "fakeEventId", "2026-12-12T10:00:00Z")
            )
            receiver(repository).notificatieReceive(
                classicHeaders(),
                classicZaakUpdate(zaakUuid, "2026-12-12T11:00:00.999+01:00")
            )

            then("the CloudEvent is handled and the classic notification is its twin") {
                repository.statusPerForm() shouldBe listOf(
                    NotificationForm.CLOUDEVENT to ReceivedNotificationStatus.TE_VERWERKEN,
                    NotificationForm.KLASSIEK to ReceivedNotificationStatus.TWEELING
                )
            }
        }
    }

    given("two updates of a zaak in the same second, each as a classic notification and as a CloudEvent") {
        val repository = InMemoryReceivedNotificationRepository()
        val zaakUuid = UUID.randomUUID()

        `when`("all four are received") {
            receiver(repository).notificatieReceive(classicHeaders(), classicZaakUpdate(zaakUuid, "2026-12-12T10:00:00.100Z"))
            receiver(repository).notificatieReceive(classicHeaders(), classicZaakUpdate(zaakUuid, "2026-12-12T10:00:00.700Z"))
            receiver(repository).notificatieReceive(
                cloudEventHeaders(),
                cloudEventZaakUpdate(zaakUuid, "fakeFirstEventId", "2026-12-12T10:00:00Z")
            )
            receiver(repository).notificatieReceive(
                cloudEventHeaders(),
                cloudEventZaakUpdate(zaakUuid, "fakeSecondEventId", "2026-12-12T10:00:00Z")
            )

            then("two are handled, one for each change, and the other two are their twins") {
                repository.statusPerForm() shouldContainExactlyInAnyOrder listOf(
                    NotificationForm.KLASSIEK to ReceivedNotificationStatus.TE_VERWERKEN,
                    NotificationForm.KLASSIEK to ReceivedNotificationStatus.TE_VERWERKEN,
                    NotificationForm.CLOUDEVENT to ReceivedNotificationStatus.TWEELING,
                    NotificationForm.CLOUDEVENT to ReceivedNotificationStatus.TWEELING
                )
                listOf(repository.twinOf(3), repository.twinOf(4)) shouldContainExactlyInAnyOrder listOf(1L, 2L)
            }
        }
    }

    given("a CloudEvent that ZAC recognised as a twin") {
        val repository = InMemoryReceivedNotificationRepository()
        val zaakUuid = UUID.randomUUID()
        val cloudEvent = cloudEventZaakUpdate(zaakUuid, "fakeEventId", "2026-12-12T10:00:00Z")
        receiver(repository).notificatieReceive(classicHeaders(), classicZaakUpdate(zaakUuid, "2026-12-12T10:00:00Z"))
        receiver(repository).notificatieReceive(cloudEventHeaders(), cloudEvent)

        `when`("Open Notificaties delivers it again") {
            val response = receiver(repository).notificatieReceive(cloudEventHeaders(), cloudEvent)

            then("it is acknowledged and nothing new is stored") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                repository.notifications.size shouldBe 2
            }
        }
    }

    given("a classic notification and a CloudEvent of the same kind of change of two zaken in the same second") {
        val repository = InMemoryReceivedNotificationRepository()

        `when`("both are received") {
            receiver(repository).notificatieReceive(
                classicHeaders(),
                classicZaakUpdate(UUID.randomUUID(), "2026-12-12T10:00:00Z")
            )
            receiver(repository).notificatieReceive(
                cloudEventHeaders(),
                cloudEventZaakUpdate(UUID.randomUUID(), "fakeEventId", "2026-12-12T10:00:00Z")
            )

            then("both are handled") {
                repository.statusPerForm() shouldBe listOf(
                    NotificationForm.KLASSIEK to ReceivedNotificationStatus.TE_VERWERKEN,
                    NotificationForm.CLOUDEVENT to ReceivedNotificationStatus.TE_VERWERKEN
                )
            }
        }
    }
})
