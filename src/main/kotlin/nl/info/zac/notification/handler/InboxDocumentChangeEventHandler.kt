/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.util.extractUuid
import nl.info.zac.document.inboxdocument.InboxDocumentService
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Resource
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

/**
 * Puts a new document that is not linked to a zaak in the inbox, and takes it out again when it is linked to a zaak or
 * deleted.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
class InboxDocumentChangeEventHandler @Inject constructor(
    private val inboxDocumentService: InboxDocumentService,
    private val drcClientService: DrcClientService
) : ChangeEventHandler {
    override val name = ChangeEventHandlerName.INBOX_DOCUMENTS

    override fun appliesTo(changeEvent: ChangeEvent) =
        when (changeEvent.resource) {
            Resource.INFORMATIEOBJECT -> changeEvent.action == Action.CREATE || changeEvent.action == Action.DELETE
            Resource.ZAAKINFORMATIEOBJECT -> changeEvent.action == Action.CREATE
            else -> false
        }

    override fun handle(changeEvent: ChangeEvent) {
        val uuid = changeEvent.resourceUrl.extractUuid()
        when {
            changeEvent.resource == Resource.ZAAKINFORMATIEOBJECT -> skipWhenResourceIsGone(changeEvent) {
                inboxDocumentService.deleteForZaakinformatieobject(uuid)
            }
            changeEvent.action == Action.CREATE -> skipWhenResourceIsGone(
                changeEvent,
                isResourceGone = { isNotFound { drcClientService.readEnkelvoudigInformatieobject(uuid) } }
            ) {
                inboxDocumentService.create(uuid)
            }
            else -> inboxDocumentService.deleteIfExists(uuid)
        }
    }
}
