/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

enum class ScheduleAgainOutcome {
    SCHEDULED_AGAIN,
    NOT_FOUND,

    /**
     * The notification exists but did not fail for good, so it is handled already or will be.
     */
    NOT_FAILED
}
