/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.config.BEHEERDER_1
import nl.info.zac.itest.config.ItestConfiguration.INFORMATIE_OBJECT_TYPE_BIJLAGE_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_1_ID
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_1_NAME
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_1_TEMPLATE_1_ID
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_1_TEMPLATE_1_NAME
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_1_TEMPLATE_2_ID
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_1_TEMPLATE_2_NAME
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_2_ID
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_2_NAME
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_2_TEMPLATE_1_ID
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_2_TEMPLATE_1_NAME
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_2_TEMPLATE_2_ID
import nl.info.zac.itest.config.SMART_DOCUMENTS_GROUP_2_TEMPLATE_2_NAME
import nl.info.zac.itest.config.SMART_DOCUMENTS_ROOT_GROUP_ID
import nl.info.zac.itest.config.SMART_DOCUMENTS_ROOT_GROUP_NAME
import nl.info.zac.itest.config.SMART_DOCUMENTS_ROOT_TEMPLATE_1_ID
import nl.info.zac.itest.config.SMART_DOCUMENTS_ROOT_TEMPLATE_1_NAME
import nl.info.zac.itest.config.SMART_DOCUMENTS_ROOT_TEMPLATE_2_ID
import nl.info.zac.itest.config.SMART_DOCUMENTS_ROOT_TEMPLATE_2_NAME
import nl.info.zac.itest.config.SMART_DOCUMENTS_TEMPLATE_MAPPINGS
import nl.info.zac.itest.util.shouldEqualJsonIgnoringOrder
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.util.UUID

@Isolate
class ZaaktypeCmmnConfigurationRestServiceSmartDocumentsTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()

    given(
        """
        ZAC Docker container is running and zaaktypeCmmnConfiguration have been created,
        and a beheerder is logged in
        """
    ) {
        `when`("the list SmartDocuments templates endpoint is called") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaakafhandelparameters/smartdocuments-templates",
                testUser = BEHEERDER_1
            )

            then("the response should be ok") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody shouldEqualJsonIgnoringOrder """
                [
                  {
                    "groups": [
                      {
                        "groups": [],
                        "id": "$SMART_DOCUMENTS_GROUP_1_ID",
                        "name": "$SMART_DOCUMENTS_GROUP_1_NAME",
                        "templates": [
                          {
                            "id": "$SMART_DOCUMENTS_GROUP_1_TEMPLATE_1_ID",
                            "name": "$SMART_DOCUMENTS_GROUP_1_TEMPLATE_1_NAME"
                          },
                          {
                            "id": "$SMART_DOCUMENTS_GROUP_1_TEMPLATE_2_ID",
                            "name": "$SMART_DOCUMENTS_GROUP_1_TEMPLATE_2_NAME"
                          }
                        ]
                      },
                      {
                        "groups": [],
                        "id": "$SMART_DOCUMENTS_GROUP_2_ID",
                        "name": "$SMART_DOCUMENTS_GROUP_2_NAME",
                        "templates": [
                          {
                            "id": "$SMART_DOCUMENTS_GROUP_2_TEMPLATE_1_ID",
                            "name": "$SMART_DOCUMENTS_GROUP_2_TEMPLATE_1_NAME"
                          },
                          {
                            "id": "$SMART_DOCUMENTS_GROUP_2_TEMPLATE_2_ID",
                            "name": "$SMART_DOCUMENTS_GROUP_2_TEMPLATE_2_NAME"
                          }
                        ]
                      }
                    ],
                    "id": "$SMART_DOCUMENTS_ROOT_GROUP_ID",
                    "name": "$SMART_DOCUMENTS_ROOT_GROUP_NAME",
                    "templates": [
                      {
                        "id": "$SMART_DOCUMENTS_ROOT_TEMPLATE_1_ID",
                        "name": "$SMART_DOCUMENTS_ROOT_TEMPLATE_1_NAME"
                      },
                      {
                        "id": "$SMART_DOCUMENTS_ROOT_TEMPLATE_2_ID",
                        "name": "$SMART_DOCUMENTS_ROOT_TEMPLATE_2_NAME"
                      }
                    ]
                  }
                ]
                """.trimIndent()
            }
        }

        `when`("the list SmartDocuments template names endpoint is called") {
            val response = itestHttpClient.performPutRequest(
                url = "$ZAC_API_URI/zaakafhandelparameters/smartdocuments-group-template-names",
                requestBodyAsString = """
                    {
                        "path": [ "$SMART_DOCUMENTS_ROOT_GROUP_NAME", "$SMART_DOCUMENTS_GROUP_1_NAME" ]
                    }
                """.trimIndent(),
                testUser = BEHEERDER_1
            )

            then("the response should be ok") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody shouldEqualJsonIgnoringOrder """
                [ "$SMART_DOCUMENTS_GROUP_1_TEMPLATE_1_NAME", "$SMART_DOCUMENTS_GROUP_1_TEMPLATE_2_NAME" ]                    
                """.trimIndent()
            }
        }

        `when`("the create mapping endpoint is called with correct payload") {
            val smartDocumentsZaakafhandelParametersUrl = "$ZAC_API_URI/zaakafhandelparameters/" +
                "$ZAAKTYPE_CMMN_TEST_3_UUID/smartdocuments-templates-mapping"
            val storeResponse = itestHttpClient.performJSONPostRequest(
                url = smartDocumentsZaakafhandelParametersUrl,
                requestBodyAsString = SMART_DOCUMENTS_TEMPLATE_MAPPINGS,
                testUser = BEHEERDER_1
            )
            val storeBody = storeResponse.bodyAsString
            logger.info { "Response: $storeBody" }
            storeResponse.code shouldBe HTTP_NO_CONTENT

            and("then the mapping is fetched back") {
                val fetchResponse = itestHttpClient.performGetRequest(
                    url = smartDocumentsZaakafhandelParametersUrl,
                    testUser = BEHEERDER_1
                )

                then("the data is fetched correctly") {
                    val fetchResponseBody = fetchResponse.bodyAsString
                    logger.info { "Response: $fetchResponseBody" }

                    fetchResponse.code shouldBe HTTP_OK
                    fetchResponseBody shouldEqualJsonIgnoringOrder SMART_DOCUMENTS_TEMPLATE_MAPPINGS
                }
            }
        }

        `when`("the create mapping endpoint is called for a zaaktype UUID that has no zaaktype configuration") {
            val unknownZaaktypeUuid = UUID.randomUUID()
            val storeResponse = itestHttpClient.performJSONPostRequest(
                url = "$ZAC_API_URI/zaakafhandelparameters/$unknownZaaktypeUuid/smartdocuments-templates-mapping",
                requestBodyAsString = SMART_DOCUMENTS_TEMPLATE_MAPPINGS,
                testUser = BEHEERDER_1
            )
            val storeResponseBody = storeResponse.bodyAsString
            logger.info { "Response: $storeResponseBody" }
            val fetchResponse = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/zaakafhandelparameters/$ZAAKTYPE_CMMN_TEST_3_UUID/smartdocuments-templates-mapping",
                testUser = BEHEERDER_1
            )

            then(
                """the request is not found with the error code of a missing zaaktype configuration, and the mapping of
                a configured zaaktype is unchanged"""
            ) {
                storeResponse.code shouldBe HTTP_NOT_FOUND
                storeResponseBody shouldBe """{"message":"msg.error.zaaktype.configuration.not.found"}"""
                fetchResponse.code shouldBe HTTP_OK
                fetchResponse.bodyAsString shouldEqualJsonIgnoringOrder SMART_DOCUMENTS_TEMPLATE_MAPPINGS
            }
        }

        `when`("the create mapping endpoint is called with invalid payload") {
            val smartDocumentsZaakafhandelParametersUrl = "$ZAC_API_URI/zaakafhandelparameters/" +
                "$ZAAKTYPE_CMMN_TEST_3_UUID/smartdocuments-templates-mapping"
            val restTemplateGroups = """
            [
              {
                "id": "$SMART_DOCUMENTS_ROOT_GROUP_ID",
                "name": "$SMART_DOCUMENTS_ROOT_GROUP_NAME",
                "groups": [
                  {
                    "groups": [],
                    "id": "$SMART_DOCUMENTS_GROUP_1_ID",
                    "name": "group A",
                    "templates": [
                      {
                        "id": "4",
                        "name": "group A template 1",
                        "informatieObjectTypeUUID": "$INFORMATIE_OBJECT_TYPE_BIJLAGE_UUID"
                      }
                    ]
                  }
                ],
                "templates": [
                  {
                    "id": "$SMART_DOCUMENTS_ROOT_TEMPLATE_1_ID",
                    "name": "$SMART_DOCUMENTS_ROOT_TEMPLATE_1_NAME",
                    "informatieObjectTypeUUID": "$INFORMATIE_OBJECT_TYPE_BIJLAGE_UUID"
                  }
                ]
              }
            ]
            """.trimIndent()
            val storeResponse = itestHttpClient.performJSONPostRequest(
                url = smartDocumentsZaakafhandelParametersUrl,
                requestBodyAsString = restTemplateGroups,
                testUser = BEHEERDER_1
            )

            then("the request errors") {
                val storeResponseBody = storeResponse.bodyAsString
                logger.info { "Response: $storeResponseBody" }

                storeResponse.code shouldBe HTTP_INTERNAL_ERROR
                storeResponseBody shouldBe """{"message":"msg.error.smartdocuments.not.configured"}"""
            }
        }
    }
})
