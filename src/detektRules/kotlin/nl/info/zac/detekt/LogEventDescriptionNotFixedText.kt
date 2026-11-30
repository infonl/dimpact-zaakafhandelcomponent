/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.RequiresAnalysisApi
import dev.detekt.api.Rule
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtSuperTypeCallEntry
import org.jetbrains.kotlin.psi.psiUtil.getStrictParentOfType

/**
 * Reports a log event whose description is not fixed text, such as `LogEvent("Zaak $zaakUuid assigned")`. The
 * description is the message of every log record of the event, so a value in it bypasses the typed fields, and with
 * them the masking of `@Redacted` fields. Fixed text may be split into concatenated literals. An abstract or sealed
 * event may pass on the description of its subclasses; their descriptions are checked where they pass them.
 */
class LogEventDescriptionNotFixedText(config: Config) :
    Rule(config, "The description of a log event is fixed text; values belong in the fields of the event."),
    RequiresAnalysisApi {
    companion object {
        private const val DESCRIPTION_PARAMETER = "description"
    }

    override fun visitSuperTypeCallEntry(call: KtSuperTypeCallEntry) {
        super.visitSuperTypeCallEntry(call)
        val description = descriptionArgumentOfLogEvent(call) ?: return
        if (!description.isFixedText(call)) {
            report(
                Finding(
                    Entity.from(description),
                    "Pass fixed text as the description of a log event, and put the values in fields of the event."
                )
            )
        }
    }

    @OptIn(KaExperimentalApi::class)
    private fun descriptionArgumentOfLogEvent(call: KtSuperTypeCallEntry): KtExpression? =
        analyze(call) {
            val isLogEvent = call.typeReference?.type?.isSubtypeOf(LOG_EVENT_CLASS_ID) == true
            if (isLogEvent) {
                call.resolveCall()?.valueArgumentMapping
                    ?.entries
                    ?.firstOrNull { (_, parameter) -> parameter.name.asString() == DESCRIPTION_PARAMETER }
                    ?.key
            } else {
                null
            }
        }

    private fun KtExpression.isFixedText(call: KtSuperTypeCallEntry): Boolean =
        when (this) {
            is KtStringTemplateExpression -> !hasInterpolation()
            is KtParenthesizedExpression -> expression?.isFixedText(call) == true
            is KtBinaryExpression ->
                operationToken == KtTokens.PLUS && left?.isFixedText(call) == true && right?.isFixedText(call) == true
            is KtNameReferenceExpression -> isDescriptionPassedOnByAbstractEvent(call)
            else -> false
        }

    private fun KtNameReferenceExpression.isDescriptionPassedOnByAbstractEvent(call: KtSuperTypeCallEntry): Boolean {
        val event = call.getStrictParentOfType<KtClassOrObject>() ?: return false
        val isAbstract = event.hasModifier(KtTokens.ABSTRACT_KEYWORD) || event.hasModifier(KtTokens.SEALED_KEYWORD)
        return isAbstract &&
            event.primaryConstructorParameters.any { it.name == getReferencedName() && !it.hasValOrVar() }
    }
}
