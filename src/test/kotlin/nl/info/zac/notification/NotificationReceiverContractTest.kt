/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.json.Json
import jakarta.json.JsonObject
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.Response
import nl.info.zac.notification.handler.ChangeEventHandlers
import nl.info.zac.notification.inbox.InMemoryReceivedNotificationRepository
import nl.info.zac.notification.inbox.NotificationProcessor
import nl.info.zac.notification.inbox.ReceivedNotificationRepository
import nl.info.zac.notification.intake.PROBLEM_JSON
import nl.info.zac.notification.intake.createCloudEventReader
import java.io.StringReader
import java.util.UUID

class NotificationReceiverContractTest : BehaviorSpec({
    val zaakUuid = UUID.randomUUID()
    val validBody = """
        {
            "kanaal": "zaken",
            "hoofdObject": "https://example.com/zaken/api/v1/zaken/$zaakUuid",
            "resource": "zaak",
            "resourceUrl": "https://example.com/zaken/api/v1/zaken/$zaakUuid",
            "actie": "update",
            "aanmaakdatum": "2026-12-12T10:00:00.123456Z",
            "kenmerken": { "bronorganisatie": "123443210" }
        }
    """.trimIndent()

    fun headers(authorization: String? = SECRET, contentType: String? = "application/json") =
        mockk<HttpHeaders> {
            every { getHeaderString(HttpHeaders.AUTHORIZATION) } returns authorization
            every { getHeaderString(HttpHeaders.CONTENT_TYPE) } returns contentType
            every { getHeaderString("ce-specversion") } returns null
        }

    fun changeEventHandlers() = mockk<ChangeEventHandlers>(relaxed = true)

    fun receiver(
        repository: ReceivedNotificationRepository = InMemoryReceivedNotificationRepository(),
        changeEventHandlers: ChangeEventHandlers = changeEventHandlers()
    ) = NotificationReceiver(
        changeEventHandlers = changeEventHandlers,
        receivedNotificationRepository = repository,
        notificationProcessor = mockk<NotificationProcessor>(relaxed = true),
        cloudEventReader = createCloudEventReader(),
        secret = SECRET
    )

    fun Response.problem(): JsonObject = Json.createReader(StringReader(entity as String)).use { it.readObject() }

    fun Response.invalidParams() = problem().getJsonArray("invalid-params").map { it.asJsonObject() }
        .map { it.getString("name") to it.getString("code") }

    given("a valid notification") {
        val repository = InMemoryReceivedNotificationRepository()

        `when`("it is posted as application/json with a charset") {
            val response = receiver(repository).notificatieReceive(
                headers(contentType = "application/json; charset=utf-8"),
                validBody
            )

            then("it is stored and acknowledged with 204 and an empty body") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                response.entity shouldBe null
                repository.notifications.size shouldBe 1
            }
        }
    }

    given("a notification with a wrong Authorization header") {
        val repository = InMemoryReceivedNotificationRepository()

        `when`("it is posted") {
            val response = receiver(repository).notificatieReceive(headers(authorization = "fakeWrongSecret"), "{")

            then("it is refused with 403 and a Fout, without reading the body, and nothing is stored") {
                response.status shouldBe Response.Status.FORBIDDEN.statusCode
                response.mediaType.toString() shouldBe PROBLEM_JSON
                response.problem().getString("code") shouldBe "permission_denied"
                response.problem().getInt("status") shouldBe 403
                response.problem().getString("instance") shouldStartWith "urn:uuid:"
                repository.notifications.shouldBeEmpty()
            }
        }
    }

    given("a notification without an Authorization header") {
        `when`("it is posted") {
            val response = receiver().notificatieReceive(headers(authorization = null), validBody)

            then("it is refused with 403") {
                response.status shouldBe Response.Status.FORBIDDEN.statusCode
            }
        }
    }

    given("a body with a content type other than JSON") {
        `when`("it is posted as text/plain") {
            val response = receiver().notificatieReceive(headers(contentType = "text/plain"), validBody)

            then("it is refused with 415 and a Fout") {
                response.status shouldBe Response.Status.UNSUPPORTED_MEDIA_TYPE.statusCode
                response.mediaType.toString() shouldBe PROBLEM_JSON
                response.problem().getString("code") shouldBe "unsupported_media_type"
            }
        }

        `when`("it is posted without a content type") {
            val response = receiver().notificatieReceive(headers(contentType = null), validBody)

            then("it is refused with 415") {
                response.status shouldBe Response.Status.UNSUPPORTED_MEDIA_TYPE.statusCode
            }
        }
    }

    given("a body that is a JSON array instead of an object") {
        `when`("it is posted") {
            val response = receiver().notificatieReceive(headers(), "[]")

            then("it is refused with 400 and one invalid param nonFieldErrors") {
                response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                response.mediaType.toString() shouldBe PROBLEM_JSON
                response.invalidParams() shouldBe listOf("nonFieldErrors" to "parse_error")
            }
        }
    }

    given("an empty body") {
        `when`("it is posted") {
            val response = receiver().notificatieReceive(headers(), null)

            then("it is refused with 400 and one invalid param nonFieldErrors") {
                response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                response.invalidParams() shouldBe listOf("nonFieldErrors" to "parse_error")
            }
        }
    }

    given("a notification without any of its required fields") {
        val repository = InMemoryReceivedNotificationRepository()

        `when`("it is posted") {
            val response = receiver(repository).notificatieReceive(headers(), "{}")

            then("the ValidatieFout names each missing field with code required, and nothing is stored") {
                response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                response.problem().getString("code") shouldBe "invalid"
                response.problem().getInt("status") shouldBe 400
                response.invalidParams() shouldContainExactlyInAnyOrder listOf(
                    "kanaal" to "required",
                    "hoofdObject" to "required",
                    "resource" to "required",
                    "resourceUrl" to "required",
                    "actie" to "required",
                    "aanmaakdatum" to "required"
                )
                repository.notifications.shouldBeEmpty()
            }
        }
    }

    given("a notification whose fields have the wrong type or format") {
        val body = """
            {
                "kanaal": 1,
                "hoofdObject": "fakeNotAUri",
                "resource": "zaak",
                "resourceUrl": "https://example.com/zaken/api/v1/zaken/$zaakUuid",
                "actie": "",
                "aanmaakdatum": "2026-12-12T10:00:00",
                "kenmerken": { "fakeKenmerk": 1 }
            }
        """.trimIndent()

        `when`("it is posted") {
            val response = receiver().notificatieReceive(headers(), body)

            then("the ValidatieFout names each invalid field with code invalid") {
                response.status shouldBe Response.Status.BAD_REQUEST.statusCode
                response.invalidParams() shouldContainExactlyInAnyOrder listOf(
                    "kanaal" to "invalid",
                    "hoofdObject" to "invalid",
                    "actie" to "invalid",
                    "aanmaakdatum" to "invalid",
                    "kenmerken" to "invalid"
                )
            }

            and("the problem holds none of the content of the notification") {
                response.entity as String shouldNotContain "fakeNotAUri"
            }
        }
    }

    given("a test notification of Open Notificaties") {
        val repository = InMemoryReceivedNotificationRepository()
        val body = """
            {
                "kanaal": "test",
                "hoofdObject": "https://example.com/test",
                "resource": "test",
                "resourceUrl": "https://example.com/test",
                "actie": "test",
                "aanmaakdatum": "2026-12-12T10:00:00Z"
            }
        """.trimIndent()

        `when`("it is posted") {
            val response = receiver(repository).notificatieReceive(headers(), body)

            then("it is acknowledged with 204 and nothing is stored") {
                response.status shouldBe Response.Status.NO_CONTENT.statusCode
                repository.notifications.shouldBeEmpty()
            }
        }
    }

    given("a valid notification while the database is not available") {
        val repository = mockk<ReceivedNotificationRepository> {
            every { store(any(), any(), any()) } throws IllegalStateException("fakeDatabaseDown")
        }
        val changeEventHandlers = changeEventHandlers()

        `when`("it is posted") {
            val response = receiver(repository, changeEventHandlers).notificatieReceive(headers(), validBody)

            then("it is answered with 500 and a Fout without the exception message, so that it is delivered again") {
                response.status shouldBe Response.Status.INTERNAL_SERVER_ERROR.statusCode
                response.mediaType.toString() shouldBe PROBLEM_JSON
                response.problem().getString("code") shouldBe "error"
                response.entity as String shouldNotContain "fakeDatabaseDown"
                verify(exactly = 1) { repository.store(any(), any(), any()) }
            }
        }
    }
})
