/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.smartdocuments.log

import nl.info.zac.log.LogEvent
import java.util.UUID

class PersistedTemplateMappingReadStarted(
    val zaaktypeUuid: UUID,
    val source: TemplateMappingSource
) : LogEvent("Read of the persisted template mapping for zaaktype started")
