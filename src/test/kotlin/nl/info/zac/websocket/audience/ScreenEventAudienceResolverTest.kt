/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.audience

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.websocket.Session
import jakarta.ws.rs.ForbiddenException
import jakarta.ws.rs.NotFoundException
import jakarta.ws.rs.ProcessingException
import jakarta.ws.rs.WebApplicationException
import jakarta.ws.rs.core.Response
import nl.info.client.zgw.brc.BrcClientService
import nl.info.client.zgw.brc.model.createBesluit
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakInformatieobjectForReads
import nl.info.client.zgw.shared.exception.ZgwErrorException
import nl.info.client.zgw.shared.model.ZgwError
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.exception.ZrcRuntimeException
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.zac.flowable.ZaakVariabelenService.Companion.VAR_ZAAK_UUID
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.log.LogCapture
import nl.info.zac.policy.ScreenEventReaderKind
import nl.info.zac.websocket.ScreenEventConnectionRegistry
import nl.info.zac.websocket.ScreenEventDeliveryStatistics
import nl.info.zac.websocket.ZaakFactSource
import nl.info.zac.websocket.event.SIGNALERING_INSTELLINGEN_OF_GROUP
import nl.info.zac.websocket.event.ScreenEventType
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import org.flowable.task.api.TaskInfo
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.logging.Level

class ScreenEventAudienceResolverTest : BehaviorSpec({
    val zrcClientService = mockk<ZrcClientService>()
    val ztcClientService = mockk<ZtcClientService>()
    val brcClientService = mockk<BrcClientService>()
    val drcClientService = mockk<DrcClientService>()
    val flowableTaskService = mockk<FlowableTaskService>()
    val zaakspecifiekeAutorisatieService = mockk<ZaakspecifiekeAutorisatieService>()
    val screenEventDeliveryStatistics = mockk<ScreenEventDeliveryStatistics>(relaxed = true)
    val screenEventConnectionRegistry = mockk<ScreenEventConnectionRegistry>()
    val resolver = ScreenEventAudienceResolver(
        zrcClientService = zrcClientService,
        ztcClientService = ztcClientService,
        brcClientService = brcClientService,
        drcClientService = drcClientService,
        flowableTaskService = flowableTaskService,
        zaakspecifiekeAutorisatieService = zaakspecifiekeAutorisatieService,
        screenEventDeliveryStatistics = screenEventDeliveryStatistics,
        zaakFactsMemory = InMemoryZaakFactsMemory(),
        screenEventConnectionRegistry = screenEventConnectionRegistry
    )
    val zaaktype = createZaakType(omschrijving = "fakeZaaktype")
    val now = Instant.parse("2026-11-29T12:00:00Z")

    fun givenZaak(zaakUuid: UUID = UUID.randomUUID()) = createZaak(uuid = zaakUuid, zaaktypeUri = zaaktype.url).also {
        every { zrcClientService.readZaak(it.uuid) } returns it
        every { ztcClientService.readZaaktype(zaaktype.url) } returns zaaktype
        every { zrcClientService.listZaakeigenschappen(it.uuid) } returns emptyList()
        resolver.clock = Clock.fixed(now, ZoneOffset.UTC)
    }

    afterEach { checkUnnecessaryStub() }

    given("a zaak event") {
        val zaak = givenZaak()

        `when`("its audience is determined") {
            val audience = resolver.audienceOf(ScreenEventType.ZAAK.updated(zaak))

            then("the readers of the zaak by the zaak policy receive it") {
                audience.shouldBeInstanceOf<ScreenEventAudience.ZaakReaders>()
                audience.kind shouldBe ScreenEventReaderKind.ZAAK
                audience.zaaktypeOmschrijving shouldBe "fakeZaaktype"
                audience.zaakAutorisatieGegevens.isZaakspecifiekGeautoriseerd shouldBe false
            }
        }
    }

    given("two events about the same zaak within 10 seconds") {
        val zaak = givenZaak()

        `when`("their audiences are determined") {
            resolver.audienceOf(ScreenEventType.ZAAK.updated(zaak))
            resolver.clock = Clock.fixed(now.plusSeconds(9), ZoneOffset.UTC)
            resolver.audienceOf(ScreenEventType.ZAAK_TAKEN.updated(zaak))

            then("the zaak is read from Open Zaak once") {
                verify(exactly = 1) { zrcClientService.readZaak(zaak.uuid) }
            }

            then("the statistics count one read from Open Zaak and one remembered zaak") {
                verify(atLeast = 1) { screenEventDeliveryStatistics.recordZaakFacts(ZaakFactSource.OPEN_ZAAK) }
                verify(atLeast = 1) { screenEventDeliveryStatistics.recordZaakFacts(ZaakFactSource.REMEMBERED) }
            }
        }
    }

    given("two events about the same zaak more than 10 seconds apart") {
        val zaak = givenZaak()

        `when`("their audiences are determined") {
            resolver.audienceOf(ScreenEventType.ZAAK.updated(zaak))
            resolver.clock = Clock.fixed(now.plusSeconds(11), ZoneOffset.UTC)
            resolver.audienceOf(ScreenEventType.ZAAK.updated(zaak))

            then("the zaak is read again") {
                verify(exactly = 2) { zrcClientService.readZaak(zaak.uuid) }
            }
        }
    }

    given("a rol event right after another event about the same zaak") {
        val zaak = givenZaak()

        `when`("their audiences are determined") {
            resolver.audienceOf(ScreenEventType.ZAAK.updated(zaak))
            resolver.audienceOf(ScreenEventType.ZAAK_ROLLEN.updated(zaak))

            then("the zaak is read again, because a rol can change who may read it") {
                verify(exactly = 2) { zrcClientService.readZaak(zaak.uuid) }
            }
        }
    }

    given("a zaak event right after another event about the same zaak") {
        val zaak = givenZaak()

        `when`("their audiences are determined") {
            resolver.audienceOf(ScreenEventType.ZAAK_TAKEN.updated(zaak))
            resolver.audienceOf(ScreenEventType.ZAAK.updated(zaak))

            then(
                "the zaak is read again, because a change of the zaak, such as zaakspecifieke autorisatie, " +
                    "can change who may read it"
            ) {
                verify(exactly = 2) { zrcClientService.readZaak(zaak.uuid) }
            }
        }
    }

    given("an event about a zaak that is deleted right after") {
        val zaak = givenZaak()

        `when`("the audience of its deletion is determined") {
            resolver.audienceOf(ScreenEventType.ZAAK_TAKEN.updated(zaak))
            val audience = resolver.audienceOf(ScreenEventType.ZAAK.deleted(zaak.uuid))

            then("the readers of the zaak as it was remembered receive it, because a deleted zaak cannot be read") {
                audience.shouldBeInstanceOf<ScreenEventAudience.ZaakReaders>()
                verify(exactly = 1) { zrcClientService.readZaak(zaak.uuid) }
            }
        }
    }

    given("a taak event") {
        val zaak = givenZaak()
        val taskInfo = mockk<TaskInfo>()
        every { flowableTaskService.readTask("fakeTaskId") } returns taskInfo
        every { taskInfo.scopeType } returns "cmmn"
        every { taskInfo.caseVariables } returns mapOf(VAR_ZAAK_UUID to zaak.uuid)

        `when`("its audience is determined") {
            val audience = resolver.audienceOf(ScreenEventType.TAAK.updated("fakeTaskId"))

            then("the readers of its zaak by the taak policy receive it") {
                audience.shouldBeInstanceOf<ScreenEventAudience.ZaakReaders>()
                audience.kind shouldBe ScreenEventReaderKind.TAAK
            }
        }
    }

    given("a document event for a document in two zaken") {
        val firstZaak = givenZaak()
        val secondZaak = givenZaak()
        val documentUuid = UUID.randomUUID()
        val enkelvoudigInformatieobject = createEnkelvoudigInformatieObject(uuid = documentUuid)
        every { drcClientService.readEnkelvoudigInformatieobject(documentUuid) } returns enkelvoudigInformatieobject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieobject) } returns listOf(
            createZaakInformatieobjectForReads(zaak = URI("https://example.com/zaken/${firstZaak.uuid}")),
            createZaakInformatieobjectForReads(zaak = URI("https://example.com/zaken/${secondZaak.uuid}"))
        )

        `when`("its audience is determined") {
            val audience = resolver.audienceOf(ScreenEventType.ENKELVOUDIG_INFORMATIEOBJECT.updated(documentUuid))

            then("the readers of either zaak by the document policy receive it") {
                audience.shouldBeInstanceOf<ScreenEventAudience.AnyOf>()
                audience.audiences.map { (it as ScreenEventAudience.ZaakReaders).kind } shouldBe
                    listOf(ScreenEventReaderKind.DOCUMENT, ScreenEventReaderKind.DOCUMENT)
            }
        }
    }

    given("a document event for a document without a zaak") {
        val documentUuid = UUID.randomUUID()
        val enkelvoudigInformatieobject = createEnkelvoudigInformatieObject(uuid = documentUuid)
        every { drcClientService.readEnkelvoudigInformatieobject(documentUuid) } returns enkelvoudigInformatieobject
        every { zrcClientService.listZaakinformatieobjecten(enkelvoudigInformatieobject) } returns emptyList()

        `when`("its audience is determined") {
            val audience = resolver.audienceOf(ScreenEventType.ENKELVOUDIG_INFORMATIEOBJECT.updated(documentUuid))

            then(
                "the users with the inbox right receive it, which includes every user with the ontkoppelde " +
                    "documenten right"
            ) {
                audience shouldBe ScreenEventAudience.WerklijstReaders("inbox")
            }
        }
    }

    given("a besluit event") {
        val zaak = givenZaak()
        val besluitUuid = UUID.randomUUID()
        every { brcClientService.readBesluit(besluitUuid) } returns
            createBesluit(zaakUri = URI("https://example.com/zaken/${zaak.uuid}"))

        `when`("its audience is determined") {
            val audience = resolver.audienceOf(ScreenEventType.BESLUIT.updated(besluitUuid))

            then("the readers of its zaak receive it") {
                audience.shouldBeInstanceOf<ScreenEventAudience.ZaakReaders>()
            }
        }
    }

    given("a configuration event") {
        `when`("its audience is determined") {
            then("everyone receives it") {
                resolver.audienceOf(ScreenEventType.ZAAKTYPE_CONFIGURATIES.updated("fakeId")) shouldBe
                    ScreenEventAudience.Everyone
            }
        }
    }

    given("a signaleringen event") {
        `when`("its audience is determined") {
            then("the user or the members of the group it is for receive it") {
                resolver.audienceOf(ScreenEventType.SIGNALERINGEN.updated("fakeTarget")) shouldBe
                    ScreenEventAudience.AnyOf(
                        listOf(ScreenEventAudience.User("fakeTarget"), ScreenEventAudience.GroupMembers("fakeTarget"))
                    )
            }
        }
    }

    given("signalering instellingen events") {
        `when`("their audiences are determined") {
            then("a change of the settings of a user goes to that user") {
                resolver.audienceOf(ScreenEventType.SIGNALERING_INSTELLINGEN.updated("fakeUsername")) shouldBe
                    ScreenEventAudience.User("fakeUsername")
            }

            then("a change of the settings of a group goes to everyone, because beheerders read those settings") {
                resolver.audienceOf(
                    ScreenEventType.SIGNALERING_INSTELLINGEN.updated("fakeGroup", SIGNALERING_INSTELLINGEN_OF_GROUP)
                ) shouldBe ScreenEventAudience.Everyone
            }
        }
    }

    given("a batch progress event") {
        val event = ScreenEventType.ZAKEN_VERDELEN.updated("fakeBatchId").apply { actorUsername = "fakeUsername" }

        `when`("its audience is determined") {
            then("only the user who started the batch receives it") {
                resolver.audienceOf(event) shouldBe ScreenEventAudience.User("fakeUsername")
            }
        }
    }

    given("an event whose producer set the audience") {
        val event = ScreenEventType.ZAAK.updated(UUID.randomUUID()).apply { audience = ScreenEventAudience.Everyone }

        `when`("its audience is determined") {
            then("that audience is used and nothing is read") {
                resolver.audienceOf(event) shouldBe ScreenEventAudience.Everyone
            }
        }
    }

    given("a zaak event for a zaak that was deleted") {
        val zaakUuid = UUID.randomUUID()
        every { zrcClientService.readZaak(zaakUuid) } throws NotFoundException("fakeExceptionMessage")

        `when`("its audience is determined") {
            lateinit var audience: ScreenEventAudience
            val records = LogCapture(ScreenEventAudienceResolver::class).use { logCapture ->
                audience = resolver.audienceOf(ScreenEventType.ZAAK.updated(zaakUuid))
                logCapture.records
            }

            then("nobody receives it") {
                audience shouldBe ScreenEventAudience.Nobody
            }

            then(
                "the expected failure is logged at FINE with the type of the event and of the exception, " +
                    "but not with its message"
            ) {
                with(records.single()) {
                    level shouldBe Level.FINE
                    message shouldBe "No audience for screen event, so it is sent to nobody"
                    fields["screenEventType"] shouldBe "ZAAK"
                    fields["errorType"] shouldBe NotFoundException::class.java.name
                    thrown shouldBe null
                    containsAnywhere("fakeExceptionMessage") shouldBe false
                }
            }
        }
    }

    given("the events of the new beheer, inbox and personal lists") {
        `when`("their audiences are determined") {
            then("configuration goes to everyone, the inbox lists to the users with the inbox right, " +
                "and preferences to their user") {
                listOf(
                    ScreenEventType.MAIL_TEMPLATES,
                    ScreenEventType.REFERENTIETABELLEN,
                    ScreenEventType.BPMN_PROCESS_DEFINITIONS
                ).forEach { resolver.audienceOf(it.updated("fakeId")) shouldBe ScreenEventAudience.Everyone }
                listOf(
                    ScreenEventType.INBOX_DOCUMENTEN,
                    ScreenEventType.ONTKOPPELDE_DOCUMENTEN,
                    ScreenEventType.INBOX_PRODUCTAANVRAGEN
                ).forEach {
                    resolver.audienceOf(it.updated("fakeId")) shouldBe ScreenEventAudience.WerklijstReaders("inbox")
                }
                resolver.audienceOf(ScreenEventType.GEBRUIKERSVOORKEUREN.updated("fakeUsername")) shouldBe
                    ScreenEventAudience.User("fakeUsername")
            }
        }
    }

    given("a zaak event while Open Zaak cannot be reached") {
        val zaakUuid = UUID.randomUUID()
        val processingException = ProcessingException("fakeExceptionMessage")
        every { zrcClientService.readZaak(zaakUuid) } throws processingException

        `when`("its audience is determined") {
            val screenEventAudienceUnavailableException = shouldThrow<ScreenEventAudienceUnavailableException> {
                resolver.audienceOf(ScreenEventType.ZAAK.updated(zaakUuid))
            }

            then("it is reported as unavailable for now, so that the delivery is tried again, and not sent to nobody") {
                screenEventAudienceUnavailableException.cause shouldBe processingException
            }
        }
    }

    given("a zaak event while Open Zaak answers with a server error") {
        val zaakUuid = UUID.randomUUID()
        every { zrcClientService.readZaak(zaakUuid) } throws ZrcRuntimeException("fakeExceptionMessage")

        `when`("its audience is determined") {
            val screenEventAudienceUnavailableException = shouldThrow<ScreenEventAudienceUnavailableException> {
                resolver.audienceOf(ScreenEventType.ZAAK.updated(zaakUuid))
            }

            then("it is reported as unavailable for now") {
                screenEventAudienceUnavailableException.cause.shouldBeInstanceOf<ZrcRuntimeException>()
            }
        }
    }

    given("a zaak event while Open Zaak answers that it gets too many requests") {
        val zaakUuid = UUID.randomUUID()
        val zgwErrorException = ZgwErrorException(
            ZgwError(type = null, code = "throttled", title = null, status = 429, detail = null, instance = null)
        )
        every { zrcClientService.readZaak(zaakUuid) } throws zgwErrorException

        `when`("its audience is determined") {
            val screenEventAudienceUnavailableException = shouldThrow<ScreenEventAudienceUnavailableException> {
                resolver.audienceOf(ScreenEventType.ZAAK.updated(zaakUuid))
            }

            then("it is reported as unavailable for now, so that the delivery is tried again and not dropped") {
                screenEventAudienceUnavailableException.cause shouldBe zgwErrorException
            }
        }
    }

    given("a zaak event while Open Zaak answers that it is unavailable") {
        val zaakUuid = UUID.randomUUID()
        val webApplicationException = WebApplicationException(Response.Status.SERVICE_UNAVAILABLE)
        every { zrcClientService.readZaak(zaakUuid) } throws webApplicationException

        `when`("its audience is determined") {
            val screenEventAudienceUnavailableException = shouldThrow<ScreenEventAudienceUnavailableException> {
                resolver.audienceOf(ScreenEventType.ZAAK.updated(zaakUuid))
            }

            then("it is reported as unavailable for now") {
                screenEventAudienceUnavailableException.cause shouldBe webApplicationException
            }
        }
    }

    given("a zaak event that Open Zaak rejects as a bad request") {
        val zaakUuid = UUID.randomUUID()
        every { zrcClientService.readZaak(zaakUuid) } throws ZgwErrorException(
            ZgwError(type = null, code = "invalid", title = null, status = 400, detail = null, instance = null)
        )

        `when`("its audience is determined") {
            val audience = LogCapture(ScreenEventAudienceResolver::class).use {
                resolver.audienceOf(ScreenEventType.ZAAK.updated(zaakUuid))
            }

            then("nobody receives it, because trying again does not help") {
                audience shouldBe ScreenEventAudience.Nobody
            }
        }
    }

    given("a zaak event whose zaak the system user may not read") {
        val zaakUuid = UUID.randomUUID()
        every { zrcClientService.readZaak(zaakUuid) } throws ForbiddenException("fakeExceptionMessage")

        `when`("its audience is determined") {
            val audience = LogCapture(ScreenEventAudienceResolver::class).use {
                resolver.audienceOf(ScreenEventType.ZAAK.updated(zaakUuid))
            }

            then("nobody receives it, because trying again does not help") {
                audience shouldBe ScreenEventAudience.Nobody
            }
        }
    }

    given("a zaak whose readers a write changed right after an event of the zaak") {
        val zaak = givenZaak()
        resolver.audienceOf(ScreenEventType.ZAAK_TAKEN.updated(zaak))

        `when`("the next event of the zaak is routed, before the notification of the change arrives") {
            resolver.onZaakReadershipChanged(ZaakReadershipChanged(zaak.uuid))
            resolver.audienceOf(ScreenEventType.ZAAK_NOTITIES.updated(zaak.uuid))

            then("the zaak is read again, so that a removed medewerker no longer and an added one already gets it") {
                verify(exactly = 2) { zrcClientService.readZaak(zaak.uuid) }
            }
        }
    }

    given("a zaak whose readers a write changed, and the rol event of that change") {
        val zaak = givenZaak()
        val zaaktypeAfterChange = createZaakType(omschrijving = "fakeZaaktypeAfterChange")
        resolver.audienceOf(ScreenEventType.ZAAK_TAKEN.updated(zaak))
        resolver.onZaakReadershipChanged(ZaakReadershipChanged(zaak.uuid))
        every { ztcClientService.readZaaktype(zaaktype.url) } returns zaaktypeAfterChange
        resolver.audienceOf(ScreenEventType.ZAAK_NOTITIES.updated(zaak.uuid))

        `when`("the audience of the rol event is determined") {
            val resolvedAudience = resolver.resolve(ScreenEventType.ZAAK_ROLLEN.updated(zaak))
            val audience = resolvedAudience.audience

            then("the readers after and the readers before the change receive it, so a user who lost access learns it") {
                audience.shouldBeInstanceOf<ScreenEventAudience.AnyOf>()
                audience.audiences.map { (it as ScreenEventAudience.ZaakReaders).zaaktypeOmschrijving } shouldBe
                    listOf("fakeZaaktypeAfterChange", "fakeZaaktype")
            }

            then("a retry of its delivery, before it reached anyone, still goes to the readers before the change") {
                resolver.audienceOf(ScreenEventType.ZAAK_ROLLEN.updated(zaak))
                    .shouldBeInstanceOf<ScreenEventAudience.AnyOf>()
                    .audiences.map { (it as ScreenEventAudience.ZaakReaders).zaaktypeOmschrijving } shouldBe
                    listOf("fakeZaaktypeAfterChange", "fakeZaaktype")
            }

            then("once it reached its readers, a later rol event goes to the readers after the change only") {
                resolvedAudience.routed()
                resolver.audienceOf(ScreenEventType.ZAAK_ROLLEN.updated(zaak))
                    .shouldBeInstanceOf<ScreenEventAudience.ZaakReaders>()
                    .zaaktypeOmschrijving shouldBe "fakeZaaktypeAfterChange"
            }
        }
    }

    given("a zaak that was last seen half an hour before it is deleted") {
        val zaak = givenZaak()
        resolver.audienceOf(ScreenEventType.ZAAK_TAKEN.updated(zaak))
        resolver.clock = Clock.fixed(now.plus(Duration.ofMinutes(30)), ZoneOffset.UTC)

        `when`("the audience of its deletion is determined") {
            val audience = resolver.audienceOf(ScreenEventType.ZAAK.deleted(zaak.uuid))

            then("the users who could read it last receive it, without reading the zaak that is gone") {
                audience.shouldBeInstanceOf<ScreenEventAudience.ZaakReaders>()
                    .zaaktypeOmschrijving shouldBe "fakeZaaktype"
                verify(exactly = 1) { zrcClientService.readZaak(zaak.uuid) }
            }
        }
    }

    given("a zaak that was not seen in the last hour before it is deleted") {
        val zaakUuid = UUID.randomUUID()
        every { zrcClientService.readZaak(zaakUuid) } throws NotFoundException("fakeExceptionMessage")

        `when`("the audience of its deletion is determined") {
            val audience = LogCapture(ScreenEventAudienceResolver::class).use {
                resolver.audienceOf(ScreenEventType.ZAAK.deleted(zaakUuid))
            }

            then("nobody receives it, because nobody can be known to have read it") {
                audience shouldBe ScreenEventAudience.Nobody
            }
        }
    }

    given("a zaak event whose audience fails for a reason other than unreadable facts") {
        val zaakUuid = UUID.randomUUID()
        every { zrcClientService.readZaak(zaakUuid) } throws IllegalStateException("fakeExceptionMessage")

        `when`("its audience is determined") {
            val illegalStateException = shouldThrow<IllegalStateException> {
                resolver.audienceOf(ScreenEventType.ZAAK.updated(zaakUuid))
            }

            then("the failure is thrown, so that the observer logs it as a fault") {
                illegalStateException.message shouldBe "fakeExceptionMessage"
            }
        }
    }

    given("a zaak that ZAC did not see since it started, and a user who is connected") {
        val zaak = givenZaak()
        val zaaktypeAfterChange = createZaakType(omschrijving = "fakeZaaktypeAfterChange")
        every { screenEventConnectionRegistry.listSessions() } returns setOf(mockk<Session>())

        `when`("a write takes readers away and the audience of its rol event is determined") {
            resolver.onZaakReadershipChanged(ZaakReadershipChanged(zaak.uuid, isAboutToChange = true))
            every { ztcClientService.readZaaktype(zaaktype.url) } returns zaaktypeAfterChange
            resolver.onZaakReadershipChanged(ZaakReadershipChanged(zaak.uuid))
            val audience = resolver.audienceOf(ScreenEventType.ZAAK_ROLLEN.updated(zaak))

            then("the readers before the change receive it too, so that a medewerker who lost access learns it") {
                audience.shouldBeInstanceOf<ScreenEventAudience.AnyOf>()
                    .audiences.map { (it as ScreenEventAudience.ZaakReaders).zaaktypeOmschrijving } shouldBe
                    listOf("fakeZaaktypeAfterChange", "fakeZaaktype")
            }
        }
    }

    given("a zaak that ZAC did not see since it started, and nobody who is connected") {
        val zaakUuid = UUID.randomUUID()
        every { screenEventConnectionRegistry.listSessions() } returns emptySet()

        `when`("a write is about to take readers away") {
            resolver.onZaakReadershipChanged(ZaakReadershipChanged(zaakUuid, isAboutToChange = true))

            then("the zaak is not read, because nobody can hold it on screen") {
                verify(exactly = 0) { zrcClientService.readZaak(zaakUuid) }
            }
        }
    }

    given("a zaak whose facts were read just before, and a user who is connected") {
        val zaak = givenZaak()
        every { screenEventConnectionRegistry.listSessions() } returns setOf(mockk<Session>())
        resolver.audienceOf(ScreenEventType.ZAAK_TAKEN.updated(zaak))

        `when`("a write is about to take readers away") {
            resolver.onZaakReadershipChanged(ZaakReadershipChanged(zaak.uuid, isAboutToChange = true))

            then("the zaak is not read again, because the readers before the change are known already") {
                verify(exactly = 1) { zrcClientService.readZaak(zaak.uuid) }
            }
        }
    }

    given("a zaak that cannot be read before a write takes readers away, and a user who is connected") {
        val zaakUuid = UUID.randomUUID()
        every { screenEventConnectionRegistry.listSessions() } returns setOf(mockk<Session>())
        every { zrcClientService.readZaak(zaakUuid) } throws ProcessingException("fakeExceptionMessage")

        `when`("the write is about to take readers away") {
            val records = LogCapture(ScreenEventAudienceResolver::class).use { logCapture ->
                resolver.onZaakReadershipChanged(ZaakReadershipChanged(zaakUuid, isAboutToChange = true))
                logCapture.records
            }

            then("the write goes on and the failure is logged as a warning") {
                with(records.single()) {
                    level shouldBe Level.WARNING
                    message shouldBe "The readers of a zaak before a change of its readers could not be read"
                    fields["errorType"] shouldBe ProcessingException::class.java.name
                }
            }
        }
    }
})
