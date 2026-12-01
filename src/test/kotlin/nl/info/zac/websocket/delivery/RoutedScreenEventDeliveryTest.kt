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

    given("an actor with two tabs, a reader who may read the zaak and a user who may not") {
        val fixture = Fixture()
        val actor = createLoggedInUser(username = "fakeActorUsername")
        val reader = createLoggedInUser(username = "fakeReaderUsername")
        val nonReader = createLoggedInUser(username = "fakeNonReaderUsername")
        val actorFirstTab = fixture.connection("fakeActorFirstTabId", actor)
        val actorSecondTab = fixture.connection("fakeActorSecondTabId", actor)
        val readerTab = fixture.connection("fakeReaderTabId", reader)
        val nonReaderTab = fixture.connection("fakeNonReaderTabId", nonReader)
        val event = ScreenEventType.ZAAK.updated(UUID.randomUUID()).apply {
            actorUsername = "fakeActorUsername"
            originTabId = "fakeActorFirstTabId"
        }
        val audience = ScreenEventAudience.Everyone
        val users = slot<Collection<LoggedInUser>>()
        every { fixture.connectionRegistry.listConnections() } returns
            listOf(actorFirstTab, actorSecondTab, readerTab, nonReaderTab)
        every { fixture.audienceResolver.audienceOf(event) } returns audience
        every { fixture.audienceService.recipients(audience, capture(users)) } returns
            setOf("fakeActorUsername", "fakeReaderUsername")
        val actorSecondTabMessage = slot<String>()
        val readerMessage = slot<String>()
        every { actorSecondTab.send(capture(actorSecondTabMessage)) } just runs
        every { readerTab.send(capture(readerMessage)) } just runs

        `when`("the actor changes the zaak in the first tab") {
            fixture.delivery.deliver(event)

            then("the first tab gets nothing, because it refreshed itself after the write") {
                verify(exactly = 0) { actorFirstTab.send(any()) }
            }

            then("the second tab of the actor gets the event marked as caused by its user") {
                objectMapper.readTree(actorSecondTabMessage.captured)["byYou"].asBoolean() shouldBe true
            }

            then("the reader gets the event, not marked as caused by the reader") {
                objectMapper.readTree(readerMessage.captured)["byYou"].asBoolean() shouldBe false
                objectMapper.readTree(readerMessage.captured)["objectType"].asText() shouldBe "ZAAK"
            }

            then("the event itself is not marked, because each recipient gets its own copy") {
                event.isByYou shouldBe null
            }

            then("the user who may not read the zaak gets nothing") {
                verify(exactly = 0) { nonReaderTab.send(any()) }
            }

            then("the audience is asked once for each user") {
                users.captured.map { it.username } shouldBe
                    listOf("fakeActorUsername", "fakeReaderUsername", "fakeNonReaderUsername")
            }

            then("the delivery is counted") {
                verify { fixture.statistics.recordDelivery(ScreenEventType.ZAAK, 2, any()) }
            }
        }
    }

    given("a tab of another user that claims the tab id of the tab in which the actor changed the zaak") {
        val fixture = Fixture()
        val otherUser = createLoggedInUser(username = "fakeOtherUsername")
        val otherUserTab = fixture.connection("fakeActorTabId", otherUser)
        val event = ScreenEventType.ZAAK.updated(UUID.randomUUID()).apply {
            actorUsername = "fakeActorUsername"
            originTabId = "fakeActorTabId"
        }
        every { fixture.connectionRegistry.listConnections() } returns listOf(otherUserTab)
        every { fixture.audienceResolver.audienceOf(event) } returns ScreenEventAudience.Everyone
        every { fixture.audienceService.recipients(any(), any()) } returns setOf("fakeOtherUsername")
        every { otherUserTab.send(any()) } just runs

        `when`("the event is delivered") {
            fixture.delivery.deliver(event)

            then("the other user still gets it, because only a tab of the user who caused the event is left out") {
                verify(exactly = 1) { otherUserTab.send(any()) }
            }
        }
    }

    given("an event from background work that the actor started") {
        val fixture = Fixture()
        val actor = createLoggedInUser(username = "fakeActorUsername")
        val actorTab = fixture.connection("fakeActorTabId", actor)
        val event = ScreenEventType.ZAKEN_VERDELEN.updated("fakeBatch").apply { actorUsername = "fakeActorUsername" }
        val message = slot<String>()
        every { fixture.connectionRegistry.listConnections() } returns listOf(actorTab)
        every { fixture.audienceResolver.audienceOf(event) } returns ScreenEventAudience.User("fakeActorUsername")
        every { fixture.audienceService.recipients(any(), any()) } returns setOf("fakeActorUsername")
        every { actorTab.send(capture(message)) } just runs

        `when`("it is delivered") {
            fixture.delivery.deliver(event)

            then("the tab that started the work gets it, marked as caused by its user") {
                objectMapper.readTree(message.captured)["byYou"].asBoolean() shouldBe true
            }
        }
    }

    given("a connection whose session has ended") {
        val fixture = Fixture()
        val endedTab = fixture.connection("fakeEndedTabId", null)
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
