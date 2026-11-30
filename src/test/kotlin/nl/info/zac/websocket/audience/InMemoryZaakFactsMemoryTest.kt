/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.audience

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
            isReadershipChangeRouted = true
        )
        repeat(InMemoryZaakFactsMemory.MAX_REMEMBERED_ZAKEN - 1) {
            memory.remember(zaakUuid = UUID.randomUUID(), facts = facts, now = now, isReadershipChangeRouted = true)
        }

        `when`("the facts of one more zaak are remembered") {
            memory.remember(zaakUuid = UUID.randomUUID(), facts = facts, now = now, isReadershipChangeRouted = true)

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
            isReadershipChangeRouted = true
        )

        `when`("the last known facts are asked for") {
            then("there are none") {
                memory.lastKnownFacts(zaakUuid, now).shouldBeEmpty()
            }
        }
    }
})
