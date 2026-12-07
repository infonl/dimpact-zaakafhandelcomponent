/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package net.atos.zac.flowable.delegate

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.Runs
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.verify
import jakarta.enterprise.inject.Instance
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakStatusSub
import nl.info.client.zgw.shared.ZgwApiService
import nl.info.client.zgw.shared.exception.ZgwValidationErrorException
import nl.info.client.zgw.shared.model.createValidationZgwError
import nl.info.client.zgw.ztc.model.createBrondatumArchiefprocedure
import nl.info.client.zgw.ztc.model.createResultaatType
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.client.zgw.ztc.model.generated.AfleidingswijzeEnum
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.exception.ErrorCode
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.flowable.FlowableHelper
import nl.info.zac.flowable.ZaakVariabelenService
import nl.info.zac.flowable.cmmn.exception.FlowableZgwValidationErrorException
import nl.info.zac.log.LogCapture
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.exception.PolicyException
import nl.info.zac.policy.output.createZaakRechtenAllDeny
import nl.info.zac.zaak.ZaakService
import org.flowable.common.engine.impl.el.FixedValue
import org.flowable.engine.delegate.DelegateExecution
import org.flowable.engine.impl.el.JuelExpression
import java.net.URI
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Date
import java.util.UUID
import java.util.logging.Level

class UpdateZaakJavaDelegateTest : BehaviorSpec({
    val delegateExecution = mockk<DelegateExecution>()
    val parentDelegateExecution = mockk<DelegateExecution>()
    val zgwApiService = mockk<ZgwApiService>()
    mockkObject(FlowableHelper)
    val flowableHelper = mockk<FlowableHelper>()
    val zaakService = mockk<ZaakService>()
    val policyService = mockk<PolicyService>()
    val loggedInUserInstance = mockk<Instance<LoggedInUser>>()
    val loggedInUser = createLoggedInUser()
    val zaak = createZaak()
    val zaaktype = createZaakType(uri = zaak.zaaktype)
    val zaakStatusName = "fakeStatus"
    val zaakStatus = createZaakStatusSub()

    afterEach {
        checkUnnecessaryStub()
    }

    fun stubZaakAndPolicy() {
        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.zgwApiService } returns zgwApiService
        every { flowableHelper.zaakService } returns zaakService
        every { flowableHelper.policyService } returns policyService
        every { flowableHelper.loggedInUserInstance } returns loggedInUserInstance
        every { delegateExecution.parent } returns parentDelegateExecution
        every { parentDelegateExecution.getVariable(ZaakVariabelenService.VAR_ZAAK_IDENTIFICATIE) } returns zaak.identificatie
        every { zaakService.readZaakAndZaakTypeByZaakID(zaak.identificatie) } returns Pair(zaak, zaaktype)
        every { loggedInUserInstance.get() } returns loggedInUser
        every {
            policyService.readZaakRechten(zaak = zaak, zaaktype = zaaktype, loggedInUser = loggedInUser)
        } returns createZaakRechtenAllDeny(behandelen = true)
    }

    given("JUEL expression in a BPMN service task") {
        val juelExpression = mockk<JuelExpression>()
        val updateZaakJavaDelegate = UpdateZaakJavaDelegate().apply {
            statustypeOmschrijving = juelExpression
        }

        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.zgwApiService } returns zgwApiService
        every { flowableHelper.zaakService } returns zaakService
        every { flowableHelper.policyService } returns policyService
        every { flowableHelper.loggedInUserInstance } returns loggedInUserInstance
        every { delegateExecution.parent } returns parentDelegateExecution
        every { parentDelegateExecution.getVariable(ZaakVariabelenService.VAR_ZAAK_IDENTIFICATIE) } returns zaak.identificatie
        every { zaakService.readZaakAndZaakTypeByZaakID(zaak.identificatie) } returns Pair(zaak, zaaktype)
        every { loggedInUserInstance.get() } returns loggedInUser
        every {
            policyService.readZaakRechten(zaak = zaak, zaaktype = zaaktype, loggedInUser = loggedInUser)
        } returns createZaakRechtenAllDeny(behandelen = true)
        every { juelExpression.getValue(delegateExecution) } returns zaakStatusName
        every {
            zgwApiService.createStatusForZaak(zaak, zaakStatusName, "Aangepast vanuit proces")
        } returns zaakStatus

        `when`("the delegate is called") {
            updateZaakJavaDelegate.execute(delegateExecution)

            then("the expression was resolved") {
                verify(exactly = 1) {
                    juelExpression.getValue(delegateExecution)
                }
            }

            and("the status was updated in the ZGW API") {
                verify(exactly = 1) {
                    zgwApiService.createStatusForZaak(zaak, zaakStatusName, "Aangepast vanuit proces")
                }
            }
        }
    }

    given("Fixed value in a BPMN service task") {
        val fixedValueExpression = mockk<FixedValue>()
        val updateZaakJavaDelegate = UpdateZaakJavaDelegate().apply {
            statustypeOmschrijving = fixedValueExpression
        }

        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.zgwApiService } returns zgwApiService
        every { flowableHelper.zaakService } returns zaakService
        every { flowableHelper.policyService } returns policyService
        every { flowableHelper.loggedInUserInstance } returns loggedInUserInstance
        every { delegateExecution.parent } returns parentDelegateExecution
        every { parentDelegateExecution.getVariable(ZaakVariabelenService.VAR_ZAAK_IDENTIFICATIE) } returns zaak.identificatie
        every { zaakService.readZaakAndZaakTypeByZaakID(zaak.identificatie) } returns Pair(zaak, zaaktype)
        every { loggedInUserInstance.get() } returns loggedInUser
        every {
            policyService.readZaakRechten(zaak = zaak, zaaktype = zaaktype, loggedInUser = loggedInUser)
        } returns createZaakRechtenAllDeny(behandelen = true)
        every { fixedValueExpression.getValue(delegateExecution) } returns zaakStatusName
        every {
            zgwApiService.createStatusForZaak(zaak, zaakStatusName, "Aangepast vanuit proces")
        } returns zaakStatus

        `when`("the delegate is called") {
            updateZaakJavaDelegate.execute(delegateExecution)

            then("the value is obtained") {
                verify(exactly = 1) {
                    fixedValueExpression.getValue(delegateExecution)
                }
            }

            and("the status was updated in the ZGW API") {
                verify(exactly = 1) {
                    zgwApiService.createStatusForZaak(zaak, zaakStatusName, "Aangepast vanuit proces")
                }
            }
        }
    }

    given("a resultaattype omschrijving is set in a BPMN service task without a brondatum field") {
        val resultaattypeDescription = "fakeResultaattype"
        val resultaattypeUuid = UUID.randomUUID()
        val resultaatType = createResultaatType(url = URI("https://example.com/resultaattype/$resultaattypeUuid"))
        val fixedValueExpression = mockk<FixedValue>()
        val updateZaakJavaDelegate = UpdateZaakJavaDelegate().apply {
            statustypeOmschrijving = mockk()
            resultaattypeOmschrijving = fixedValueExpression
        }

        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.zgwApiService } returns zgwApiService
        every { flowableHelper.zaakService } returns zaakService
        every { flowableHelper.policyService } returns policyService
        every { flowableHelper.loggedInUserInstance } returns loggedInUserInstance
        every { delegateExecution.parent } returns parentDelegateExecution
        every { parentDelegateExecution.getVariable(ZaakVariabelenService.VAR_ZAAK_IDENTIFICATIE) } returns zaak.identificatie
        every { zaakService.readZaakAndZaakTypeByZaakID(zaak.identificatie) } returns Pair(zaak, zaaktype)
        every { loggedInUserInstance.get() } returns loggedInUser
        every {
            policyService.readZaakRechten(zaak = zaak, zaaktype = zaaktype, loggedInUser = loggedInUser)
        } returns createZaakRechtenAllDeny(behandelen = true)
        every { fixedValueExpression.getValue(delegateExecution) } returns resultaattypeDescription
        every { zgwApiService.getResultaatType(zaak.zaaktype, resultaattypeDescription) } returns resultaatType
        every { zgwApiService.closeZaak(zaak, resultaattypeUuid, "Aangepast vanuit proces") } just Runs

        `when`("the delegate is called") {
            updateZaakJavaDelegate.execute(delegateExecution)

            then("the resultaattype was looked up") {
                verify(exactly = 1) {
                    zgwApiService.getResultaatType(zaak.zaaktype, resultaattypeDescription)
                }
            }

            and("the zaak was closed via the ZGW API without a brondatum") {
                verify(exactly = 1) {
                    zgwApiService.closeZaak(
                        zaak = zaak,
                        resultaatTypeUUID = resultaattypeUuid,
                        description = "Aangepast vanuit proces",
                        brondatum = null
                    )
                }
            }
        }
    }

    mapOf(
        "a blank string" to "  ",
        "a null value" to null
    ).forEach { (description, brondatumValue) ->
        given("a resultaattype omschrijving and a brondatum expression that resolves to $description") {
            val resultaattypeDescription = "fakeResultaattype"
            val resultaattypeUuid = UUID.randomUUID()
            val resultaatType = createResultaatType(url = URI("https://example.com/resultaattype/$resultaattypeUuid"))
            val resultaattypeExpression = mockk<FixedValue>()
            val brondatumExpression = mockk<JuelExpression>()
            val updateZaakJavaDelegate = UpdateZaakJavaDelegate().apply {
                statustypeOmschrijving = mockk()
                resultaattypeOmschrijving = resultaattypeExpression
                brondatum = brondatumExpression
            }
            stubZaakAndPolicy()
            every { resultaattypeExpression.getValue(delegateExecution) } returns resultaattypeDescription
            every { brondatumExpression.getValue(delegateExecution) } returns brondatumValue
            every { zgwApiService.getResultaatType(zaak.zaaktype, resultaattypeDescription) } returns resultaatType
            every {
                zgwApiService.closeZaak(
                    zaak = zaak,
                    resultaatTypeUUID = resultaattypeUuid,
                    description = "Aangepast vanuit proces",
                    brondatum = null
                )
            } just Runs

            `when`("the delegate is called") {
                updateZaakJavaDelegate.execute(delegateExecution)

                then("the zaak is closed without a brondatum") {
                    verify(exactly = 1) {
                        zgwApiService.closeZaak(
                            zaak = zaak,
                            resultaatTypeUUID = resultaattypeUuid,
                            description = "Aangepast vanuit proces",
                            brondatum = null
                        )
                    }
                }
            }
        }
    }

    mapOf(
        "a LocalDate" to Pair<Any, LocalDate>(LocalDate.of(2027, 3, 15), LocalDate.of(2027, 3, 15)),
        "an ISO date string" to Pair<Any, LocalDate>("2027-03-15", LocalDate.of(2027, 3, 15)),
        "an ISO date-time string with an offset that is the next day in the ZAC time zone" to
            Pair<Any, LocalDate>("2027-03-14T23:30:00Z", LocalDate.of(2027, 3, 15)),
        "a java.util.Date that is the next day in the ZAC time zone" to Pair<Any, LocalDate>(
            Date.from(ZonedDateTime.parse("2027-03-14T23:30:00Z").toInstant()),
            LocalDate.of(2027, 3, 15)
        )
    ).forEach { (description, brondatumValueAndExpectedDate) ->
        val (brondatumValue, expectedBrondatum) = brondatumValueAndExpectedDate
        given("a resultaattype omschrijving and a brondatum expression that resolves to $description") {
            val resultaattypeDescription = "fakeResultaattype"
            val resultaattypeUuid = UUID.randomUUID()
            val resultaatType = createResultaatType(url = URI("https://example.com/resultaattype/$resultaattypeUuid"))
            val resultaattypeExpression = mockk<FixedValue>()
            val brondatumExpression = mockk<JuelExpression>()
            val updateZaakJavaDelegate = UpdateZaakJavaDelegate().apply {
                statustypeOmschrijving = mockk()
                resultaattypeOmschrijving = resultaattypeExpression
                brondatum = brondatumExpression
            }
            stubZaakAndPolicy()
            every { resultaattypeExpression.getValue(delegateExecution) } returns resultaattypeDescription
            every { brondatumExpression.getValue(delegateExecution) } returns brondatumValue
            every { zgwApiService.getResultaatType(zaak.zaaktype, resultaattypeDescription) } returns resultaatType
            every {
                zgwApiService.closeZaak(
                    zaak = zaak,
                    resultaatTypeUUID = resultaattypeUuid,
                    description = "Aangepast vanuit proces",
                    brondatum = expectedBrondatum
                )
            } just Runs

            `when`("the delegate is called") {
                updateZaakJavaDelegate.execute(delegateExecution)

                then("the zaak is closed with the brondatum as a date in the ZAC time zone") {
                    verify(exactly = 1) {
                        zgwApiService.closeZaak(
                            zaak = zaak,
                            resultaatTypeUUID = resultaattypeUuid,
                            description = "Aangepast vanuit proces",
                            brondatum = expectedBrondatum
                        )
                    }
                }
            }
        }
    }

    mapOf(
        "a number" to 20270315L,
        "a date without dashes" to "20270604",
        "a date in the Dutch notation" to "04-06-2027"
    ).forEach { (description, brondatumValue) ->
        given("a resultaattype omschrijving and a brondatum expression that resolves to $description") {
            val resultaattypeDescription = "fakeResultaattype"
            val resultaattypeUuid = UUID.randomUUID()
            val resultaatType = createResultaatType(url = URI("https://example.com/resultaattype/$resultaattypeUuid"))
            val resultaattypeExpression = mockk<FixedValue>()
            val brondatumExpression = mockk<JuelExpression>()
            val updateZaakJavaDelegate = UpdateZaakJavaDelegate().apply {
                statustypeOmschrijving = mockk()
                resultaattypeOmschrijving = resultaattypeExpression
                brondatum = brondatumExpression
            }
            stubZaakAndPolicy()
            every { resultaattypeExpression.getValue(delegateExecution) } returns resultaattypeDescription
            every { brondatumExpression.getValue(delegateExecution) } returns brondatumValue
            every { zgwApiService.getResultaatType(zaak.zaaktype, resultaattypeDescription) } returns resultaatType

            `when`("the delegate is called") {
                val inputValidationFailedException = shouldThrow<InputValidationFailedException> {
                    updateZaakJavaDelegate.execute(delegateExecution)
                }

                then("the brondatum is refused as not a valid date and the zaak is not closed") {
                    inputValidationFailedException.errorCode shouldBe ErrorCode.ERROR_CODE_BRONDATUM_INVALID
                    verify(exactly = 0) {
                        zgwApiService.closeZaak(
                            zaak = any(),
                            resultaatTypeUUID = any(),
                            description = any(),
                            brondatum = any()
                        )
                    }
                }
            }
        }
    }

    data class BrondatumWarningCase(
        val description: String,
        val afleidingswijze: AfleidingswijzeEnum,
        val brondatumValue: Any?,
        val expectedBrondatum: LocalDate?,
        val isWarningExpected: Boolean
    )

    listOf(
        BrondatumWarningCase(
            description = "afleidingswijze 'Afgehandeld' and a brondatum",
            afleidingswijze = AfleidingswijzeEnum.AFGEHANDELD,
            brondatumValue = "2027-03-15",
            expectedBrondatum = LocalDate.of(2027, 3, 15),
            isWarningExpected = true
        ),
        BrondatumWarningCase(
            description = "afleidingswijze 'Afgehandeld' and no brondatum",
            afleidingswijze = AfleidingswijzeEnum.AFGEHANDELD,
            brondatumValue = null,
            expectedBrondatum = null,
            isWarningExpected = false
        ),
        BrondatumWarningCase(
            description = "afleidingswijze 'Afgehandeld' and an empty brondatum",
            afleidingswijze = AfleidingswijzeEnum.AFGEHANDELD,
            brondatumValue = "",
            expectedBrondatum = null,
            isWarningExpected = false
        ),
        BrondatumWarningCase(
            description = "afleidingswijze 'Eigenschap' and a brondatum",
            afleidingswijze = AfleidingswijzeEnum.EIGENSCHAP,
            brondatumValue = "2027-03-15",
            expectedBrondatum = LocalDate.of(2027, 3, 15),
            isWarningExpected = false
        )
    ).forEach { brondatumWarningCase ->
        given("a resultaattype with ${brondatumWarningCase.description}") {
            val resultaattypeDescription = "fakeResultaattype"
            val resultaattypeUuid = UUID.randomUUID()
            val resultaatType = createResultaatType(
                url = URI("https://example.com/resultaattype/$resultaattypeUuid"),
                brondatumArchiefprocedure = createBrondatumArchiefprocedure(
                    afleidingswijze = brondatumWarningCase.afleidingswijze
                )
            )
            val resultaattypeExpression = mockk<FixedValue>()
            val brondatumExpression = mockk<JuelExpression>()
            val updateZaakJavaDelegate = UpdateZaakJavaDelegate().apply {
                statustypeOmschrijving = mockk()
                resultaattypeOmschrijving = resultaattypeExpression
                brondatum = brondatumExpression
            }
            stubZaakAndPolicy()
            every { resultaattypeExpression.getValue(delegateExecution) } returns resultaattypeDescription
            every { brondatumExpression.getValue(delegateExecution) } returns brondatumWarningCase.brondatumValue
            every { zgwApiService.getResultaatType(zaak.zaaktype, resultaattypeDescription) } returns resultaatType
            every {
                zgwApiService.closeZaak(
                    zaak = zaak,
                    resultaatTypeUUID = resultaattypeUuid,
                    description = "Aangepast vanuit proces",
                    brondatum = brondatumWarningCase.expectedBrondatum
                )
            } just Runs

            `when`("the delegate is called") {
                val warningRecords = LogCapture(UpdateZaakJavaDelegate::class).use { logCapture ->
                    updateZaakJavaDelegate.execute(delegateExecution)
                    logCapture.records.filter { it.level == Level.WARNING }
                }

                then("the zaak is closed") {
                    verify(exactly = 1) {
                        zgwApiService.closeZaak(
                            zaak = zaak,
                            resultaatTypeUUID = resultaattypeUuid,
                            description = "Aangepast vanuit proces",
                            brondatum = brondatumWarningCase.expectedBrondatum
                        )
                    }
                }

                and(
                    if (brondatumWarningCase.isWarningExpected) {
                        "a warning is logged that the brondatum is not used"
                    } else {
                        "no brondatum warning is logged"
                    }
                ) {
                    warningRecords.any { it.containsAnywhere("Brondatum afleidingswijze not supported") } shouldBe
                        brondatumWarningCase.isWarningExpected
                }
            }
        }
    }

    given("a brondatum expression in a BPMN service task without a resultaattype omschrijving") {
        val statustypeExpression = mockk<FixedValue>()
        val brondatumExpression = mockk<JuelExpression>()
        val updateZaakJavaDelegate = UpdateZaakJavaDelegate().apply {
            statustypeOmschrijving = statustypeExpression
            brondatum = brondatumExpression
        }
        stubZaakAndPolicy()
        every { statustypeExpression.getValue(delegateExecution) } returns zaakStatusName
        every {
            zgwApiService.createStatusForZaak(zaak, zaakStatusName, "Aangepast vanuit proces")
        } returns zaakStatus

        `when`("the delegate is called") {
            updateZaakJavaDelegate.execute(delegateExecution)

            then("only the status is changed and the brondatum is ignored") {
                verify(exactly = 1) {
                    zgwApiService.createStatusForZaak(zaak, zaakStatusName, "Aangepast vanuit proces")
                }
                verify(exactly = 0) {
                    brondatumExpression.getValue(any())
                    zgwApiService.closeZaak(
                        zaak = any(),
                        resultaatTypeUUID = any(),
                        description = any(),
                        brondatum = any()
                    )
                }
            }
        }
    }

    given("a resultaattype omschrijving is set but ZGW validation fails") {
        val resultaattypeDescription = "fakeResultaattype"
        val resultaattypeUuid = UUID.randomUUID()
        val resultaatType = createResultaatType(url = URI("https://example.com/resultaattype/$resultaattypeUuid"))
        val fixedValueExpression = mockk<FixedValue>()
        val updateZaakJavaDelegate = UpdateZaakJavaDelegate().apply {
            statustypeOmschrijving = mockk()
            resultaattypeOmschrijving = fixedValueExpression
        }

        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.zgwApiService } returns zgwApiService
        every { flowableHelper.zaakService } returns zaakService
        every { flowableHelper.policyService } returns policyService
        every { flowableHelper.loggedInUserInstance } returns loggedInUserInstance
        every { delegateExecution.parent } returns parentDelegateExecution
        every { parentDelegateExecution.getVariable(ZaakVariabelenService.VAR_ZAAK_IDENTIFICATIE) } returns zaak.identificatie
        every { zaakService.readZaakAndZaakTypeByZaakID(zaak.identificatie) } returns Pair(zaak, zaaktype)
        every { loggedInUserInstance.get() } returns loggedInUser
        every {
            policyService.readZaakRechten(zaak = zaak, zaaktype = zaaktype, loggedInUser = loggedInUser)
        } returns createZaakRechtenAllDeny(behandelen = true)
        every { fixedValueExpression.getValue(delegateExecution) } returns resultaattypeDescription
        every { zgwApiService.getResultaatType(zaak.zaaktype, resultaattypeDescription) } returns resultaatType
        every { zgwApiService.closeZaak(zaak, resultaattypeUuid, "Aangepast vanuit proces") } throws
            ZgwValidationErrorException(createValidationZgwError())

        `when`("the delegate is called") {
            val exception = shouldThrow<FlowableZgwValidationErrorException> {
                updateZaakJavaDelegate.execute(delegateExecution)
            }

            then("a FlowableZgwValidationErrorException is thrown") {
                exception.message shouldBe "Failed to close zaak with UUID: '${zaak.uuid}'"
            }
        }
    }

    given("Policy denies handling zaak in a BPMN service task") {
        val updateZaakJavaDelegate = UpdateZaakJavaDelegate().apply {
            statustypeOmschrijving = mockk()
        }

        every { FlowableHelper.getInstance() } returns flowableHelper
        every { flowableHelper.zaakService } returns zaakService
        every { flowableHelper.policyService } returns policyService
        every { flowableHelper.loggedInUserInstance } returns loggedInUserInstance
        every { delegateExecution.parent } returns parentDelegateExecution
        every { parentDelegateExecution.getVariable(ZaakVariabelenService.VAR_ZAAK_IDENTIFICATIE) } returns zaak.identificatie
        every { zaakService.readZaakAndZaakTypeByZaakID(zaak.identificatie) } returns Pair(zaak, zaaktype)
        every { loggedInUserInstance.get() } returns loggedInUser
        every {
            policyService.readZaakRechten(zaak = zaak, zaaktype = zaaktype, loggedInUser = loggedInUser)
        } returns createZaakRechtenAllDeny()

        `when`("the delegate is called") {
            val policyException = shouldThrow<PolicyException> {
                updateZaakJavaDelegate.execute(delegateExecution)
            }

            then("a PolicyException is thrown") {
                policyException shouldNotBe null
            }

            and("no ZGW API calls are made") {
                verify(exactly = 0) {
                    zgwApiService.createStatusForZaak(any(), any(), any())
                    zgwApiService.closeZaak(any(), any(), any())
                }
            }
        }
    }
})
