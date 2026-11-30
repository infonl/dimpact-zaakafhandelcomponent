/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import jakarta.websocket.Session
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ScreenEventConnectionRegistryTest : BehaviorSpec({
    given("two registered connections") {
        val registry = ScreenEventConnectionRegistry()
        val firstSession = mockk<Session>()
        val secondSession = mockk<Session>()
        val firstConnection = mockk<ScreenEventConnection>()
        val secondConnection = mockk<ScreenEventConnection>()
        registry.register(firstSession, firstConnection)
        registry.register(secondSession, secondConnection)

        `when`("the connections are listed") {
            val connections = registry.listConnections()

            then("both are listed") {
                connections shouldContainExactlyInAnyOrder listOf(firstConnection, secondConnection)
            }

            then("both sessions are listed for the heartbeat") {
                registry.listSessions() shouldContainExactlyInAnyOrder listOf(firstSession, secondSession)
            }
        }

        `when`("the first session is unregistered") {
            registry.unregister(firstSession)

            then("only the second connection is listed") {
                registry.listConnections() shouldContainExactly listOf(secondConnection)
            }
        }
    }

    given("an empty registry") {
        val registry = ScreenEventConnectionRegistry()

        `when`("a session that was never registered is unregistered") {
            registry.unregister(mockk<Session>())

            then("no connection is listed") {
                registry.listConnections().shouldBeEmpty()
            }
        }
    }

    given("a connection registered before an event arrived and one registered after it") {
        val registry = ScreenEventConnectionRegistry()
        val eventArrivedAt = Instant.parse("2026-11-30T09:00:00Z")
        val earlierSession = mockk<Session>()
        val laterSession = mockk<Session>()
        every { earlierSession.isOpen } returns true
        every { earlierSession.close(any()) } just runs
        registry.clock = Clock.fixed(eventArrivedAt.minusSeconds(1), ZoneOffset.UTC)
        registry.register(earlierSession, mockk())
        registry.clock = Clock.fixed(eventArrivedAt.plusSeconds(1), ZoneOffset.UTC)
        registry.register(laterSession, mockk())

        `when`("the connections are closed for a resync of that event") {
            val closedConnections = registry.closeForResync(registeredBefore = eventArrivedAt)

            then("only the earlier connection is closed, with the resync close code, so its client reads everything again") {
                closedConnections shouldBe 1
                verify(exactly = 1) {
                    earlierSession.close(match { it.closeCode.code == 4000 && it.reasonPhrase == "resync" })
                }
                verify(exactly = 0) { laterSession.close(any()) }
            }
        }
    }
})
