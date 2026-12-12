/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.signalering.log

import nl.info.zac.log.LogEvent
import nl.info.zac.signalering.model.SignaleringSubject

class DueDateEmailNotificationFailed(
    val subjecttype: SignaleringSubject,
    val subjectId: String
) : LogEvent("Sending a due date email notification failed")
