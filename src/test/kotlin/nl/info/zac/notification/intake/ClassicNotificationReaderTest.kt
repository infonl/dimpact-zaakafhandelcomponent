/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import jakarta.json.Json
import jakarta.json.JsonObject
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createNotificatie
import nl.info.zac.notification.inbox.deliveryIdentity
import java.io.StringReader
import java.net.URI
import java.time.ZonedDateTime
import java.util.UUID

class ClassicNotificationReaderTest : BehaviorSpec({
    val zaakUrl = "https://example.com/zaken/api/v1/zaken/${UUID.randomUUID()}"

    fun json(body: String): JsonObject = Json.createReader(StringReader(body)).use { it.readObject() }

    fun zaakNotificationBody(
        kanaal: String = "\"zaken\"",
        resource: String = "\"zaak\"",
        actie: String = "\"update\"",
        aanmaakdatum: String = "\"2026-12-12T10:00:00.123456Z\"",
        kenmerken: String = "{ \"bronorganisatie\": \"123443210\" }"
    ) = """
        {
            "kanaal": $kanaal,
            "hoofdObject": "$zaakUrl",
            "resource": $resource,
            "resourceUrl": "$zaakUrl",
            "actie": $actie,
            "aanmaakdatum": $aanmaakdatum,
            "kenmerken": $kenmerken
        }
    """.trimIndent()

    fun NotificationReadResult.invalidParamNamesAndCodes() =
        (this as NotificationReadResult.Invalid).invalidParams.map { it.name to it.code.code }

    given("a valid zaak update notification") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(json(zaakNotificationBody()))

            then("it gives the change event, and the identity of a classic notification with the same fields") {
                val expectedNotification = createNotificatie(
                    channel = Channel.ZAKEN,
                    resource = Resource.ZAAK,
                    action = Action.UPDATE,
                    resourceUrl = URI(zaakUrl),
                    creationDateTime = ZonedDateTime.parse("2026-12-12T10:00:00.123456Z"),
                    properties = mutableMapOf("bronorganisatie" to "123443210")
                )
                readResult shouldBe NotificationReadResult.Valid(
                    identity = expectedNotification.deliveryIdentity(),
                    changeEvent = expectedNotification.toChangeEvent()
                )
            }
        }
    }

    given("a zaak notification with actie partial_update") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(json(zaakNotificationBody(actie = "\"partial_update\"")))

            then("it is an update of the zaak") {
                readResult.shouldBeInstanceOf<NotificationReadResult.Valid>().changeEvent.action shouldBe Action.UPDATE
            }
        }
    }

    given("a zaak notification whose aanmaakdatum has no fraction digits") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(
                json(zaakNotificationBody(aanmaakdatum = "\"2026-12-12T10:00:00Z\""))
            )

            then("it is valid, because any ISO 8601 date-time with an offset is accepted") {
                readResult.shouldBeInstanceOf<NotificationReadResult.Valid>()
                    .changeEvent.creationDateTime.toInstant().toString() shouldBe "2026-12-12T10:00:00Z"
            }
        }
    }

    given("a zaak notification whose aanmaakdatum has no offset") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(
                json(zaakNotificationBody(aanmaakdatum = "\"2026-12-12T10:00:00\""))
            )

            then("it is invalid, because a date-time without an offset names no moment in time") {
                readResult.invalidParamNamesAndCodes() shouldBe listOf("aanmaakdatum" to "invalid")
            }
        }
    }

    given("a notification without any of its required fields") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(json("{}"))

            then("each missing field is named with code required") {
                readResult.invalidParamNamesAndCodes() shouldContainExactlyInAnyOrder listOf(
                    "kanaal" to "required",
                    "hoofdObject" to "required",
                    "resource" to "required",
                    "resourceUrl" to "required",
                    "actie" to "required",
                    "aanmaakdatum" to "required"
                )
            }
        }
    }

    given("a notification with a JSON null hoofdObject") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(
                json(zaakNotificationBody().replace("\"hoofdObject\": \"$zaakUrl\"", "\"hoofdObject\": null"))
            )

            then("hoofdObject is named with code required") {
                readResult.invalidParamNamesAndCodes() shouldBe listOf("hoofdObject" to "required")
            }
        }
    }

    given("a notification whose fields have the wrong type or format") {
        val body = """
            {
                "kanaal": 1,
                "hoofdObject": "fakeNotAUri",
                "resource": "zaak",
                "resourceUrl": "$zaakUrl",
                "actie": "",
                "aanmaakdatum": "2026-12-12T10:00:00",
                "kenmerken": { "fakeKenmerk": { "fakeNested": "fakeValue" } }
            }
        """.trimIndent()

        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(json(body))

            then("each invalid field is named with code invalid, and no reason holds the content of the field") {
                readResult.invalidParamNamesAndCodes() shouldContainExactlyInAnyOrder listOf(
                    "kanaal" to "invalid",
                    "hoofdObject" to "invalid",
                    "actie" to "invalid",
                    "aanmaakdatum" to "invalid",
                    "kenmerken" to "invalid"
                )
                (readResult as NotificationReadResult.Invalid).invalidParams
                    .none { it.reason.contains("fakeNotAUri") } shouldBe true
            }
        }
    }

    given("a notification whose kanaal, resource and actie are longer than the consumer OAS allows") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(
                json(
                    zaakNotificationBody(
                        kanaal = "\"${"k".repeat(51)}\"",
                        resource = "\"${"r".repeat(101)}\"",
                        actie = "\"${"a".repeat(101)}\""
                    )
                )
            )

            then("each of them is named with code invalid, so that it is refused instead of failing to be stored") {
                readResult.invalidParamNamesAndCodes() shouldContainExactlyInAnyOrder listOf(
                    "kanaal" to "invalid",
                    "resource" to "invalid",
                    "actie" to "invalid"
                )
            }
        }
    }

    given("a notification whose kanaal, resource and actie have the longest length that the consumer OAS allows") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(
                json(
                    zaakNotificationBody(
                        kanaal = "\"${"k".repeat(50)}\"",
                        resource = "\"${"r".repeat(100)}\"",
                        actie = "\"${"a".repeat(100)}\""
                    )
                )
            )

            then("it is valid, with codes that ZAC does not know") {
                readResult shouldBe NotificationReadResult.NotHandled
            }
        }
    }

    fun urlOfLength(length: Int) = "https://example.com/".let { it + "u".repeat(length - it.length) }

    given("a notification whose hoofdObject and resourceUrl are longer than 1000 characters") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(
                json(zaakNotificationBody().replace(zaakUrl, urlOfLength(1001)))
            )

            then("both are named with code invalid, so that they are refused instead of failing to be stored") {
                readResult.invalidParamNamesAndCodes() shouldContainExactlyInAnyOrder listOf(
                    "hoofdObject" to "invalid",
                    "resourceUrl" to "invalid"
                )
            }
        }
    }

    given("a notification whose hoofdObject and resourceUrl have 1000 characters") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(
                json(zaakNotificationBody().replace(zaakUrl, urlOfLength(1000)))
            )

            then("it is valid") {
                readResult.shouldBeInstanceOf<NotificationReadResult.Valid>()
            }
        }
    }

    given(
        "a notification with a NUL character in a kenmerk, an unpaired surrogate in its resourceUrl and an aanmaakdatum " +
            "in the year 999999999"
    ) {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(
                json(
                    zaakNotificationBody(
                        aanmaakdatum = "\"+999999999-12-12T10:00:00Z\"",
                        kenmerken = "{ \"fake\\u0000Kenmerk\": \"fakeValue\" }"
                    ).replace("\"resourceUrl\": \"$zaakUrl\"", "\"resourceUrl\": \"$zaakUrl\\ud800\"")
                )
            )

            then("each of them is named with code invalid, so that it is refused instead of failing to be stored") {
                readResult.invalidParamNamesAndCodes() shouldContainExactlyInAnyOrder listOf(
                    "kenmerken" to "invalid",
                    "resourceUrl" to "invalid",
                    "aanmaakdatum" to "invalid"
                )
            }
        }
    }

    given("a notification with a kenmerk value that is empty or longer than 1000 characters") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(
                json(zaakNotificationBody(kenmerken = "{ \"fakeEmpty\": \"\", \"fakeLong\": \"${"v".repeat(1001)}\" }"))
            )

            then("kenmerken is named with code invalid") {
                readResult.invalidParamNamesAndCodes() shouldBe listOf("kenmerken" to "invalid")
            }
        }
    }

    given("a notification with a kenmerk value of 1000 characters, one of which is outside the Basic Multilingual Plane") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(
                json(zaakNotificationBody(kenmerken = "{ \"fakeKenmerk\": \"${"v".repeat(999)}\uD83D\uDE00\" }"))
            )

            then("it is valid, because the maximum length counts characters and not UTF-16 code units") {
                readResult.shouldBeInstanceOf<NotificationReadResult.Valid>()
            }
        }
    }

    given("a notification with kenmerken whose values are a number and booleans") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(
                json(
                    zaakNotificationBody(
                        kenmerken = "{ \"fakeNumber\": 12.5, \"fakeTrue\": true, \"fakeFalse\": false }"
                    )
                )
            )

            then("it is valid, with each value as its JSON text, as Open Notificaties passes on what the producer sent") {
                readResult.shouldBeInstanceOf<NotificationReadResult.Valid>().changeEvent.properties shouldBe mapOf(
                    "fakeNumber" to "12.5",
                    "fakeTrue" to "true",
                    "fakeFalse" to "false"
                )
            }
        }
    }

    given("a notification of the test kanaal, with which Open Notificaties checks an abonnement") {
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

        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(json(body))

            then("it is a test notification") {
                readResult shouldBe NotificationReadResult.TestNotification
            }
        }
    }

    given("a well-formed zaakcontactmoment notification, a resource that ZAC does not know") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(json(zaakNotificationBody(resource = "\"zaakcontactmoment\"")))

            then("it has an unknown code, so that it is acknowledged and ignored") {
                readResult shouldBe NotificationReadResult.NotHandled
            }
        }
    }

    given("a well-formed notification on a kanaal that ZAC does not know") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(json(zaakNotificationBody(kanaal = "\"verzoeken\"")))

            then("it has an unknown code") {
                readResult shouldBe NotificationReadResult.NotHandled
            }
        }
    }

    given("a well-formed notification with an actie that ZAC does not know") {
        `when`("it is read") {
            val readResult = ClassicNotificationReader.read(json(zaakNotificationBody(actie = "\"archive\"")))

            then("it has an unknown code") {
                readResult shouldBe NotificationReadResult.NotHandled
            }
        }
    }
})
