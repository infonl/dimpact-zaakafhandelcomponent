/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.flowable.log

import nl.info.zac.log.LogEvent

class EndedTaskZaakNotFound(
    val taakId: String
) : LogEvent("The zaak of an ended task cannot be read, so only the task is announced")
