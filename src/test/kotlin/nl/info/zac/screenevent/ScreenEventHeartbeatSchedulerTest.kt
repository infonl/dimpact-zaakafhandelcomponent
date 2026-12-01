/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import io.kotest.core.spec.style.BehaviorSpec
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify

class ScreenEventHeartbeatSchedulerTest : BehaviorSpec({
    given("two open screen event streams") {
        val firstConnection = mockk<SseScreenEventConnection> { every { sendHeartbeat() } just runs }
        val secondConnection = mockk<SseScreenEventConnection> { every { sendHeartbeat() } just runs }
        val registry = mockk<ScreenEventConnectionRegistry> {
            every { openConnections() } returns listOf(firstConnection, secondConnection)
        }
        val scheduler = ScreenEventHeartbeatScheduler(registry)

        `when`("the heartbeats are sent") {
            scheduler.sendHeartbeats()

            then("each stream gets a heartbeat") {
                verify(exactly = 1) { firstConnection.sendHeartbeat() }
                verify(exactly = 1) { secondConnection.sendHeartbeat() }
            }
        }
    }
})
