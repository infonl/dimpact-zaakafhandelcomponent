/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.andThenJust
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import io.mockk.verifyOrder
import nl.info.zac.event.EventingService
import nl.info.zac.log.LogCapture
import nl.info.zac.policy.ScreenEventReaderKind
import nl.info.zac.screenevent.audience.ScreenEventAudience
import nl.info.zac.screenevent.event.ScreenEvent
import nl.info.zac.screenevent.event.ScreenEventType
import nl.info.zac.search.model.zoekobject.ZaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import java.time.Duration
import java.util.logging.Level

class SearchIndexChangeNotifierTest : BehaviorSpec({
    fun zaakZoekObject(zaaktypeOmschrijving: String, isZaakspecifiekGeautoriseerd: Boolean = false) =
        mockk<ZaakZoekObject>().also {
            every { it.getType() } returns ZoekObjectType.ZAAK
            every { it.zaaktypeOmschrijving } returns zaaktypeOmschrijving
            every { it.isZaakspecifiekGeautoriseerd } returns isZaakspecifiekGeautoriseerd
            every { it.zaakGeautoriseerdeMedewerkers } returns listOf("fakeUsername")
        }

    given("three indexed zaken, two of the same zaaktype") {
        val reindexSupportService = mockk<ReindexSupportService>()
        val eventingService = mockk<EventingService>()
        val notifier = SearchIndexChangeNotifier(reindexSupportService, eventingService).apply { start() }
        val events = mutableListOf<ScreenEvent>()
        every { reindexSupportService.softCommit() } just runs
        every { eventingService.send(capture(events)) } just runs
        notifier.indexed(listOf(zaakZoekObject("fakeZaaktype"), zaakZoekObject("fakeZaaktype")))
        notifier.indexed(listOf(zaakZoekObject("fakeOtherZaaktype", isZaakspecifiekGeautoriseerd = true)))

        `when`("the pending changes are flushed") {
            notifier.flush()
            notifier.stop()

            then("ZAC commits Solr first and then sends one ZOEKINDEX event for zaken") {
                verifyOrder {
                    reindexSupportService.softCommit()
                    eventingService.send(any<ScreenEvent>())
                }
                events shouldHaveSize 1
                events.single().objectType shouldBe ScreenEventType.ZOEKINDEX
                events.single().objectId.resource shouldBe "ZAAK"
            }

            then("the event goes to the readers of either zaaktype, one readership per zaaktype") {
                val audience = events.single().audience
                audience.shouldBeInstanceOf<ScreenEventAudience.AnyOf>()
                audience.audiences.map { (it as ScreenEventAudience.ZaakReaders).zaaktypeOmschrijving }.toSet() shouldBe
                    setOf("fakeZaaktype", "fakeOtherZaaktype")
                audience.audiences shouldHaveSize 2
                audience.audiences.all { (it as ScreenEventAudience.ZaakReaders).kind == ScreenEventReaderKind.ZAAK } shouldBe
                    true
            }
        }
    }

    given("a removed taak") {
        val reindexSupportService = mockk<ReindexSupportService>()
        val eventingService = mockk<EventingService>()
        val notifier = SearchIndexChangeNotifier(reindexSupportService, eventingService).apply { start() }
        val events = mutableListOf<ScreenEvent>()
        every { reindexSupportService.softCommit() } just runs
        every { eventingService.send(capture(events)) } just runs
        notifier.removed(ZoekObjectType.TAAK)

        `when`("the pending changes are flushed") {
            notifier.flush()
            notifier.stop()

            then("the ZOEKINDEX event for taken goes to everyone, because a removed taak has no facts left") {
                events.single().objectId.resource shouldBe "TAAK"
                events.single().audience shouldBe ScreenEventAudience.Everyone
            }
        }
    }

    given("indexed zaken of more zaaktypen than the maximum number of readerships") {
        val reindexSupportService = mockk<ReindexSupportService>()
        val eventingService = mockk<EventingService>()
        val notifier = SearchIndexChangeNotifier(reindexSupportService, eventingService).apply { start() }
        val events = mutableListOf<ScreenEvent>()
        every { reindexSupportService.softCommit() } just runs
        every { eventingService.send(capture(events)) } just runs
        notifier.indexed((0..SearchIndexChangeNotifier.MAX_READERSHIPS).map { zaakZoekObject("fakeZaaktype$it") })

        `when`("the pending changes are flushed") {
            notifier.flush()
            notifier.stop()

            then("one ZOEKINDEX event for zaken goes to everyone, so that its audience stays small enough for OPA") {
                events.single().objectId.resource shouldBe "ZAAK"
                events.single().audience shouldBe ScreenEventAudience.Everyone
            }
        }
    }

    given("nothing indexed") {
        val reindexSupportService = mockk<ReindexSupportService>()
        val eventingService = mockk<EventingService>()
        val notifier = SearchIndexChangeNotifier(reindexSupportService, eventingService)

        `when`("a flush runs") {
            notifier.flush()

            then("ZAC neither commits nor sends an event") {
                verify(exactly = 0) {
                    reindexSupportService.softCommit()
                    eventingService.send(any<ScreenEvent>())
                }
            }
        }
    }

    given("a commit that fails once") {
        val reindexSupportService = mockk<ReindexSupportService>()
        val eventingService = mockk<EventingService>()
        val notifier = SearchIndexChangeNotifier(reindexSupportService, eventingService).apply { start() }
        val events = mutableListOf<ScreenEvent>()
        every { reindexSupportService.softCommit() } throws IndexingException("fakeMessage") andThenJust runs
        notifier.indexed(listOf(zaakZoekObject("fakeZaaktype")))

        `when`("the pending changes are flushed") {
            val records = LogCapture(SearchIndexChangeNotifier::class).use { logCapture ->
                notifier.flush()
                logCapture.records
            }

            then("no event is sent, so that no list reads the search index before Solr shows the change") {
                verify(exactly = 0) { eventingService.send(any<ScreenEvent>()) }
            }

            then("a warning with the exception of the failed commit is logged") {
                with(records.single()) {
                    level shouldBe Level.WARNING
                    message shouldBe "Soft commit of the search index failed, so the search index event waits for a later commit"
                    thrown.shouldBeInstanceOf<IndexingException>()
                }
            }
        }

        `when`("the changes are flushed again once Solr is reachable") {
            every { eventingService.send(capture(events)) } just runs
            notifier.flush()
            notifier.stop()

            then("the kept changes are committed and their ZOEKINDEX event is sent to the readers of the zaak") {
                events.single().objectId.resource shouldBe "ZAAK"
                val audience = events.single().audience
                audience.shouldBeInstanceOf<ScreenEventAudience.AnyOf>()
                audience.audiences.map { (it as ScreenEventAudience.ZaakReaders).zaaktypeOmschrijving } shouldBe
                    listOf("fakeZaaktype")
            }
        }
    }

    given("a complete reindex of documenten") {
        val reindexSupportService = mockk<ReindexSupportService>()
        val eventingService = mockk<EventingService>()
        val notifier = SearchIndexChangeNotifier(reindexSupportService, eventingService).apply { start() }
        val events = mutableListOf<ScreenEvent>()
        every { reindexSupportService.softCommit() } just runs
        every { eventingService.send(capture(events)) } just runs
        notifier.reindexed(ZoekObjectType.DOCUMENT)

        `when`("the pending changes are flushed") {
            notifier.flush()
            notifier.stop()

            then("one ZOEKINDEX event for documenten goes to everyone, because any list of documenten can have changed") {
                events.single().objectId.resource shouldBe "DOCUMENT"
                events.single().audience shouldBe ScreenEventAudience.Everyone
            }
        }
    }

    given("a notifier that never flushed") {
        val notifier = SearchIndexChangeNotifier(mockk(), mockk())

        `when`("the delay of the next flush is determined") {
            val delay = notifier.nextFlushDelay()

            then("the first change is flushed after the short debounce") {
                delay shouldBe SearchIndexChangeNotifier.DEBOUNCE
            }
        }
    }

    given("a notifier that flushed one second ago") {
        val reindexSupportService = mockk<ReindexSupportService>()
        var now = 0L
        val notifier = SearchIndexChangeNotifier(reindexSupportService, mockk(relaxed = true)).apply {
            nanoTime = { now }
            start()
        }
        every { reindexSupportService.softCommit() } just runs
        notifier.removed(ZoekObjectType.ZAAK)
        notifier.flush()
        notifier.stop()
        now = Duration.ofSeconds(1).toNanos()

        `when`("the delay of the next flush is determined") {
            val delay = notifier.nextFlushDelay()

            then("the next flush backs off until the back-off time since the last flush has passed") {
                delay shouldBe SearchIndexChangeNotifier.BACKOFF - Duration.ofSeconds(1)
            }
        }

        `when`("the delay is determined once the back-off time has passed") {
            now = SearchIndexChangeNotifier.BACKOFF.toNanos()
            val delay = notifier.nextFlushDelay()

            then("the next change is flushed after the short debounce again") {
                delay shouldBe SearchIndexChangeNotifier.DEBOUNCE
            }
        }
    }
})
