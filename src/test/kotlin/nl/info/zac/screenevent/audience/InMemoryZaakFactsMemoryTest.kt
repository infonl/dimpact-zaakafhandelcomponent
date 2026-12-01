/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import nl.info.zac.search.model.ZaakAutorisatieGegevens
import java.time.Instant
import java.util.UUID

class InMemoryZaakFactsMemoryTest : BehaviorSpec({
    val now = Instant.parse("2026-11-30T09:00:00Z")
    val facts = ZaakFacts("fakeZaaktype", ZaakAutorisatieGegevens(false) { emptyList() })

    given("a memory that holds the facts of as many zaken as it may") {
        val memory = InMemoryZaakFactsMemory()
        val oldestZaakUuid = UUID.randomUUID()
        memory.remember(
            zaakUuid = oldestZaakUuid,
            facts = facts,
            now = now.minusSeconds(1),
            readAfterChange = 0L
        )
        repeat(InMemoryZaakFactsMemory.MAX_REMEMBERED_ZAKEN - 1) {
            memory.remember(zaakUuid = UUID.randomUUID(), facts = facts, now = now, readAfterChange = 0L)
        }

        `when`("the facts of one more zaak are remembered") {
            memory.remember(zaakUuid = UUID.randomUUID(), facts = facts, now = now, readAfterChange = 0L)

            then("the facts read longest ago are forgotten, so the memory stays bounded") {
                memory.lastKnownFacts(oldestZaakUuid, now).shouldBeEmpty()
                (memory.size() <= InMemoryZaakFactsMemory.MAX_REMEMBERED_ZAKEN) shouldBe true
            }
        }
    }

    given("facts that were read more than an hour ago") {
        val memory = InMemoryZaakFactsMemory()
        val zaakUuid = UUID.randomUUID()
        memory.remember(
            zaakUuid = zaakUuid,
            facts = facts,
            now = now.minus(InMemoryZaakFactsMemory.ZAAK_FACTS_MEMORY),
            readAfterChange = 0L
        )

        `when`("the last known facts are asked for") {
            then("there are none") {
                memory.lastKnownFacts(zaakUuid, now).shouldBeEmpty()
            }
        }
    }

    given("a read of the facts of a zaak that started before a change of its readers") {
        val memory = InMemoryZaakFactsMemory()
        val zaakUuid = UUID.randomUUID()
        val factsBefore = ZaakFacts("fakeZaaktypeBefore", ZaakAutorisatieGegevens(false) { emptyList() })
        memory.remember(zaakUuid = zaakUuid, facts = factsBefore, now = now, readAfterChange = memory.lastChange())
        val readStartedAfter = memory.lastChange()
        memory.forgetCurrentFacts(zaakUuid, now)

        `when`("the read ends after the change") {
            memory.remember(zaakUuid = zaakUuid, facts = facts, now = now, readAfterChange = readStartedAfter)

            then("its facts are not taken as current, because they may have the readers before the change") {
                memory.currentFacts(zaakUuid, now) shouldBe null
            }

            then("the readers before the change are still known for the event of the change") {
                memory.lastKnownFacts(zaakUuid, now) shouldBe listOf(factsBefore, facts)
            }
        }
    }

    given("a change of the readers of a zaak that was not remembered, during a read of its facts") {
        val memory = InMemoryZaakFactsMemory()
        val zaakUuid = UUID.randomUUID()
        val readStartedAfter = memory.lastChange()
        memory.forgetCurrentFacts(zaakUuid, now)

        `when`("the read ends after the change") {
            memory.remember(zaakUuid = zaakUuid, facts = facts, now = now, readAfterChange = readStartedAfter)

            then("its facts are not taken as current") {
                memory.currentFacts(zaakUuid, now) shouldBe null
            }
        }
    }

    given("two reads of the facts of a zaak, of which the older one ends last") {
        val memory = InMemoryZaakFactsMemory()
        val zaakUuid = UUID.randomUUID()
        val olderFacts = ZaakFacts("fakeOlderZaaktype", ZaakAutorisatieGegevens(false) { emptyList() })
        val olderReadStartedAfter = memory.lastChange()
        memory.forgetCurrentFacts(UUID.randomUUID(), now)
        memory.remember(zaakUuid = zaakUuid, facts = facts, now = now, readAfterChange = memory.lastChange())

        `when`("the older read ends") {
            memory.remember(zaakUuid = zaakUuid, facts = olderFacts, now = now, readAfterChange = olderReadStartedAfter)

            then("the facts of the newer read stay current") {
                memory.currentFacts(zaakUuid, now) shouldBe facts
            }
        }
    }

    given("two changes of the readers of a zaak, of which the event of the first is routed") {
        val memory = InMemoryZaakFactsMemory()
        val zaakUuid = UUID.randomUUID()
        val factsBeforeFirstChange = ZaakFacts("fakeFirstZaaktype", ZaakAutorisatieGegevens(false) { emptyList() })
        val factsBeforeSecondChange = ZaakFacts("fakeSecondZaaktype", ZaakAutorisatieGegevens(false) { emptyList() })
        memory.remember(zaakUuid = zaakUuid, facts = factsBeforeFirstChange, now = now, readAfterChange = 0L)
        memory.forgetCurrentFacts(zaakUuid, now)
        val firstChange = memory.lastChange()
        memory.remember(zaakUuid = zaakUuid, facts = factsBeforeSecondChange, now = now, readAfterChange = firstChange)
        memory.forgetCurrentFacts(zaakUuid, now)

        `when`("the event of the first change reached its readers") {
            memory.readershipChangesRouted(zaakUuid, lastRoutedChange = firstChange)

            then("only the readers before the second change are still known for the event of the second change") {
                memory.lastKnownFacts(zaakUuid, now) shouldBe listOf(factsBeforeSecondChange, factsBeforeSecondChange)
            }
        }
    }

    given("a zaak whose readers change again and again without a change of who reads it, while no event is routed") {
        val memory = InMemoryZaakFactsMemory()
        val zaakUuid = UUID.randomUUID()
        memory.remember(zaakUuid = zaakUuid, facts = facts, now = now, readAfterChange = 0L)

        `when`("the readership is invalidated many times") {
            repeat(100) { memory.forgetCurrentFacts(zaakUuid, now) }

            then("the readers before the changes are kept once, so the memory does not grow with every change") {
                memory.lastKnownFacts(zaakUuid, now) shouldBe listOf(facts, facts)
            }
        }
    }

    given("a zaak whose readers change many times to other readers, while no event is routed") {
        val memory = InMemoryZaakFactsMemory()
        val zaakUuid = UUID.randomUUID()

        `when`("the readership is invalidated after every read") {
            repeat(100) { index ->
                memory.remember(
                    zaakUuid = zaakUuid,
                    facts = ZaakFacts("fakeZaaktype$index", ZaakAutorisatieGegevens(false) { emptyList() }),
                    now = now,
                    readAfterChange = memory.lastChange()
                )
                memory.forgetCurrentFacts(zaakUuid, now)
            }

            then("only the readers before the latest changes are kept, so the memory stays bounded") {
                memory.lastKnownFacts(zaakUuid, now).map { it.zaaktypeOmschrijving } shouldBe
                    (100 - InMemoryZaakFactsMemory.MAX_FACTS_BEFORE_CHANGES until 100).map { "fakeZaaktype$it" } +
                    "fakeZaaktype99"
            }
        }
    }

    given("two changes of the readers of a zaak with the same readers before them, of which the first is routed") {
        val memory = InMemoryZaakFactsMemory()
        val zaakUuid = UUID.randomUUID()
        val factsAfterChanges = ZaakFacts("fakeZaaktypeAfter", ZaakAutorisatieGegevens(false) { emptyList() })
        memory.remember(zaakUuid = zaakUuid, facts = facts, now = now, readAfterChange = 0L)
        memory.forgetCurrentFacts(zaakUuid, now)
        val firstChange = memory.lastChange()
        memory.forgetCurrentFacts(zaakUuid, now)
        memory.remember(
            zaakUuid = zaakUuid,
            facts = factsAfterChanges,
            now = now,
            readAfterChange = memory.lastChange()
        )

        `when`("the event of the first change reached its readers") {
            memory.readershipChangesRouted(zaakUuid, lastRoutedChange = firstChange)

            then("the readers before the second change are still known for the event of the second change") {
                memory.lastKnownFacts(zaakUuid, now) shouldBe listOf(facts, factsAfterChanges)
            }
        }
    }

    given("facts that were read more than an hour before a change of the readers of the zaak") {
        val memory = InMemoryZaakFactsMemory()
        val zaakUuid = UUID.randomUUID()
        memory.remember(
            zaakUuid = zaakUuid,
            facts = facts,
            now = now.minus(InMemoryZaakFactsMemory.ZAAK_FACTS_MEMORY),
            readAfterChange = 0L
        )

        val factsAfterChange = ZaakFacts("fakeZaaktypeAfter", ZaakAutorisatieGegevens(false) { emptyList() })

        `when`("the readership is invalidated and the facts are read again") {
            memory.forgetCurrentFacts(zaakUuid, now)
            memory.remember(zaakUuid = zaakUuid, facts = factsAfterChange, now = now, readAfterChange = memory.lastChange())

            then("the expired facts are dropped and not kept as the readers before the change") {
                memory.lastKnownFacts(zaakUuid, now) shouldBe listOf(factsAfterChange)
            }
        }
    }
})
