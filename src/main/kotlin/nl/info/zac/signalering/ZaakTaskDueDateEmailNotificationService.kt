/*
 * SPDX-FileCopyrightText: 2022 Atos, 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.signalering

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.transaction.Transactional
import jakarta.transaction.Transactional.TxType.SUPPORTS
import jakarta.ws.rs.NotFoundException
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.generated.ZaakType
import nl.info.zac.admin.ZaaktypeConfigurationService
import nl.info.zac.authentication.runAsSystemUser
import nl.info.zac.configuration.ConfigurationService
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.gebruikersvoorkeuren.model.TabelInstellingen
import nl.info.zac.log.Outcome
import nl.info.zac.log.ZacLogger
import nl.info.zac.search.SearchService
import nl.info.zac.search.model.DatumVeld
import nl.info.zac.search.model.FilterVeld
import nl.info.zac.search.model.FilterWaarde
import nl.info.zac.search.model.ZoekParameters
import nl.info.zac.search.model.zoekobject.ZaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.signalering.log.DueDateEmailNotificationEvent.DueDateEmailNotificationFailed
import nl.info.zac.signalering.log.DueDateEmailNotificationEvent.DueDateEmailNotificationSkipped
import nl.info.zac.signalering.log.DueDateEmailNotificationsCompleted
import nl.info.zac.signalering.model.Signalering
import nl.info.zac.signalering.model.SignaleringDetail
import nl.info.zac.signalering.model.SignaleringSubject
import nl.info.zac.signalering.model.SignaleringTarget
import nl.info.zac.signalering.model.SignaleringType
import nl.info.zac.signalering.model.SignaleringVerzendInfo
import nl.info.zac.signalering.model.SignaleringVerzondenZoekParameters
import nl.info.zac.time.DateRange
import nl.info.zac.time.ZacTime
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.flowable.task.api.Task
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.logging.Level

/**
 * Each e-mail and its 'signalering verzonden' record are written in a transaction of their own, so that a failure for
 * one zaak or taak neither stops the job nor undoes the records of the e-mails that were already sent.
 */
@ApplicationScoped
@Transactional(SUPPORTS)
@Suppress("TooManyFunctions")
@NoArgConstructor
@AllOpen
class ZaakTaskDueDateEmailNotificationService @Inject constructor(
    private val signaleringService: SignaleringService,
    private val configurationService: ConfigurationService,
    private val ztcClientService: ZtcClientService,
    private val zaaktypeConfigurationService: ZaaktypeConfigurationService,
    private val searchService: SearchService,
    private val flowableTaskService: FlowableTaskService
) {
    companion object {
        private val LOG = ZacLogger.getLogger(ZaakTaskDueDateEmailNotificationService::class)
        const val ZAAK_AFGEHANDELD_QUERY = "zaak_afgehandeld"
    }

    /**
     * Send zaak and task due date email notifications as warnings that the
     * user should take action.
     */
    fun sendDueDateEmailNotifications() = runAsSystemUser {
        sendZaakDueDateEmailNotifications()
        sendTaskDueDateEmailNotifications()
    }

    /**
     * Sends e-mail notifications about tasks that are at or past their due date.
     * Typically run as part of a cron job.
     */
    private fun sendTaskDueDateEmailNotifications() =
        logDueDateEmailNotifications(SignaleringSubject.TAAK) { signaleringVerzendInfo ->
            sendTaskDueDateNotifications(signaleringVerzendInfo)
            deleteUnjustlySentTaskDueSignaleringen()
        }

    /**
     * Sends e-mail notifications about zaken that are approaching their target date or their
     * fatal date.
     * Typically run as part of a cron job.
     */
    private fun sendZaakDueDateEmailNotifications() =
        logDueDateEmailNotifications(SignaleringSubject.ZAAK) { signaleringVerzendInfo ->
            ztcClientService.listZaaktypen(configurationService.readDefaultCatalogusURI())
            .forEach { zaaktype ->
                zaaktypeConfigurationService.findConfiguration(
                    zaaktype.url.extractUuid()
                )?.let { parameters ->
                    parameters.einddatumGeplandWaarschuwing?.let { venster ->
                        zaakEinddatumGeplandVerzenden(zaaktype, venster, signaleringVerzendInfo)
                        zaakEinddatumGeplandOnterechtVerzondenVerwijderen(
                            zaaktype,
                            venster
                        )
                    }
                    parameters.uiterlijkeEinddatumAfdoeningWaarschuwing?.let { venster ->
                        zaakUiterlijkeEinddatumAfdoeningVerzenden(zaaktype, venster, signaleringVerzendInfo)
                        zaakUiterlijkeEinddatumAfdoeningOnterechtVerzondenVerwijderen(
                            zaaktype,
                            venster
                        )
                    }
                }
            }
        }

    @Suppress("TooGenericExceptionCaught")
    private fun logDueDateEmailNotifications(
        subjecttype: SignaleringSubject,
        send: (SignaleringVerzendInfo) -> Unit
    ) {
        val signaleringVerzendInfo = SignaleringVerzendInfo()
        val startTime = System.nanoTime()
        var outcome = Outcome.FAILURE
        var errorType: String? = null
        try {
            send(signaleringVerzendInfo)
            outcome = if (signaleringVerzendInfo.mislukt == 0) Outcome.SUCCESS else Outcome.FAILURE
        } catch (runtimeException: RuntimeException) {
            errorType = runtimeException.javaClass.name
            throw runtimeException
        } finally {
            LOG.log(
                if (outcome == Outcome.SUCCESS) Level.INFO else Level.WARNING,
                DueDateEmailNotificationsCompleted(
                    subjecttype = subjecttype,
                    streefdatumWarningCount = signaleringVerzendInfo.streefdatumVerzonden
                        .takeIf { subjecttype == SignaleringSubject.ZAAK },
                    fataledatumWarningCount = signaleringVerzendInfo.fataledatumVerzonden,
                    skippedCount = signaleringVerzendInfo.overgeslagen,
                    failedCount = signaleringVerzendInfo.mislukt,
                    outcome = outcome,
                    durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime),
                    errorType = errorType
                )
            )
        }
    }

    /**
     * Sends einddatum gepland zaak email notifications
     */
    private fun zaakEinddatumGeplandVerzenden(
        zaaktype: ZaakType,
        venster: Int,
        signaleringVerzendInfo: SignaleringVerzendInfo
    ) =
        searchService.search(getZaakSignaleringTeVerzendenZoekParameters(DatumVeld.ZAAK_STREEFDATUM, zaaktype, venster))
            .items
            .map { it as ZaakZoekObject }
            .filter { hasZaakSignaleringTarget(it, SignaleringDetail.STREEFDATUM) }
            .mapNotNull { zaakZoekObject ->
                zaakZoekObject.behandelaarGebruikersnaam?.let {
                    buildZaakSignalering(it, zaakZoekObject, SignaleringDetail.STREEFDATUM)
                }
            }
            .forEach {
                if (verzendZaakSignalering(it, signaleringVerzendInfo)) signaleringVerzendInfo.streefdatumVerzonden++
            }

    /**
     * Sends fatal date zaak email notifications
     */
    private fun zaakUiterlijkeEinddatumAfdoeningVerzenden(
        zaaktype: ZaakType,
        venster: Int,
        signaleringVerzendInfo: SignaleringVerzendInfo
    ) =
        searchService.search(getZaakSignaleringTeVerzendenZoekParameters(DatumVeld.ZAAK_FATALE_DATUM, zaaktype, venster))
            .items
            .map { it as ZaakZoekObject }
            .filter { hasZaakSignaleringTarget(it, SignaleringDetail.FATALE_DATUM) }
            .mapNotNull { zaakZoekObject ->
                zaakZoekObject.behandelaarGebruikersnaam?.let {
                    buildZaakSignalering(it, zaakZoekObject, SignaleringDetail.FATALE_DATUM)
                }
            }
            .forEach {
                if (verzendZaakSignalering(it, signaleringVerzendInfo)) signaleringVerzendInfo.fataledatumVerzonden++
            }

    private fun hasZaakSignaleringTarget(zaakZoekObject: ZaakZoekObject, detail: SignaleringDetail): Boolean =
        zaakZoekObject.behandelaarGebruikersnaam?.let {
            signaleringService.readInstellingenUser(SignaleringType.Type.ZAAK_VERLOPEND, it).isMail &&
                // only send signalering if it was not already sent before
                signaleringService.findSignaleringVerzonden(
                    getZaakSignaleringVerzondenParameters(
                        it,
                        zaakZoekObject.getObjectId(),
                        detail
                    )
                ) == null
        } == true

    private fun buildZaakSignalering(
        target: String,
        zaakZoekObject: ZaakZoekObject,
        detail: SignaleringDetail
    ): Signalering {
        // refactor this? silly to create an entire Zaak object just to set it as a signalering subject
        val zaak = Zaak(
            null,
            UUID.fromString(zaakZoekObject.getObjectId()),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null
        )
        return signaleringService.signaleringInstance(SignaleringType.Type.ZAAK_VERLOPEND).apply {
            setTargetUser(target)
            setSubject(zaak)
            setDetailFromSignaleringDetail(detail)
        }
    }

    private fun verzendZaakSignalering(signalering: Signalering, signaleringVerzendInfo: SignaleringVerzendInfo) =
        sendItem(signaleringVerzendInfo, SignaleringSubject.ZAAK, signalering.subject) {
            sendAndRecordSignalering(signalering)
        }

    private fun sendAndRecordSignalering(signalering: Signalering) =
        signaleringService.sendSignalering(signalering).also { isSent ->
            if (isSent) signaleringService.createSignaleringVerzonden(signalering)
        }

    @Suppress("TooGenericExceptionCaught")
    private fun sendItem(
        signaleringVerzendInfo: SignaleringVerzendInfo,
        subjecttype: SignaleringSubject,
        subjectId: String,
        send: () -> Boolean
    ) = try {
        send().also { isSent ->
            if (!isSent) countFailure(signaleringVerzendInfo, subjecttype, subjectId)
        }
    } catch (notFoundException: NotFoundException) {
        signaleringVerzendInfo.overgeslagen++
        LOG.info(DueDateEmailNotificationSkipped(subjecttype = subjecttype, subjectId = subjectId), notFoundException)
        false
    } catch (runtimeException: RuntimeException) {
        countFailure(signaleringVerzendInfo, subjecttype, subjectId, runtimeException)
        false
    }

    private fun countFailure(
        signaleringVerzendInfo: SignaleringVerzendInfo,
        subjecttype: SignaleringSubject,
        subjectId: String,
        runtimeException: RuntimeException? = null
    ) {
        signaleringVerzendInfo.mislukt++
        LOG.warning(DueDateEmailNotificationFailed(subjecttype = subjecttype, subjectId = subjectId), runtimeException)
    }

    /**
     * Make sure already sent E-Mail warnings will get send again (in cases where the einddatum gepland has changed)
     */
    private fun zaakEinddatumGeplandOnterechtVerzondenVerwijderen(
        zaaktype: ZaakType,
        venster: Int
    ) = searchService.search(
        getZaakSignaleringLaterTeVerzendenZoekParameters(DatumVeld.ZAAK_STREEFDATUM, zaaktype, venster)
    ).items.map { it as ZaakZoekObject }
        .mapNotNull { zaakZoekObject ->
            zaakZoekObject.behandelaarGebruikersnaam?.let {
                getZaakSignaleringVerzondenParameters(
                    it,
                    zaakZoekObject.getObjectId(),
                    SignaleringDetail.STREEFDATUM
                )
            }
        }.forEach(signaleringService::deleteSignaleringVerzonden)

    /**
     * Make sure already sent E-Mail warnings will get send again
     * (in cases where the uiterlijke einddatum afdoening has changed)
     */
    private fun zaakUiterlijkeEinddatumAfdoeningOnterechtVerzondenVerwijderen(
        zaaktype: ZaakType,
        venster: Int
    ) = searchService.search(
        getZaakSignaleringLaterTeVerzendenZoekParameters(DatumVeld.ZAAK_FATALE_DATUM, zaaktype, venster)
    ).items.map { it as ZaakZoekObject }
        .mapNotNull { zaakZoekObject ->
            zaakZoekObject.behandelaarGebruikersnaam?.let {
                getZaakSignaleringVerzondenParameters(
                    it,
                    zaakZoekObject.getObjectId(),
                    SignaleringDetail.FATALE_DATUM
                )
            }
        }
        .forEach(signaleringService::deleteSignaleringVerzonden)

    private fun getZaakSignaleringTeVerzendenZoekParameters(
        veld: DatumVeld,
        zaaktype: ZaakType,
        venster: Int
    ): ZoekParameters {
        val now = ZacTime.today()
        val parameters = getOpenZaakMetBehandelaarZoekParameters(zaaktype)
        parameters.addDatum(veld, DateRange.Between(now, now.plusDays(venster.toLong())))
        return parameters
    }

    private fun getZaakSignaleringLaterTeVerzendenZoekParameters(
        veld: DatumVeld,
        zaaktype: ZaakType,
        venster: Int
    ): ZoekParameters {
        val now = ZacTime.today()
        val parameters = getOpenZaakMetBehandelaarZoekParameters(zaaktype)
        parameters.addDatum(veld, DateRange.From(now.plusDays(venster.toLong() + 1)))
        return parameters
    }

    private fun getOpenZaakMetBehandelaarZoekParameters(zaaktype: ZaakType): ZoekParameters {
        val parameters = ZoekParameters(ZoekObjectType.ZAAK)
        parameters.addFilter(FilterVeld.ZAAK_ZAAKTYPE_UUID, zaaktype.url.extractUuid().toString())
        parameters.addFilter(FilterVeld.ZAAK_BEHANDELAAR, FilterWaarde.NIET_LEEG.toString())
        parameters.addFilterQuery(ZAAK_AFGEHANDELD_QUERY, "false")
        parameters.rows = TabelInstellingen.AANTAL_PER_PAGINA_MAX
        return parameters
    }

    private fun getZaakSignaleringVerzondenParameters(
        target: String,
        zaakUUID: String,
        detail: SignaleringDetail
    ) = SignaleringVerzondenZoekParameters(SignaleringTarget.USER, target)
        .types(SignaleringType.Type.ZAAK_VERLOPEND)
        .subjectZaak(UUID.fromString(zaakUUID))
        .detail(detail)

    private fun sendTaskDueDateNotifications(signaleringVerzendInfo: SignaleringVerzendInfo) =
        flowableTaskService.listOpenTasksDueNow()
            .filter(::hasTaskSignaleringTarget)
            .map { buildTaskSignalering(it.assignee, it) }
            .forEach {
                if (sendTaskSignalering(it, signaleringVerzendInfo)) signaleringVerzendInfo.fataledatumVerzonden++
            }

    private fun hasTaskSignaleringTarget(task: Task): Boolean =
        signaleringService.readInstellingenUser(
            SignaleringType.Type.TAAK_VERLOPEN,
            task.assignee
        ).isMail &&
            // only send signalering if it was not already sent before
            signaleringService.findSignaleringVerzonden(
                getTaskSignaleringSentParameters(task.assignee, task.id)
            ) == null

    private fun buildTaskSignalering(target: String, task: Task): Signalering =
        signaleringService.signaleringInstance(
            SignaleringType.Type.TAAK_VERLOPEN
        ).apply {
            setTargetUser(target)
            setSubject(task)
            setDetailFromSignaleringDetail(SignaleringDetail.STREEFDATUM)
        }

    private fun sendTaskSignalering(signalering: Signalering, signaleringVerzendInfo: SignaleringVerzendInfo) =
        sendItem(signaleringVerzendInfo, SignaleringSubject.TAAK, signalering.subject) {
            sendAndRecordSignalering(signalering)
        }

    /**
     * Make sure already sent task email notifications will get sent again (in cases where the due date has changed)
     * by deleting the corresponding 'signalering verzonden' record from the database.
     */
    private fun deleteUnjustlySentTaskDueSignaleringen() {
        flowableTaskService.listOpenTasksDueLater()
            .map { getTaskSignaleringSentParameters(it.assignee, it.id) }
            .forEach(signaleringService::deleteSignaleringVerzonden)
    }

    private fun getTaskSignaleringSentParameters(
        target: String,
        taskId: String
    ) = SignaleringVerzondenZoekParameters(SignaleringTarget.USER, target)
        .types(SignaleringType.Type.TAAK_VERLOPEN)
        .subjectTaak(taskId)
        .detail(SignaleringDetail.STREEFDATUM)
}
