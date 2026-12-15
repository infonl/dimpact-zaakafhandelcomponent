/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.NotFoundException
import nl.info.client.zgw.util.extractUuid
import nl.info.zac.event.EventingService
import nl.info.zac.log.ZaakEvent
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Channel
import nl.info.zac.notification.NotificationEchoCorrelation
import nl.info.zac.notification.Resource
import nl.info.zac.notification.log.FormerBehandelaarSignaleringenDeleted
import nl.info.zac.notification.log.ZaakSignaleringenDeleted
import nl.info.zac.signalering.SignaleringService
import nl.info.zac.signalering.event.getSignaleringEvents
import nl.info.zac.signalering.model.SignaleringSubject
import nl.info.zac.signalering.model.SignaleringVerzondenZoekParameters
import nl.info.zac.signalering.model.SignaleringZoekParameters
import nl.info.zac.task.TaskService
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.util.UUID

@ApplicationScoped
@NoArgConstructor
@AllOpen
class SignaleringenChangeEventHandler @Inject constructor(
    private val signaleringService: SignaleringService,
    private val taskService: TaskService,
    private val eventingService: EventingService,
    private val notificationEchoCorrelation: NotificationEchoCorrelation
) : ChangeEventHandler {
    companion object {
        private val LOG = ZacLogger.getLogger(SignaleringenChangeEventHandler::class)
    }

    override val name = ChangeEventHandlerName.SIGNALERINGEN

    override fun appliesTo(changeEvent: ChangeEvent) = true

    override fun handle(changeEvent: ChangeEvent) {
        if (changeEvent.isOf(Channel.ZAKEN, Resource.ZAAK, Action.DELETE)) {
            deleteSignaleringenForZaak(changeEvent.resourceUrl.extractUuid())
        }
        if (changeEvent.isOf(Channel.ZAKEN, Resource.ROL, Action.DELETE)) {
            changeEvent.mainResourceUrl.extractUuid().let(::deleteZaakSignaleringenOfFormerBehandelaren)
        }
        getSignaleringEvents(
            channel = changeEvent.channel,
            mainResource = changeEvent.mainResourceInfo(),
            resource = changeEvent.resourceInfo(),
            actorUsername = notificationEchoCorrelation.findWrite(
                resourceUrl = changeEvent.resourceUrl,
                action = changeEvent.action,
                creationDateTime = changeEvent.creationDateTime.toInstant()
            )?.actorUsername
        ).forEach(eventingService::send)
    }

    /**
     * Deletes the zaak and taak signaleringen, and the 'zaak verzonden' and 'taak verzonden' records, of the zaak.
     */
    private fun deleteSignaleringenForZaak(zaakUUID: UUID) {
        val zaakSignaleringCount = signaleringService.deleteSignaleringen(
            SignaleringZoekParameters(SignaleringSubject.ZAAK, zaakUUID.toString())
        )
        val isZaakSignaleringVerzondenDeleted = signaleringService.deleteSignaleringVerzonden(
            SignaleringVerzondenZoekParameters(SignaleringSubject.ZAAK, zaakUUID.toString())
        )
        var taakSignaleringCount = 0
        var taakSignaleringVerzondenCount = 0
        taskService.listTasksForZaak(zaakUUID).forEach { task ->
            taakSignaleringCount += signaleringService.deleteSignaleringen(
                SignaleringZoekParameters(SignaleringSubject.TAAK, task.id)
            )
            if (signaleringService.deleteSignaleringVerzonden(
                    SignaleringVerzondenZoekParameters(SignaleringSubject.TAAK, task.id)
                )
            ) {
                taakSignaleringVerzondenCount++
            }
        }
        LOG.info(
            ZaakSignaleringenDeleted(
                zaakUuid = zaakUUID,
                zaakSignaleringCount = zaakSignaleringCount,
                isZaakSignaleringVerzondenDeleted = isZaakSignaleringVerzondenDeleted,
                taakSignaleringCount = taakSignaleringCount,
                taakSignaleringVerzondenCount = taakSignaleringVerzondenCount
            )
        )
    }

    private fun deleteZaakSignaleringenOfFormerBehandelaren(zaakUUID: UUID) {
        try {
            signaleringService.deleteZaakSignaleringenOfFormerBehandelaren(zaakUUID).also {
                LOG.info(FormerBehandelaarSignaleringenDeleted(zaakUuid = zaakUUID, signaleringCount = it))
            }
        } catch (notFoundException: NotFoundException) {
            LOG.fine(ZaakEvent.ZaakOfDeletedRolNotFound(zaakUuid = zaakUUID), notFoundException)
        }
    }
}
