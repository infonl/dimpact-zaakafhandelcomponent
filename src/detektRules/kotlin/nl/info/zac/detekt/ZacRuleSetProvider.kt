/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.detekt

import dev.detekt.api.RuleSet
import dev.detekt.api.RuleSetId
import dev.detekt.api.RuleSetProvider

/**
 * The Detekt rules of ZAC; Detekt finds this provider through `META-INF/services`.
 */
class ZacRuleSetProvider : RuleSetProvider {
    override val ruleSetId = RuleSetId("zac")

    override fun instance() = RuleSet(ruleSetId, listOf(::LogEventDescriptionNotFixedText, ::NonStandardLogFieldName))
}
