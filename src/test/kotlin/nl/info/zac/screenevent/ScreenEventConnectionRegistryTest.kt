/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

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
import nl.info.zac.screenevent.SseScreenEventConnection.CloseReason
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * An open connection; a connection that no listing or close reaches needs no stubs.
 */
private fun openConnection(reached: Boolean = true, closable: Boolean = false) = mockk<SseScreenEventConnection> {
    if (reached) every { isOpen } returns true
    if (closable) every { close(any()) } just runs
}

class ScreenEventConnectionRegistryTest : BehaviorSpec({
    given("two registered open connections") {
        val registry = ScreenEventConnectionRegistry()
        val firstConnection = openConnection()
        val secondConnection = openConnection()
        registry.register(firstConnection, "fakeHttpSessionId")
        registry.register(secondConnection, "fakeHttpSessionId")

        `when`("the connections are listed") {
            val connections = registry.listConnections()

            then("both are listed") {
                connections shouldContainExactlyInAnyOrder listOf(firstConnection, secondConnection)
                registry.hasConnections() shouldBe true
            }
        }

        `when`("the first connection is unregistered") {
            registry.unregister(firstConnection)

            then("only the second connection is listed") {
                registry.listConnections() shouldContainExactly listOf(secondConnection)
            }
        }
    }

    given("a registered connection whose client went away") {
        val registry = ScreenEventConnectionRegistry()
        val closedConnection = mockk<SseScreenEventConnection> { every { isOpen } returns false }
        registry.register(closedConnection, "fakeHttpSessionId")

        `when`("the open connections are listed") {
            val connections = registry.openConnections()

            then("it is not listed and the registry has no connections") {
                connections.shouldBeEmpty()
                registry.hasConnections() shouldBe false
            }
        }
    }

    given("a connection registered before an event arrived and one registered after it") {
        val registry = ScreenEventConnectionRegistry()
        val eventArrivedAt = Instant.parse("2026-11-30T09:00:00Z")
        val earlierConnection = openConnection(closable = true)
        val laterConnection = openConnection(reached = false)
        registry.clock = Clock.fixed(eventArrivedAt.minusSeconds(1), ZoneOffset.UTC)
        registry.register(earlierConnection, "fakeHttpSessionId")
        registry.clock = Clock.fixed(eventArrivedAt.plusSeconds(1), ZoneOffset.UTC)
        registry.register(laterConnection, "fakeHttpSessionId")

        `when`("the connections are closed for a resync of that event") {
            val closedConnections = registry.closeForResync(registeredBefore = eventArrivedAt)

            then("only the earlier connection is closed for a resync, so its client reads everything again") {
                closedConnections shouldBe 1
                verify(exactly = 1) { earlierConnection.close(CloseReason.RESYNC) }
                verify(exactly = 0) { laterConnection.close(any()) }
            }
        }
    }

    given("two connections of the HTTP session that signs out and one of another HTTP session") {
        val registry = ScreenEventConnectionRegistry()
        val firstSignedOutConnection = openConnection(closable = true)
        val secondSignedOutConnection = openConnection(closable = true)
        val otherConnection = openConnection(reached = false)
        registry.register(firstSignedOutConnection, "fakeSignedOutHttpSessionId")
        registry.register(secondSignedOutConnection, "fakeSignedOutHttpSessionId")
        registry.register(otherConnection, "fakeOtherHttpSessionId")

        `when`("the connections are closed for the sign-out") {
            val closedConnections = registry.closeForSignOut("fakeSignedOutHttpSessionId")

            then(
                "only the connections of that HTTP session are closed as signed out, " +
                    "so that their clients check the login instead of reconnecting in a loop"
            ) {
                closedConnections shouldBe 2
                verify(exactly = 1) { firstSignedOutConnection.close(CloseReason.SIGNED_OUT) }
                verify(exactly = 1) { secondSignedOutConnection.close(CloseReason.SIGNED_OUT) }
                verify(exactly = 0) { otherConnection.close(any()) }
            }
        }
    }

    given("a connection of an HTTP session that was unregistered") {
        val registry = ScreenEventConnectionRegistry()
        val connection = openConnection(reached = false)
        registry.register(connection, "fakeHttpSessionId")
        registry.unregister(connection)

        `when`("the connections are closed for the sign-out of that HTTP session") {
            val closedConnections = registry.closeForSignOut("fakeHttpSessionId")

            then("no connection is closed") {
                closedConnections shouldBe 0
                verify(exactly = 0) { connection.close(any()) }
            }
        }
    }
})
