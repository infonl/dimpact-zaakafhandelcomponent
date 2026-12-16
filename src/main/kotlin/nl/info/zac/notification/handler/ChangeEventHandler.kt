/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import nl.info.zac.notification.ChangeEvent

/**
 * Keeps one kind of ZAC data in line with a change in another system. A handler must leave ZAC in the same state, and
 * send no extra e-mail, when it handles a change event that it already handled, because a change event can be
 * handled again after a failure of this or another handler.
 */
interface ChangeEventHandler {
    /**
     * Identifies the handler in the stored status of a change event and in the logs, so it must never change.
     */
    val name: ChangeEventHandlerName

    /**
     * Handlers that must have succeeded for the change event before this handler runs.
     */
    val runsAfter: Set<ChangeEventHandlerName> get() = emptySet()

    fun appliesTo(changeEvent: ChangeEvent): Boolean

    /**
     * Throws when the handling failed and may succeed when it is tried again.
     */
    fun handle(changeEvent: ChangeEvent)
}
