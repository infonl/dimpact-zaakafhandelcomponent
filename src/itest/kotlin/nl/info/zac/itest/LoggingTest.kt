/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ZaakHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.COORDINATOR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.TEST_PERSON_HENDRIKA_JANSE_BIRTHDATE
import nl.info.zac.itest.config.ItestConfiguration.TEST_PERSON_HENDRIKA_JANSE_BSN
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.ItestKindStack
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.config.RECORDMANAGER_2
import nl.info.zac.itest.util.ExpectedLogRecord
import nl.info.zac.itest.util.newLogsSince
import nl.info.zac.itest.util.shouldContainLogRecord
import nl.info.zac.itest.util.zacContainerLogs
import okhttp3.Headers
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import kotlin.time.Duration.Companion.seconds

const val NUMBER_OF_LOG_LINES = 10
private const val PERSONAL_DATA_MASKING_FILTER = "personalDataMaskingFilter"
private const val MASKED_TEST_PERSON_HENDRIKA_JANSE_BSN = "******896"
private const val BRP_PERSONEN_PATH = "/haalcentraal/api/brp/personen"
private const val ZAC_LOGGER = "nl.info"
private const val RECORDMANAGER_2_KEYCLOAK_USER_ID = "ff14aff2-fe5b-44b8-8d81-89f4c41e7dbc"

@Isolate
class LoggingTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()
    val zaakHelper = ZaakHelper(ZacClient(itestHttpClient))

    given("ZAC Docker container is running") {
        `when`("the ZAC container log output is retrieved") {
            val jsonLogLines = zacContainerLogs()
                .lines()
                .filter { it.trimStart().startsWith("{") }
            logger.info { "Found ${jsonLogLines.size} JSON log lines in ZAC container output" }

            then("log lines should be structured as valid JSON with required fields including service metadata") {
                jsonLogLines.isNotEmpty() shouldBe true

                jsonLogLines.take(NUMBER_OF_LOG_LINES).forEach { line ->
                    val logEntry = JSONObject(line)
                    logEntry.has("timestamp") shouldBe true
                    logEntry.has("level") shouldBe true
                    logEntry.has("message") shouldBe true
                    logEntry.has("loggerName") shouldBe true
                    logEntry.getString("service") shouldBe "zac"
                }
            }
        }
    }

    given("ZAC Docker container is running in the WildFly server of the ZAC Docker image") {
        `when`("the configuration of the console log handler and its filter is read") {
            val filterSpec = ItestKindStack.runZacCliCommand(
                "/subsystem=logging/console-handler=CONSOLE:read-attribute(name=filter-spec)"
            )
            val filter = ItestKindStack.runZacCliCommand(
                "/subsystem=logging/filter=$PERSONAL_DATA_MASKING_FILTER:read-resource"
            )
            val namedFormatter = ItestKindStack.runZacCliCommand(
                "/subsystem=logging/console-handler=CONSOLE:read-attribute(name=named-formatter)"
            )
            val formatter = ItestKindStack.runZacCliCommand(
                "/subsystem=logging/custom-formatter=JSON:read-resource"
            )

            then("the console log handler masks the personal data with the filter of the ZAC logging filter module") {
                filterSpec.opt("result") shouldBe PERSONAL_DATA_MASKING_FILTER
                filter.getJSONObject("result").run {
                    getString("class") shouldBe "nl.info.zac.logfilter.PersonalDataMaskingLogFilter"
                    getString("module") shouldBe "nl.info.zac.logfilter"
                }
            }

            then("the console log handler writes JSON with the formatter of the ZAC logging filter module") {
                namedFormatter.opt("result") shouldBe "JSON"
                formatter.getJSONObject("result").run {
                    getString("class") shouldBe "nl.info.zac.logfilter.ZacJsonFormatter"
                    getString("module") shouldBe "nl.info.zac.logfilter"
                }
            }
        }
    }

    given(
        "ZAC Docker container is running, a person with a BSN and a date of birth exists in the BRP, " +
            "and all logging of ZAC is at level FINE"
    ) {
        `when`("the person is looked up in the BRP by BSN") {
            val logsBeforeLookup = zacContainerLogs()
            val consoleLogLevel = ItestKindStack.runZacCliCommand(
                "/subsystem=logging/console-handler=CONSOLE:read-attribute(name=level)"
            ).getString("result")
            val response = try {
                ItestKindStack.runZacCliCommand("/subsystem=logging/logger=$ZAC_LOGGER:add(level=FINE)")
                ItestKindStack.runZacCliCommand(
                    "/subsystem=logging/console-handler=CONSOLE:write-attribute(name=level,value=FINE)"
                )
                itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/klanten/personen",
                    headers = Headers.Builder().add("X-ZAAKTYPE-UUID", "$ZAAKTYPE_CMMN_TEST_3_UUID").build(),
                    requestBodyAsString = """{ "bsn": "$TEST_PERSON_HENDRIKA_JANSE_BSN" }""",
                    testUser = RAADPLEGER_1
                )
            } finally {
                ItestKindStack.runZacCliCommand(
                    "/subsystem=logging/console-handler=CONSOLE:write-attribute(name=level,value=$consoleLogLevel)"
                )
                ItestKindStack.runZacCliCommand("/subsystem=logging/logger=$ZAC_LOGGER:remove")
            }
            val logsOfLookup = zacContainerLogs().newLogsSince(logsBeforeLookup)

            then(
                "the logs contain neither the BSN, plain or masked, nor the date of birth nor the path of the BRP call"
            ) {
                response.code shouldBe HTTP_OK
                logsOfLookup shouldNotContain TEST_PERSON_HENDRIKA_JANSE_BSN
                logsOfLookup shouldNotContain MASKED_TEST_PERSON_HENDRIKA_JANSE_BSN
                logsOfLookup shouldNotContain TEST_PERSON_HENDRIKA_JANSE_BIRTHDATE
                logsOfLookup shouldNotContain BRP_PERSONEN_PATH
            }

            then(
                "the request is logged as one record of its unit of work with its fields at the top, without a " +
                    "record per log event, next to a record of its own when the request logs the employee in"
            ) {
                val logRecords = logsOfLookup.lines()
                    .filter { it.trimStart().startsWith("{") }
                    .map(::JSONObject)
                val unitOfWorkRecord = logRecords.single { it.optString("path") == "/rest/klanten/personen" }
                unitOfWorkRecord.getString("event") shouldBe "UnitOfWorkCompleted"
                unitOfWorkRecord.getString("unitOfWorkType") shouldBe "REST_REQUEST"
                unitOfWorkRecord.getInt("httpStatus") shouldBe HTTP_OK
                unitOfWorkRecord.getString("outcome") shouldBe "SUCCESS"
                unitOfWorkRecord.has("mdc") shouldBe false
                logRecords
                    .filter { it.optString("requestId") == unitOfWorkRecord.getString("requestId") }
                    .map { it.getString("event") }
                    .filterNot { it == "UserLoggedIn" } shouldBe listOf("UnitOfWorkCompleted")
            }
        }
    }

    given("A zaak, and an employee who is not in the behandelaar group and who has never logged in to ZAC") {
        val (_, zaakUuid) = zaakHelper.createZaak(
            zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
            testUser = BEHANDELAAR_1
        )

        `when`("a coordinator assigns the zaak from the werklijst to that employee and that group") {
            val logsBeforeAssignment = zacContainerLogs()
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/zaken/lijst/verdelen",
                requestBodyAsString = """
                    {
                        "uuids": [ "$zaakUuid" ],
                        "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "behandelaarGebruikersnaam": "${RECORDMANAGER_2.username}",
                        "reden": "fakeReason"
                    }
                """.trimIndent(),
                testUser = COORDINATOR_1
            )

            then("the skipped assignment is logged with the Keycloak user ID of the employee") {
                response.code shouldBe HTTP_NO_CONTENT
                eventually(10.seconds) {
                    zacContainerLogs().newLogsSince(logsBeforeAssignment).shouldContainLogRecord(
                        ExpectedLogRecord("EmployeeNotInGroup for ${RECORDMANAGER_2.username}") {
                            it.optJSONObject("mdc")?.run {
                                optString("event") == "EmployeeNotInGroup" &&
                                    optString("assignee") == RECORDMANAGER_2_KEYCLOAK_USER_ID
                            } == true
                        }
                    )
                }
            }
        }
    }
})
