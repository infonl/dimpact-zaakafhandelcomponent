/*
 * SPDX-FileCopyrightText: 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.inspectors.forAtLeastOne
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2000_01_01
import nl.info.zac.itest.config.ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
import nl.info.zac.itest.config.ItestConfiguration.OPEN_ZAAK_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.SCREEN_EVENT_TYPE_ZAAK_ROLLEN
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.util.ScreenEventStreamTestListener
import okhttp3.Headers
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

/**
 * This test tests the handling of zaak-update notifications, which should result in messages being sent to a
 * screen event stream listener.
 */
class NotificationZaakUpdateScreenEventStreamTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    lateinit var zaakUuid: UUID

    given(
        """A zaak exists and a screen event stream is connected for a raadpleger who may read this zaak"""
    ) {
        zacClient.createZaakAndRetrieve(
            zaakTypeUUID = ZAAKTYPE_CMMN_TEST_3_UUID,
            groupId = GROUP_BEHANDELAARS_TEST_1.name,
            groupName = GROUP_BEHANDELAARS_TEST_1.description,
            startDate = DATE_TIME_2000_01_01,
            testUser = BEHANDELAAR_1
        ).run {
            code shouldBe HTTP_OK
            JSONObject(bodyAsString).run {
                zaakUuid = getString("uuid").run(UUID::fromString)
            }
        }
        val screenEventStreamTestListener = ScreenEventStreamTestListener()
        itestHttpClient.connectNewScreenEventStream(
            url = ItestConfiguration.ZAC_SCREEN_EVENTS_URI,
            listener = screenEventStreamTestListener,
            testUser = RAADPLEGER_1
        )
        `when`("""a notification is sent to ZAC that the zaak in question has been updated""") {
            // wait a bit because it takes some time before the new screen event stream has been successfully created in ZAC
            eventually(30.seconds) {
                val response = itestHttpClient.performJSONPostRequest(
                    url = "$ZAC_API_URI/notificaties",
                    headers = Headers.headersOf(
                        "Content-Type",
                        "application/json",
                        "Authorization",
                        OPEN_NOTIFICATIONS_API_SECRET_KEY
                    ),
                    requestBodyAsString = JSONObject(
                        mapOf(
                            "kanaal" to "zaken",
                            "resource" to "zaak",
                            "resourceUrl" to "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid",
                            "hoofdObject" to "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid",
                            "actie" to "partial_update",
                            "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString(),
                            "kenmerken" to mapOf(
                                "zaaktype" to "$OPEN_ZAAK_BASE_URI/catalogi/api/v1/zaaktypen/$ZAAKTYPE_CMMN_TEST_3_UUID",
                                "bronorganisatie" to "123443210",
                                "vertrouwelijkheidaanduiding" to "openbaar"
                            )
                        )
                    ).toString()
                )
                response.code shouldBe HTTP_NO_CONTENT
                // because of the retries using eventually, we can end up with duplicate messages. that's ok.
                screenEventStreamTestListener.screenEventsFor("ZAAK", zaakUuid).shouldNotBeEmpty()
            }
        }
        then(
            """the response should be 'no content' and an event that the zaak has been updated should be sent to the screen event stream"""
        ) {
            screenEventStreamTestListener.screenEventsFor("ZAAK", zaakUuid).forAtLeastOne {
                it.getString("opcode") shouldBe "UPDATED"
            }
        }
    }

    given("""A screen event stream is connected for a raadpleger who may read the zaak""") {
        val screenEventStreamTestListener = ScreenEventStreamTestListener()
        itestHttpClient.connectNewScreenEventStream(
            url = ItestConfiguration.ZAC_SCREEN_EVENTS_URI,
            listener = screenEventStreamTestListener,
            testUser = RAADPLEGER_1
        )
        `when`("""a notification is sent to ZAC that a zaak-rol has been created""") {
            // wait a bit because it takes some time before the new screen event stream has been successfully created in ZAC
            eventually(30.seconds) {
                val response = itestHttpClient.performJSONPostRequest(
                    url = "$ZAC_API_URI/notificaties",
                    headers = Headers.headersOf(
                        "Content-Type",
                        "application/json",
                        "Authorization",
                        OPEN_NOTIFICATIONS_API_SECRET_KEY
                    ),
                    requestBodyAsString = JSONObject(
                        mapOf(
                            "kanaal" to "zaken",
                            "resource" to "rol",
                            // we use a random UUID for the role ID here; this is fine for this test
                            "resourceUrl" to "$OPEN_ZAAK_BASE_URI/zaken/api/v1/rollen/${UUID.randomUUID()}",
                            "hoofdObject" to "$OPEN_ZAAK_BASE_URI/zaken/api/v1/zaken/$zaakUuid",
                            "actie" to "create",
                            "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString(),
                            "kenmerken" to mapOf(
                                "zaaktype" to "$OPEN_ZAAK_BASE_URI/catalogi/api/v1/zaaktypen/$ZAAKTYPE_CMMN_TEST_3_UUID",
                                "bronorganisatie" to "123443210",
                                "vertrouwelijkheidaanduiding" to "openbaar"
                            )
                        )
                    ).toString()
                )
                response.code shouldBe HTTP_NO_CONTENT
                // because of the retries using eventually, we can end up with duplicate messages. that's ok.
                screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_ROLLEN, zaakUuid).shouldNotBeEmpty()
            }
        }
        then(
            """the response should be 'no content' and an event that the zaak-rol
                has been updated should be sent to the screen event stream"""
        ) {
            screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAAK_ROLLEN, zaakUuid).forAtLeastOne {
                it.getString("opcode") shouldBe "UPDATED"
            }
        }
    }
})
