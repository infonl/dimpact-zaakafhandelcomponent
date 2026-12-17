/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

enum class StoreOutcome {
    /**
     * Stored as a new notification, to be handled.
     */
    STORED,

    /**
     * Stored as a new notification to which no handler applies, so there is nothing to handle.
     */
    STORED_WITHOUT_HANDLERS,

    /**
     * Stored as the twin of the same change that ZAC received before in the other form; it is not handled.
     */
    TWIN,

    /**
     * Received before; it is handled already or will be.
     */
    ALREADY_RECEIVED,

    /**
     * Received before and failed for good; it is handled again.
     */
    SCHEDULED_AGAIN
}
