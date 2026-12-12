/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.client.zgw.util.extractUuid
import nl.info.zac.flowable.ZaakProcessService
import nl.info.zac.log.ZaakEvent
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

/**
 * Deletes the Flowable process data, including the taken, of a deleted zaak. It runs after the handlers that find the
 * taken of the zaak through Flowable, because they cannot find them once this handler has run.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
class FlowableProcessDataChangeEventHandler @Inject constructor(
    private val zaakProcessService: ZaakProcessService
) : ChangeEventHandler {
    companion object {
        private val LOG = ZacLogger.getLogger(FlowableProcessDataChangeEventHandler::class)
    }

    override val name = ChangeEventHandlerName.FLOWABLE_PROCESS_DATA

    override val runsAfter = setOf(ChangeEventHandlerName.SIGNALERINGEN, ChangeEventHandlerName.INDEXING)

    override fun appliesTo(changeEvent: ChangeEvent) = changeEvent.isOf(Channel.ZAKEN, Resource.ZAAK, Action.DELETE)

    override fun handle(changeEvent: ChangeEvent) {
        changeEvent.resourceUrl.extractUuid().let { zaakUUID ->
            zaakProcessService.deleteInAllEngines(zaakUUID)
            LOG.info(ZaakEvent.FlowableProcessDataDeleted(zaakUuid = zaakUUID))
        }
    }
}
