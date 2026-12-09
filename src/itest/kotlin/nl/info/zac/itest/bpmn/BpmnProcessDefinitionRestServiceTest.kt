/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest.bpmn

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.config.BEHEERDER_1
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.util.shouldEqualJsonIgnoringExtraneousFields
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_OK
import java.util.zip.ZipInputStream

class BpmnProcessDefinitionRestServiceTest : BehaviorSpec({
    val logger = KotlinLogging.logger {}
    val itestHttpClient = ItestHttpClient()

    given(
        """BPMN process definitions have been created in ZAC in the integration test setup phase
            and a beheerder is logged in"""
    ) {
        `when`("the process definitions are retrieved") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/bpmn-process-definitions",
                testUser = BEHEERDER_1
            )
            then("the response contains the BPMN process definitions that were just created") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody shouldEqualJsonIgnoringExtraneousFields """
                 [
                  {
                    "key": "closeZaakWithBrondatum",
                    "name": "Close Zaak With Brondatum",
                    "version": 1
                  },
                  {
                    "key": "itProcessDefinition",
                    "name": "Integration Tests BPMN Process Definition",
                    "version": 1
                  },
                  {
                    "key": "permissionCheckProcess",
                    "name": "Permission Check Process",
                    "version": 1
                  },
                  {
                    "key": "sendConfirmationEmailAndSignDocumentsProcess",
                    "name": "Send Confirmation Email And Sign Documents Process",
                    "version": 1
                  },
                  {
                    "key": "suspendResume",
                    "name": "Suspend & Resume",
                    "version": 1
                  },
                  {
                    "key": "userManagement",
                    "name": "User Management",
                    "version": 1
                  }
                ]
                """.trimIndent()
            }
        }
    }

    given(
        """BPMN process definitions have been created in ZAC in the integration test setup phase
            and a beheerder is logged in"""
    ) {
        `when`("the process definitions are retrieved with details") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/bpmn-process-definitions?details=true",
                testUser = BEHEERDER_1
            )
            then("the response contains the BPMN process definitions that were just created") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_OK
                responseBody shouldEqualJsonIgnoringExtraneousFields """
                 [
                  {
                    "key": "closeZaakWithBrondatum",
                    "name": "Close Zaak With Brondatum",
                    "version": 1,
                    "details": {
                      "isInUse": true,
                      "documentation": "Closes a zaak with the resultaattype and the optional brondatum of a form. Used in ZAC integration tests.",
                      "forms": [
                        {
                          "formKey": "closeZaakForm",
                          "title": "Close zaak form",
                          "isUploaded": true
                        }
                      ],
                      "orphanedForms": []
                    }
                  },
                  {
                    "key": "itProcessDefinition",
                    "name": "Integration Tests BPMN Process Definition",
                    "version": 1,
                    "details": {
                      "isInUse": true,
                      "documentation": "Simple BPMN process definition to test various functionalities. Used in ZAC integration tests.",
                      "forms": [
                        {
                          "formKey": "summaryForm",
                          "title": "Summary form",
                          "isUploaded": true
                        },
                        {
                          "formKey": "testForm",
                          "title": "Test form",
                          "isUploaded": true
                        }
                      ],
                      "orphanedForms": []
                    }
                  },
                  {
                    "key": "permissionCheckProcess",
                    "name": "Permission Check Process",
                    "version": 1,
                    "details": {
                      "isInUse": true,
                      "documentation": "Integration Test Process To Check Permissions",
                      "forms": [
                        {
                          "formKey": "chooseTestProcess",
                          "title": "Choose Test Process",
                          "isUploaded": true
                        }
                      ],
                      "orphanedForms": []
                    }
                  },
                  {
                    "key": "sendConfirmationEmailAndSignDocumentsProcess",
                    "name": "Send Confirmation Email And Sign Documents Process",
                    "version": 1,
                    "details": {
                      "isInUse": true,
                      "forms": [
                        {
                          "formKey": "selectDocumentsForm",
                          "title": "SelectDocumentsForm",
                          "isUploaded": true
                        },
                        {
                          "formKey": "signDocumentForm",
                          "title": "signDocumentForm",
                          "isUploaded": true
                        }
                      ],
                      "orphanedForms": []
                    }
                  },
                  {
                    "key": "suspendResume",
                    "name": "Suspend & Resume",
                    "version": 1,
                    "details": {
                      "isInUse": true,
                      "forms": [
                        {
                          "formKey": "suspendForm",
                          "title": "Suspend form",
                          "isUploaded": true
                        },
                        {
                          "formKey": "resumeForm",
                          "title": "Resume form",
                          "isUploaded": true
                        },
                        {
                          "formKey": "extendForm",
                          "title": "Extend form",
                          "isUploaded": true
                        }
                      ],
                      "orphanedForms": []
                    }
                  },
                  {
                    "key": "userManagement",
                    "name": "User Management",
                    "version": 1,
                    "details": {
                      "isInUse": true,
                      "forms": [
                        {
                          "formKey": "zaakDefaults",
                          "title": "Zaak defaults",
                          "isUploaded": true
                        },
                        {
                          "formKey": "hardCoded",
                          "title": "Hard-coded",
                          "isUploaded": true
                        },
                        {
                          "formKey": "userGroupSelection",
                          "title": "User and group selection",
                          "isUploaded": true
                        },
                        {
                          "formKey": "newZaakDefaults",
                          "title": "New Zaak Defaults",
                          "isUploaded": true
                        },
                        {
                          "formKey": "copyUserGroup",
                          "title": "Copy user and group",
                          "isUploaded": true
                        }
                      ],
                      "orphanedForms": []
                    }
                  }
                ]
                """.trimIndent()
            }
        }
    }

    given(
        """The process definition 'itProcessDefinition' with its task forms exists
            and a beheerder is logged in"""
    ) {
        `when`("the process definition 'itProcessDefinition' is downloaded") {
            val response = itestHttpClient.performGetRequest(
                url = "$ZAC_API_URI/bpmn-process-definitions/itProcessDefinition/download",
                testUser = BEHEERDER_1
            )
            then("the response is a zip attachment named after the process definition and its version") {
                response.code shouldBe HTTP_OK
                response.headers["Content-Type"] shouldBe "application/zip"
                response.headers["Content-Disposition"] shouldBe
                    """attachment; filename="itProcessDefinition-v1.zip""""
            }
            then("the zip contains the BPMN model and the task forms, without the folders they were uploaded from") {
                ZipInputStream(response.bodyAsBytes.inputStream()).use { zipInputStream ->
                    generateSequence { zipInputStream.nextEntry }
                        .map { it.name }
                        .toList()
                } shouldContainExactlyInAnyOrder listOf(
                    "itProcessDefinition.bpmn",
                    "testForm.json",
                    "summaryForm.json"
                )
            }
        }
    }

    given(
        "The in-use process definition 'itProcessDefinition' exists and a beheerder is logged in"
    ) {
        `when`("the process definition 'itProcessDefinition' is attempted to be deleted") {
            val response = itestHttpClient.performDeleteRequest(
                url = "$ZAC_API_URI/bpmn-process-definitions/itProcessDefinition",
                testUser = BEHEERDER_1
            )
            then("the response contains Bad Request") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_BAD_REQUEST
                responseBody shouldEqualJsonIgnoringExtraneousFields """
                    {
                      "message": "BPMN process definition 'itProcessDefinition' cannot be deleted as it is in use"
                    }
                """.trimIndent()
            }
        }
    }

    given("A beheerder is logged in") {
        `when`("a BPMN file whose executable process has no name is uploaded") {
            val processDefinitionContent = bpmnContent("<process id='processWithoutName' isExecutable='true'>")
            val response = itestHttpClient.performJSONPostRequest(
                url = "$ZAC_API_URI/bpmn-process-definitions",
                requestBodyAsString = """
                    {
                        "filename": "processWithoutName.bpmn",
                        "content": "$processDefinitionContent"
                    }
                """.trimIndent(),
                testUser = BEHEERDER_1
            )

            then("the upload is rejected with the error that the process definition has no name") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_BAD_REQUEST
                responseBody shouldEqualJsonIgnoringExtraneousFields """
                    {
                      "message": "msg.error.bpmn.processdefinition.name-missing"
                    }
                """.trimIndent()
            }
        }

        `when`("a BPMN file with two processes is uploaded") {
            val processDefinitionContent = bpmnContent(
                "<process id='firstProcess' name='First process' isExecutable='true'>",
                "<process id='secondProcess' name='Second process' isExecutable='true'>"
            )
            val response = itestHttpClient.performJSONPostRequest(
                url = "$ZAC_API_URI/bpmn-process-definitions",
                requestBodyAsString = """
                    {
                        "filename": "twoProcesses.bpmn",
                        "content": "$processDefinitionContent"
                    }
                """.trimIndent(),
                testUser = BEHEERDER_1
            )

            then("the upload is rejected with the error that the file contains more than one process") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_BAD_REQUEST
                responseBody shouldEqualJsonIgnoringExtraneousFields """
                    {
                      "message": "msg.error.bpmn.processdefinition.multiple-processes"
                    }
                """.trimIndent()
            }
        }

        `when`("a BPMN file with a service task that runs a shell command is uploaded") {
            val processDefinitionContent = "<?xml version='1.0' encoding='UTF-8'?>" +
                "<definitions xmlns='http://www.omg.org/spec/BPMN/20100524/MODEL' " +
                "xmlns:flowable='http://flowable.org/bpmn' targetNamespace='https://example.com/bpmn'>" +
                "<process id='shellProcess' name='Shell process' isExecutable='true'>" +
                "<startEvent id='start'/>" +
                "<sequenceFlow id='flow1' sourceRef='start' targetRef='shellTask'/>" +
                "<serviceTask id='shellTask' flowable:type='shell'>" +
                "<extensionElements>" +
                "<flowable:field name='command'><flowable:string>echo</flowable:string></flowable:field>" +
                "<flowable:field name='arg1'><flowable:string>zac-shell-test</flowable:string></flowable:field>" +
                "<flowable:field name='outputVariable'><flowable:string>out</flowable:string></flowable:field>" +
                "</extensionElements>" +
                "</serviceTask>" +
                "<sequenceFlow id='flow2' sourceRef='shellTask' targetRef='end'/>" +
                "<endEvent id='end'/>" +
                "</process></definitions>"
            val response = itestHttpClient.performJSONPostRequest(
                url = "$ZAC_API_URI/bpmn-process-definitions",
                requestBodyAsString = """
                    {
                        "filename": "shellProcess.bpmn",
                        "content": "$processDefinitionContent"
                    }
                """.trimIndent(),
                testUser = BEHEERDER_1
            )

            then("the upload is rejected with the element and the reason, so that the shell command cannot run") {
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }
                response.code shouldBe HTTP_BAD_REQUEST
                responseBody shouldEqualJsonIgnoringExtraneousFields """
                    {
                      "message": "msg.error.bpmn.processdefinition.not-allowed",
                      "exception": "'shellTask': service task of type 'shell' is not allowed"
                    }
                """.trimIndent()
            }
        }
    }
})

private fun bpmnContent(vararg processStartTags: String) =
    "<?xml version='1.0' encoding='UTF-8'?>" +
        "<definitions xmlns='http://www.omg.org/spec/BPMN/20100524/MODEL' targetNamespace='https://example.com/bpmn'>" +
        processStartTags.joinToString("") { "$it<startEvent id='start'/></process>" } +
        "</definitions>"
