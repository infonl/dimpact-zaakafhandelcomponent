/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.delivery

import com.fasterxml.jackson.databind.ObjectMapper
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import jakarta.ws.rs.ProcessingException
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.log.LogCapture
import nl.info.zac.screenevent.ScreenEventConnection
import nl.info.zac.screenevent.ScreenEventConnectionRegistry
import nl.info.zac.screenevent.ScreenEventDeliveryStatistics
import nl.info.zac.screenevent.audience.ResolvedScreenEventAudience
import nl.info.zac.screenevent.audience.ScreenEventAudience
import nl.info.zac.screenevent.audience.ScreenEventAudienceResolver
import nl.info.zac.screenevent.audience.ScreenEventAudienceService
import nl.info.zac.screenevent.audience.ScreenEventAudienceUnavailableException
import nl.info.zac.screenevent.event.ScreenEvent
import nl.info.zac.screenevent.event.ScreenEventType
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class RoutedScreenEventDeliveryTest : BehaviorSpec({
    val objectMapper = ObjectMapper()

    class Fixture {
        val connectionRegistry = mockk<ScreenEventConnectionRegistry>()
        val audienceResolver = mockk<ScreenEventAudienceResolver>()
        val audienceService = mockk<ScreenEventAudienceService>()
        val statistics = mockk<ScreenEventDeliveryStatistics>(relaxed = true)
        val scheduler = mockk<ScreenEventDeliveryScheduler>()
        val resync = mockk<ScreenEventResync>()
        val scheduledSteps = mutableListOf<Pair<Duration, () -> Unit>>()
        val delivery = RoutedScreenEventDelivery(
            screenEventConnectionRegistry = connectionRegistry,
            screenEventAudienceResolver = audienceResolver,
            screenEventAudienceService = audienceService,
            screenEventDeliveryStatistics = statistics,
            screenEventCoalescer = object : ScreenEventCoalescer {
                override fun coalesce(event: ScreenEvent, deliver: (ScreenEvent) -> Unit) = deliver(event)
            },
            screenEventDeliveryScheduler = scheduler,
            screenEventResync = resync
        ).also { it.clock = Clock.fixed(Instant.parse("2026-11-30T09:00:00Z"), ZoneOffset.UTC) }

        fun stubScheduler() {
            val delay = slot<Duration>()
            val step = slot<() -> Unit>()
            every { scheduler.runLater(event = any(), delay = capture(delay), step = capture(step), rejected = any()) } answers {
                scheduledSteps += delay.captured to step.captured
            }
        }

        fun runScheduledSteps() {
            while (scheduledSteps.isNotEmpty()) scheduledSteps.removeAt(0).second()
        }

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
        every { fixture.audienceResolver.resolve(event) } returns ResolvedScreenEventAudience(audience)
        every { fixture.audienceService.recipients(audience, capture(users)) } returns setOf(actor, reader)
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

            then("the audience is asked for the user of every connection but the origin tab") {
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
        every { fixture.audienceResolver.resolve(event) } returns ResolvedScreenEventAudience(ScreenEventAudience.Everyone)
        every { fixture.audienceService.recipients(any(), any()) } returns setOf(otherUser)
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
        every { fixture.audienceResolver.resolve(event) } returns ResolvedScreenEventAudience(ScreenEventAudience.User("fakeActorUsername"))
        every { fixture.audienceService.recipients(any(), any()) } returns setOf(actor)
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
                verify(exactly = 0) { fixture.audienceResolver.resolve(any()) }
            }
        }
    }

    given("a reader and an event whose audience cannot be determined for now") {
        val fixture = Fixture().apply { stubScheduler() }
        val reader = createLoggedInUser(username = "fakeReaderUsername")
        val readerTab = fixture.connection("fakeReaderTabId", reader)
        val event = ScreenEventType.ZAAK.updated(UUID.randomUUID())
        every { fixture.connectionRegistry.listConnections() } returns listOf(readerTab)
        every { fixture.audienceResolver.resolve(event) } throws
            ScreenEventAudienceUnavailableException(ProcessingException("fakeExceptionMessage")) andThen
            ResolvedScreenEventAudience(ScreenEventAudience.Everyone)
        every { fixture.audienceService.recipients(any(), any()) } returns setOf(reader)
        every { readerTab.send(any()) } just runs

        `when`("it is delivered and Open Zaak recovers before the next try") {
            fixture.delivery.deliver(event)
            val delays = fixture.scheduledSteps.map { it.first }
            fixture.runScheduledSteps()

            then("the delivery is tried again later, not dropped, and reaches the reader") {
                delays shouldBe listOf(Duration.ofSeconds(2))
                verify(exactly = 1) { readerTab.send(any()) }
            }
        }
    }

    given("a reader and a zaak event whose recipients cannot be asked of OPA the first time") {
        val fixture = Fixture().apply { stubScheduler() }
        val reader = createLoggedInUser(username = "fakeReaderUsername")
        val readerTab = fixture.connection("fakeReaderTabId", reader)
        val event = ScreenEventType.ZAAK.updated(UUID.randomUUID())
        var routedCount = 0
        val routedCountAtSend = mutableListOf<Int>()
        every { fixture.connectionRegistry.listConnections() } returns listOf(readerTab)
        every { fixture.audienceResolver.resolve(event) } returns
            ResolvedScreenEventAudience(ScreenEventAudience.Everyone) { routedCount++ }
        every { fixture.audienceService.recipients(any(), any()) } throws
            ScreenEventAudienceUnavailableException(ProcessingException("fakeExceptionMessage")) andThen setOf(reader)
        every { readerTab.send(any()) } answers { routedCountAtSend += routedCount }

        `when`("it is delivered") {
            fixture.delivery.deliver(event)
            val routedCountBeforeRetry = routedCount
            fixture.runScheduledSteps()

            then(
                "the resolver hears that the event was routed only once it reached its readers, so that the " +
                    "readers before a change are kept for the retry"
            ) {
                routedCountBeforeRetry shouldBe 0
                routedCountAtSend shouldBe listOf(0)
                routedCount shouldBe 1
            }
        }
    }

    given("a reader and an event whose audience stays unavailable") {
        val fixture = Fixture().apply { stubScheduler() }
        val reader = createLoggedInUser(username = "fakeReaderUsername")
        val readerTab = fixture.connection("fakeReaderTabId", reader)
        val event = ScreenEventType.ZAAK.updated(UUID.randomUUID())
        every { fixture.connectionRegistry.listConnections() } returns listOf(readerTab)
        every { fixture.audienceResolver.resolve(event) } throws
            ScreenEventAudienceUnavailableException(ProcessingException("fakeExceptionMessage"))
        every { fixture.resync.resyncConnectedBefore(any()) } returns 1

        `when`("it is delivered") {
            val records = LogCapture(RoutedScreenEventDelivery::class).use { logCapture ->
                fixture.delivery.deliver(event)
                fixture.runScheduledSteps()
                logCapture.records
            }

            then("it is tried four times in about 30 seconds") {
                verify(exactly = 4) { fixture.audienceResolver.resolve(event) }
                verify(exactly = 3) { fixture.scheduler.runLater(event = any(), delay = any(), step = any(), rejected = any()) }
            }

            then(
                "the clients that were connected when it arrived are made to read everything again, because they " +
                    "may have missed it, and nothing is sent to anybody who may not read it"
            ) {
                verify(exactly = 1) { fixture.resync.resyncConnectedBefore(Instant.parse("2026-11-30T09:00:00Z")) }
                verify(exactly = 0) { readerTab.send(any()) }
            }

            then("every retry and the resync are logged") {
                records.map { it.message } shouldBe List(3) {
                    "Audience of screen event unavailable, so its delivery is tried again later"
                } + "Audience of screen event stayed unavailable, so every connection is closed to make its client resync"
            }
        }
    }

    given("a user who is connected twice, with roles of which only one may read the zaak") {
        val fixture = Fixture()
        val loginWithReadRole = createLoggedInUser(username = "fakeUsername", roles = setOf("fakeReadRole"))
        val loginWithoutReadRole = createLoggedInUser(username = "fakeUsername", roles = setOf("fakeOtherRole"))
        val tabWithReadRole = fixture.connection("fakeFirstTabId", loginWithReadRole)
        val tabWithoutReadRole = fixture.connection("fakeSecondTabId", loginWithoutReadRole)
        val event = ScreenEventType.ZAAK.updated(UUID.randomUUID())
        every { fixture.connectionRegistry.listConnections() } returns listOf(tabWithReadRole, tabWithoutReadRole)
        every { fixture.audienceResolver.resolve(event) } returns ResolvedScreenEventAudience(ScreenEventAudience.Everyone)
        every { fixture.audienceService.recipients(any(), any()) } returns setOf(loginWithReadRole)
        every { tabWithReadRole.send(any()) } just runs

        `when`("the event is delivered") {
            fixture.delivery.deliver(event)

            then("only the tab whose login may read the zaak gets it") {
                verify(exactly = 1) { tabWithReadRole.send(any()) }
                verify(exactly = 0) { tabWithoutReadRole.send(any()) }
            }
        }
    }
})
