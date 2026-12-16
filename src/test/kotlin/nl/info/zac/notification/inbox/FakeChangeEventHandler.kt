/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.LoggedInUserProvider.Companion.PRODUCTAANVRAAG_GEBRUIKER
import nl.info.zac.authentication.loggedInUserInScopeOrNull
import nl.info.zac.authentication.runAsLoggedInUser
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.handler.ChangeEventHandler
import nl.info.zac.notification.handler.ChangeEventHandlerName
import nl.info.zac.search.IndexingException

/**
 * Records the change events it handled; it fails [failuresLeft] times first.
 */
class FakeChangeEventHandler(
    override val name: ChangeEventHandlerName,
    override val runsAfter: Set<ChangeEventHandlerName> = emptySet()
) : ChangeEventHandler {
    val handledChangeEvents = mutableListOf<ChangeEvent>()
    var failuresLeft = 0
    var failure: Throwable = IndexingException("fakeSolrFailure")
    var usersInScope = emptyList<LoggedInUser?>()
    var attempts = 0

    /**
     * Runs at the start of each attempt, for example to stop ZAC while the handler runs.
     */
    var onHandle: () -> Unit = {}

    override fun appliesTo(changeEvent: ChangeEvent) = true

    override fun handle(changeEvent: ChangeEvent) {
        attempts++
        onHandle()
        if (failuresLeft > 0) {
            failuresLeft--
            throw failure
        }
        handledChangeEvents += changeEvent
        usersInScope = listOf(
            loggedInUserInScopeOrNull(),
            runAsLoggedInUser(PRODUCTAANVRAAG_GEBRUIKER) { loggedInUserInScopeOrNull() },
            loggedInUserInScopeOrNull()
        )
    }
}
