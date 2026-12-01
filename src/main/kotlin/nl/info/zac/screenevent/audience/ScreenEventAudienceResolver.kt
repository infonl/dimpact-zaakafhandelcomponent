/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import jakarta.ws.rs.ProcessingException
import jakarta.ws.rs.WebApplicationException
import jakarta.ws.rs.core.Response
import nl.info.client.zgw.brc.BrcClientService
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.shared.exception.ZgwErrorException
import nl.info.client.zgw.shared.exception.ZgwRuntimeException
import nl.info.client.zgw.util.extractUuid
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.zac.authentication.runAsSystemUser
import nl.info.zac.event.Opcode
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.flowable.task.readZaakUUID
import nl.info.zac.log.ZacLogger
import nl.info.zac.policy.ScreenEventReaderKind
import nl.info.zac.screenevent.ScreenEventConnectionRegistry
import nl.info.zac.screenevent.ScreenEventDeliveryStatistics
import nl.info.zac.screenevent.ZaakFactSource
import nl.info.zac.screenevent.audience.ScreenEventAudience.AnyOf
import nl.info.zac.screenevent.audience.ScreenEventAudience.Everyone
import nl.info.zac.screenevent.audience.ScreenEventAudience.GroupMembers
import nl.info.zac.screenevent.audience.ScreenEventAudience.Nobody
import nl.info.zac.screenevent.audience.ScreenEventAudience.User
import nl.info.zac.screenevent.audience.ScreenEventAudience.WerklijstReaders
import nl.info.zac.screenevent.audience.ScreenEventAudience.ZaakReaders
import nl.info.zac.screenevent.event.SIGNALERING_INSTELLINGEN_OF_GROUP
import nl.info.zac.screenevent.event.ScreenEvent
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.screenevent.log.ScreenEventAudienceResolutionFailed
import nl.info.zac.screenevent.log.ZaakReadersBeforeChangeUnknown
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import nl.info.zac.zaak.readZaakAutorisatieGegevens
import java.time.Clock
import java.util.UUID

/**
 * Works out once per screen event who may receive it. The facts about a zaak come from the producer when it set
 * them on the event, otherwise from Open Zaak, remembered in the [ZaakFactsMemory], so that a zaak that is deleted
 * or loses readers can still reach the users who could read it.
 */
@ApplicationScoped
@AllOpen
@NoArgConstructor
@Suppress("TooManyFunctions")
class ScreenEventAudienceResolver @Inject constructor(
    private val zrcClientService: ZrcClientService,
    private val ztcClientService: ZtcClientService,
    private val brcClientService: BrcClientService,
    private val drcClientService: DrcClientService,
    private val flowableTaskService: FlowableTaskService,
    private val zaakspecifiekeAutorisatieService: ZaakspecifiekeAutorisatieService,
    private val screenEventDeliveryStatistics: ScreenEventDeliveryStatistics,
    private val zaakFactsMemory: ZaakFactsMemory,
    private val screenEventConnectionRegistry: ScreenEventConnectionRegistry
) {
    companion object {
        private val LOG = ZacLogger.getLogger(ScreenEventAudienceResolver::class)
        const val INBOX_DOCUMENTEN_RECHT = "inbox"
    }

    internal var clock: Clock = Clock.systemUTC()

    /**
     * Who may receive [event]: [Nobody] when the facts it depends on are gone or may not be read. The facts are read
     * as the system user, because delivery runs outside the request that created the event.
     *
     * @throws ScreenEventAudienceUnavailableException when Open Zaak fails in a way that can pass, so that the
     * delivery can be tried again. Any other failure is a fault in ZAC and is thrown as it is.
     */
    fun audienceOf(event: ScreenEvent): ScreenEventAudience = resolve(event).audience

    /**
     * Like [audienceOf], together with what to do once the event reached that audience.
     */
    fun resolve(event: ScreenEvent): ResolvedScreenEventAudience =
        event.audience
            ?.also { screenEventDeliveryStatistics.recordZaakFacts(ZaakFactSource.PRODUCER) }
            ?.let(::ResolvedScreenEventAudience)
            ?: try {
                runAsSystemUser { resolveAudience(event) }
            } catch (webApplicationException: WebApplicationException) {
                ResolvedScreenEventAudience(nobodyUnlessTransient(event, webApplicationException))
            } catch (processingException: ProcessingException) {
                ResolvedScreenEventAudience(nobodyUnlessTransient(event, processingException))
            } catch (zgwRuntimeException: ZgwRuntimeException) {
                ResolvedScreenEventAudience(nobodyUnlessTransient(event, zgwRuntimeException))
            } catch (zgwErrorException: ZgwErrorException) {
                ResolvedScreenEventAudience(nobodyUnlessTransient(event, zgwErrorException))
            }

    /**
     * Forgets that the remembered facts of the zaak are current, so that the next screen event of the zaak is routed
     * with its new readers, and keeps who could read it before for the event of the change itself. A channel shared
     * by replicas can forward this event to the other replicas.
     */
    fun onZaakReadershipChanged(@Observes zaakReadershipChanged: ZaakReadershipChanged) {
        if (zaakReadershipChanged.isAboutToChange) rememberReadersBeforeChange(zaakReadershipChanged.zaakUuid)
        zaakFactsMemory.forgetCurrentFacts(zaakReadershipChanged.zaakUuid, clock.instant())
    }

    /**
     * Without a connection nobody can hold the zaak on screen, so the write is not slowed down by a read for nobody.
     * A failed read does not fail the write: the event of the change then reaches the readers after it only.
     */
    private fun rememberReadersBeforeChange(zaakUuid: UUID) {
        if (!screenEventConnectionRegistry.hasConnections() ||
            zaakFactsMemory.currentFacts(zaakUuid, clock.instant()) != null
        ) {
            return
        }
        try {
            runAsSystemUser { readAndRemember(zaakUuid, readAfterChange = zaakFactsMemory.lastChange()) }
        } catch (webApplicationException: WebApplicationException) {
            logReadersBeforeChangeUnknown(webApplicationException)
        } catch (processingException: ProcessingException) {
            logReadersBeforeChangeUnknown(processingException)
        } catch (zgwRuntimeException: ZgwRuntimeException) {
            logReadersBeforeChangeUnknown(zgwRuntimeException)
        } catch (zgwErrorException: ZgwErrorException) {
            logReadersBeforeChangeUnknown(zgwErrorException)
        }
    }

    private fun logReadersBeforeChangeUnknown(exception: RuntimeException) =
        LOG.warning(ZaakReadersBeforeChangeUnknown(errorType = exception.javaClass.name), exception)

    private fun nobodyUnlessTransient(event: ScreenEvent, exception: RuntimeException): Nobody {
        if (exception.isTransientFailure()) throw ScreenEventAudienceUnavailableException(exception)
        val logEvent = ScreenEventAudienceResolutionFailed(
            opcode = event.opcode,
            screenEventType = event.objectType,
            errorType = exception.javaClass.name
        )
        if (exception.isResourceGone()) LOG.fine(logEvent) else LOG.warning(logEvent, exception)
        return Nobody
    }

    private fun RuntimeException.isResourceGone() =
        this is WebApplicationException && response?.status == Response.Status.NOT_FOUND.statusCode

    private fun resolveAudience(event: ScreenEvent): ResolvedScreenEventAudience {
        val resource = event.objectId.resource
        val audience = when (event.objectType) {
            ScreenEventType.ZAAK,
            ScreenEventType.ZAAK_ROLLEN -> return readersOfChangedZaak(event)
            ScreenEventType.ZAAK_BESLUITEN,
            ScreenEventType.ZAAK_INFORMATIEOBJECTEN,
            ScreenEventType.ZAAK_NOTITIES,
            ScreenEventType.ZAAK_TAKEN -> zaakReaders(ScreenEventReaderKind.ZAAK, UUID.fromString(resource))
            ScreenEventType.TAAK ->
                zaakReaders(ScreenEventReaderKind.TAAK, readZaakUUID(flowableTaskService.readTask(resource)))
            ScreenEventType.BESLUIT,
            ScreenEventType.BESLUIT_INFORMATIEOBJECTEN -> zaakReaders(
                ScreenEventReaderKind.ZAAK,
                brcClientService.readBesluit(UUID.fromString(resource)).zaak.extractUuid()
            )
            ScreenEventType.ENKELVOUDIG_INFORMATIEOBJECT -> documentReaders(UUID.fromString(resource))
            ScreenEventType.SIGNALERINGEN -> AnyOf(listOf(User(resource), GroupMembers(resource)))
            ScreenEventType.SIGNALERING_INSTELLINGEN -> signaleringInstellingenAudience(event)
            ScreenEventType.GEBRUIKERSVOORKEUREN -> User(resource)
            // the notifier sets the audience of its events; the event names only an object type
            ScreenEventType.ZOEKINDEX,
            ScreenEventType.ZAAKTYPE_CONFIGURATIES,
            ScreenEventType.MAIL_TEMPLATES,
            ScreenEventType.REFERENTIETABELLEN,
            ScreenEventType.BPMN_PROCESS_DEFINITIONS -> Everyone
            ScreenEventType.INBOX_DOCUMENTEN,
            ScreenEventType.ONTKOPPELDE_DOCUMENTEN,
            ScreenEventType.INBOX_PRODUCTAANVRAGEN -> WerklijstReaders(INBOX_DOCUMENTEN_RECHT)
            ScreenEventType.ZAKEN_VERDELEN,
            ScreenEventType.ZAKEN_VRIJGEVEN,
            ScreenEventType.TAKEN_VERDELEN,
            ScreenEventType.TAKEN_VRIJGEVEN -> event.actorUsername?.let(::User) ?: Nobody
            ScreenEventType.ANY -> Nobody
        }
        return ResolvedScreenEventAudience(audience)
    }

    /**
     * A change of the zaak or its rollen can change who may read it, so the zaak is read again, and the users who
     * could read it before the change receive the event too, so that a user who lost access drops what they hold
     * of it. A deleted zaak can no longer be read, so its event goes to the users who could read it last. The readers
     * before the change are only forgotten once the event reached them, so that a retry of the delivery still has
     * them.
     */
    private fun readersOfChangedZaak(event: ScreenEvent): ResolvedScreenEventAudience {
        val zaakUuid = UUID.fromString(event.objectId.resource)
        val lastChange = zaakFactsMemory.lastChange()
        val previousFacts = zaakFactsMemory.lastKnownFacts(zaakUuid, clock.instant())
        val facts = if (event.opcode == Opcode.DELETED && previousFacts.isNotEmpty()) {
            screenEventDeliveryStatistics.recordZaakFacts(ZaakFactSource.REMEMBERED)
            previousFacts
        } else {
            listOf(readAndRemember(zaakUuid, readAfterChange = lastChange)) + previousFacts
        }
        return ResolvedScreenEventAudience(readersOf(ScreenEventReaderKind.ZAAK, facts)) {
            zaakFactsMemory.readershipChangesRouted(zaakUuid, lastRoutedChange = lastChange)
        }
    }

    private fun readersOf(kind: ScreenEventReaderKind, facts: List<ZaakFacts>): ScreenEventAudience {
        val distinctFacts = facts.fold(emptyList<ZaakFacts>()) { distinct, candidate ->
            if (distinct.any { it.hasSameReadersAs(candidate) }) distinct else distinct + candidate
        }
        val audiences = distinctFacts.map { ZaakReaders(kind, it.zaaktypeOmschrijving, it.zaakAutorisatieGegevens) }
        return audiences.singleOrNull() ?: AnyOf(audiences)
    }

    /**
     * The settings of a group are read by beheerders, and the event names only the group.
     */
    private fun signaleringInstellingenAudience(event: ScreenEvent) =
        if (event.objectId.detail == SIGNALERING_INSTELLINGEN_OF_GROUP) Everyone else User(event.objectId.resource)

    private fun documentReaders(enkelvoudigInformatieobjectUuid: UUID): ScreenEventAudience {
        val enkelvoudigInformatieobject = drcClientService.readEnkelvoudigInformatieobject(enkelvoudigInformatieobjectUuid)
        val zaakUuids = zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieobject)
            .map { it.zaak.extractUuid() }
            .distinct()
        return if (zaakUuids.isEmpty()) {
            WerklijstReaders(INBOX_DOCUMENTEN_RECHT)
        } else {
            AnyOf(zaakUuids.map { zaakReaders(ScreenEventReaderKind.DOCUMENT, it) })
        }
    }

    private fun zaakReaders(kind: ScreenEventReaderKind, zaakUuid: UUID): ZaakReaders {
        val facts = currentFacts(zaakUuid)
        return ZaakReaders(kind, facts.zaaktypeOmschrijving, facts.zaakAutorisatieGegevens)
    }

    private fun currentFacts(zaakUuid: UUID): ZaakFacts =
        zaakFactsMemory.currentFacts(zaakUuid, clock.instant())
            ?.also { screenEventDeliveryStatistics.recordZaakFacts(ZaakFactSource.REMEMBERED) }
            ?: readAndRemember(zaakUuid, readAfterChange = zaakFactsMemory.lastChange())

    private fun readAndRemember(zaakUuid: UUID, readAfterChange: Long): ZaakFacts {
        screenEventDeliveryStatistics.recordZaakFacts(ZaakFactSource.OPEN_ZAAK)
        val zaak = zrcClientService.readZaak(zaakUuid)
        val facts = ZaakFacts(
            zaaktypeOmschrijving = ztcClientService.readZaaktype(zaak.zaaktype).omschrijving,
            zaakAutorisatieGegevens = readAutorisatieGegevensNow(zaak)
        )
        zaakFactsMemory.remember(
            zaakUuid = zaakUuid,
            facts = facts,
            now = clock.instant(),
            readAfterChange = readAfterChange
        )
        return facts
    }

    /**
     * The geautoriseerde medewerkers are read here, as the system user, and not later when OPA is asked.
     */
    private fun readAutorisatieGegevensNow(zaak: Zaak): ZaakAutorisatieGegevens {
        val zaakAutorisatieGegevens = zaakspecifiekeAutorisatieService.readZaakAutorisatieGegevens(zrcClientService, zaak)
        val geautoriseerdeMedewerkers = if (zaakAutorisatieGegevens.isZaakspecifiekGeautoriseerd) {
            zaakAutorisatieGegevens.geautoriseerdeMedewerkers
        } else {
            emptyList()
        }
        return ZaakAutorisatieGegevens(zaakAutorisatieGegevens.isZaakspecifiekGeautoriseerd) { geautoriseerdeMedewerkers }
    }
}
