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
import jakarta.ws.rs.NotFoundException
import jakarta.ws.rs.ProcessingException
import nl.info.client.zgw.brc.BrcClientService
import nl.info.client.zgw.brc.model.createBesluit
import nl.info.client.zgw.drc.DrcClientService
import nl.info.client.zgw.drc.model.createEnkelvoudigInformatieObject
import nl.info.client.zgw.model.createZaak
import nl.info.client.zgw.model.createZaakInformatieobjectForReads
import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.ztc.ZtcClientService
import nl.info.client.zgw.ztc.model.createZaakType
import nl.info.zac.flowable.ZaakVariabelenService.Companion.VAR_ZAAK_UUID
import nl.info.zac.flowable.task.FlowableTaskService
import nl.info.zac.log.LogCapture
import nl.info.zac.policy.ScreenEventReaderKind
import nl.info.zac.websocket.ScreenEventDeliveryStatistics
import nl.info.zac.websocket.ZaakFactSource
import nl.info.zac.websocket.event.SIGNALERING_INSTELLINGEN_OF_GROUP
import nl.info.zac.websocket.event.ScreenEventType
import nl.info.zac.zaak.ZaakspecifiekeAutorisatieService
import org.flowable.task.api.TaskInfo
import java.net.URI
import java.time.Clock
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
    val resolver = ScreenEventAudienceResolver(
        zrcClientService = zrcClientService,
        ztcClientService = ztcClientService,
        brcClientService = brcClientService,
        drcClientService = drcClientService,
        flowableTaskService = flowableTaskService,
        zaakspecifiekeAutorisatieService = zaakspecifiekeAutorisatieService,
        screenEventDeliveryStatistics = screenEventDeliveryStatistics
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
                    mdc["screenEventType"] shouldBe "ZAAK"
                    mdc["errorType"] shouldBe NotFoundException::class.java.name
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
            lateinit var audience: ScreenEventAudience
            val records = LogCapture(ScreenEventAudienceResolver::class).use { logCapture ->
                audience = resolver.audienceOf(ScreenEventType.ZAAK.updated(zaakUuid))
                logCapture.records
            }

            then("nobody receives it") {
                audience shouldBe ScreenEventAudience.Nobody
            }

            then("the unexpected failure is logged as a warning with the exception") {
                with(records.single()) {
                    level shouldBe Level.WARNING
                    mdc["errorType"] shouldBe ProcessingException::class.java.name
                    thrown shouldBe processingException
                }
            }
        }
    }

    given("a zaak event whose audience fails for a reason other than unreadable facts") {
        val zaakUuid = UUID.randomUUID()
        every { zrcClientService.readZaak(zaakUuid) } throws IllegalStateException("fakeExceptionMessage")

        `when`("its audience is determined") {
            val exception = shouldThrow<IllegalStateException> {
                resolver.audienceOf(ScreenEventType.ZAAK.updated(zaakUuid))
            }

            then("the failure is thrown, so that the observer logs it as a fault") {
                exception.message shouldBe "fakeExceptionMessage"
            }
        }
    }
})
