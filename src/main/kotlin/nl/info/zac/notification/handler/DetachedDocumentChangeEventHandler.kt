/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.client.zgw.util.extractUuid
import nl.info.zac.document.detacheddocument.DetachedDocumentService
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Resource
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

/**
 * Removes an ontkoppeld document when the document is deleted.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
class DetachedDocumentChangeEventHandler @Inject constructor(
    private val detachedDocumentService: DetachedDocumentService
) : ChangeEventHandler {
    override val name = ChangeEventHandlerName.DETACHED_DOCUMENTS

    override fun appliesTo(changeEvent: ChangeEvent) =
        changeEvent.resource == Resource.INFORMATIEOBJECT && changeEvent.action == Action.DELETE

    override fun handle(changeEvent: ChangeEvent) =
        detachedDocumentService.deleteIfExists(changeEvent.resourceUrl.extractUuid())
}
