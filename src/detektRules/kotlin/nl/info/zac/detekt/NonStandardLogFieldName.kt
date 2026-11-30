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
import org.jetbrains.kotlin.analysis.api.KaConstantInitializerValue
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtNamedDeclaration

/**
 * Reports a field of a log event that names a shared concept with another name than the standard field name in
 * `LogFieldNames`, so that operators can filter on one field name per concept. A field is reported when it:
 * - spells a standard field name differently, such as `zaakidentificatie` for `zaakIdentificatie`;
 * - names a ZAC concept with a key, such as `zaakID` or `zaakNr`, while `LogFieldNames` has no such name.
 *
 * The standard field names are read from `LogFieldNames`, so a new standard name needs no change to this rule.
 */
class NonStandardLogFieldName(config: Config) :
    Rule(config, "A field of a log event that names a shared concept uses the standard field name of LogFieldNames."),
    RequiresAnalysisApi {
    companion object {
        private val CONCEPT_WITH_KEY = Regex(
            "(zaak|zaaktype|taak|task|informatieobject|group|groep|besluittype|rol)" +
                "(id|uuid|uri|url|identificatie|nummer|nr)",
            RegexOption.IGNORE_CASE
        )

        private fun String.normalized() = lowercase().replace("_", "")
    }

    override fun visitClassOrObject(classOrObject: KtClassOrObject) {
        super.visitClassOrObject(classOrObject)
        val standardFieldNames = standardFieldNamesIfLogEvent(classOrObject) ?: return
        classOrObject.eventFields().forEach { field ->
            field.name?.let { name -> violation(name, standardFieldNames) }?.let { message ->
                report(Finding(Entity.atName(field), message))
            }
        }
    }

    private fun standardFieldNamesIfLogEvent(classOrObject: KtClassOrObject): Set<String>? =
        analyze(classOrObject) {
            val classSymbol = classOrObject.classSymbol
            val isLogEvent = classSymbol != null &&
                classSymbol.classId != LOG_EVENT_CLASS_ID &&
                classSymbol.defaultType.isSubtypeOf(LOG_EVENT_CLASS_ID)
            if (isLogEvent) standardFieldNames() else null
        }

    @OptIn(KaExperimentalApi::class)
    private fun KaSession.standardFieldNames(): Set<String>? =
        findClass(LOG_FIELD_NAMES_CLASS_ID)?.declaredMemberScope?.callables
            ?.filterIsInstance<KaPropertySymbol>()
            ?.mapNotNull { (it.initializer as? KaConstantInitializerValue)?.constant?.value as? String }
            ?.toSet()

    /**
     * The fields that `LogEventRenderer` writes: the properties of the primary constructor and the properties in the
     * body that have a backing field.
     */
    private fun KtClassOrObject.eventFields(): List<KtNamedDeclaration> =
        primaryConstructorParameters.filter { it.hasValOrVar() } +
            body?.properties.orEmpty().filter { it.initializer != null || it.getter == null }

    private fun violation(name: String, standardFieldNames: Set<String>): String? {
        val respelledStandardName = standardFieldNames.firstOrNull { it.normalized() == name.normalized() }
        return when {
            name in standardFieldNames -> null
            respelledStandardName != null ->
                "Field '$name' spells the standard field name '$respelledStandardName' differently; " +
                    "name it '$respelledStandardName'."
            CONCEPT_WITH_KEY.matches(name) ->
                "Field '$name' names a ZAC concept with a key, but LogFieldNames has no such standard field name; " +
                    "use a standard field name or add this one to LogFieldNames."
            else -> null
        }
    }
}
