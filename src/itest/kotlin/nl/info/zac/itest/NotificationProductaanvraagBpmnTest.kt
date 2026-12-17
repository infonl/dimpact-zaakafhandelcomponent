/*
 * SPDX-FileCopyrightText: 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeAtLeast
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration
import nl.info.zac.itest.config.ItestConfiguration.CONFIG_GEMEENTE_NAAM
import nl.info.zac.itest.config.ItestConfiguration.GREENMAIL_API_URI
import nl.info.zac.itest.config.ItestConfiguration.OBJECTS_BASE_URI
import nl.info.zac.itest.config.ItestConfiguration.OBJECTTYPE_UUID_PRODUCTAANVRAAG_DIMPACT
import nl.info.zac.itest.config.ItestConfiguration.OBJECT_PRODUCTAANVRAAG_BPMN_1_BRON_KENMERK
import nl.info.zac.itest.config.ItestConfiguration.OBJECT_PRODUCTAANVRAAG_BPMN_1_UUID
import nl.info.zac.itest.config.ItestConfiguration.OPEN_FORMULIEREN_FORMULIER_BRON_NAAM
import nl.info.zac.itest.config.ItestConfiguration.OPEN_NOTIFICATIONS_API_SECRET_KEY
import nl.info.zac.itest.config.ItestConfiguration.TEST_GEMEENTE_EMAIL_ADDRESS
import nl.info.zac.itest.config.ItestConfiguration.TEST_VESTIGING_EMAIL
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_1_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_1_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_PRODUCTAANVRAAG_BPMN_IDENTIFICATION
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_PRODUCTAANVRAAG_BPMN_UITERLIJKE_EINDDATUM_AFDOENING
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.util.awaitNotificationsHandled
import nl.info.zac.itest.util.shouldEqualJsonIgnoringExtraneousFields
import okhttp3.Headers
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

/**
 * This test tests the productaanvraag flow in ZAC for BPMN zaaktypes.
 * The productaanvraag flow starts with a received productaanvraag notification.
 */
@Suppress("LargeClass")
class NotificationProductaanvraagBpmnTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()
    lateinit var zaakProductaanvraagUuid: UUID

    given(
        """
        A productaanvraag object exists in Objecten with a productaanvraag type and an initiator that is a vestiging
        with an email address, and a BPMN zaaktype configuration exists in ZAC for the same productaanvraag type with
        an enabled automatic confirmation of receipt that uses the 'Ontvangstbevestiging' template and the gemeente as
        sender
            """
    ) {
        `when`(
            """
            the notificaties endpoint is called with a 'create productaanvraag' payload with authentication header
            and initiator of type 'BSN'
                """
        ) {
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
                        "kanaal" to "objecten",
                        "resource" to "object",
                        "resourceUrl" to "$OBJECTS_BASE_URI/$OBJECT_PRODUCTAANVRAAG_BPMN_1_UUID",
                        "hoofdObject" to "$OBJECTS_BASE_URI/$OBJECT_PRODUCTAANVRAAG_BPMN_1_UUID",
                        "actie" to "create",
                        "aanmaakdatum" to ZonedDateTime.now(ZoneId.of("UTC")).toString(),
                        "kenmerken" to mapOf(
                            "objectType" to "$OBJECTS_BASE_URI/$OBJECTTYPE_UUID_PRODUCTAANVRAAG_DIMPACT"
                        )
                    )
                ).toString()
            )
            awaitNotificationsHandled("$OBJECTS_BASE_URI/$OBJECT_PRODUCTAANVRAAG_BPMN_1_UUID")
            logger.info { "Requested product aanvraag: $OBJECT_PRODUCTAANVRAAG_BPMN_1_UUID" }

            then(
                """the response should be 'no content', a zaak should be created in OpenZaak
                    using the BPMN-configured zaaktype and a BPMN process should be started in ZAC"""
            ) {
                response.code shouldBe HTTP_NO_CONTENT

                itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaken/zaak/id/$ZAAK_PRODUCTAANVRAAG_BPMN_IDENTIFICATION",
                    testUser = RAADPLEGER_1
                ).let { getZaakResponse ->
                    val responseBody = getZaakResponse.bodyAsString
                    logger.info { "Response: $responseBody" }
                    with(JSONObject(responseBody)) {
                        getJSONObject("zaaktype").getString("uuid") shouldBe ZAAKTYPE_BPMN_TEST_1_UUID.toString()
                        getJSONObject("zaaktype").getString("omschrijving") shouldBe ZAAKTYPE_BPMN_TEST_1_DESCRIPTION
                        getJSONObject("groep").getString("id") shouldBe GROUP_BEHANDELAARS_TEST_1.name
                        getJSONObject("behandelaar").getString("username") shouldBe BEHANDELAAR_1.username
                        getBoolean("isOpen") shouldBe true
                        getBoolean("isProcesGestuurd") shouldBe true
                        getBoolean("isOntvangstbevestigingVerstuurd") shouldBe true
                        getString("communicatiekanaal") shouldBe "E-formulier"
                        getString("uiterlijkeEinddatumAfdoening") shouldBe ZAAK_PRODUCTAANVRAAG_BPMN_UITERLIJKE_EINDDATUM_AFDOENING
                        getString("toelichting") shouldBe "Aangemaakt vanuit $OPEN_FORMULIEREN_FORMULIER_BRON_NAAM " +
                            "met kenmerk '$OBJECT_PRODUCTAANVRAAG_BPMN_1_BRON_KENMERK'."
                        zaakProductaanvraagUuid = getString("uuid").let(UUID::fromString)
                        with(getJSONObject("zaakdata")) {
                            getString("zaakBehandelaar") shouldBe BEHANDELAAR_1.username
                            getString("zaakCommunicatiekanaal") shouldBe "E-formulier"
                            getString("zaakGroep") shouldBe GROUP_BEHANDELAARS_TEST_1.name
                        }
                    }
                }
            }

            and("ZAC sent one confirmation of receipt with the configured template and sender to the initiator") {
                val receivedMailsResponse = itestHttpClient.performGetRequest(
                    url = "$GREENMAIL_API_URI/user/$TEST_VESTIGING_EMAIL/messages/"
                )
                logger.info { "Response: ${receivedMailsResponse.bodyAsString}" }
                receivedMailsResponse.code shouldBe HTTP_OK

                val receivedMails = JSONArray(receivedMailsResponse.bodyAsString)
                val confirmationMails = (0 until receivedMails.length()).map { receivedMails.getJSONObject(it) }
                    .filter {
                        it.getString("subject").contains(
                            "Ontvangstbevestiging van zaak $ZAAK_PRODUCTAANVRAAG_BPMN_IDENTIFICATION"
                        )
                    }
                confirmationMails shouldHaveSize 1
                with(confirmationMails.single().getString("mimeMessage")) {
                    shouldContain("From: $CONFIG_GEMEENTE_NAAM <$TEST_GEMEENTE_EMAIL_ADDRESS>")
                    shouldContain("Wij hebben uw verzoek ontvangen en deze op")
                }
            }

            and("the get betrokkene endpoint is called for the BPMN zaak created from the productaanvraag") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaken/zaak/$zaakProductaanvraagUuid/betrokkene",
                    testUser = RAADPLEGER_1
                )

                then("the response should be a 200 HTTP response with a list consisting of the betrokkenen") {
                    response.code shouldBe HTTP_OK
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    responseBody shouldEqualJsonIgnoringExtraneousFields """
                    [ {
                      "bsn" : "999992958",
                      "roltoelichting" : "Overgenomen vanuit de product aanvraag",
                      "roltype" : "Plaatsvervanger",
                      "type" : "NATUURLIJK_PERSOON"
                    }, {
                      "bsn" : "999991838",
                      "roltoelichting" : "Overgenomen vanuit de product aanvraag",
                      "roltype" : "Bewindvoerder",
                      "type" : "NATUURLIJK_PERSOON"
                    }, {
                      "bsn" : "999991838",
                      "roltoelichting" : "Overgenomen vanuit de product aanvraag",
                      "roltype" : "Medeaanvrager",
                      "type" : "NATUURLIJK_PERSOON"
                    } ]
                    """.trimIndent()
                }

                and("the send email service task sent an email to show that the functional user has permission to do so") {
                    val receivedMailsResponse = itestHttpClient.performGetRequest(
                        url = "${ItestConfiguration.GREENMAIL_API_URI}/user/productaanvraag-test-1@example.com/messages/",
                        testUser = BEHANDELAAR_1
                    )
                    receivedMailsResponse.code shouldBe HttpURLConnection.HTTP_OK

                    val receivedMails = JSONArray(receivedMailsResponse.bodyAsString)
                    with(receivedMails) {
                        length() shouldBeAtLeast 1
                        with(getJSONObject(0)) {
                            getString("subject") shouldContain "Ontvangstbevestiging van zaak ZAAK-"
                        }
                    }
                }
            }
        }
    }
})
