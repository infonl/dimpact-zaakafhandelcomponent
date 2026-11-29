/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.mockk.mockk
import jakarta.websocket.Session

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
})
