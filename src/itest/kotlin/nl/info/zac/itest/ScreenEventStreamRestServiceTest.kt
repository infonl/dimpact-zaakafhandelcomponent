/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.nondeterministic.continually
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.inspectors.forAll
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.longs.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.DocumentHelper
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.OpenZaakClient
import nl.info.zac.itest.client.TaskHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.buildHeaders
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.COORDINATOR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.ACTIE_INTAKE_AFRONDEN
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2000_01_01
import nl.info.zac.itest.config.ItestConfiguration.FAKE_AUTHOR_NAME
import nl.info.zac.itest.config.ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_EXTERNAL_URI
import nl.info.zac.itest.config.ItestConfiguration.ROLTYPE_NAME_BEHANDELAAR
import nl.info.zac.itest.config.ItestConfiguration.SCREEN_EVENT_TYPE_ZAAK_ROLLEN
import nl.info.zac.itest.config.ItestConfiguration.TEST_PDF_FILE_NAME
import nl.info.zac.itest.config.ItestConfiguration.VERTROUWELIJKHEIDAANDUIDING_OPENBAAR
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.ItestConfiguration.ZAC_SCREEN_EVENTS_URI
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.config.TestUser
import nl.info.zac.itest.config.USER_WITHOUT_READ_ROLE
import nl.info.zac.itest.util.ScreenEventStreamTestListener
import nl.info.zac.itest.util.sleepForOpenZaakUniqueConstraint
import nl.info.zac.itest.util.todayInZac
import okhttp3.Headers
import okhttp3.sse.EventSource
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

private const val SCREEN_EVENT_TYPE_ZAAK = "ZAAK"
private const val SCREEN_EVENT_TYPE_TAAK = "TAAK"
private const val SCREEN_EVENT_TYPE_ZAAK_TAKEN = "ZAAK_TAKEN"
private const val SCREEN_EVENT_TYPE_ZAAK_NOTITIES = "ZAAK_NOTITIES"
private const val SCREEN_EVENT_TYPE_SIGNALERINGEN = "SIGNALERINGEN"
private const val CLIENT_ID_HEADER = "X-ZAC-Client-Id"
private const val BESLUIT_PUBLICATION_MONTHS = 2L
private const val BESLUIT_LAST_RESPONSE_MONTHS = 3L

class ScreenEventStreamRestServiceTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val taskHelper = TaskHelper(zacClient)
    val documentHelper = DocumentHelper(zacClient)
    val openZaakClient = OpenZaakClient(itestHttpClient)
    val testStartEpochSecond = Instant.now().epochSecond
    val openScreenEventStreams = mutableListOf<EventSource>()
    lateinit var zaakUuid: UUID
    lateinit var enkelvoudigInformatieobjectUuid: UUID

    fun connectScreenEventStream(
        testUser: TestUser = RAADPLEGER_1,
        tabId: UUID? = null
    ): ScreenEventStreamTestListener {
        val screenEventStreamTestListener = ScreenEventStreamTestListener()
        openScreenEventStreams += itestHttpClient.connectNewScreenEventStream(
            url = tabId?.let { "$ZAC_SCREEN_EVENTS_URI?tabId=$it" } ?: ZAC_SCREEN_EVENTS_URI,
            listener = screenEventStreamTestListener,
            testUser = testUser
        )
        return screenEventStreamTestListener
    }

    fun sendNotification(
        resource: String,
        resourceUrl: String,
        kanaal: String = "zaken",
        hoofdObject: String = "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid",
        actie: String = "partial_update"
    ) {
        itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/notificaties",
            headers = Headers.headersOf(
                "Content-Type",
                "application/json",
                "Authorization",
                OPEN_NOTIFICATIONS_API_SECRET_KEY
            ),
            requestBodyAsString = JSONObject(
                mapOf(
                    "kanaal" to kanaal,
                    "resource" to resource,
                    "resourceUrl" to resourceUrl,
                    "hoofdObject" to hoofdObject,
                    "actie" to actie,
                    "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString(),
                    "kenmerken" to mapOf(
                        "bronorganisatie" to "123443210",
                        "vertrouwelijkheidaanduiding" to "openbaar"
                    ) + if (kanaal == "zaken") {
                        mapOf("zaaktype" to "$OPEN_ZAAK_BASE_URI/catalogi/api/v1/zaaktypen/$ZAAKTYPE_CMMN_TEST_3_UUID")
                    } else {
                        emptyMap()
                    }
                )
            ).toString()
        ).code shouldBe HTTP_NO_CONTENT
    }

    fun sendZaakNotification() = sendNotification("zaak", "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid")

    fun sendRolNotification() =
        sendNotification("rol", "$OPEN_ZAAK_BASE_URI/zaken/api/v1/rollen/${UUID.randomUUID()}")

    fun addNotitie(headers: Headers = buildHeaders(), notitieZaakUuid: UUID = zaakUuid) =
        itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/notities",
            headers = headers,
            requestBodyAsString = """
                {
                    "zaakUUID": "$notitieZaakUuid",
                    "tekst": "fakeNoteText",
                    "gebruikersnaamMedewerker": "${BEHANDELAAR_1.username}"
                }
            """.trimIndent(),
            testUser = BEHANDELAAR_1
        ).code shouldBe HTTP_OK

    fun createZaakWithCompletedIntake(): UUID {
        val besluitZaakUuid = zacClient.createZaakAndRetrieve(
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            startDate = DATE_TIME_2000_01_01,
            testUser = BEHANDELAAR_1
        ).run {
            code shouldBe HTTP_OK
            JSONObject(bodyAsString).getString("uuid").let(UUID::fromString)
        }
        val intakeId = itestHttpClient.performGetRequest(
            url = "$ZAC_API_URI/planitems/zaak/$besluitZaakUuid/userEventListenerPlanItems",
            testUser = BEHANDELAAR_1
        ).run {
            code shouldBe HTTP_OK
            JSONArray(bodyAsString).getJSONObject(0).getString("id").toInt()
        }
        sleepForOpenZaakUniqueConstraint(1)
        itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/planitems/doUserEventListenerPlanItem",
            requestBodyAsString = """
                {
                    "zaakUuid":"$besluitZaakUuid",
                    "planItemInstanceId":"$intakeId",
                    "actie":"$ACTIE_INTAKE_AFRONDEN",
                    "isZaakOntvankelijk":true
                }
            """.trimIndent(),
            testUser = BEHANDELAAR_1
        ).code shouldBe HTTP_NO_CONTENT
        return besluitZaakUuid
    }

    fun createBesluitOfNewZaak(): UUID {
        val besluitZaakUuid = createZaakWithCompletedIntake()
        val resultaattypeUuid = itestHttpClient.performGetRequest(
            url = "$ZAC_API_URI/zaken/resultaattypes/$ZAAKTYPE_CMMN_TEST_2_UUID",
            testUser = BEHANDELAAR_1
        ).run {
            code shouldBe HTTP_OK
            JSONArray(bodyAsString).getJSONObject(0).getString("id")
        }
        val besluittypeUuid = itestHttpClient.performGetRequest(
            url = "$ZAC_API_URI/zaken/besluittypes/$ZAAKTYPE_CMMN_TEST_2_UUID",
            testUser = BEHANDELAAR_1
        ).run {
            code shouldBe HTTP_OK
            JSONArray(bodyAsString).getJSONObject(0).getString("id")
        }
        val today = todayInZac()
        itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/zaken/besluit",
            requestBodyAsString = """
                {
                    "zaakUuid":"$besluitZaakUuid",
                    "resultaattypeUuid":"$resultaattypeUuid",
                    "besluittypeUuid":"$besluittypeUuid",
                    "toelichting":"fakeToelichting",
                    "ingangsdatum":"$today",
                    "vervaldatum":"${today.plusDays(1)}",
                    "publicationDate":"${today.plusMonths(BESLUIT_PUBLICATION_MONTHS)}",
                    "lastResponseDate":"${today.plusMonths(BESLUIT_LAST_RESPONSE_MONTHS)}"
                }
            """.trimIndent(),
            testUser = BEHANDELAAR_1
        ).code shouldBe HTTP_OK
        return itestHttpClient.performGetRequest(
            url = "$ZAC_API_URI/zaken/besluit/zaakUuid/$besluitZaakUuid",
            testUser = BEHANDELAAR_1
        ).run {
            code shouldBe HTTP_OK
            JSONArray(bodyAsString).getJSONObject(0).getString("uuid").let(UUID::fromString)
        }
    }

    beforeSpec {
        zacClient.createZaakAndRetrieve(
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_3_UUID,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            startDate = DATE_TIME_2000_01_01,
            testUser = BEHANDELAAR_1
        ).run {
            code shouldBe HTTP_OK
            zaakUuid = JSONObject(bodyAsString).getString("uuid").let(UUID::fromString)
        }
        enkelvoudigInformatieobjectUuid = documentHelper.uploadDocumentToZaak(
            zaakUuid = zaakUuid,
            fileName = TEST_PDF_FILE_NAME,
            documentTitle = "screenEventStreamTestDocument-${System.currentTimeMillis()}",
            authorName = FAKE_AUTHOR_NAME,
            vertrouwelijkheidsaanduiding = VERTROUWELIJKHEIDAANDUIDING_OPENBAAR,
            testUser = BEHANDELAAR_1
        ).first
    }

    afterSpec {
        openScreenEventStreams.forEach { eventSource -> eventSource.cancel() }
    }

    context("Receiving a screen event on a screen event stream") {
        given("a screen event stream of a raadpleger who may read a zaak") {
            val screenEventStreamTestListener = connectScreenEventStream()

            `when`("a notification is sent to ZAC that the zaak has been updated") {
                eventually(30.seconds) {
                    sendZaakNotification()
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK, zaakUuid).shouldNotBeEmpty()
                }

                then(
                    "the screen event stream receives the complete screen event, with the id of the zaak, without a detail " +
                        "and not marked as caused by the raadpleger"
                ) {
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK, zaakUuid).forAll {
                        with(it) {
                            keySet() shouldBe setOf("timestamp", "opcode", "objectType", "objectId", "byYou")
                            getLong("timestamp") shouldBeGreaterThanOrEqual testStartEpochSecond
                            getString("opcode") shouldBe "UPDATED"
                            getJSONObject("objectId").isNull("detail") shouldBe true
                            getBoolean("byYou") shouldBe false
                        }
                    }
                }
            }
        }
    }

    context("Receiving the screen events of a taak on a screen event stream") {
        given("a zaak with an open taak, and a screen event stream of a behandelaar who may read the taak") {
            val zaakMetTaakJson = zacClient.createZaakAndRetrieve(
                zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
                groupId = GROUP_BEHANDELAARS_TEST_1.name,
                groupName = GROUP_BEHANDELAARS_TEST_1.description,
                startDate = DATE_TIME_2000_01_01,
                testUser = BEHANDELAAR_1
            ).run {
                code shouldBe HTTP_OK
                JSONObject(bodyAsString)
            }
            val zaakMetTaakUuid = zaakMetTaakJson.getString("uuid").let(UUID::fromString)
            val taskId = taskHelper.startAanvullendeInformatieTaskForZaak(
                zaakUuid = zaakMetTaakUuid,
                zaakIdentificatie = zaakMetTaakJson.getString("identificatie"),
                fatalDate = todayInZac().plusWeeks(1),
                group = GROUP_BEHANDELAARS_TEST_1,
                testUser = BEHANDELAAR_1
            )
            val screenEventStreamTestListener = connectScreenEventStream(testUser = BEHANDELAAR_1)

            `when`("the behandelaar assigns the taak to themselves") {
                eventually(30.seconds) {
                    itestHttpClient.performPatchRequest(
                        url = "$ZAC_API_URI/taken/toekennen",
                        requestBodyAsString = """
                            {
                                "taakId": "$taskId",
                                "zaakUuid": "$zaakMetTaakUuid",
                                "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                                "behandelaarId": "${BEHANDELAAR_1.username}",
                                "reden": "fakeReason"
                            }
                        """.trimIndent(),
                        testUser = BEHANDELAAR_1
                    ).code shouldBe HTTP_NO_CONTENT
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_TAAK, taskId).shouldNotBeEmpty()
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_TAKEN, zaakMetTaakUuid).shouldNotBeEmpty()
                }

                then("the screen event stream receives an update of the taak, marked as caused by the behandelaar") {
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_TAAK, taskId).forAll {
                        with(it) {
                            getString("opcode") shouldBe "UPDATED"
                            getJSONObject("objectId").isNull("detail") shouldBe true
                            has("actorUsername") shouldBe false
                            getBoolean("byYou") shouldBe true
                        }
                    }
                }

                and("the screen event stream receives an update of the taken of the zaak, marked as caused by the behandelaar") {
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_TAKEN, zaakMetTaakUuid).forAll {
                        with(it) {
                            getString("opcode") shouldBe "UPDATED"
                            getJSONObject("objectId").isNull("detail") shouldBe true
                            has("actorUsername") shouldBe false
                            getBoolean("byYou") shouldBe true
                        }
                    }
                }
            }
        }
    }

    context("Receiving the screen events of notifications about zaken, besluiten and documenten on a screen event stream") {
        val besluitUuid by lazy { createBesluitOfNewZaak() }

        data class NotifiedResource(
            val kanaal: String,
            val resource: String,
            val hoofdObjectPath: String,
            val resourcePath: String?,
            val expectedScreenEventType: String,
            val readHoofdObjectUuid: () -> UUID,
            val testUser: TestUser = RAADPLEGER_1
        )

        listOf(
            NotifiedResource(
                kanaal = "besluiten",
                resource = "besluit",
                hoofdObjectPath = "besluiten/api/v1/besluiten",
                resourcePath = null,
                expectedScreenEventType = "BESLUIT",
                readHoofdObjectUuid = { besluitUuid },
                testUser = BEHANDELAAR_1
            ),
            NotifiedResource(
                kanaal = "besluiten",
                resource = "besluitinformatieobject",
                hoofdObjectPath = "besluiten/api/v1/besluiten",
                resourcePath = "besluiten/api/v1/besluitinformatieobjecten",
                expectedScreenEventType = "BESLUIT_INFORMATIEOBJECTEN",
                readHoofdObjectUuid = { besluitUuid },
                testUser = BEHANDELAAR_1
            ),
            NotifiedResource(
                kanaal = "documenten",
                resource = "enkelvoudiginformatieobject",
                hoofdObjectPath = "documenten/api/v1/enkelvoudiginformatieobjecten",
                resourcePath = null,
                expectedScreenEventType = "ENKELVOUDIG_INFORMATIEOBJECT",
                readHoofdObjectUuid = { enkelvoudigInformatieobjectUuid }
            ),
            NotifiedResource(
                kanaal = "documenten",
                resource = "gebruiksrechten",
                hoofdObjectPath = "documenten/api/v1/enkelvoudiginformatieobjecten",
                resourcePath = "documenten/api/v1/gebruiksrechten",
                expectedScreenEventType = "ENKELVOUDIG_INFORMATIEOBJECT",
                readHoofdObjectUuid = { enkelvoudigInformatieobjectUuid }
            ),
            NotifiedResource(
                kanaal = "zaken",
                resource = "zaakinformatieobject",
                hoofdObjectPath = "zaken/api/v1/zaken",
                resourcePath = "zaken/api/v1/zaakinformatieobjecten",
                expectedScreenEventType = "ZAAK_INFORMATIEOBJECTEN",
                readHoofdObjectUuid = { zaakUuid }
            ),
            NotifiedResource(
                kanaal = "zaken",
                resource = "zaakbesluit",
                hoofdObjectPath = "zaken/api/v1/zaken",
                resourcePath = "zaken/api/v1/zaakbesluiten",
                expectedScreenEventType = "ZAAK_BESLUITEN",
                readHoofdObjectUuid = { zaakUuid }
            )
        ).forEach { notifiedResource ->
            given(
                "a screen event stream of a user who may read an object, " +
                    "and a notification about a ${notifiedResource.resource} of that object"
            ) {
                val hoofdObjectUuid = notifiedResource.readHoofdObjectUuid()
                val resourceUuid = notifiedResource.resourcePath?.let { UUID.randomUUID() }
                val hoofdObjectUrl = "$OPEN_ZAAK_BASE_URI/${notifiedResource.hoofdObjectPath}/$hoofdObjectUuid"
                val screenEventStreamTestListener = connectScreenEventStream(testUser = notifiedResource.testUser)

                fun notifiedScreenEvents() =
                    screenEventStreamTestListener.screenEventsFor(notifiedResource.expectedScreenEventType, hoofdObjectUuid)
                        .filter {
                            with(it.getJSONObject("objectId")) {
                                if (resourceUuid == null) isNull("detail") else optString("detail") == resourceUuid.toString()
                            }
                        }

                `when`("the notification is sent to ZAC") {
                    eventually(30.seconds) {
                        sendNotification(
                            resource = notifiedResource.resource,
                            resourceUrl = notifiedResource.resourcePath
                                ?.let { "$OPEN_ZAAK_BASE_URI/$it/$resourceUuid" }
                                ?: hoofdObjectUrl,
                            kanaal = notifiedResource.kanaal,
                            hoofdObject = hoofdObjectUrl
                        )
                        notifiedScreenEvents().shouldNotBeEmpty()
                    }

                    then(
                        "the screen event stream receives an update of the object, " +
                            "with the id of the ${notifiedResource.resource} as detail if it is not the object itself"
                    ) {
                        notifiedScreenEvents().forAll { it.getString("opcode") shouldBe "UPDATED" }
                    }
                }
            }
        }
    }

    context("Receiving the screen events of zaak notities on a screen event stream") {
        given("a screen event stream of a raadpleger who may read a zaak") {
            val screenEventStreamTestListener = connectScreenEventStream()

            `when`("a behandelaar adds a notitie to the zaak") {
                eventually(30.seconds) {
                    addNotitie()
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_NOTITIES, zaakUuid).shouldNotBeEmpty()
                }

                then("the screen event stream receives an update of the notities of the zaak, caused by the behandelaar") {
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_NOTITIES, zaakUuid).forAll {
                        with(it) {
                            getString("opcode") shouldBe "UPDATED"
                            has("actorUsername") shouldBe false
                            getBoolean("byYou") shouldBe false
                        }
                    }
                }
            }
        }
    }

    context("Receiving the screen events of signaleringen on a screen event stream") {
        given(
            "a behandelaar who shows 'zaak op naam' signaleringen on the dashboard, a zaak assigned to this behandelaar, " +
                "and a screen event stream of the behandelaar"
        ) {
            itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/signaleringen/instellingen",
                headers = Headers.headersOf("Content-Type", "application/json"),
                requestBodyAsString = """
                    {"isDashboardEnabled":true,"isMailEnabled":false,"subjecttype":"ZAAK","type":"ZAAK_OP_NAAM"}
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            ).code shouldBe HTTP_OK
            val zaakOpNaamUuid = zacClient.createZaakAndRetrieve(
                zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
                groupId = GROUP_BEHANDELAARS_TEST_1.name,
                groupName = GROUP_BEHANDELAARS_TEST_1.description,
                behandelaarId = BEHANDELAAR_1.username,
                startDate = DATE_TIME_2000_01_01,
                testUser = BEHANDELAAR_1
            ).run {
                code shouldBe HTTP_OK
                JSONObject(bodyAsString).getString("uuid").let(UUID::fromString)
            }
            val behandelaarRolUrl = JSONObject(openZaakClient.getRolesForZaak(zaakOpNaamUuid).bodyAsString)
                .getJSONArray("results")
                .let { rollen -> (0 until rollen.length()).map(rollen::getJSONObject) }
                .single {
                    it.getString("omschrijving") == ROLTYPE_NAME_BEHANDELAAR &&
                        it.getString("betrokkeneType") == "medewerker"
                }
                .getString("url")
                .replace(OPEN_ZAAK_EXTERNAL_URI, OPEN_ZAAK_BASE_URI)
            val screenEventStreamTestListener = connectScreenEventStream(testUser = BEHANDELAAR_1)

            `when`("a notification is sent to ZAC that the behandelaar rol of the zaak has been created") {
                eventually(30.seconds) {
                    sendNotification(
                        resource = "rol",
                        resourceUrl = behandelaarRolUrl,
                        hoofdObject = "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakOpNaamUuid",
                        actie = "create"
                    )
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_SIGNALERINGEN, BEHANDELAAR_1.username)
                        .shouldNotBeEmpty()
                }

                then("the screen event stream receives an update of the 'zaak op naam' signaleringen of the behandelaar") {
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_SIGNALERINGEN, BEHANDELAAR_1.username)
                        .forAll {
                            it.getString("opcode") shouldBe "UPDATED"
                            it.getJSONObject("objectId").getString("detail") shouldBe "ZAAK_OP_NAAM"
                        }
                }
            }
        }
    }

    context("Receiving the screen events of all types of a zaak without subscribing to them") {
        given("a screen event stream of a raadpleger who may read a zaak") {
            val screenEventStreamTestListener = connectScreenEventStream()

            `when`("notifications are sent to ZAC that the zaak and one of its rollen have been updated") {
                eventually(30.seconds) {
                    sendZaakNotification()
                    sendRolNotification()
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK, zaakUuid).shouldNotBeEmpty()
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_ROLLEN, zaakUuid).shouldNotBeEmpty()
                }

                then("the screen event stream receives the updates of both the zaak and its rollen") {
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK, zaakUuid).shouldNotBeEmpty()
                    screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_ROLLEN, zaakUuid).shouldNotBeEmpty()
                }
            }
        }
    }

    context("Opening a screen event stream without a logged-in user") {
        given("no logged-in user") {
            `when`("a screen event stream is requested") {
                val response = itestHttpClient.performGetRequest(url = ZAC_SCREEN_EVENTS_URI)

                then("ZAC answers 403 instead of a login redirect, which an EventSource cannot follow") {
                    response.code shouldBe HTTP_FORBIDDEN
                }
            }
        }
    }

    context("Sending a screen event only to the users who may read it") {
        given("a screen event stream of a raadpleger who may read a zaak, and a screen event stream of a user who may not read it") {
            val raadplegerScreenEventStreamTestListener = connectScreenEventStream()
            val userWithoutReadRoleScreenEventStreamTestListener = connectScreenEventStream(testUser = USER_WITHOUT_READ_ROLE)

            `when`("a notification is sent to ZAC that the zaak has been updated") {
                eventually(30.seconds) {
                    sendZaakNotification()
                    raadplegerScreenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK, zaakUuid).shouldNotBeEmpty()
                }

                then("the user without a read role gets a 403 instead of a stream, and never receives the event") {
                    userWithoutReadRoleScreenEventStreamTestListener.failureStatusCode shouldBe HTTP_FORBIDDEN
                    continually(5.seconds) {
                        userWithoutReadRoleScreenEventStreamTestListener.isOpen shouldBe false
                        userWithoutReadRoleScreenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK, zaakUuid)
                            .shouldBeEmpty()
                    }
                }
            }
        }
    }

    context("Sending a screen event of a zaakspecifiek geautoriseerde zaak only to its geautoriseerde medewerkers") {
        given(
            "a zaakspecifiek geautoriseerde zaak of a behandelaar, a screen event stream of that behandelaar, and a screen event stream " +
                "of a coordinator who may read the zaaktype but is not a geautoriseerde medewerker"
        ) {
            val zaakspecifiekGeautoriseerdeZaakUuid = zacClient.createZaakAndRetrieve(
                zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
                groupId = GROUP_BEHANDELAARS_TEST_1.name,
                groupName = GROUP_BEHANDELAARS_TEST_1.description,
                behandelaarId = BEHANDELAAR_1.username,
                startDate = DATE_TIME_2000_01_01,
                testUser = BEHANDELAAR_1
            ).run {
                code shouldBe HTTP_OK
                JSONObject(bodyAsString).getString("uuid").let(UUID::fromString)
            }
            itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/zaken/zaak/$zaakspecifiekGeautoriseerdeZaakUuid",
                requestBodyAsString = """
                    {
                        "zaak": { "omschrijving": "itestOmschrijving", "isZaakspecifiekGeautoriseerd": true },
                        "reden": "fakeReason"
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            ).code shouldBe HTTP_OK
            val behandelaarScreenEventStreamTestListener = connectScreenEventStream(testUser = BEHANDELAAR_1)
            val coordinatorScreenEventStreamTestListener = connectScreenEventStream(testUser = COORDINATOR_1)

            `when`("the behandelaar adds a notitie to the zaak") {
                eventually(30.seconds) {
                    addNotitie(notitieZaakUuid = zaakspecifiekGeautoriseerdeZaakUuid)
                    behandelaarScreenEventStreamTestListener
                        .screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_NOTITIES, zaakspecifiekGeautoriseerdeZaakUuid)
                        .shouldNotBeEmpty()
                }

                then("the screen event stream of the behandelaar, a geautoriseerde medewerker, receives the event") {
                    behandelaarScreenEventStreamTestListener
                        .screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_NOTITIES, zaakspecifiekGeautoriseerdeZaakUuid)
                        .forAll { it.has("actorUsername") shouldBe false }
                }

                and("the coordinator keeps the connection but never receives the event") {
                    continually(5.seconds) {
                        coordinatorScreenEventStreamTestListener.isOpen shouldBe true
                        coordinatorScreenEventStreamTestListener
                            .screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_NOTITIES, zaakspecifiekGeautoriseerdeZaakUuid)
                            .shouldBeEmpty()
                    }
                }
            }
        }
    }

    context("Leaving out the browser tab whose request caused a screen event") {
        given(
            "two screen event streams of a behandelaar, each with its own client id, and a screen event stream of a raadpleger, " +
                "who may all read a zaak"
        ) {
            val originClientId = UUID.randomUUID()
            val originScreenEventStreamTestListener = connectScreenEventStream(testUser = BEHANDELAAR_1, tabId = originClientId)
            val otherTabScreenEventStreamTestListener = connectScreenEventStream(testUser = BEHANDELAAR_1, tabId = UUID.randomUUID())
            val raadplegerScreenEventStreamTestListener = connectScreenEventStream()

            `when`("the behandelaar adds a notitie to the zaak from the tab with the first client id") {
                eventually(30.seconds) {
                    addNotitie(
                        headers = buildHeaders().newBuilder().add(CLIENT_ID_HEADER, originClientId.toString()).build()
                    )
                    otherTabScreenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_NOTITIES, zaakUuid)
                        .shouldNotBeEmpty()
                    raadplegerScreenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_NOTITIES, zaakUuid)
                        .shouldNotBeEmpty()
                }

                then("the screen event stream of the other tab of the behandelaar receives the event, marked as caused by them") {
                    otherTabScreenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_NOTITIES, zaakUuid).forAll {
                        it.has("actorUsername") shouldBe false
                        it.getBoolean("byYou") shouldBe true
                    }
                }

                and("the screen event stream of the raadpleger receives the event, not marked as caused by them") {
                    raadplegerScreenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_NOTITIES, zaakUuid).forAll {
                        it.has("actorUsername") shouldBe false
                        it.getBoolean("byYou") shouldBe false
                    }
                }

                and("the screen event stream of the tab that added the notitie never receives the event") {
                    continually(5.seconds) {
                        originScreenEventStreamTestListener.isOpen shouldBe true
                        originScreenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_NOTITIES, zaakUuid)
                            .shouldBeEmpty()
                    }
                }
            }
        }
    }
})
