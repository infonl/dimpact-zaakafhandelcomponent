/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.log

import nl.info.zac.log.LogEvent
import java.util.UUID

class CaseVariableUpdateStarted(
    val caseInstanceId: String,
    val variable: String,
    val zaaktypeUuid: UUID
) : LogEvent("Case variable update started")
