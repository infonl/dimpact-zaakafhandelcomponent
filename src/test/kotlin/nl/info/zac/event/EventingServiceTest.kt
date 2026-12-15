/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.event

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import jakarta.enterprise.context.ContextNotActiveException
import jakarta.enterprise.event.Event
import jakarta.enterprise.event.NotificationOptions
import jakarta.enterprise.inject.Instance
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.LoggedInUserProvider
import nl.info.zac.authentication.LoggedInUserProvider.Companion.FUNCTIONEEL_GEBRUIKER
import nl.info.zac.authentication.createLoggedInUser
import nl.info.zac.identity.model.createUser
import nl.info.zac.signalering.event.SignaleringEvent
import nl.info.zac.signalering.event.SignaleringEventId
import nl.info.zac.signalering.model.SignaleringType
import nl.info.zac.util.event.JobEvent
import nl.info.zac.websocket.ScreenEventDeliveryStatistics
import nl.info.zac.websocket.delivery.ScreenEventDeliveryScheduler
import nl.info.zac.websocket.event.ScreenEvent
import nl.info.zac.websocket.event.ScreenEventType
import java.net.URI
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger

class EventingServiceTest : BehaviorSpec({
    afterEach { checkUnnecessaryStub() }

    val screenUpdateEvent = mockk<Event<ScreenEvent>>()
    val signaleringEvent = mockk<Event<SignaleringEvent<*>>>()
    val signaleringJobEvent = mockk<Event<JobEvent>>()
    val loggedInUserInstance = mockk<Instance<LoggedInUser>>()
    val requestOriginInstance = mockk<Instance<RequestOrigin>>()
    val committedScreenEvent = mockk<Event<CommittedScreenEvent>>()
    val screenEventDeliveryExecutor = mockk<Executor>()
    val screenEventDeliveryStatistics = ScreenEventDeliveryStatistics()
    val screenEventDeliveryScheduler = mockk<ScreenEventDeliveryScheduler>()
    val eventingService = EventingService(
        screenUpdateEvent = screenUpdateEvent,
        signaleringEvent = signaleringEvent,
        signaleringJobEvent = signaleringJobEvent,
        loggedInUserInstance = loggedInUserInstance,
        requestOriginInstance = requestOriginInstance,
        committedScreenEvent = committedScreenEvent,
        screenEventDeliveryExecutor = screenEventDeliveryExecutor,
        screenEventDeliveryStatistics = screenEventDeliveryStatistics,
        screenEventDeliveryScheduler = screenEventDeliveryScheduler
    )

    context("Sending a screen event") {
        given("a logged-in user") {
            val loggedInUser = createLoggedInUser(username = "fakeUsername")
            val screenEvent = ScreenEventType.ZAAK.updated(UUID.randomUUID())
            val sentScreenEvent = slot<ScreenEvent>()

            every { loggedInUserInstance.get() } returns loggedInUser
            every { requestOriginInstance.get() } returns RequestOrigin()
            every {
                screenUpdateEvent.fireAsync(capture(sentScreenEvent), any<NotificationOptions>())
            } returns CompletableFuture<ScreenEvent>()

            `when`("the screen event is sent") {
                eventingService.send(screenEvent)

                then("the event identifies the user that caused it, so that a screen can recognise its own change") {
                    sentScreenEvent.captured.actorUsername shouldBe "fakeUsername"
                }
            }
        }

        given("a screen event") {
            val screenEvent = ScreenEventType.ZAAK.updated(UUID.randomUUID())
            val notificationOptions = slot<NotificationOptions>()

            every { loggedInUserInstance.get() } returns createLoggedInUser()
            every { requestOriginInstance.get() } returns RequestOrigin()
            every {
                screenUpdateEvent.fireAsync(screenEvent, capture(notificationOptions))
            } returns CompletableFuture<ScreenEvent>()

            `when`("it is sent") {
                eventingService.send(screenEvent)

                then(
                    "its observers run on the screen event delivery executor, so that a slow delivery does not " +
                        "hold up the signaleringen and background jobs on the shared executor of CDI"
                ) {
                    notificationOptions.captured.executor shouldBe screenEventDeliveryExecutor
                }
            }
        }

        given("a change made outside a user session, such as a notification or a cron job") {
            val screenEvent = ScreenEventType.ZAAK.updated(UUID.randomUUID())
            val sentScreenEvent = slot<ScreenEvent>()

            every { loggedInUserInstance.get() } returns FUNCTIONEEL_GEBRUIKER
            every { requestOriginInstance.get() } throws ContextNotActiveException()
            every {
                screenUpdateEvent.fireAsync(capture(sentScreenEvent), any<NotificationOptions>())
            } returns CompletableFuture<ScreenEvent>()

            `when`("the screen event is sent") {
                eventingService.send(screenEvent)

                then("the event identifies the functionele gebruiker, which no screen mistakes for its own user") {
                    sentScreenEvent.captured.actorUsername shouldBe FUNCTIONEEL_GEBRUIKER.username
                }

                then("the event has no origin tab, so that it reaches every tab") {
                    sentScreenEvent.captured.originTabId.shouldBeNull()
                }
            }
        }

        given("a screen event whose actor is already known") {
            val screenEvent = ScreenEventType.ZAAK.updated(UUID.randomUUID()).apply { actorUsername = "fakeEchoedUsername" }
            val sentScreenEvent = slot<ScreenEvent>()

            every { requestOriginInstance.get() } throws ContextNotActiveException()
            every {
                screenUpdateEvent.fireAsync(capture(sentScreenEvent), any<NotificationOptions>())
            } returns CompletableFuture<ScreenEvent>()

            `when`("the screen event is sent") {
                eventingService.send(screenEvent)

                then("the known actor is kept") {
                    sentScreenEvent.captured.actorUsername shouldBe "fakeEchoedUsername"
                }
            }
        }

        given("a REST request of a logged-in user from a browser tab") {
            val screenEvent = ScreenEventType.ZAAK.updated(UUID.randomUUID())
            val sentScreenEvent = slot<ScreenEvent>()

            every { loggedInUserInstance.get() } returns createLoggedInUser(username = "fakeUsername")
            every { requestOriginInstance.get() } returns RequestOrigin().apply { tabId = "fakeTabId" }
            every {
                screenUpdateEvent.fireAsync(capture(sentScreenEvent), any<NotificationOptions>())
            } returns CompletableFuture<ScreenEvent>()

            `when`("the screen event is sent") {
                eventingService.send(screenEvent)

                then("the event names the tab that made the change, so that it is not sent back to that tab") {
                    sentScreenEvent.captured.originTabId shouldBe "fakeTabId"
                }
            }
        }

        given("background work that a request of a logged-in user started") {
            val loggedInUser = createLoggedInUser(username = "fakeUsername")
            val screenEvent = ScreenEventType.ZAAK.updated(UUID.randomUUID())
            val sentScreenEvent = slot<ScreenEvent>()

            every { loggedInUserInstance.get() } returns loggedInUser
            every {
                screenUpdateEvent.fireAsync(capture(sentScreenEvent), any<NotificationOptions>())
            } returns CompletableFuture<ScreenEvent>()

            `when`("the screen event is sent while the work runs as that user") {
                LoggedInUserProvider.asyncContextUser.set(loggedInUser)
                try {
                    eventingService.send(screenEvent)
                } finally {
                    LoggedInUserProvider.asyncContextUser.remove()
                }

                then("the event names the user but no tab, because the tab needs the event when the work ends") {
                    sentScreenEvent.captured.actorUsername shouldBe "fakeUsername"
                    sentScreenEvent.captured.originTabId.shouldBeNull()
                }
            }
        }

        given("system work inside a REST request from a browser tab") {
            val screenEvent = ScreenEventType.ZAAK.updated(UUID.randomUUID())
            val sentScreenEvent = slot<ScreenEvent>()

            every { loggedInUserInstance.get() } returns FUNCTIONEEL_GEBRUIKER
            every {
                screenUpdateEvent.fireAsync(capture(sentScreenEvent), any<NotificationOptions>())
            } returns CompletableFuture<ScreenEvent>()

            `when`("the screen event is sent while the work runs as the system user") {
                LoggedInUserProvider.systemUser.set(true)
                try {
                    eventingService.send(screenEvent)
                } finally {
                    LoggedInUserProvider.systemUser.remove()
                }

                then("the event has no origin tab") {
                    sentScreenEvent.captured.originTabId.shouldBeNull()
                }
            }
        }
    }

    context("Sending a screen event after the commit") {
        given("a REST request of a logged-in user from a browser tab inside a transaction") {
            val screenEvent = ScreenEventType.MAIL_TEMPLATES.updated("mail-templates")
            val committed = slot<CommittedScreenEvent>()
            every { loggedInUserInstance.get() } returns createLoggedInUser(username = "fakeUsername")
            every { requestOriginInstance.get() } returns RequestOrigin().apply { tabId = "fakeTabId" }
            every { committedScreenEvent.fire(capture(committed)) } just runs

            `when`("the screen event is sent after the commit") {
                eventingService.sendAfterCommit(screenEvent)

                then("it is stamped now and handed to the observer of the commit, not sent yet") {
                    committed.captured.screenEvent.actorUsername shouldBe "fakeUsername"
                    committed.captured.screenEvent.originTabId shouldBe "fakeTabId"
                    verify(exactly = 0) { screenUpdateEvent.fireAsync(any(), any<NotificationOptions>()) }
                }
            }
        }

        given("a screen event whose transaction has committed") {
            val screenEvent = ScreenEventType.MAIL_TEMPLATES.updated("mail-templates")
            every {
                screenUpdateEvent.fireAsync(screenEvent, any<NotificationOptions>())
            } returns CompletableFuture<ScreenEvent>()

            `when`("the commit is observed") {
                eventingService.onCommitted(CommittedScreenEvent(screenEvent))

                then("the screen event is sent on the delivery executor") {
                    verify(exactly = 1) {
                        screenUpdateEvent.fireAsync(
                            screenEvent,
                            match<NotificationOptions> { it.executor == screenEventDeliveryExecutor }
                        )
                    }
                }
            }
        }
    }

    context("Sending a screen event while the delivery executor is full") {
        given("a screen event that the delivery executor rejects") {
            val screenEvent = ScreenEventType.ZAAK.updated(UUID.randomUUID())
            every { loggedInUserInstance.get() } returns createLoggedInUser()
            every { requestOriginInstance.get() } returns RequestOrigin()
            every {
                screenUpdateEvent.fireAsync(screenEvent, any<NotificationOptions>())
            } throws RejectedExecutionException("fakeExceptionMessage")
            every { screenEventDeliveryScheduler.rejected(screenEvent) } just runs

            `when`("it is sent") {
                val pendingBefore = screenEventDeliveryStatistics.pendingDeliveries()
                eventingService.send(screenEvent)

                then(
                    "the request that sent it does not fail, and the clients that may have missed it are made to " +
                        "read everything again"
                ) {
                    verify(exactly = 1) { screenEventDeliveryScheduler.rejected(screenEvent) }
                }

                then("it is not counted as waiting for its delivery") {
                    screenEventDeliveryStatistics.pendingDeliveries() shouldBe pendingBefore
                }
            }
        }

        given("a screen event whose delivery is queued and then finishes") {
            val screenEvent = ScreenEventType.ZAAK.updated(UUID.randomUUID())
            val delivery = CompletableFuture<ScreenEvent>()
            every { loggedInUserInstance.get() } returns createLoggedInUser()
            every { requestOriginInstance.get() } returns RequestOrigin()
            every { screenUpdateEvent.fireAsync(screenEvent, any<NotificationOptions>()) } returns delivery

            `when`("it is sent") {
                val pendingBefore = screenEventDeliveryStatistics.pendingDeliveries()
                eventingService.send(screenEvent)
                val pendingWhileQueued = screenEventDeliveryStatistics.pendingDeliveries()
                delivery.complete(screenEvent)

                then("it counts as pending until its delivery finishes") {
                    pendingWhileQueued shouldBe pendingBefore + 1
                    screenEventDeliveryStatistics.pendingDeliveries() shouldBe pendingBefore
                }
            }
        }
    }

    context("Sending a signalering event") {
        given("an observer that fails with an error") {
            val actor = createUser(username = "fakeActorId")
            val zaakOpNaamSignaleringEvent = SignaleringEvent(
                SignaleringType.Type.ZAAK_OP_NAAM,
                SignaleringEventId(URI("https://example.com/rol/fakeRolUuid"), null),
                actor.username
            )
            val notImplementedError = NotImplementedError("fakeError")
            every {
                signaleringEvent.fireAsync(zaakOpNaamSignaleringEvent)
            } returns CompletableFuture.failedFuture(notImplementedError)

            `when`("the signalering event is sent") {
                val logRecords = captureLogRecords { eventingService.send(zaakOpNaamSignaleringEvent) }

                then("the failure is logged, because nothing else observes the outcome of an asynchronous event") {
                    logRecords shouldHaveSize 1
                    with(logRecords.single()) {
                        level shouldBe Level.SEVERE
                        thrown shouldBe notImplementedError
                    }
                }

                then("the actor is not logged, because a user ID is personal data") {
                    logRecords.single().message shouldNotContain actor.username
                }
            }
        }
    }
})

private fun captureLogRecords(block: () -> Unit): List<LogRecord> {
    val logger = Logger.getLogger(EventingService::class.java.name)
    val records = mutableListOf<LogRecord>()
    val handler = object : Handler() {
        override fun publish(record: LogRecord) {
            records.add(record)
        }
        override fun flush() = Unit
        override fun close() = Unit
    }
    logger.addHandler(handler)
    try {
        block()
    } finally {
        logger.removeHandler(handler)
    }
    return records
}
