/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.signalering.log

import nl.info.zac.log.LogEvent
import nl.info.zac.signalering.model.SignaleringSubject

/**
 * The zaak of a due date e-mail no longer exists in Open Zaak, while the search index or Flowable still has it.
 */
class DueDateEmailNotificationSkipped(
    val subjecttype: SignaleringSubject,
    val subjectId: String
) : LogEvent("Skipped the due date email notification of a zaak that no longer exists")
