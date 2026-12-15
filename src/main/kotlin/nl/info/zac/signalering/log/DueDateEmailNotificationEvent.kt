/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.signalering.log

import nl.info.zac.log.LogEvent
import nl.info.zac.signalering.model.SignaleringSubject

sealed class DueDateEmailNotificationEvent(
    description: String,
    val subjecttype: SignaleringSubject,
    val subjectId: String
) : LogEvent(description) {
    class DueDateEmailNotificationFailed(subjecttype: SignaleringSubject, subjectId: String) :
        DueDateEmailNotificationEvent("Sending a due date email notification failed", subjecttype, subjectId)

    /**
     * The zaak of a due date e-mail, or the zaak of its taak, no longer exists in Open Zaak, while the search index or
     * Flowable still has it.
     */
    class DueDateEmailNotificationSkipped(subjecttype: SignaleringSubject, subjectId: String) :
        DueDateEmailNotificationEvent(
            "Skipped a due date email notification because its subject no longer exists",
            subjecttype,
            subjectId
        )
}
