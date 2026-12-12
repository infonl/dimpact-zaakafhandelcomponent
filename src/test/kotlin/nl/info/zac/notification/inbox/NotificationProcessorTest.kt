/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.authentication.LoggedInUserProvider.Companion.FUNCTIONEEL_GEBRUIKER
import nl.info.zac.authentication.LoggedInUserProvider.Companion.PRODUCTAANVRAAG_GEBRUIKER
import nl.info.zac.authentication.loggedInUserInScopeOrNull
import nl.info.zac.authentication.runAsLoggedInUser
import nl.info.zac.notification.Action
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.notification.handler.ChangeEventHandler
import nl.info.zac.notification.handler.ChangeEventHandlerName
import nl.info.zac.notification.handler.ChangeEventHandlers
import nl.info.zac.search.IndexingException
import nl.info.zac.signalering.SignaleringMailVerzondenRepository
import java.time.Duration

class NotificationProcessorTest : BehaviorSpec({
    isolationMode = IsolationMode.InstancePerTest

    val signaleringenHandler = FakeChangeEventHandler(ChangeEventHandlerName.SIGNALERINGEN)
    val indexingHandler = FakeChangeEventHandler(ChangeEventHandlerName.INDEXING)
    val flowableHandler = FakeChangeEventHandler(
        ChangeEventHandlerName.FLOWABLE_PROCESS_DATA,
        runsAfter = setOf(ChangeEventHandlerName.SIGNALERINGEN, ChangeEventHandlerName.INDEXING)
    )
    val screenEventHandler = FakeChangeEventHandler(ChangeEventHandlerName.SCREEN_EVENTS)
    val allHandlers = listOf(signaleringenHandler, indexingHandler, flowableHandler, screenEventHandler)
    val changeEventHandlers = mockk<ChangeEventHandlers>()

    /**
     * Stubbed in each given, because the project configuration clears all mocks before each test.
     */
    fun stubHandlers() = every { changeEventHandlers.named(any()) } answers {
        val names = firstArg<Collection<ChangeEventHandlerName>>()
        allHandlers.filter { handler -> handler.name in names }
    }
    val repository = InMemoryReceivedNotificationRepository()
    val signaleringMailVerzondenRepository = mockk<SignaleringMailVerzondenRepository>()
    val maxAttempts = 3
    val notificationProcessor = NotificationProcessor(
        receivedNotificationRepository = repository,
        changeEventHandlers = changeEventHandlers,
        signaleringMailVerzondenRepository = signaleringMailVerzondenRepository,
        maxAttempts = maxAttempts,
        failedRetentionDays = 1
    )
    val zaakDeleted = createChangeEvent(channel = Channel.ZAKEN, resource = Resource.ZAAK, action = Action.DELETE)
    val handlersOfZaakDeleted = listOf(
        ChangeEventHandlerName.SIGNALERINGEN,
        ChangeEventHandlerName.INDEXING,
        ChangeEventHandlerName.FLOWABLE_PROCESS_DATA,
        ChangeEventHandlerName.SCREEN_EVENTS
    )
    fun storeZaakDeleted() = repository.store(
        DeliveryIdentity(CLASSIC_NOTIFICATION_SOURCE, "fakeMessageId", NotificationForm.KLASSIEK),
        zaakDeleted,
        handlersOfZaakDeleted
    )
    fun stored() = repository.notifications.single()
    fun handlerStatus(name: ChangeEventHandlerName) = stored().handlers.single { it.name == name }.status

    context("The delay before the next attempt") {
        withData(
            nameFn = { (attempt, delay) -> "after attempt $attempt it is $delay" },
            1 to Duration.ofSeconds(30),
            2 to Duration.ofMinutes(1),
            3 to Duration.ofMinutes(2),
            7 to Duration.ofMinutes(32),
            8 to Duration.ofHours(1),
            30 to Duration.ofHours(1)
        ) { (attempt, delay) ->
            NotificationProcessor.retryDelay(attempt) shouldBe delay
        }
    }

    given("A stored notification of a deleted zaak whose handlers all succeed") {
        stubHandlers()
        storeZaakDeleted()

        `when`("the due notifications are processed") {
            notificationProcessor.processDue()

            then("every handler ran once and the notification is handled") {
                allHandlers.map { it.handledChangeEvents } shouldBe List(4) { listOf(zaakDeleted) }
                stored().status shouldBe ReceivedNotificationStatus.VERWERKT
            }
        }

        `when`("the due notifications are processed twice") {
            notificationProcessor.processDue()
            notificationProcessor.processDue()

            then("the handled notification is not processed again") {
                indexingHandler.handledChangeEvents.size shouldBe 1
            }
        }
    }

    given("A stored notification whose handler runs part of its work as another user") {
        stubHandlers()
        storeZaakDeleted()

        `when`("the due notifications are processed") {
            notificationProcessor.processDue()

            then(
                "the handler runs as the functionele gebruiker, the part it runs as the productaanvraag user runs " +
                    "as that user, and the functionele gebruiker applies again after that part"
            ) {
                indexingHandler.usersInScope shouldBe listOf(
                    FUNCTIONEEL_GEBRUIKER,
                    PRODUCTAANVRAAG_GEBRUIKER,
                    FUNCTIONEEL_GEBRUIKER
                )
            }
        }
    }

    given("A stored notification of a deleted zaak, while the search index fails once") {
        stubHandlers()
        storeZaakDeleted()
        indexingHandler.failuresLeft = 1

        `when`("the due notifications are processed") {
            notificationProcessor.processDue()

            then("the handlers that do not depend on indexing ran, and the Flowable handler waits for indexing") {
                handlerStatus(ChangeEventHandlerName.SIGNALERINGEN) shouldBe HandlerStatus.GESLAAGD
                handlerStatus(ChangeEventHandlerName.SCREEN_EVENTS) shouldBe HandlerStatus.GESLAAGD
                handlerStatus(ChangeEventHandlerName.INDEXING) shouldBe HandlerStatus.MISLUKT
                handlerStatus(ChangeEventHandlerName.FLOWABLE_PROCESS_DATA) shouldBe HandlerStatus.TE_VERWERKEN
                flowableHandler.handledChangeEvents.shouldBeEmpty()
            }

            and("the notification is tried again after the first delay") {
                stored().status shouldBe ReceivedNotificationStatus.TE_VERWERKEN
                repository.nextAttemptAt(stored().id) shouldBe repository.now.plusSeconds(30)
            }
        }

        `when`("the due notifications are processed again before and after the delay") {
            notificationProcessor.processDue()
            notificationProcessor.processDue()
            repository.now = repository.now.plusSeconds(30)
            notificationProcessor.processDue()

            then(
                "only the failed handler and the one that waited for it ran again, so each succeeded once, and the notification is handled"
            ) {
                listOf(signaleringenHandler, screenEventHandler, flowableHandler).map { it.handledChangeEvents.size } shouldBe
                    listOf(1, 1, 1)
                indexingHandler.handledChangeEvents.size shouldBe 1
                indexingHandler.failuresLeft shouldBe 0
                stored().status shouldBe ReceivedNotificationStatus.VERWERKT
            }
        }
    }

    given("A stored notification of a deleted zaak, while the search index keeps failing") {
        stubHandlers()
        storeZaakDeleted()
        indexingHandler.failuresLeft = Int.MAX_VALUE

        `when`("it is processed the maximum number of times") {
            repeat(maxAttempts) {
                notificationProcessor.processDue()
                repository.now = repository.now.plus(Duration.ofHours(1))
            }

            then("it failed for good and is not tried again") {
                stored().status shouldBe ReceivedNotificationStatus.MISLUKT
                stored().attempts shouldBe maxAttempts
                repository.claimDue(10, NotificationProcessor.LEASE).shouldBeEmpty()
            }

            and("Open Notificaties delivering it again schedules it again, for the failed handlers only") {
                storeZaakDeleted() shouldBe StoreOutcome.SCHEDULED_AGAIN
                indexingHandler.failuresLeft = 0
                notificationProcessor.processDue()

                stored().status shouldBe ReceivedNotificationStatus.VERWERKT
                signaleringenHandler.handledChangeEvents.size shouldBe 1
            }
        }
    }

    given("A notification that one ZAC instance claimed, and that instance stopped before it finished") {
        storeZaakDeleted()
        val claimed = repository.claimDue(10, NotificationProcessor.LEASE)

        `when`("the due notifications are processed while the lease runs") {
            notificationProcessor.processDue()

            then("it is left alone") {
                claimed shouldBe listOf(stored().id)
                indexingHandler.handledChangeEvents.shouldBeEmpty()
            }
        }

        `when`("the due notifications are processed after the lease expired") {
            stubHandlers()
            repository.now = repository.now.plus(NotificationProcessor.LEASE).plusSeconds(1)
            notificationProcessor.processDue()

            then("it is handled") {
                stored().status shouldBe ReceivedNotificationStatus.VERWERKT
            }
        }
    }

    given("A handled notification and a failed one, received three days ago, with a failed retention of one day") {
        stubHandlers()
        storeZaakDeleted()
        repository.store(
            DeliveryIdentity(CLASSIC_NOTIFICATION_SOURCE, "fakeOtherMessageId", NotificationForm.KLASSIEK),
            zaakDeleted,
            emptyList()
        )
        indexingHandler.failuresLeft = Int.MAX_VALUE
        repeat(maxAttempts) {
            notificationProcessor.processDue()
            repository.now = repository.now.plus(Duration.ofHours(1))
        }
        repository.now = repository.now.plus(Duration.ofDays(3))
        every { signaleringMailVerzondenRepository.removeOlderThan(NotificationProcessor.HANDLED_RETENTION) } returns 0

        `when`("the expired notifications are removed") {
            notificationProcessor.removeExpired()

            then("both are removed, because a failed one is kept at least as long as a handled one, and no longer") {
                repository.notifications.shouldBeEmpty()
            }
        }
    }

    given("A handled notification and a failed one, received one day ago") {
        stubHandlers()
        storeZaakDeleted()
        indexingHandler.failuresLeft = Int.MAX_VALUE
        repeat(maxAttempts) { notificationProcessor.processDue().also { repository.now = repository.now.plusSeconds(3600) } }
        repository.store(
            DeliveryIdentity(CLASSIC_NOTIFICATION_SOURCE, "fakeOtherMessageId", NotificationForm.KLASSIEK),
            zaakDeleted,
            emptyList()
        )
        repository.now = repository.now.plus(Duration.ofDays(1))
        every { signaleringMailVerzondenRepository.removeOlderThan(NotificationProcessor.HANDLED_RETENTION) } returns 0

        `when`("the expired notifications are removed") {
            notificationProcessor.removeExpired()

            then("both are kept, because Open Notificaties may still deliver them again") {
                repository.notifications.size shouldBe 2
            }
        }
    }
})

/**
 * Records the change events it handled; it fails [failuresLeft] times first.
 */
private class FakeChangeEventHandler(
    override val name: ChangeEventHandlerName,
    override val runsAfter: Set<ChangeEventHandlerName> = emptySet()
) : ChangeEventHandler {
    val handledChangeEvents = mutableListOf<ChangeEvent>()
    var failuresLeft = 0
    var usersInScope = listOf<LoggedInUser?>()

    override fun appliesTo(changeEvent: ChangeEvent) = true

    override fun handle(changeEvent: ChangeEvent) {
        if (failuresLeft > 0) {
            failuresLeft--
            throw IndexingException("fakeSolrFailure")
        }
        handledChangeEvents += changeEvent
        usersInScope = listOf(
            loggedInUserInScopeOrNull(),
            runAsLoggedInUser(PRODUCTAANVRAAG_GEBRUIKER) { loggedInUserInScopeOrNull() },
            loggedInUserInScopeOrNull()
        )
    }
}
