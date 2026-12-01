/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.audience

import jakarta.enterprise.context.ApplicationScoped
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
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import nl.info.zac.websocket.ScreenEventDeliveryStatistics
import nl.info.zac.websocket.ZaakFactSource
import nl.info.zac.websocket.audience.ScreenEventAudience.AnyOf
import nl.info.zac.websocket.audience.ScreenEventAudience.Everyone
import nl.info.zac.websocket.audience.ScreenEventAudience.GroupMembers
import nl.info.zac.websocket.audience.ScreenEventAudience.Nobody
import nl.info.zac.websocket.audience.ScreenEventAudience.User
import nl.info.zac.websocket.audience.ScreenEventAudience.WerklijstReaders
import nl.info.zac.websocket.audience.ScreenEventAudience.ZaakReaders
import nl.info.zac.websocket.event.SIGNALERING_INSTELLINGEN_OF_GROUP
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import nl.info.zac.websocket.log.ScreenEventAudienceResolutionFailed
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import nl.info.zac.zaak.readZaakAutorisatieGegevens
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Works out once per screen event who may receive it. The facts about a zaak come from the producer when it set
 * them on the event, otherwise from Open Zaak, remembered per zaak for [ZAAK_FACTS_TIME_TO_LIVE].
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
    private val screenEventDeliveryStatistics: ScreenEventDeliveryStatistics
) {
    companion object {
        private val LOG = ZacLogger.getLogger(ScreenEventAudienceResolver::class)
        val ZAAK_FACTS_TIME_TO_LIVE: Duration = Duration.ofSeconds(10)
        const val INBOX_DOCUMENTEN_RECHT = "inbox"
        private const val MAX_REMEMBERED_ZAKEN = 1000
    }

    private val rememberedZaken = ConcurrentHashMap<UUID, RememberedZaak>()

    internal var clock: Clock = Clock.systemUTC()

    /**
     * Who may receive [event]: [Nobody] when the facts it depends on cannot be read, for example because the
     * zaak was deleted or Open Zaak cannot be reached. The facts are read as the system user, because delivery
     * runs outside the request that created the event. Any other failure is a fault in ZAC and is thrown.
     */
    fun audienceOf(event: ScreenEvent): ScreenEventAudience =
        event.audience?.also { screenEventDeliveryStatistics.recordZaakFacts(ZaakFactSource.PRODUCER) }
            ?: try {
                runAsSystemUser { resolve(event) }
            } catch (webApplicationException: WebApplicationException) {
                nobodyBecauseFactsAreUnreadable(event, webApplicationException)
            } catch (processingException: ProcessingException) {
                nobodyBecauseFactsAreUnreadable(event, processingException)
            } catch (zgwRuntimeException: ZgwRuntimeException) {
                nobodyBecauseFactsAreUnreadable(event, zgwRuntimeException)
            } catch (zgwErrorException: ZgwErrorException) {
                nobodyBecauseFactsAreUnreadable(event, zgwErrorException)
            }

    private fun nobodyBecauseFactsAreUnreadable(event: ScreenEvent, exception: RuntimeException): Nobody {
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

    private fun resolve(event: ScreenEvent): ScreenEventAudience {
        val resource = event.objectId.resource
        return when (event.objectType) {
            ScreenEventType.ZAAK,
            ScreenEventType.ZAAK_ROLLEN -> readersOfChangedZaak(event)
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
    }

    private fun readersOfChangedZaak(event: ScreenEvent): ZaakReaders {
        val zaakUuid = UUID.fromString(event.objectId.resource)
        // a change of the zaak or its rollen can change who may read it; a deleted zaak can no longer be read
        if (event.opcode != Opcode.DELETED) rememberedZaken.remove(zaakUuid)
        return zaakReaders(ScreenEventReaderKind.ZAAK, zaakUuid)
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
        val zaak = rememberedZaak(zaakUuid)
        return ZaakReaders(kind, zaak.zaaktypeOmschrijving, zaak.zaakAutorisatieGegevens)
    }

    private fun rememberedZaak(zaakUuid: UUID): RememberedZaak {
        val now = clock.instant()
        rememberedZaken[zaakUuid]?.takeIf { it.validUntil.isAfter(now) }?.let {
            screenEventDeliveryStatistics.recordZaakFacts(ZaakFactSource.REMEMBERED)
            return it
        }
        screenEventDeliveryStatistics.recordZaakFacts(ZaakFactSource.OPEN_ZAAK)
        val zaak = zrcClientService.readZaak(zaakUuid)
        val rememberedZaak = RememberedZaak(
            zaaktypeOmschrijving = ztcClientService.readZaaktype(zaak.zaaktype).omschrijving,
            zaakAutorisatieGegevens = readAutorisatieGegevensNow(zaak),
            validUntil = now.plus(ZAAK_FACTS_TIME_TO_LIVE)
        )
        if (rememberedZaken.size >= MAX_REMEMBERED_ZAKEN) {
            rememberedZaken.entries.removeIf { !it.value.validUntil.isAfter(now) }
            if (rememberedZaken.size >= MAX_REMEMBERED_ZAKEN) rememberedZaken.clear()
        }
        rememberedZaken[zaakUuid] = rememberedZaak
        return rememberedZaak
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
