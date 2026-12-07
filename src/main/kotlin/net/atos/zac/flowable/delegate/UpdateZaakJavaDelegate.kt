/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package net.atos.zac.flowable.delegate

import net.atos.zac.flowable.cmmn.log.ZaakStatusChangeStarted
import net.atos.zac.flowable.delegate.log.ZaakClosureStarted
import nl.info.client.zgw.shared.exception.ZgwValidationErrorException
import nl.info.client.zgw.shared.log.BrondatumAfleidingswijzeNotSupported
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.ztc.model.generated.AfleidingswijzeEnum
import nl.info.client.zgw.ztc.model.generated.ResultaatType
import nl.info.zac.exception.ErrorCode
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.flowable.FlowableHelper
import nl.info.zac.flowable.cmmn.exception.FlowableZgwValidationErrorException
import nl.info.zac.log.ZacLogger
import nl.info.zac.policy.assertPolicy
import nl.info.zac.policy.log.PolicyDenied
import org.flowable.common.engine.api.delegate.Expression
import org.flowable.engine.delegate.DelegateExecution
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Flowable BPMN delegate to update a zaak.
 *
 * This class may be used in existing BPMN process definitions, so be careful renaming or moving it to another package
 * because that will break all zaken and tasks created with (previous versions of) the related BPMN process.
 */
class UpdateZaakJavaDelegate : AbstractDelegate() {
    // Set by Flowable. Can be either FixedValue or JuelExpression
    lateinit var statustypeOmschrijving: Expression

    // Set by Flowable. Can be either FixedValue or JuelExpression
    var resultaattypeOmschrijving: Expression? = null

    // Set by Flowable. Can be either FixedValue or JuelExpression
    var brondatum: Expression? = null

    companion object {
        private val LOG = ZacLogger.getLogger(UpdateZaakJavaDelegate::class)

        private const val TOELICHTING = "Aangepast vanuit proces"
    }

    override fun execute(execution: DelegateExecution) {
        val flowableHelper = FlowableHelper.getInstance()
        val (zaak, zaaktype) = flowableHelper.zaakService.readZaakAndZaakTypeByZaakID(getZaakIdentificatie(execution))
        val loggedInUser = flowableHelper.loggedInUserInstance.get()
        assertPolicy(
            flowableHelper.policyService.readZaakRechten(
                zaak = zaak,
                zaaktype = zaaktype,
                loggedInUser = loggedInUser
            ).canBehandelen,
            LOG,
            PolicyDenied(action = "updateZaak", zaakIdentificatie = zaak.identificatie)
        )

        val resultaattypeDescription = resultaattypeOmschrijving?.resolveValueAsString(execution)
        if (resultaattypeDescription != null) {
            LOG.fine(ZaakClosureStarted(zaakUuid = zaak.uuid, resultaattypeOmschrijving = resultaattypeDescription))
            try {
                val resultaattype = flowableHelper.zgwApiService.getResultaatType(
                    zaak.zaaktype,
                    resultaattypeDescription
                )
                val resolvedBrondatum = resolveBrondatum(execution)
                warnWhenBrondatumIsIgnored(resolvedBrondatum, resultaattype, zaak.identificatie)
                flowableHelper.zgwApiService.closeZaak(
                    zaak = zaak,
                    resultaatTypeUUID = resultaattype.url.extractUuid(),
                    description = TOELICHTING,
                    brondatum = resolvedBrondatum
                )
            } catch (zgwValidationErrorException: ZgwValidationErrorException) {
                // rethrow as a FlowableException
                // just to ensure that it is logged in [CommandContext] at log level INFO instead of ERROR
                throw FlowableZgwValidationErrorException(
                    "Failed to close zaak with UUID: '${zaak.uuid}'",
                    zgwValidationErrorException
                )
            }
        } else {
            val statustypeOmschrijving = statustypeOmschrijving.resolveValueAsString(execution)
            LOG.fine(ZaakStatusChangeStarted(zaakUuid = zaak.uuid, statustypeOmschrijving = statustypeOmschrijving))
            flowableHelper.zgwApiService.createStatusForZaak(zaak, statustypeOmschrijving, TOELICHTING)
        }
    }

    private fun resolveBrondatum(execution: DelegateExecution): LocalDate? =
        try {
            brondatum?.resolveValueAsOptionalLocalDate(execution)
        } catch (_: DateTimeParseException) {
            throw InputValidationFailedException(ErrorCode.ERROR_CODE_BRONDATUM_INVALID)
        } catch (_: IllegalArgumentException) {
            throw InputValidationFailedException(ErrorCode.ERROR_CODE_BRONDATUM_INVALID)
        }

    private fun warnWhenBrondatumIsIgnored(
        resolvedBrondatum: LocalDate?,
        resultaattype: ResultaatType,
        zaakIdentificatie: String
    ) {
        val afleidingswijze = resultaattype.brondatumArchiefprocedure?.afleidingswijze
        if (resolvedBrondatum != null && afleidingswijze != AfleidingswijzeEnum.EIGENSCHAP) {
            LOG.warning(
                BrondatumAfleidingswijzeNotSupported(
                    brondatum = resolvedBrondatum,
                    afleidingswijze = afleidingswijze?.toString(),
                    zaakIdentificatie = zaakIdentificatie
                )
            )
        }
    }
}
