/*
 * SPDX-FileCopyrightText: 2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.document.detacheddocument

import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import jakarta.transaction.Transactional
import jakarta.transaction.Transactional.TxType.REQUIRED
import jakarta.transaction.Transactional.TxType.SUPPORTS
import nl.info.client.zgw.drc.model.generated.EnkelvoudigInformatieObject
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.document.detacheddocument.DetachedDocumentNotFoundException
import nl.info.zac.document.detacheddocument.repository.DetachedDocumentRepository
import nl.info.zac.document.detacheddocument.repository.model.DetachedDocument
import nl.info.zac.document.detacheddocument.repository.model.DetachedDocumentListParameters
import nl.info.zac.document.detacheddocument.repository.model.DetachedDocumentResult
import nl.info.zac.event.EventingService
import nl.info.zac.screenevent.event.FixedScreenEventResourceId
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.time.ZacTime
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.util.UUID

@ApplicationScoped
@Transactional(SUPPORTS)
@NoArgConstructor
@AllOpen
class DetachedDocumentService @Inject constructor(
    private val detachedDocumentRepository: DetachedDocumentRepository,
    private val loggedInUserInstance: Instance<LoggedInUser>,
    private val eventingService: EventingService
) {
    @Transactional(REQUIRED)
    fun create(
        enkelvoudigInformatieObject: EnkelvoudigInformatieObject,
        zaak: Zaak,
        reason: String
    ) {
        val detachedDocument = DetachedDocument().apply {
            documentID = enkelvoudigInformatieObject.getIdentificatie()
            documentUUID = enkelvoudigInformatieObject.getUrl().extractUuid()
            creatiedatum = enkelvoudigInformatieObject.getCreatiedatum()
            titel = enkelvoudigInformatieObject.getTitel()
            bestandsnaam = enkelvoudigInformatieObject.getBestandsnaam()
            ontkoppeldOp = ZacTime.now()
            ontkoppeldDoor = loggedInUserInstance.get().username
            zaakID = zaak.getIdentificatie()
            reden = reason
        }
        detachedDocumentRepository.save(detachedDocument)
        detachedDocumentsChanged()
    }

    fun getDetachedDocumentResult(listParameters: DetachedDocumentListParameters) = DetachedDocumentResult(
        items = detachedDocumentRepository.list(listParameters),
        count = detachedDocumentRepository.count(listParameters).toLong(),
        detachedByFilter = detachedDocumentRepository.getOntkoppeldDoor(listParameters)
    )

    fun read(enkelvoudiginformatieobjectUUID: UUID): DetachedDocument =
        detachedDocumentRepository.find(enkelvoudiginformatieobjectUUID) ?: throw DetachedDocumentNotFoundException(
            "No detached document found for enkelvoudiginformatieobject UUID: '$enkelvoudiginformatieobjectUUID'"
        )

    fun find(id: Long): DetachedDocument? = detachedDocumentRepository.find(id)

    fun find(uuid: UUID): DetachedDocument? = detachedDocumentRepository.find(uuid)

    @Transactional(REQUIRED)
    fun deleteIfExists(detachedDocumentID: Long) {
        detachedDocumentRepository.find(detachedDocumentID)?.run(::delete)
    }

    @Transactional(REQUIRED)
    fun deleteIfExists(detachedDocumentUUID: UUID) {
        detachedDocumentRepository.find(detachedDocumentUUID)?.run(::delete)
    }

    private fun delete(detachedDocument: DetachedDocument) {
        detachedDocumentRepository.delete(detachedDocument)
        detachedDocumentsChanged()
    }

    private fun detachedDocumentsChanged() =
        eventingService.sendAfterCommit(
            ScreenEventType.ONTKOPPELDE_DOCUMENTEN.updated(FixedScreenEventResourceId.ONTKOPPELDE_DOCUMENTEN)
        )
}
