/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Channel
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

/**
 * All handlers, in the order in which they run for a change event.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
@Suppress("LongParameterList")
class ChangeEventHandlers @Inject constructor(
    signaleringenChangeEventHandler: SignaleringenChangeEventHandler,
    productaanvraagChangeEventHandler: ProductaanvraagChangeEventHandler,
    indexingChangeEventHandler: IndexingChangeEventHandler,
    inboxDocumentChangeEventHandler: InboxDocumentChangeEventHandler,
    detachedDocumentChangeEventHandler: DetachedDocumentChangeEventHandler,
    flowableProcessDataChangeEventHandler: FlowableProcessDataChangeEventHandler,
    zaaktypeChangeEventHandler: ZaaktypeChangeEventHandler,
    besluittypeAndInformatieobjecttypeChangeEventHandler: BesluittypeAndInformatieobjecttypeChangeEventHandler,
    screenEventChangeEventHandler: ScreenEventChangeEventHandler
) {
    private val handlers: List<ChangeEventHandler> = listOf(
        // Before the screen event handler, because that one uses up the write of ZAC that this one looks up.
        signaleringenChangeEventHandler,
        productaanvraagChangeEventHandler,
        indexingChangeEventHandler,
        inboxDocumentChangeEventHandler,
        detachedDocumentChangeEventHandler,
        flowableProcessDataChangeEventHandler,
        zaaktypeChangeEventHandler,
        besluittypeAndInformatieobjecttypeChangeEventHandler,
        screenEventChangeEventHandler
    )

    /**
     * Open Notificaties sends a notification on the test kanaal to check that an abonnement works; it changes nothing.
     */
    fun applyingTo(changeEvent: ChangeEvent) =
        if (changeEvent.channel == Channel.TEST) emptyList() else handlers.filter { it.appliesTo(changeEvent) }

    /**
     * @return the handlers with these [names], in the order in which they run
     */
    fun named(names: Collection<ChangeEventHandlerName>) = handlers.filter { it.name in names }
}
