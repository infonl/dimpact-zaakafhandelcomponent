/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.assertions.nondeterministic.eventuallyConfig
import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.TaskHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.BEHANDELAAR_1_EN_BRP_ZOEKER_2
import nl.info.zac.itest.config.BEHANDELAAR_2
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2000_01_01
import nl.info.zac.itest.config.ItestConfiguration.GREENMAIL_API_URI
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.TestUser
import nl.info.zac.itest.util.todayInZac
import okhttp3.Headers
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Isolate
class SignaleringRestServiceTaakSignaleringenTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val taskHelper = TaskHelper(zacClient)
    val recipient = BEHANDELAAR_1_EN_BRP_ZOEKER_2
    val behandelaarWithoutReadRight = BEHANDELAAR_2
    val afterThirtySeconds = eventuallyConfig {
        duration = 30.seconds
        interval = 500.milliseconds
    }

    given("Two behandelaars with the taak op naam signalering on their dashboard and a zaak with an unassigned task") {
        fun updateTaakOpNaamInstellingen(testUser: TestUser, isDashboardEnabled: Boolean, isMailEnabled: Boolean) =
            itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/signaleringen/instellingen",
                headers = Headers.headersOf("Content-Type", "application/json"),
                requestBodyAsString = JSONObject(
                    mapOf(
                        "isDashboardEnabled" to isDashboardEnabled,
                        "isMailEnabled" to isMailEnabled,
                        "subjecttype" to "TAAK",
                        "type" to "TAAK_OP_NAAM"
                    )
                ).toString(),
                testUser = testUser
            ).code shouldBe HTTP_OK

        fun listTaakOpNaamSignaleringTaskIds(testUser: TestUser) =
            itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/signaleringen/taken/TAAK_OP_NAAM",
                testUser = testUser
            ).run {
                logger.info { "Response: $bodyAsString" }
                code shouldBe HTTP_OK
                JSONArray(bodyAsString).let { taken ->
                    (0 until taken.length()).map { taken.getJSONObject(it).getString("id") }
                }
            }

        updateTaakOpNaamInstellingen(recipient, isDashboardEnabled = true, isMailEnabled = false)
        updateTaakOpNaamInstellingen(behandelaarWithoutReadRight, isDashboardEnabled = true, isMailEnabled = true)
        lateinit var zaakUuid: UUID
        lateinit var zaakIdentificatie: String
        zacClient.createZaakAndRetrieve(
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            startDate = DATE_TIME_2000_01_01,
            testUser = BEHANDELAAR_1
        ).run {
            logger.info { "Response: $bodyAsString" }
            code shouldBe HTTP_OK
            JSONObject(bodyAsString).run {
                zaakUuid = getString("uuid").run(UUID::fromString)
                zaakIdentificatie = getString("identificatie")
            }
        }
        val taskId = taskHelper.startAanvullendeInformatieTaskForZaak(
            zaakUuid = zaakUuid,
            zaakIdentificatie = zaakIdentificatie,
            fatalDate = todayInZac().plusWeeks(1),
            group = GROUP_BEHANDELAARS_TEST_1,
            testUser = BEHANDELAAR_1
        )

        fun assignTaskTo(assignee: TestUser) =
            itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/taken/toekennen",
                requestBodyAsString = """
                    {
                        "taakId": "$taskId",
                        "zaakUuid": "$zaakUuid",
                        "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "behandelaarId": "${assignee.username}",
                        "reden": "fakeReason"
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            ).code shouldBe HTTP_NO_CONTENT

        `when`("the task is assigned to a behandelaar who may read it") {
            assignTaskTo(recipient)

            then("the task is listed in the taak op naam signaleringen of that behandelaar") {
                eventually(afterThirtySeconds) {
                    listTaakOpNaamSignaleringTaskIds(recipient) shouldContain taskId
                }
            }
        }

        `when`("the task is assigned to a behandelaar who may not read it") {
            assignTaskTo(behandelaarWithoutReadRight)
            eventually(afterThirtySeconds) {
                itestHttpClient.performGetRequest(
                    url = "$GREENMAIL_API_URI/user/${behandelaarWithoutReadRight.email}/messages/"
                ).run {
                    code shouldBe HTTP_OK
                    JSONArray(bodyAsString).let { mails ->
                        (0 until mails.length()).map { mails.getJSONObject(it).getString("subject") }
                    } shouldContain "Nieuwe taak op jouw naam voor een $ZAAKTYPE_CMMN_TEST_2_DESCRIPTION-zaak"
                }
            }

            then("the task is not listed in the taak op naam signaleringen of that behandelaar") {
                listTaakOpNaamSignaleringTaskIds(behandelaarWithoutReadRight) shouldNotContain taskId
            }
        }

        `when`("the taak op naam signalering is turned off again") {
            then("both behandelaars have it off") {
                updateTaakOpNaamInstellingen(recipient, isDashboardEnabled = false, isMailEnabled = false)
                updateTaakOpNaamInstellingen(
                    behandelaarWithoutReadRight,
                    isDashboardEnabled = false,
                    isMailEnabled = false
                )
            }
        }
    }
})
