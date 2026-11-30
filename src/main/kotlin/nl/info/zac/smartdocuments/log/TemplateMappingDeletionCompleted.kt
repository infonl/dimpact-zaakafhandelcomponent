/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.smartdocuments.log

import nl.info.zac.log.LogEvent
import nl.info.zac.log.Outcome
import java.util.UUID

class TemplateMappingDeletionCompleted(
    val zaaktypeUuid: UUID,
    val deletedCount: Int?,
    val outcome: Outcome,
    val durationMs: Long,
    val errorType: String?
) : LogEvent("Deletion of the template mapping for zaaktype completed")
