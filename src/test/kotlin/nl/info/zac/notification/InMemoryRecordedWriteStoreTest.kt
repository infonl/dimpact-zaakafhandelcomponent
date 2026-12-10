/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import nl.info.zac.log.EmployeeKeycloakUserIds
import nl.info.zac.log.LogCapture
import nl.info.zac.log.ZacLogger
import java.time.Instant
import java.util.logging.Level

class InMemoryRecordedWriteStoreTest : BehaviorSpec({
    val start = Instant.parse("2026-11-29T12:00:00Z")
    val resourceKey = "rollen/fakeRolUuid" to Action.UPDATE

    fun recordedWrite(at: Instant, actorUsername: String = "fakeUsername", key: Pair<String, Action> = resourceKey) =
        RecordedWrite(resourceKey = key, actorUsername = actorUsername, originTabId = null, at = at, directScreenEvents = null)

    afterSpec {
        EmployeeKeycloakUserIds.reset()
    }

    given("a write whose notification did not come within the lifetime of 600 seconds") {
        ZacLogger.registerEmployee("fakeUsername", "fakeKeycloakUserId")
        val store = InMemoryRecordedWriteStore(recordLifetimeSeconds = 600)
        store.add(recordedWrite(start), start)

        `when`("the store is used 601 seconds later") {
            val (writes, records) = LogCapture(InMemoryRecordedWriteStore::class).use { logCapture ->
                store.find(resourceKey, start.plusSeconds(601)) to logCapture.records
            }

            then("the write is gone") {
                writes.shouldBeEmpty()
            }

            and("its expiry is logged at INFO with its age and the Keycloak user ID of the user, not the username") {
                with(records.single()) {
                    level shouldBe Level.INFO
                    fields["ageMs"] shouldBe 601_000L
                    fields["resource"] shouldBe "rollen/fakeRolUuid"
                    fields["actor"] shouldBe "fakeKeycloakUserId"
                    containsAnywhere("fakeUsername") shouldBe false
                }
            }
        }
    }

    given("a store that holds the maximum number of writes") {
        val store = InMemoryRecordedWriteStore(recordLifetimeSeconds = 600)
        repeat(InMemoryRecordedWriteStore.MAX_RECORDED_WRITES) {
            store.add(recordedWrite(start, key = "zaken/fakeZaakUuid$it" to Action.UPDATE), start)
        }

        `when`("one more write is added") {
            val records = LogCapture(InMemoryRecordedWriteStore::class).use { logCapture ->
                store.add(recordedWrite(start.plusSeconds(1)), start.plusSeconds(1))
                logCapture.records
            }

            then("the oldest write is dropped and logged, so that the store stays bounded") {
                store.find("zaken/fakeZaakUuid0" to Action.UPDATE, start.plusSeconds(1)).shouldBeEmpty()
                store.find(resourceKey, start.plusSeconds(1)).size shouldBe 1
                records.single().message shouldBe
                    "The oldest recorded write was dropped to keep the number of recorded writes bounded; its " +
                    "notification has the functionele gebruiker as actor"
            }
        }
    }

    given("a write that was removed") {
        val store = InMemoryRecordedWriteStore(recordLifetimeSeconds = 600)
        val write = recordedWrite(start)
        store.add(write, start)
        store.remove(write) shouldBe true

        `when`("it is removed again") {
            val isRemoved = store.remove(write)

            then("that is reported, so that the write matches one notification only") {
                isRemoved shouldBe false
            }
        }
    }
})
