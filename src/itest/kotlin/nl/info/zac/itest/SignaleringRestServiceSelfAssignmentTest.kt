/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.assertions.nondeterministic.eventuallyConfig
import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.OpenZaakClient
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.BEHANDELAAR_1_EN_BRP_ZOEKER_2
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2000_01_01
import nl.info.zac.itest.config.ItestConfiguration.GREENMAIL_API_URI
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_EXTERNAL_URI
import nl.info.zac.itest.config.ItestConfiguration.ROLTYPE_NAME_BEHANDELAAR
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import okhttp3.Headers
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val ZAAK_ZELF_TOEGEKEND_OMSCHRIJVING = "fakeZelfToegekendZaak"
private const val ZAAK_DOOR_ANDER_TOEGEKEND_OMSCHRIJVING = "fakeDoorAnderToegekendZaak"
private const val ZAAK_OP_NAAM_MAIL_SUBJECT = "Nieuwe zaak op jouw naam met omschrijving: "

@Isolate
class SignaleringRestServiceSelfAssignmentTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val openZaakClient = OpenZaakClient(itestHttpClient)
    val afterThirtySeconds = eventuallyConfig {
        duration = 30.seconds
        interval = 500.milliseconds
    }
    val behandelaar = BEHANDELAAR_1_EN_BRP_ZOEKER_2

    fun readZaakOpNaamInstelling() =
        itestHttpClient.performGetRequest(url = "$ZAC_API_URI/signaleringen/instellingen", testUser = behandelaar).run {
            code shouldBe HTTP_OK
            JSONArray(bodyAsString).let { instellingen ->
                (0 until instellingen.length())
                    .map(instellingen::getJSONObject)
                    .single { it.getString("type") == "ZAAK_OP_NAAM" }
            }
        }

    fun updateZaakOpNaamInstelling(isEnabled: Boolean) =
        itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/signaleringen/instellingen",
            headers = Headers.headersOf("Content-Type", "application/json"),
            requestBodyAsString = readZaakOpNaamInstelling()
                .put("isMailEnabled", isEnabled)
                .put("isDashboardEnabled", isEnabled)
                .toString(),
            testUser = behandelaar
        )

    fun createZaak(description: String, behandelaarId: String? = null): UUID =
        zacClient.createZaakAndRetrieve(
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            behandelaarId = behandelaarId,
            description = description,
            startDate = DATE_TIME_2000_01_01,
            testUser = BEHANDELAAR_1
        ).run {
            code shouldBe HTTP_OK
            JSONObject(bodyAsString).getString("uuid").let(UUID::fromString)
        }

    fun behandelaarRolUrlOf(zaakUuid: UUID): String =
        JSONObject(openZaakClient.getRolesForZaak(zaakUuid).bodyAsString)
            .getJSONArray("results")
            .let { rollen -> (0 until rollen.length()).map(rollen::getJSONObject) }
            .single {
                it.getString("omschrijving") == ROLTYPE_NAME_BEHANDELAAR &&
                    it.getString("betrokkeneType") == "medewerker"
            }
            .getString("url")
            .replace(OPEN_ZAAK_EXTERNAL_URI, OPEN_ZAAK_BASE_URI)

    fun sendRolNotification(action: String, zaakUuid: UUID, rolUrl: String) =
        itestHttpClient.performJSONPostRequest(
            url = "$ZAC_API_URI/notificaties",
            headers = Headers.headersOf(
                "Content-Type",
                "application/json",
                "Authorization",
                ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
            ),
            requestBodyAsString = JSONObject(
                mapOf(
                    "actie" to action,
                    "kanaal" to "zaken",
                    "resource" to "rol",
                    "hoofdObject" to "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid",
                    "resourceUrl" to rolUrl,
                    "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString()
                )
            ).toString()
        ).code shouldBe HTTP_NO_CONTENT

    fun receivedMailCount(subject: String): Int {
        val response = itestHttpClient.performGetRequest(url = "$GREENMAIL_API_URI/user/${behandelaar.email}/messages/")
        response.code shouldBe HTTP_OK
        return JSONArray(response.bodyAsString).let { mails ->
            (0 until mails.length()).map(mails::getJSONObject).count { it.getString("subject") == subject }
        }
    }

    fun readZaakOpNaamOmschrijvingen() =
        itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/signaleringen/zaken/ZAAK_OP_NAAM",
            requestBodyAsString = """{ "page": 0, "rows": 100, "sortField": "SIGNALERING_TIJDSTIP", "sortOrder": "DESC" }""",
            testUser = behandelaar
        ).run {
            code shouldBe HTTP_OK
            JSONObject(bodyAsString).getJSONArray("resultaten").let { zaken ->
                (0 until zaken.length()).map { zaken.getJSONObject(it).getString("omschrijving") }
            }
        }

    fun releaseZaak(zaakUuid: UUID) =
        itestHttpClient.performPatchRequest(
            url = "$ZAC_API_URI/zaken/toekennen",
            requestBodyAsString = """
                {
                    "zaakUUID": "$zaakUuid",
                    "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                    "behandelaarGebruikersnaam": "",
                    "reden": "fakeReleaseReason"
                }
            """.trimIndent(),
            testUser = behandelaar
        ).code shouldBe HTTP_OK

    given("A behandelaar who has the dashboard and the mail of the zaak op naam signalering turned on") {
        updateZaakOpNaamInstelling(isEnabled = true).code shouldBe HTTP_OK
        val zelfToegekendeZaakUuid = createZaak(description = ZAAK_ZELF_TOEGEKEND_OMSCHRIJVING)
        lateinit var zelfToegekendeRolUrl: String
        lateinit var doorAnderToegekendeZaakUuid: UUID
        lateinit var doorAnderToegekendeRolUrl: String

        `when`(
            "this behandelaar assigns a zaak to themselves with 'Ken aan mij toe' in the werkvoorraad, " +
                "another behandelaar assigns a second zaak to them, and ZAC is notified of both behandelaar rollen"
        ) {
            itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/zaken/lijst/toekennen/mij",
                requestBodyAsString = """
                    {
                        "zaakUUID": "$zelfToegekendeZaakUuid",
                        "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "reden": "fakeKenAanMijToeReason"
                    }
                """.trimIndent(),
                testUser = behandelaar
            ).code shouldBe HTTP_OK
            zelfToegekendeRolUrl = behandelaarRolUrlOf(zelfToegekendeZaakUuid)
            sendRolNotification(action = "create", zaakUuid = zelfToegekendeZaakUuid, rolUrl = zelfToegekendeRolUrl)
            doorAnderToegekendeZaakUuid = createZaak(
                description = ZAAK_DOOR_ANDER_TOEGEKEND_OMSCHRIJVING,
                behandelaarId = behandelaar.username
            )
            doorAnderToegekendeRolUrl = behandelaarRolUrlOf(doorAnderToegekendeZaakUuid)
            sendRolNotification(action = "create", zaakUuid = doorAnderToegekendeZaakUuid, rolUrl = doorAnderToegekendeRolUrl)

            then("the behandelaar is mailed about the zaak that the other behandelaar assigned to them") {
                eventually(afterThirtySeconds) {
                    receivedMailCount("$ZAAK_OP_NAAM_MAIL_SUBJECT$ZAAK_DOOR_ANDER_TOEGEKEND_OMSCHRIJVING") shouldBe 1
                }
            }

            and("the behandelaar is not mailed about the zaak they assigned to themselves") {
                receivedMailCount("$ZAAK_OP_NAAM_MAIL_SUBJECT$ZAAK_ZELF_TOEGEKEND_OMSCHRIJVING") shouldBe 0
            }

            and("'Recent aan mij toegewezen zaken' lists the zaak that the other behandelaar assigned, not their own") {
                with(readZaakOpNaamOmschrijvingen()) {
                    shouldContain(ZAAK_DOOR_ANDER_TOEGEKEND_OMSCHRIJVING)
                    shouldNotContain(ZAAK_ZELF_TOEGEKEND_OMSCHRIJVING)
                }
            }
        }

        `when`("the behandelaar releases both zaken and ZAC is notified that their behandelaar rollen were deleted") {
            releaseZaak(zelfToegekendeZaakUuid)
            sendRolNotification(action = "destroy", zaakUuid = zelfToegekendeZaakUuid, rolUrl = zelfToegekendeRolUrl)
            releaseZaak(doorAnderToegekendeZaakUuid)
            sendRolNotification(action = "destroy", zaakUuid = doorAnderToegekendeZaakUuid, rolUrl = doorAnderToegekendeRolUrl)
            val response = updateZaakOpNaamInstelling(isEnabled = false)

            then("no zaak op naam signalering of the behandelaar is left, and the signalering is turned off again") {
                readZaakOpNaamOmschrijvingen() shouldHaveSize 0
                response.code shouldBe HTTP_OK
                with(readZaakOpNaamInstelling()) {
                    getBoolean("isMailEnabled") shouldBe false
                    getBoolean("isDashboardEnabled") shouldBe false
                }
            }
        }
    }
})
