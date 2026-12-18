/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.util.ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD
import nl.info.client.zgw.zrc.util.isZaakspecifiekGeautoriseerd
import nl.info.zac.log.ZaakEvent
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.search.IndexingService
import nl.info.zac.task.TaskService
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.util.UUID

/**
 * Keeps the search index in line with the zaken and documenten in Open Zaak.
 */
@ApplicationScoped
@NoArgConstructor
@AllOpen
class IndexingChangeEventHandler @Inject constructor(
    private val indexingService: IndexingService,
    private val taskService: TaskService,
    private val zrcClientService: ZrcClientService,
    private val drcClientService: DrcClientService
) : ChangeEventHandler {
    companion object {
        private val LOG = ZacLogger.getLogger(IndexingChangeEventHandler::class)
        private val ZAAK_RESOURCES = setOf(
            Resource.ZAAK,
            Resource.STATUS,
            Resource.RESULTAAT,
            Resource.ZAAKOBJECT,
            Resource.ROL,
            Resource.ZAAKEIGENSCHAP,
            Resource.ZAAKINFORMATIEOBJECT
        )
    }

    override val name = ChangeEventHandlerName.INDEXING

    override fun appliesTo(changeEvent: ChangeEvent) =
        when (changeEvent.channel) {
            Channel.ZAKEN -> changeEvent.resource in ZAAK_RESOURCES
            Channel.INFORMATIEOBJECTEN -> changeEvent.resource == Resource.INFORMATIEOBJECT
            else -> false
        }

    override fun handle(changeEvent: ChangeEvent) =
        skipWhenResourceIsGone(changeEvent, isResourceGone = { isIndexedResourceGone(changeEvent) }) {
            when (changeEvent.channel) {
                Channel.ZAKEN -> handleZaakResource(changeEvent)
                Channel.INFORMATIEOBJECTEN -> handleInformatieobject(changeEvent)
                else -> {}
            }
        }

    /**
     * Reindexing reads more than the resource it indexes, so a `404` may be for a related resource, which can be back
     * at a later attempt. Only when the resource that is indexed is gone too, a retry cannot help.
     */
    private fun isIndexedResourceGone(changeEvent: ChangeEvent) =
        isNotFound {
            when {
                changeEvent.channel == Channel.INFORMATIEOBJECTEN ->
                    drcClientService.readEnkelvoudigInformatieobject(changeEvent.resourceUrl.extractUuid())
                changeEvent.resource == Resource.ZAAKINFORMATIEOBJECT && changeEvent.action == Action.CREATE ->
                    zrcClientService.readZaakinformatieobject(changeEvent.resourceUrl.extractUuid())
                else -> zrcClientService.readZaak(changeEvent.mainResourceUrl.extractUuid())
            }
        }

    private fun handleZaakResource(changeEvent: ChangeEvent) {
        val zaakUuid = changeEvent.mainResourceUrl.extractUuid()
        when (changeEvent.resource) {
            Resource.ZAAK -> when (changeEvent.action) {
                Action.CREATE, Action.UPDATE -> indexingService.addOrUpdateZaakOrFail(
                    changeEvent.resourceUrl.extractUuid(),
                    inclusiefTaken = changeEvent.action == Action.UPDATE
                )
                Action.DELETE -> removeZaakWithTaken(changeEvent.resourceUrl.extractUuid())
                else -> {}
            }
            Resource.STATUS, Resource.RESULTAAT, Resource.ZAAKOBJECT ->
                indexingService.addOrUpdateZaakOrFail(zaakUuid, inclusiefTaken = false)
            Resource.ROL -> handleRol(zaakUuid)
            Resource.ZAAKEIGENSCHAP -> handleZaakeigenschap(changeEvent, zaakUuid)
            Resource.ZAAKINFORMATIEOBJECT -> handleZaakinformatieobject(changeEvent, zaakUuid)
            else -> {}
        }
    }

    /**
     * Lists the taken before removing the zaak, because they are found through Flowable, whose data of the zaak is
     * deleted by another handler only after this one has succeeded. A failure throws, so that the removal is retried
     * while the taken can still be found.
     */
    private fun removeZaakWithTaken(zaakUuid: UUID) {
        val taskIds = taskService.listTasksForZaak(zaakUuid).map { it.id }
        indexingService.removeZaak(zaakUuid)
        taskIds.forEach(indexingService::removeTaak)
    }

    /**
     * Reindexes the zaak and, when it is zaakspecifiek geautoriseerd, its taken and - asynchronously - its documenten,
     * because a behandelaar change moves the geautoriseerde medewerker that those taak- and document-rows carry a copy
     * of.
     */
    private fun handleRol(zaakUuid: UUID) {
        indexingService.addOrUpdateZaakOrFail(zaakUuid, inclusiefTaken = false)
        if (zrcClientService.isZaakspecifiekGeautoriseerd(zaakUuid)) {
            indexingService.addOrUpdateTakenForZaakOrFail(zaakUuid)
            indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid)
        }
    }

    /**
     * Reindexes the zaak, its taken and, asynchronously, its documenten, only when the changed zaakeigenschap is
     * ZAAK_GEAUTORISEERD, because reindexing the documenten of a zaak takes a ZGW call per document. A destroyed
     * zaakeigenschap cannot be read back, and neither can one whose read fails, so both reindex anyway: an extra
     * reindex is cheaper than a zaak whose search visibility is out of date.
     */
    private fun handleZaakeigenschap(changeEvent: ChangeEvent, zaakUuid: UUID) {
        if (changeEvent.action != Action.DELETE && !isZaakeigenschapGeautoriseerdOrUnreadable(changeEvent, zaakUuid)) {
            return
        }
        indexingService.addOrUpdateZaakWithTakenOrFail(zaakUuid)
        indexingService.addOrUpdateInformatieobjectenForZaakAsync(zaakUuid)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun isZaakeigenschapGeautoriseerdOrUnreadable(changeEvent: ChangeEvent, zaakUuid: UUID) =
        try {
            zrcClientService.readZaakeigenschap(zaakUuid, changeEvent.resourceUrl.extractUuid()).naam ==
                ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD
        } catch (runtimeException: RuntimeException) {
            LOG.warning(ZaakEvent.ZaakeigenschapReadFailed(zaakUuid = zaakUuid), runtimeException)
            true
        }

    /**
     * A destroyed zaakinformatieobject cannot be read back, so its document is unknown. The documents that the index
     * still links to the zaak are brought in line with Open Zaak instead.
     */
    private fun handleZaakinformatieobject(changeEvent: ChangeEvent, zaakUuid: UUID) {
        when (changeEvent.action) {
            Action.CREATE -> indexingService.addOrUpdateInformatieobjectByZaakinformatieobjectOrFail(
                changeEvent.resourceUrl.extractUuid()
            )
            Action.DELETE -> indexingService.refreshInformatieobjectenIndexedForZaak(zaakUuid)
            else -> {}
        }
    }

    private fun handleInformatieobject(changeEvent: ChangeEvent) {
        val informatieobjectUuid = changeEvent.resourceUrl.extractUuid()
        when (changeEvent.action) {
            Action.CREATE, Action.UPDATE -> indexingService.addOrUpdateInformatieobjectOrFail(informatieobjectUuid)
            Action.DELETE -> indexingService.removeInformatieobject(informatieobjectUuid)
            else -> {}
        }
    }
}
