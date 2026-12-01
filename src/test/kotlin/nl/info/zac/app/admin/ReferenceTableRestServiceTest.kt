/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.app.admin

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import nl.info.zac.admin.ReferenceTableAdminService
import nl.info.zac.admin.ReferenceTableService
import nl.info.zac.admin.exception.ReferenceTableNotFoundException
import nl.info.zac.admin.model.ReferenceTable
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.BRP_DOELBINDING_RAADPLEEG_WAARDE
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.BRP_DOELBINDING_ZOEK_WAARDE
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.BRP_VERWERKINGSREGISTER_WAARDE
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.COMMUNICATIEKANAAL
import nl.info.zac.admin.model.ReferenceTable.SystemReferenceTable.SERVER_ERROR_ERROR_PAGINA_TEKST
import nl.info.zac.admin.model.createReferenceTable
import nl.info.zac.admin.model.createReferenceTableValue
import nl.info.zac.app.admin.model.createRestReferenceTableUpdate
import nl.info.zac.app.admin.model.createRestReferenceTableValue
import nl.info.zac.event.EventingService
import nl.info.zac.exception.ErrorCode.ERROR_CODE_REFERENCE_TABLE_SYSTEM_VALUES_CANNOT_BE_CHANGED
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.policy.PolicyService

class ReferenceTableRestServiceTest : BehaviorSpec({
    val referenceTableService = mockk<ReferenceTableService>()
    val referenceTableAdminService = mockk<ReferenceTableAdminService>()
    val policyService = mockk<PolicyService>()
    val eventingService = mockk<EventingService>(relaxed = true)
    val referenceTableRestService = ReferenceTableRestService(
        referenceTableService,
        referenceTableAdminService,
        policyService,
        eventingService
    )

    afterEach {
        checkUnnecessaryStub()
    }

    context("Read a reference table by a caller-supplied id or code") {
        given("No reference table exists for the given id") {
            val id = 1234L
            every { policyService.readOverigeRechten().canBeheren } returns true
            every { referenceTableService.readReferenceTable(id) } throws ReferenceTableNotFoundException(id)

            `when`("the reference table is requested by id") {
                val exception = shouldThrow<ReferenceTableNotFoundException> {
                    referenceTableRestService.readReferenceTableById(id)
                }

                then("it should propagate ReferenceTableNotFoundException, which maps to a 404") {
                    exception.message shouldBe "No reference table found with id '$id'"
                }
            }
        }

        given("No reference table exists for the given code") {
            val code = "fakeCode"
            every {
                referenceTableService.readReferenceTable(code)
            } throws ReferenceTableNotFoundException("No reference table found with code '$code'")

            `when`("the reference table is requested by code") {
                val exception = shouldThrow<ReferenceTableNotFoundException> {
                    referenceTableRestService.readReferenceTableByCode(code)
                }

                then("it should propagate ReferenceTableNotFoundException, which maps to a 404") {
                    exception.message shouldBe "No reference table found with code '$code'"
                }
            }
        }
    }

    context("List communication channels") {
        given("Two communication channels including E-formulier") {
            val referenceTable = createReferenceTable(
                id = 1L,
                code = "fakeCode",
                name = "fakeName"
            )
            val referenceValue1 = "fakeValue1"
            val referenceValue2 = "E-formulier"
            val referenceTableValue1 = createReferenceTableValue(
                id = 1L,
                name = referenceValue1,
                sortOrder = 1
            )
            val referenceTableValue2 = createReferenceTableValue(
                id = 2L,
                name = referenceValue2,
                sortOrder = 2
            )
            val referenceTableValues = listOf(
                referenceTableValue1,
                referenceTableValue2
            )
            referenceTable.values = referenceTableValues.toMutableList()
            every { referenceTableService.readSystemReferenceTable(COMMUNICATIEKANAAL) } returns referenceTable

            `when`("the communication channels are retrieved including E-formulier") {
                val communicationChannels = referenceTableRestService.listCommunicationChannels(true)

                then("the communication channels are returned successfully including E-formulier") {
                    communicationChannels.size shouldBe referenceTableValues.size
                    communicationChannels[0] shouldBe referenceValue1
                    communicationChannels[1] shouldBe referenceValue2
                }
            }

            `when`("the communication channels are retrieved excluding E-formulier") {
                val communicationChannels = referenceTableRestService.listCommunicationChannels(false)

                then("the communication channels are returned successfully excluding E-formulier") {
                    communicationChannels.size shouldBe referenceTableValues.size - 1
                    communicationChannels[0] shouldBe referenceValue1
                }
            }
        }
    }

    context("List server error page texts") {
        given("Two server error page texts") {
            val referenceTable = createReferenceTable(
                id = 1L,
                code = "fakeCode",
                name = "fakeName"
            )
            val referenceValue1 = "fakeValue1"
            val referenceValue2 = "fakeValue2"
            val referenceTableValue1 = createReferenceTableValue(
                id = 1L,
                name = referenceValue1,
                sortOrder = 1
            )
            val referenceTableValue2 = createReferenceTableValue(
                id = 2L,
                name = referenceValue2,
                sortOrder = 2
            )
            val referenceTableValues = listOf(
                referenceTableValue1,
                referenceTableValue2
            )
            referenceTable.values = referenceTableValues.toMutableList()

            every { referenceTableService.readSystemReferenceTable(SERVER_ERROR_ERROR_PAGINA_TEKST) } returns referenceTable

            `when`("the server error page texts are retrieved") {
                val serverErrorPageTexts = referenceTableRestService.listServerErrorPageTexts()

                then("the server error page texts are returned") {
                    serverErrorPageTexts.size shouldBe referenceTableValues.size
                    serverErrorPageTexts[0] shouldBe referenceValue1
                    serverErrorPageTexts[1] shouldBe referenceValue2
                }
            }
        }
    }

    context("Update reference tables") {
        given("An existing reference table with one value") {
            val referenceTable = createReferenceTable()
            val updatedReferenceTable = createReferenceTable()
            val updatedReferenceTableSlot = slot<ReferenceTable>()
            every { policyService.readOverigeRechten().canBeheren } returns true
            every { referenceTableService.readReferenceTable(referenceTable.id!!) } returns referenceTable
            every {
                referenceTableAdminService.updateReferenceTable(capture(updatedReferenceTableSlot))
            } returns updatedReferenceTable

            `when`("the reference table is updated with two new values and a new name") {
                val restReferenceTableUpdate = createRestReferenceTableUpdate(
                    naam = "fakeUpdatedName",
                    waarden = listOf(
                        createRestReferenceTableValue(
                            name = "fakeValue1"
                        ),
                        createRestReferenceTableValue(
                            name = "fakeValue2"
                        )
                    )
                )

                val updatedRestReferenceTable = referenceTableRestService.updateReferenceTable(
                    id = referenceTable.id!!,
                    restReferenceTableUpdate
                )

                then(
                    """
                    the reference table is updated successfully and only contains the two new values
                    and the new name thereby completely replacing the existing value(s) and the existing name
                """
                ) {
                    with(updatedRestReferenceTable) {
                        id shouldBe updatedReferenceTable.id
                        code shouldBe updatedReferenceTable.code
                        name shouldBe updatedReferenceTable.name
                        isSystemTable shouldBe updatedReferenceTable.isSystemReferenceTable
                        valuesCount shouldBe updatedReferenceTable.values.size
                        values.size shouldBe updatedReferenceTable.values.size
                    }
                    with(updatedReferenceTableSlot.captured) {
                        code shouldBe referenceTable.code
                        name shouldBe "fakeUpdatedName"
                        isSystemReferenceTable shouldBe referenceTable.isSystemReferenceTable
                        values.size shouldBe 2
                        values[0].name shouldBe "fakeValue1"
                        values[1].name shouldBe "fakeValue2"
                    }
                }
            }
        }

        given("An existing reference table with two values of which one is a system value") {
            val referenceTable = createReferenceTable(
                values = mutableListOf(
                    createReferenceTableValue(
                        name = "fakeValue1",
                        isSystemValue = true
                    ),
                    createReferenceTableValue(
                        name = "fakeValue2",
                        isSystemValue = false
                    )
                )
            )
            every { policyService.readOverigeRechten().canBeheren } returns true
            every { referenceTableService.readReferenceTable(referenceTable.id!!) } returns referenceTable

            `when`("the reference table is updated with two new values not including the existing system value") {
                val restReferenceTableUpdate = createRestReferenceTableUpdate(
                    naam = "fakeUpdatedName",
                    waarden = listOf(
                        createRestReferenceTableValue(
                            name = "fakeValue3",
                            isSystemValue = false
                        ),
                        createRestReferenceTableValue(
                            name = "fakeValue4",
                            isSystemValue = false
                        )
                    )
                )

                val exception = shouldThrow<InputValidationFailedException> {
                    referenceTableRestService.updateReferenceTable(
                        id = referenceTable.id!!,
                        restReferenceTableUpdate
                    )
                }

                then("an exception should be thrown indicating that system values cannot be updated") {
                    exception.errorCode shouldBe ERROR_CODE_REFERENCE_TABLE_SYSTEM_VALUES_CANNOT_BE_CHANGED
                    exception.message shouldBe null
                }
            }
        }
    }

    context("BRP reference tables") {
        val referenceTable = createReferenceTable(
            values = mutableListOf(
                createReferenceTableValue(
                    name = "fakeValue1",
                    isSystemValue = true
                ),
                createReferenceTableValue(
                    name = "fakeValue2",
                    isSystemValue = false
                )
            )
        )

        given("A BRP purpose search table") {
            referenceTable.code = "BRP_DOELBINDING_ZOEK_WAARDE"
            every { referenceTableService.readSystemReferenceTable(BRP_DOELBINDING_ZOEK_WAARDE) } returns referenceTable

            `when`("the purpose search table is retrieved") {
                val values = referenceTableRestService.listBrpDoelbindingZoekWaarden()

                then("it should return the correct list of values") {
                    values.size shouldBe 2
                    values shouldBe listOf("fakeValue1", "fakeValue2")
                }
            }
        }

        given("A BRP purpose consulting table") {
            referenceTable.code = "BRP_DOELBINDING_RAADPLEEG_WAARDE"
            every { referenceTableService.readSystemReferenceTable(BRP_DOELBINDING_RAADPLEEG_WAARDE) } returns referenceTable

            `when`("the purpose search table is retrieved") {
                val values = referenceTableRestService.listBrpDoelbindingRaadpleegWaarden()

                then("it should return the correct list of values") {
                    values.size shouldBe 2
                    values shouldBe listOf("fakeValue1", "fakeValue2")
                }
            }
        }

        given("A BRP processing register table") {
            referenceTable.code = "BRP_VERWERKINGSREGISTER_WAARDE"
            every { referenceTableService.readSystemReferenceTable(BRP_VERWERKINGSREGISTER_WAARDE) } returns referenceTable

            `when`("the purpose search table is retrieved") {
                val values = referenceTableRestService.listBrpVerwerkingregisterWaarde()

                then("it should return the correct list of values") {
                    values.size shouldBe 2
                    values shouldBe listOf("fakeValue1", "fakeValue2")
                }
            }
        }
    }
})
