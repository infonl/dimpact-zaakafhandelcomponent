/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import jakarta.json.Json
import jakarta.json.JsonObject
import jakarta.ws.rs.core.HttpHeaders
import nl.info.zac.log.LogCapture
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.inbox.DeliveryIdentity
import nl.info.zac.notification.inbox.NotificationForm
import nl.info.zac.notification.inbox.changeKey
import nl.info.zac.notification.inbox.unpairedChangeKey
import nl.info.zac.time.ZacTime
import java.io.StringReader
import java.net.URI
import java.time.ZonedDateTime
import java.util.Optional
import java.util.UUID
import java.util.logging.Level

class CloudEventReaderTest : BehaviorSpec({
    val cloudEventReader = createCloudEventReader()
    val zaakUuid = UUID.randomUUID()
    val zaakUrl = "${ZGW_API_BASE_URL}zaken/api/v1/zaken/$zaakUuid"

    fun json(text: String): JsonObject = Json.createReader(StringReader(text)).use { it.readObject() }

    fun event(type: String, subject: String, data: String = """{ "hoofdObject": "$zaakUrl" }""", extra: String = "") =
        json(
            """
            {
                "specversion": "1.0",
                "id": "fakeEventId",
                "source": "urn:nld:oin:00000000000000000000:systeem:fakeOpenZaak",
                "type": "$type",
                "subject": "$subject",
                "time": "2026-12-12T10:00:00Z",
                $extra
                "datacontenttype": "application/json",
                "data": $data
            }
            """.trimIndent()
        )

    fun NotificationReadResult.changeEvent() = this.shouldBeInstanceOf<NotificationReadResult.Valid>().changeEvent

    context("the resource URL of each resource type is derived from the subject") {
        val resourceUuid = UUID.randomUUID()
        withData(
            nameFn = { "${it.first} gives ${it.second}" },
            "nl.overheid.zaken.zaak.update" to "${ZGW_API_BASE_URL}zaken/api/v1/zaken/$resourceUuid",
            "nl.overheid.zaken.status.create" to "${ZGW_API_BASE_URL}zaken/api/v1/statussen/$resourceUuid",
            "nl.overheid.zaken.rol.create" to "${ZGW_API_BASE_URL}zaken/api/v1/rollen/$resourceUuid",
            "nl.overheid.zaken.resultaat.create" to "${ZGW_API_BASE_URL}zaken/api/v1/resultaten/$resourceUuid",
            "nl.overheid.zaken.zaakobject.create" to "${ZGW_API_BASE_URL}zaken/api/v1/zaakobjecten/$resourceUuid",
            "nl.overheid.zaken.zaakinformatieobject.create" to
                "${ZGW_API_BASE_URL}zaken/api/v1/zaakinformatieobjecten/$resourceUuid",
            "nl.overheid.zaken.klantcontact.create" to "${ZGW_API_BASE_URL}zaken/api/v1/klantcontacten/$resourceUuid",
            "nl.overheid.zaken.zaakeigenschap.create" to "$zaakUrl/zaakeigenschappen/$resourceUuid",
            "nl.overheid.zaken.zaakbesluit.create" to "$zaakUrl/besluiten/$resourceUuid",
            "nl.overheid.documenten.enkelvoudiginformatieobject.create" to
                "${ZGW_API_BASE_URL}documenten/api/v1/enkelvoudiginformatieobjecten/$resourceUuid",
            "nl.overheid.documenten.gebruiksrechten.create" to
                "${ZGW_API_BASE_URL}documenten/api/v1/gebruiksrechten/$resourceUuid",
            "nl.overheid.besluiten.besluit.create" to "${ZGW_API_BASE_URL}besluiten/api/v1/besluiten/$resourceUuid",
            "nl.overheid.besluiten.besluitinformatieobject.create" to
                "${ZGW_API_BASE_URL}besluiten/api/v1/besluitinformatieobjecten/$resourceUuid",
            "nl.overheid.zaaktypen.zaaktype.update" to "${ZGW_API_BASE_URL}catalogi/api/v1/zaaktypen/$resourceUuid",
            "nl.overheid.besluittypen.besluittype.update" to
                "${ZGW_API_BASE_URL}catalogi/api/v1/besluittypen/$resourceUuid",
            "nl.overheid.informatieobjecttypen.informatieobjecttype.update" to
                "${ZGW_API_BASE_URL}catalogi/api/v1/informatieobjecttypen/$resourceUuid",
            "nl.overheid.objecten.object.create" to "$OBJECTS_API_BASE_URL/api/v2/objects/$resourceUuid"
        ) { (type, expectedResourceUrl) ->
            cloudEventReader.readStructured(event(type, resourceUuid.toString()))
                .changeEvent().resourceUrl shouldBe URI(expectedResourceUrl)
        }
    }

    given("a structured CloudEvent of a status that Open Notificaties sends") {
        val statusUuid = UUID.randomUUID()
        val cloudEvent = event(
            type = "nl.overheid.zaken.status.create",
            subject = statusUuid.toString(),
            data = """{ "hoofdObject": "$zaakUrl", "bronorganisatie": "123443210", "vertrouwelijkheidaanduiding": "openbaar" }"""
        )

        `when`("it is read") {
            val result = cloudEventReader.readStructured(cloudEvent)

            then("it is the change event of that status of that zaak, identified by source and id") {
                result.shouldBeInstanceOf<NotificationReadResult.Valid>()
                result.identity shouldBe DeliveryIdentity(
                    source = "urn:nld:oin:00000000000000000000:systeem:fakeOpenZaak",
                    messageId = "fakeEventId",
                    form = NotificationForm.CLOUDEVENT
                )
                with(result.changeEvent) {
                    channel shouldBe Channel.ZAKEN
                    resource shouldBe Resource.STATUS
                    action shouldBe Action.CREATE
                    mainResourceUrl shouldBe URI(zaakUrl)
                    resourceUrl shouldBe URI("${ZGW_API_BASE_URL}zaken/api/v1/statussen/$statusUuid")
                    creationDateTime.toInstant() shouldBe ZonedDateTime.parse("2026-12-12T10:00:00Z").toInstant()
                    properties shouldBe mapOf("bronorganisatie" to "123443210", "vertrouwelijkheidaanduiding" to "openbaar")
                }
            }
        }
    }

    given("a CloudEvent with a dataref") {
        val cloudEvent = event(
            type = "nl.overheid.zaken.status.create",
            subject = UUID.randomUUID().toString(),
            extra = """"dataref": "https://fakeopenzaak.example.com/statussen/fakeStatus","""
        )

        `when`("it is read") {
            then("the dataref is the resource URL instead of a URL derived from the subject") {
                cloudEventReader.readStructured(cloudEvent).changeEvent().resourceUrl shouldBe
                    URI("https://fakeopenzaak.example.com/statussen/fakeStatus")
            }
        }
    }

    given("a CloudEvent whose data has a resourceUrl") {
        val cloudEvent = event(
            type = "nl.overheid.zaken.status.create",
            subject = UUID.randomUUID().toString(),
            data = """{ "hoofdObject": "$zaakUrl", "resourceUrl": "https://fakeproducer.example.com/fakeStatus" }"""
        )

        `when`("it is read") {
            then("data.resourceUrl is the resource URL, and it is not a kenmerk") {
                val changeEvent = cloudEventReader.readStructured(cloudEvent).changeEvent()
                changeEvent.resourceUrl shouldBe URI("https://fakeproducer.example.com/fakeStatus")
                changeEvent.properties shouldBe emptyMap()
            }
        }
    }

    given("a CloudEvent of a zaak without hoofdObject") {
        val cloudEvent = event(type = "nl.overheid.zaken.zaak.update", subject = zaakUuid.toString(), data = "{}")

        `when`("it is read") {
            then("the zaak itself is the main resource") {
                cloudEventReader.readStructured(cloudEvent).changeEvent().mainResourceUrl shouldBe URI(zaakUrl)
            }
        }
    }

    given("a CloudEvent of a status without hoofdObject") {
        val cloudEvent = event(type = "nl.overheid.zaken.status.create", subject = UUID.randomUUID().toString(), data = "{}")

        `when`("it is read") {
            val result = cloudEventReader.readStructured(cloudEvent)

            then("it is invalid, because the zaak of the status is not known") {
                result.shouldBeInstanceOf<NotificationReadResult.Invalid>()
                    .invalidParams.map { it.name to it.code } shouldBe listOf("data.hoofdObject" to InvalidParamCode.REQUIRED)
            }
        }
    }

    given("a CloudEvent of an applicatie, a resource whose URL ZAC cannot derive from the subject") {
        val cloudEvent = event(
            type = "nl.overheid.autorisaties.applicatie.create",
            subject = UUID.randomUUID().toString(),
            data = "{}"
        )

        `when`("it is read") {
            val records = LogCapture(CloudEventReader::class).use { logCapture ->
                cloudEventReader.readStructured(cloudEvent).also { result ->
                    result shouldBe NotificationReadResult.NotHandled
                }
                logCapture.records
            }

            then("it is not handled, and a warning names its type, as for a classic notification that ZAC cannot handle") {
                with(records.single { it.fields["event"] == "CloudEventWithoutResourceUrlIgnored" }) {
                    level shouldBe Level.WARNING
                    fields["type"] shouldBe "nl.overheid.autorisaties.applicatie.create"
                }
            }
        }
    }

    given("a CloudEvent of an object, while no Objects API is configured") {
        val cloudEventReaderWithoutObjectsApi = CloudEventReader(
            zgwApiBaseUrl = ZGW_API_BASE_URL,
            objectsApiBaseUrl = Optional.empty()
        )
        val cloudEvent = event(type = "nl.overheid.objecten.object.create", subject = UUID.randomUUID().toString(), data = "{}")

        `when`("it is read") {
            val result = cloudEventReaderWithoutObjectsApi.readStructured(cloudEvent)

            then("it is not handled, because its resource URL cannot be derived") {
                result shouldBe NotificationReadResult.NotHandled
            }
        }
    }

    given("a CloudEvent of an object with a subject that cannot be part of a URL, while no Objects API is configured") {
        val cloudEventReaderWithoutObjectsApi = CloudEventReader(
            zgwApiBaseUrl = ZGW_API_BASE_URL,
            objectsApiBaseUrl = Optional.empty()
        )
        val cloudEvent = event(type = "nl.overheid.objecten.object.create", subject = "fake subject", data = "{}")

        `when`("it is read") {
            val result = cloudEventReaderWithoutObjectsApi.readStructured(cloudEvent)

            then("it is not handled, because ZAC derives no resource URL from the subject at all") {
                result shouldBe NotificationReadResult.NotHandled
            }
        }
    }

    fun urlOfLength(length: Int) = "https://example.com/".let { it + "u".repeat(length - it.length) }

    fun eventWithAttributesOfLength(length: Int) = json(
        event(
            type = "nl.overheid.zaken.status.create",
            subject = UUID.randomUUID().toString(),
            data = """{ "hoofdObject": "${urlOfLength(length)}", "resourceUrl": "${urlOfLength(length)}" }""",
            extra = """"dataref": "${urlOfLength(length)}","""
        ).toString()
            .replace("\"fakeEventId\"", "\"${"i".repeat(length)}\"")
            .replace("\"urn:nld:oin:00000000000000000000:systeem:fakeOpenZaak\"", "\"${"s".repeat(length)}\"")
    )

    given("a CloudEvent whose id, source, dataref, data.hoofdObject and data.resourceUrl are longer than 1000 characters") {
        `when`("it is read") {
            val result = cloudEventReader.readStructured(eventWithAttributesOfLength(1001))

            then("each of them is named with code invalid, so that it is refused instead of failing to be stored") {
                result.shouldBeInstanceOf<NotificationReadResult.Invalid>()
                    .invalidParams.map { it.name to it.code } shouldContainExactlyInAnyOrder listOf(
                        "id" to InvalidParamCode.INVALID,
                        "source" to InvalidParamCode.INVALID,
                        "dataref" to InvalidParamCode.INVALID,
                        "data.hoofdObject" to InvalidParamCode.INVALID,
                        "data.resourceUrl" to InvalidParamCode.INVALID
                    )
            }
        }
    }

    given("a CloudEvent whose id, source, dataref, data.hoofdObject and data.resourceUrl have 1000 characters") {
        `when`("it is read") {
            val result = cloudEventReader.readStructured(eventWithAttributesOfLength(1000))

            then("it is valid") {
                result.shouldBeInstanceOf<NotificationReadResult.Valid>()
            }
        }
    }

    given("a CloudEvent whose subject gives a resource URL that is longer than 1000 characters") {
        val longestSubject = "s".repeat(1000 - "${ZGW_API_BASE_URL}zaken/api/v1/statussen/".length)

        `when`("it is read with a subject one character longer than the longest that fits") {
            val result = cloudEventReader.readStructured(event("nl.overheid.zaken.status.create", "${longestSubject}s"))

            then("the subject is named with code invalid") {
                result.shouldBeInstanceOf<NotificationReadResult.Invalid>()
                    .invalidParams.map { it.name to it.code } shouldBe listOf("subject" to InvalidParamCode.INVALID)
            }
        }

        `when`("it is read with the longest subject that fits") {
            val result = cloudEventReader.readStructured(event("nl.overheid.zaken.status.create", longestSubject))

            then("it is valid, with a resource URL of 1000 characters") {
                result.changeEvent().resourceUrl.toString().length shouldBe 1000
            }
        }

        `when`("it is read with a subject of as many characters outside the Basic Multilingual Plane") {
            val subject = TWO_CODE_UNIT_CHARACTER.repeat(longestSubject.length)
            val result = cloudEventReader.readStructured(event("nl.overheid.zaken.status.create", subject))

            then("it is valid, because the length of the resource URL counts characters, not UTF-16 code units") {
                result.changeEvent().resourceUrl.toString().let { it.codePointCount(0, it.length) } shouldBe 1000
            }
        }
    }

    given("a CloudEvent whose data has a number, a boolean and an object") {
        val cloudEvent = event(
            type = "nl.overheid.zaken.zaak.update",
            subject = zaakUuid.toString(),
            data = """{ "hoofdObject": "$zaakUrl", "bronorganisatie": 123443210, "fakeFlag": true, "fakeObject": {} }"""
        )

        `when`("it is read") {
            val changeEvent = cloudEventReader.readStructured(cloudEvent).changeEvent()

            then("the number and the boolean are kenmerken as their JSON text, and the object is left out") {
                changeEvent.properties shouldBe mapOf("bronorganisatie" to "123443210", "fakeFlag" to "true")
            }
        }
    }

    given("a CloudEvent whose data has kenmerken that are empty or longer than 1000 characters") {
        val cloudEvent = event(
            type = "nl.overheid.zaken.zaak.update",
            subject = zaakUuid.toString(),
            data = """{ "hoofdObject": "$zaakUrl", "fakeEmpty": "", "fakeLong": "${"k".repeat(1001)}" }"""
        )

        `when`("it is read") {
            val result = cloudEventReader.readStructured(cloudEvent)

            then("each of those fields is named with code invalid, as for a classic notification") {
                result.shouldBeInstanceOf<NotificationReadResult.Invalid>()
                    .invalidParams.map { it.name to it.code } shouldContainExactlyInAnyOrder listOf(
                    "data.fakeEmpty" to InvalidParamCode.INVALID,
                    "data.fakeLong" to InvalidParamCode.INVALID
                )
            }
        }
    }

    given("a CloudEvent whose data has a kenmerk of 1000 characters") {
        val cloudEvent = event(
            type = "nl.overheid.zaken.zaak.update",
            subject = zaakUuid.toString(),
            data = """{ "hoofdObject": "$zaakUrl", "fakeLongest": "${"k".repeat(1000)}" }"""
        )

        `when`("it is read") {
            val changeEvent = cloudEventReader.readStructured(cloudEvent).changeEvent()

            then("the kenmerk is kept") {
                changeEvent.properties["fakeLongest"]?.length shouldBe 1000
            }
        }
    }

    given("a CloudEvent whose data has a kenmerk of 1000 characters outside the Basic Multilingual Plane") {
        val longestKenmerk = TWO_CODE_UNIT_CHARACTER.repeat(1000)
        val cloudEvent = event(
            type = "nl.overheid.zaken.zaak.update",
            subject = zaakUuid.toString(),
            data = """{ "hoofdObject": "$zaakUrl", "fakeLongest": "$longestKenmerk" }"""
        )

        `when`("it is read") {
            val changeEvent = cloudEventReader.readStructured(cloudEvent).changeEvent()

            then("the kenmerk is kept, because its length counts characters, as for a classic notification") {
                changeEvent.properties["fakeLongest"] shouldBe longestKenmerk
            }
        }
    }

    given("a CloudEvent with a NUL character in its id and source, in a kenmerk and in the name of a kenmerk") {
        val cloudEvent = event(
            type = "nl.overheid.zaken.zaak.update",
            subject = zaakUuid.toString(),
            data = """{ "hoofdObject": "$zaakUrl", "fakeKenmerk": "fake\u0000Value", "fake\u0000Name": "fakeValue" }"""
        ).toString()
            .replace("\"fakeEventId\"", "\"fake\\u0000EventId\"")
            .replace("fakeOpenZaak\"", "fake\\u0000OpenZaak\"")

        `when`("it is read") {
            val result = cloudEventReader.readStructured(json(cloudEvent))

            then(
                "each of them is named with code invalid, without repeating the name that cannot be stored, so that " +
                    "it is refused instead of failing to be stored"
            ) {
                result.shouldBeInstanceOf<NotificationReadResult.Invalid>()
                    .invalidParams.map { it.name to it.code } shouldContainExactlyInAnyOrder listOf(
                        "id" to InvalidParamCode.INVALID,
                        "source" to InvalidParamCode.INVALID,
                        "data.fakeKenmerk" to InvalidParamCode.INVALID,
                        "data" to InvalidParamCode.INVALID
                    )
            }
        }
    }

    given("a CloudEvent whose id and source have characters of four bytes in UTF-8") {
        fun eventWithIdAndSourceOf(characterCount: Int) = json(
            event(type = "nl.overheid.zaken.zaak.update", subject = zaakUuid.toString()).toString()
                .replace("\"fakeEventId\"", "\"${TWO_CODE_UNIT_CHARACTER.repeat(characterCount)}\"")
                .replace(
                    "\"urn:nld:oin:00000000000000000000:systeem:fakeOpenZaak\"",
                    "\"${TWO_CODE_UNIT_CHARACTER.repeat(characterCount)}\""
                )
        )

        `when`("each has 1000 of them") {
            val result = cloudEventReader.readStructured(eventWithIdAndSourceOf(1000))

            then("both are named with code invalid, because together they do not fit in the index of the delivery") {
                result.shouldBeInstanceOf<NotificationReadResult.Invalid>()
                    .invalidParams.map { it.name to it.code } shouldContainExactlyInAnyOrder listOf(
                        "id" to InvalidParamCode.INVALID,
                        "source" to InvalidParamCode.INVALID
                    )
            }
        }

        `when`("each has 250 of them, which is 1000 bytes") {
            val result = cloudEventReader.readStructured(eventWithIdAndSourceOf(250))

            then("it is valid") {
                result.shouldBeInstanceOf<NotificationReadResult.Valid>()
            }
        }
    }

    context("the field that gave a URL is named when that URL does not end in a UUID") {
        val notUuid = "fakeNotUuid"
        withData(
            nameFn = { it.first },
            Triple("a resource URL derived from the subject", event("nl.overheid.zaken.status.create", notUuid), "subject"),
            Triple(
                "a dataref",
                event(
                    "nl.overheid.zaken.status.create",
                    UUID.randomUUID().toString(),
                    extra = """"dataref": "${ZGW_API_BASE_URL}zaken/api/v1/statussen/$notUuid","""
                ),
                "dataref"
            ),
            Triple(
                "a data.resourceUrl",
                event(
                    "nl.overheid.zaken.status.create",
                    UUID.randomUUID().toString(),
                    data = """{ "hoofdObject": "$zaakUrl", "resourceUrl": "${ZGW_API_BASE_URL}zaken/api/v1/statussen/$notUuid" }"""
                ),
                "data.resourceUrl"
            ),
            Triple(
                "a data.hoofdObject",
                event(
                    "nl.overheid.zaken.status.create",
                    UUID.randomUUID().toString(),
                    data = """{ "hoofdObject": "${ZGW_API_BASE_URL}zaken/api/v1/zaken/$notUuid" }"""
                ),
                "data.hoofdObject"
            ),
            Triple(
                "a zaak without hoofdObject, whose resource is its main resource",
                event("nl.overheid.zaken.zaak.update", notUuid, data = "{}"),
                "subject"
            )
        ) { (_, cloudEvent, expectedField) ->
            cloudEventReader.readStructured(cloudEvent).shouldBeInstanceOf<NotificationReadResult.Valid>()
                .urlsWithoutUuid().map { it.name to it.code } shouldBe listOf(expectedField to InvalidParamCode.INVALID)
        }
    }

    context(
        "a CloudEvent whose resource URL is derived from a subject that cannot be part of a URL, or that is a dot-segment " +
            "and names no resource, gets code invalid on its subject instead of failing as a server error"
    ) {
        withData("fake subject", ".", "..") { subject ->
            cloudEventReader.readStructured(event(type = "nl.overheid.zaken.status.create", subject = subject))
                .shouldBeInstanceOf<NotificationReadResult.Invalid>()
                .invalidParams.map { it.name to it.code } shouldBe listOf("subject" to InvalidParamCode.INVALID)
        }
    }

    given("a CloudEvent with a dataref and a subject that cannot be part of a URL") {
        val dataRef = "${ZGW_API_BASE_URL}zaken/api/v1/statussen/${UUID.randomUUID()}"
        val cloudEvent = event(
            type = "nl.overheid.zaken.status.create",
            subject = "fake subject",
            extra = """"dataref": "$dataRef","""
        )

        `when`("it is read") {
            val changeEvent = cloudEventReader.readStructured(cloudEvent).changeEvent()

            then("it is valid, because the resource URL is the dataref and the subject is not needed") {
                changeEvent.resourceUrl shouldBe URI(dataRef)
            }
        }
    }

    given("a CloudEvent without time, which CloudEvents 1.0 makes optional") {
        val cloudEvent = json(
            event("nl.overheid.zaken.zaak.update", zaakUuid.toString()).toString()
                .replace("\"time\":\"2026-12-12T10:00:00Z\",", "")
        )

        `when`("it is read") {
            val receivedFrom = ZacTime.now()
            val result = cloudEventReader.readStructured(cloudEvent).shouldBeInstanceOf<NotificationReadResult.Valid>()

            then("its creation time is the time of receipt") {
                result.changeEvent.creationDateTime.isBefore(receivedFrom) shouldBe false
                result.changeEvent.creationDateTime.isAfter(ZacTime.now()) shouldBe false
            }

            and("its change key is one that no other delivery has, so that it is never paired as a twin") {
                result.changeKey shouldBe result.identity.unpairedChangeKey()
                result.changeKey shouldNotBe result.changeEvent.changeKey()
            }
        }
    }

    given("a classic notification of a zaak update and the CloudEvent that Open Notificaties makes of it") {
        val classicNotification = json(
            """
            {
                "kanaal": "zaken",
                "hoofdObject": "$zaakUrl",
                "resource": "zaak",
                "resourceUrl": "$zaakUrl",
                "actie": "update",
                "aanmaakdatum": "2026-12-12T10:00:00.123456Z",
                "kenmerken": { "bronorganisatie": "123443210" }
            }
            """.trimIndent()
        )
        val cloudEvent = event(
            type = "nl.overheid.zaken.zaak.update",
            subject = zaakUuid.toString(),
            data = """{ "hoofdObject": "$zaakUrl", "bronorganisatie": "123443210" }"""
        )

        `when`("both are read") {
            val classicResult = ClassicNotificationReader.read(classicNotification)
                .shouldBeInstanceOf<NotificationReadResult.Valid>()
            val cloudEventResult = cloudEventReader.readStructured(cloudEvent)
                .shouldBeInstanceOf<NotificationReadResult.Valid>()

            then("they have the same change key, so that they pair as twins") {
                cloudEventResult.changeKey shouldBe classicResult.changeKey
            }

            and("they give the same change event apart from the creation time, so that the same handlers apply") {
                cloudEventResult.changeEvent.copy(creationDateTime = classicResult.changeEvent.creationDateTime) shouldBe
                    classicResult.changeEvent
            }
        }
    }

    given("a binary CloudEvent") {
        val documentUuid = UUID.randomUUID()
        val documentUrl = "${ZGW_API_BASE_URL}documenten/api/v1/enkelvoudiginformatieobjecten/$documentUuid"
        val headers = mockk<HttpHeaders> {
            every { getHeaderString(any()) } returns null
            every { getHeaderString("ce-specversion") } returns "1.0"
            every { getHeaderString("ce-id") } returns "fakeEventId"
            every { getHeaderString("ce-source") } returns "urn:nld:oin:00000000000000000000:systeem:fakeOpenZaak"
            every { getHeaderString("ce-type") } returns "nl.overheid.documenten.enkelvoudiginformatieobject.create"
            every { getHeaderString("ce-subject") } returns documentUuid.toString()
            every { getHeaderString("ce-time") } returns "2026-12-12T10:00:00Z"
        }
        val structured = event(
            type = "nl.overheid.documenten.enkelvoudiginformatieobject.create",
            subject = documentUuid.toString(),
            data = """{ "hoofdObject": "$documentUrl" }"""
        )

        `when`("it is read") {
            val result = cloudEventReader.readBinary(headers, json("""{ "hoofdObject": "$documentUrl" }"""))

            then("it is the same as the same event in structured mode") {
                cloudEventReader.isBinary(headers) shouldBe true
                result shouldBe cloudEventReader.readStructured(structured)
            }
        }
    }

    given("a CloudEvent without id, source, specversion and type") {
        val cloudEvent = json("""{ "subject": "fakeSubject", "time": "2026-12-12T10:00:00Z" }""")

        `when`("it is read") {
            then("each missing attribute is named with code required") {
                cloudEventReader.readStructured(cloudEvent)
                    .shouldBeInstanceOf<NotificationReadResult.Invalid>()
                    .invalidParams.map { it.name to it.code } shouldContainExactlyInAnyOrder listOf(
                    "specversion" to InvalidParamCode.REQUIRED,
                    "id" to InvalidParamCode.REQUIRED,
                    "source" to InvalidParamCode.REQUIRED,
                    "type" to InvalidParamCode.REQUIRED
                )
            }
        }
    }

    given("a CloudEvent of specversion 0.3") {
        val cloudEvent = json(
            event("nl.overheid.zaken.zaak.update", zaakUuid.toString()).toString().replace("\"1.0\"", "\"0.3\"")
        )

        `when`("it is read") {
            then("specversion is invalid") {
                cloudEventReader.readStructured(cloudEvent)
                    .shouldBeInstanceOf<NotificationReadResult.Invalid>()
                    .invalidParams.map { it.name } shouldBe listOf("specversion")
            }
        }
    }

    context("a CloudEvent type that ZAC does not know is acknowledged and not handled") {
        withData(
            "nl.overheid.zaken.zaak-gemuteerd",
            "nl.overheid.verzoeken.verzoek.create",
            "nl.overheid.zaken.zaak.archive",
            "com.example.zaak.update"
        ) { type ->
            cloudEventReader.readStructured(event(type, zaakUuid.toString())) shouldBe NotificationReadResult.NotHandled
        }
    }

    given("a CloudEvent of a type that ZAC does not know") {
        `when`("it is read") {
            val records = LogCapture(CloudEventReader::class).use { logCapture ->
                cloudEventReader.readStructured(event("com.example.zaak.update", zaakUuid.toString()))
                logCapture.records
            }

            then("a warning names its type") {
                with(records.single { it.fields["event"] == "CloudEventOfUnknownTypeIgnored" }) {
                    level shouldBe Level.WARNING
                    fields["type"] shouldBe "com.example.zaak.update"
                }
            }
        }
    }

    given("a CloudEvent of the form nl.overheid.<kanaal>.<resource>.<actie> with an actie that ZAC does not know") {
        `when`("it is read") {
            val records = LogCapture(CloudEventReader::class).use { logCapture ->
                cloudEventReader.readStructured(event("nl.overheid.zaken.zaak.archive", zaakUuid.toString())) shouldBe
                    NotificationReadResult.NotHandled
                logCapture.records
            }

            then("the reader logs no warning of its own, because the code of the actie is already logged as unknown") {
                records.none { it.fields["event"] == "CloudEventOfUnknownTypeIgnored" } shouldBe true
            }
        }
    }
})

private const val TWO_CODE_UNIT_CHARACTER = "\uD83D\uDE00"
