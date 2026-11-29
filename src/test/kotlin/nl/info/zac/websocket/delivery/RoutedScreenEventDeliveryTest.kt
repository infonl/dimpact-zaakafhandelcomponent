/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.delivery

import com.fasterxml.jackson.databind.ObjectMapper
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.websocket.ScreenEventConnection
import nl.info.zac.websocket.ScreenEventConnectionRegistry
import nl.info.zac.websocket.ScreenEventDeliveryStatistics
import nl.info.zac.websocket.audience.ScreenEventAudience
import nl.info.zac.websocket.audience.ScreenEventAudienceResolver
import nl.info.zac.websocket.audience.ScreenEventAudienceService
import nl.info.zac.websocket.event.ScreenEventType
import java.util.UUID

class RoutedScreenEventDeliveryTest : BehaviorSpec({
    val objectMapper = ObjectMapper()

    class Fixture {
        val connectionRegistry = mockk<ScreenEventConnectionRegistry>()
        val audienceResolver = mockk<ScreenEventAudienceResolver>()
        val audienceService = mockk<ScreenEventAudienceService>()
        val statistics = mockk<ScreenEventDeliveryStatistics>(relaxed = true)
        val delivery = RoutedScreenEventDelivery(
            screenEventConnectionRegistry = connectionRegistry,
            screenEventAudienceResolver = audienceResolver,
            screenEventAudienceService = audienceService,
            screenEventDeliveryStatistics = statistics
        )

        fun connection(tabId: String, loggedInUser: LoggedInUser?) =
            mockk<ScreenEventConnection>().also {
                every { it.tabId } returns tabId
                every { it.loggedInUser() } returns loggedInUser
            }
    }

    given("Anna with two tabs, Bram who may read the zaak and Carla who may not") {
        val fixture = Fixture()
        val anna = createLoggedInUser(username = "anna")
        val bram = createLoggedInUser(username = "bram")
        val carla = createLoggedInUser(username = "carla")
        val annaTab1 = fixture.connection("anna-tab-1", anna)
        val annaTab2 = fixture.connection("anna-tab-2", anna)
        val bramTab = fixture.connection("bram-tab", bram)
        val carlaTab = fixture.connection("carla-tab", carla)
        val event = ScreenEventType.ZAAK.updated(UUID.randomUUID()).apply {
            actorUsername = "anna"
            originTabId = "anna-tab-1"
        }
        val audience = ScreenEventAudience.Everyone
        val users = slot<Collection<LoggedInUser>>()
        every { fixture.connectionRegistry.listConnections() } returns listOf(annaTab1, annaTab2, bramTab, carlaTab)
        every { fixture.audienceResolver.audienceOf(event) } returns audience
        every { fixture.audienceService.recipients(audience, capture(users)) } returns setOf("anna", "bram")
        val annaTab2Message = slot<String>()
        val bramMessage = slot<String>()
        every { annaTab2.send(capture(annaTab2Message)) } just runs
        every { bramTab.send(capture(bramMessage)) } just runs

        `when`("Anna changes the zaak in her first tab") {
            fixture.delivery.deliver(event)

            then("her first tab gets nothing, because it refreshed itself after the write") {
                verify(exactly = 0) { annaTab1.send(any()) }
            }

            then("her second tab gets the event marked as hers") {
                objectMapper.readTree(annaTab2Message.captured)["byYou"].asBoolean() shouldBe true
            }

            then("Bram gets the event, not marked as his") {
                objectMapper.readTree(bramMessage.captured)["byYou"].asBoolean() shouldBe false
                objectMapper.readTree(bramMessage.captured)["objectType"].asText() shouldBe "ZAAK"
            }

            then("Carla gets nothing") {
                verify(exactly = 0) { carlaTab.send(any()) }
            }

            then("the audience is asked once for each user") {
                users.captured.map { it.username } shouldBe listOf("anna", "bram", "carla")
            }

            then("the delivery is counted") {
                verify { fixture.statistics.recordDelivery(ScreenEventType.ZAAK, 2, any()) }
            }
        }
    }

    given("Bram's tab that claims the tab id of the tab in which Anna changed the zaak") {
        val fixture = Fixture()
        val bram = createLoggedInUser(username = "bram")
        val bramTab = fixture.connection("anna-tab-1", bram)
        val event = ScreenEventType.ZAAK.updated(UUID.randomUUID()).apply {
            actorUsername = "anna"
            originTabId = "anna-tab-1"
        }
        every { fixture.connectionRegistry.listConnections() } returns listOf(bramTab)
        every { fixture.audienceResolver.audienceOf(event) } returns ScreenEventAudience.Everyone
        every { fixture.audienceService.recipients(any(), any()) } returns setOf("bram")
        every { bramTab.send(any()) } just runs

        `when`("the event is delivered") {
            fixture.delivery.deliver(event)

            then("Bram still gets it, because only a tab of the user who caused the event is left out") {
                verify(exactly = 1) { bramTab.send(any()) }
            }
        }
    }

    given("an event from background work that Anna started") {
        val fixture = Fixture()
        val anna = createLoggedInUser(username = "anna")
        val annaTab = fixture.connection("anna-tab-1", anna)
        val event = ScreenEventType.ZAKEN_VERDELEN.updated("fakeBatch").apply { actorUsername = "anna" }
        val message = slot<String>()
        every { fixture.connectionRegistry.listConnections() } returns listOf(annaTab)
        every { fixture.audienceResolver.audienceOf(event) } returns ScreenEventAudience.User("anna")
        every { fixture.audienceService.recipients(any(), any()) } returns setOf("anna")
        every { annaTab.send(capture(message)) } just runs

        `when`("it is delivered") {
            fixture.delivery.deliver(event)

            then("the tab that started the work gets it, marked as hers") {
                objectMapper.readTree(message.captured)["byYou"].asBoolean() shouldBe true
            }
        }
    }

    given("a connection whose session has ended") {
        val fixture = Fixture()
        val endedTab = fixture.connection("ended-tab", null)
        val event = ScreenEventType.ZAAK.updated(UUID.randomUUID())
        every { fixture.connectionRegistry.listConnections() } returns listOf(endedTab)

        `when`("an event is delivered") {
            fixture.delivery.deliver(event)

            then("nothing is sent and the audience is not determined") {
                verify(exactly = 0) { endedTab.send(any()) }
                verify(exactly = 0) { fixture.audienceResolver.audienceOf(any()) }
            }
        }
    }
})
