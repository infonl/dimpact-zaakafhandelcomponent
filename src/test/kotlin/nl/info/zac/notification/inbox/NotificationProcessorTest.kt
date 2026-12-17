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
import nl.info.zac.authentication.LoggedInUserProvider.Companion.FUNCTIONEEL_GEBRUIKER
import nl.info.zac.authentication.LoggedInUserProvider.Companion.PRODUCTAANVRAAG_GEBRUIKER
import nl.info.zac.log.captureUnitOfWorkRecords
import nl.info.zac.log.eventFields
import nl.info.zac.notification.Action
import nl.info.zac.notification.Channel
import nl.info.zac.notification.Resource
import nl.info.zac.notification.createChangeEvent
import nl.info.zac.notification.handler.ChangeEventHandlerName
import nl.info.zac.notification.handler.ChangeEventHandlers
import nl.info.zac.signalering.SignaleringMailVerzondenRepository
import java.time.Duration
import java.util.logging.Level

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
    val zaakDeleted = createChangeEvent(channel = Channel.ZAKEN, resource = Resource.ZAAK, action = Action.DELETE)
    val handlersOfZaakDeleted = listOf(
        ChangeEventHandlerName.SIGNALERINGEN,
        ChangeEventHandlerName.INDEXING,
        ChangeEventHandlerName.FLOWABLE_PROCESS_DATA,
        ChangeEventHandlerName.SCREEN_EVENTS
    )
    fun storeZaakDeleted() = repository.store(
        identity = DeliveryIdentity(CLASSIC_NOTIFICATION_SOURCE, "fakeMessageId", NotificationForm.KLASSIEK),
        changeEvent = zaakDeleted,
        changeKey = zaakDeleted.changeKey(),
        handlers = handlersOfZaakDeleted
    )
    fun stored() = repository.notifications.single()
    fun newNotificationProcessor() = NotificationProcessor(
        receivedNotificationRepository = repository,
        changeEventHandlers = changeEventHandlers,
        signaleringMailVerzondenRepository = signaleringMailVerzondenRepository,
        maxAttempts = maxAttempts,
        failedRetentionDays = 1
    )
    val notificationProcessor = newNotificationProcessor()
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
                repository.claimNext(NotificationProcessor.LEASE) shouldBe null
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
        val claimed = repository.claimNext(NotificationProcessor.LEASE)

        `when`("the due notifications are processed while the lease runs") {
            notificationProcessor.processDue()

            then("it is left alone") {
                claimed?.id shouldBe stored().id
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

    given(
        "A handled notification received three days ago and a failed one whose last attempt was three days ago, " +
            "with a failed retention of one day"
    ) {
        stubHandlers()
        storeZaakDeleted()
        repository.store(
            identity = DeliveryIdentity(CLASSIC_NOTIFICATION_SOURCE, "fakeOtherMessageId", NotificationForm.KLASSIEK),
            changeEvent = zaakDeleted,
            changeKey = zaakDeleted.changeKey(),
            handlers = emptyList()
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

    given("A handled notification received one day ago and a failed one whose last attempt was one day ago") {
        stubHandlers()
        storeZaakDeleted()
        indexingHandler.failuresLeft = Int.MAX_VALUE
        repeat(maxAttempts) { notificationProcessor.processDue().also { repository.now = repository.now.plusSeconds(3600) } }
        repository.store(
            identity = DeliveryIdentity(CLASSIC_NOTIFICATION_SOURCE, "fakeOtherMessageId", NotificationForm.KLASSIEK),
            changeEvent = zaakDeleted,
            changeKey = zaakDeleted.changeKey(),
            handlers = emptyList()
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

    given("A failed notification received twenty days ago that failed for good again one day ago") {
        stubHandlers()
        storeZaakDeleted()
        indexingHandler.failuresLeft = Int.MAX_VALUE
        repeat(maxAttempts) { notificationProcessor.processDue().also { repository.now = repository.now.plusSeconds(3600) } }
        repository.now = repository.now.plus(Duration.ofDays(19))
        storeZaakDeleted()
        repeat(maxAttempts) { notificationProcessor.processDue().also { repository.now = repository.now.plusSeconds(3600) } }
        repository.now = repository.now.plus(Duration.ofDays(1))
        every { signaleringMailVerzondenRepository.removeOlderThan(NotificationProcessor.HANDLED_RETENTION) } returns 0
        val notificationProcessorWithLongRetention = NotificationProcessor(
            receivedNotificationRepository = repository,
            changeEventHandlers = changeEventHandlers,
            signaleringMailVerzondenRepository = signaleringMailVerzondenRepository,
            maxAttempts = maxAttempts,
            failedRetentionDays = 14
        )

        `when`("the expired notifications are removed with a failed retention of fourteen days") {
            notificationProcessorWithLongRetention.removeExpired()

            then("it is kept, because the retention of a failed notification counts from its last attempt") {
                stored().status shouldBe ReceivedNotificationStatus.MISLUKT
            }
        }
    }

    given("A stored notification of a deleted zaak, while the search index fails until its last allowed attempt") {
        stubHandlers()
        storeZaakDeleted()
        indexingHandler.failuresLeft = maxAttempts - 1
        flowableHandler.failuresLeft = 1

        `when`("it is processed the maximum number of times, and the Flowable handler fails on its first attempt") {
            repeat(maxAttempts) {
                notificationProcessor.processDue()
                repository.now = repository.now.plus(Duration.ofHours(1))
            }

            then(
                "the notification is still to be handled, because the Flowable handler waited for indexing and has " +
                    "attempts of its own left"
            ) {
                stored().status shouldBe ReceivedNotificationStatus.TE_VERWERKEN
                stored().handlers.single { it.name == ChangeEventHandlerName.FLOWABLE_PROCESS_DATA }.attempts shouldBe 1
            }

            and("the Flowable handler succeeds on its next attempt") {
                notificationProcessor.processDue()

                stored().status shouldBe ReceivedNotificationStatus.VERWERKT
                flowableHandler.handledChangeEvents shouldBe listOf(zaakDeleted)
            }
        }
    }

    given("A stored notification whose handler fails") {
        stubHandlers()
        storeZaakDeleted()
        indexingHandler.failuresLeft = 1

        `when`("the due notifications are processed") {
            val records = captureUnitOfWorkRecords(NotificationProcessor::class) {
                notificationProcessor.processDue()
            }

            then("the failure is logged as a warning that names the handler, in the unit of work of the notification") {
                with(records.single()) {
                    level shouldBe Level.WARNING
                    fields["unitOfWorkType"] shouldBe "NOTIFICATION"
                    eventFields("NotificationHandlingFailed")["handler"] shouldBe ChangeEventHandlerName.INDEXING.code
                }
            }
        }
    }

    given("Two stored notifications, of which the first cannot be read") {
        stubHandlers()
        storeZaakDeleted()
        repository.store(
            identity = DeliveryIdentity(CLASSIC_NOTIFICATION_SOURCE, "fakeOtherMessageId", NotificationForm.KLASSIEK),
            changeEvent = zaakDeleted,
            changeKey = zaakDeleted.changeKey(),
            handlers = listOf(ChangeEventHandlerName.SCREEN_EVENTS)
        )
        val unreadableId = repository.notifications.first().id
        repository.unreadableIds += unreadableId

        `when`("the due notifications are processed") {
            val records = captureUnitOfWorkRecords(NotificationProcessor::class) {
                notificationProcessor.processDue()
            }

            then("the unreadable one failed for good, so that it is not claimed again, and a severe event is logged") {
                repository.notifications.first().status shouldBe ReceivedNotificationStatus.MISLUKT
                with(records.single { it.eventFields("ReceivedNotificationUnreadable").isNotEmpty() }) {
                    level shouldBe Level.SEVERE
                    eventFields("ReceivedNotificationUnreadable")["receivedNotificationId"] shouldBe unreadableId
                }
            }

            and("the other one is handled") {
                repository.notifications.last().status shouldBe ReceivedNotificationStatus.VERWERKT
            }
        }
    }

    given("A stored notification whose handler keeps throwing an error instead of an exception") {
        stubHandlers()
        storeZaakDeleted()
        indexingHandler.failuresLeft = Int.MAX_VALUE
        indexingHandler.failure = NotImplementedError("fakeError")

        `when`("it is processed the maximum number of times") {
            repeat(maxAttempts) {
                notificationProcessor.processDue()
                repository.now = repository.now.plus(Duration.ofHours(1))
            }

            then("each error is recorded as a failed attempt of the handler, with the class name of the error") {
                with(stored().handlers.single { it.name == ChangeEventHandlerName.INDEXING }) {
                    status shouldBe HandlerStatus.MISLUKT
                    attempts shouldBe maxAttempts
                    lastError shouldBe NotImplementedError::class.qualifiedName
                }
            }

            and("the notification failed for good, instead of being claimed again after every lease") {
                stored().status shouldBe ReceivedNotificationStatus.MISLUKT
                repository.claimNext(NotificationProcessor.LEASE) shouldBe null
            }
        }
    }

    given("A stored notification whose read fails in the database") {
        storeZaakDeleted()
        repository.databaseFailureIds += stored().id

        `when`("the due notifications are processed") {
            notificationProcessor.processDue()

            then("it is not marked as failed for good and its attempt is not counted, because the lease retries it") {
                stored().status shouldBe ReceivedNotificationStatus.TE_VERWERKEN
                stored().attempts shouldBe 0
            }
        }

        `when`("the due notifications are processed again after the lease expired") {
            stubHandlers()
            notificationProcessor.processDue()
            repository.now = repository.now.plus(NotificationProcessor.LEASE).plusSeconds(1)
            notificationProcessor.processDue()

            then("it is handled") {
                stored().status shouldBe ReceivedNotificationStatus.VERWERKT
            }
        }
    }

    given("Two stored notifications, while ZAC stops and interrupts the handler of the first one") {
        stubHandlers()
        storeZaakDeleted()
        repository.store(
            identity = DeliveryIdentity(CLASSIC_NOTIFICATION_SOURCE, "fakeOtherMessageId", NotificationForm.KLASSIEK),
            changeEvent = zaakDeleted,
            changeKey = zaakDeleted.changeKey(),
            handlers = listOf(ChangeEventHandlerName.SCREEN_EVENTS)
        )
        indexingHandler.failuresLeft = 1
        indexingHandler.failure = IllegalStateException("fakeInterruptedSolrCall", InterruptedException())
        indexingHandler.onHandle = { notificationProcessor.stop() }

        `when`("the due notifications are processed") {
            notificationProcessor.processDue()
            val isInterrupted = Thread.interrupted()

            then("the interrupt is kept, so that the executor can stop the worker") {
                isInterrupted shouldBe true
            }

            and("the interrupted handler has no failed attempt, and the notification keeps its lease") {
                with(repository.notifications.first()) {
                    status shouldBe ReceivedNotificationStatus.TE_VERWERKEN
                    attempts shouldBe 0
                    handlers.single { it.name == ChangeEventHandlerName.INDEXING }.attempts shouldBe 0
                }
                repository.claimNext(NotificationProcessor.LEASE)?.id shouldBe repository.notifications.last().id
            }

            and("the worker claimed no further notification") {
                screenEventHandler.handledChangeEvents.shouldBeEmpty()
                repository.notifications.last().status shouldBe ReceivedNotificationStatus.TE_VERWERKEN
            }
        }

        `when`("ZAC starts again and processes the due notifications after the lease expired") {
            notificationProcessor.processDue()
            Thread.interrupted()
            indexingHandler.onHandle = {}
            repository.now = repository.now.plus(NotificationProcessor.LEASE).plusSeconds(1)
            newNotificationProcessor().processDue()

            then("both are handled") {
                repository.notifications.map { it.status } shouldBe listOf(
                    ReceivedNotificationStatus.VERWERKT,
                    ReceivedNotificationStatus.VERWERKT
                )
            }
        }
    }

    given("Two stored notifications, while ZAC stops during a handler of the first one that swallows the interrupt") {
        stubHandlers()
        storeZaakDeleted()
        repository.store(
            identity = DeliveryIdentity(CLASSIC_NOTIFICATION_SOURCE, "fakeOtherMessageId", NotificationForm.KLASSIEK),
            changeEvent = zaakDeleted,
            changeKey = zaakDeleted.changeKey(),
            handlers = listOf(ChangeEventHandlerName.SCREEN_EVENTS)
        )
        indexingHandler.onHandle = { notificationProcessor.stop() }

        `when`("the due notifications are processed") {
            notificationProcessor.processDue()

            then("the worker claims no further notification, although the handler returned normally") {
                repository.notifications.last().status shouldBe ReceivedNotificationStatus.TE_VERWERKEN
                screenEventHandler.handledChangeEvents.size shouldBe 1
            }
        }
    }

    given("A stored notification whose handler fails with an interrupt from another thread, while ZAC keeps running") {
        stubHandlers()
        storeZaakDeleted()
        indexingHandler.failuresLeft = 1
        indexingHandler.failure = IllegalStateException("fakeInterruptedPoolCall", InterruptedException())

        `when`("the due notifications are processed") {
            notificationProcessor.processDue()
            val isInterrupted = Thread.interrupted()

            then("the failure is a failed attempt of that handler, and the worker is not interrupted") {
                isInterrupted shouldBe false
                with(stored()) {
                    status shouldBe ReceivedNotificationStatus.TE_VERWERKEN
                    attempts shouldBe 1
                    handlers.single { it.name == ChangeEventHandlerName.INDEXING }.attempts shouldBe 1
                }
            }
        }
    }

    given("A stored notification whose handler sets the interrupt flag before it fails, while ZAC keeps running") {
        stubHandlers()
        storeZaakDeleted()
        indexingHandler.failuresLeft = 1
        indexingHandler.failure = IllegalStateException("fakeInterruptedPoolCall", InterruptedException())
        indexingHandler.onHandle = { Thread.currentThread().interrupt() }

        `when`("the due notifications are processed") {
            notificationProcessor.processDue()
            Thread.interrupted()

            then("the failure is a failed attempt of that handler, so that it is not claimed again forever") {
                with(stored()) {
                    status shouldBe ReceivedNotificationStatus.TE_VERWERKEN
                    attempts shouldBe 1
                    handlers.single { it.name == ChangeEventHandlerName.INDEXING }.attempts shouldBe 1
                }
            }
        }
    }

    given("A notification that cannot be read, that failed for good and was delivered again one day later") {
        storeZaakDeleted()
        repository.unreadableIds += stored().id
        notificationProcessor.processDue()
        val firstFailureAt = stored().lastAttemptAt
        repository.now = repository.now.plus(Duration.ofDays(1))
        storeZaakDeleted()

        `when`("the due notifications are processed") {
            notificationProcessor.processDue()

            then("it failed for good again, with the time of its first failure as its last attempt") {
                stored().status shouldBe ReceivedNotificationStatus.MISLUKT
                stored().lastAttemptAt shouldBe firstFailureAt
            }
        }

        `when`("the expired notifications are removed once the retention has passed since its first failure") {
            notificationProcessor.processDue()
            repository.now = repository.now.plus(Duration.ofDays(1)).plusSeconds(1)
            every { signaleringMailVerzondenRepository.removeOlderThan(NotificationProcessor.HANDLED_RETENTION) } returns 0
            notificationProcessor.removeExpired()

            then("it is removed, because handling it again does not extend its retention") {
                repository.notifications.shouldBeEmpty()
            }
        }
    }

    given("A notification that failed for good, was delivered again ten days later and was then handled") {
        stubHandlers()
        storeZaakDeleted()
        repository.unreadableIds += stored().id
        notificationProcessor.processDue()
        repository.unreadableIds -= stored().id
        repository.now = repository.now.plus(Duration.ofDays(10))
        storeZaakDeleted()
        notificationProcessor.processDue()

        `when`("the expired notifications are removed an hour later") {
            repository.now = repository.now.plus(Duration.ofHours(1))
            every { signaleringMailVerzondenRepository.removeOlderThan(NotificationProcessor.HANDLED_RETENTION) } returns 0
            notificationProcessor.removeExpired()

            then("it is kept, so that another delivery within two days of the last one is not handled again") {
                stored().status shouldBe ReceivedNotificationStatus.VERWERKT
                storeZaakDeleted() shouldBe StoreOutcome.ALREADY_RECEIVED
            }
        }
    }

    given("More stored notifications than are handled in one round") {
        stubHandlers()
        repeat(NotificationProcessor.MAX_NOTIFICATIONS_PER_ROUND + 1) {
            repository.store(
                identity = DeliveryIdentity(CLASSIC_NOTIFICATION_SOURCE, "fakeMessageId$it", NotificationForm.KLASSIEK),
                changeEvent = zaakDeleted,
                changeKey = zaakDeleted.changeKey(),
                handlers = listOf(ChangeEventHandlerName.SCREEN_EVENTS)
            )
        }

        `when`("the due notifications are processed") {
            notificationProcessor.processDue()

            then("the round ends after its maximum, so that the removal of expired notifications gets its turn") {
                repository.notifications.count { it.status == ReceivedNotificationStatus.VERWERKT } shouldBe
                    NotificationProcessor.MAX_NOTIFICATIONS_PER_ROUND
                repository.notifications.last().status shouldBe ReceivedNotificationStatus.TE_VERWERKEN
            }
        }
    }

    given("A stored notification whose lease expires while a handler runs, after which another instance claims it") {
        stubHandlers()
        storeZaakDeleted()
        var otherClaim: NotificationClaim? = null
        indexingHandler.onHandle = {
            repository.now = repository.now.plus(NotificationProcessor.LEASE).plusSeconds(1)
            otherClaim = repository.claimNext(NotificationProcessor.LEASE)
        }

        `when`("the due notifications are processed") {
            val records = captureUnitOfWorkRecords(NotificationProcessor::class) {
                notificationProcessor.processDue()
            }

            then(
                """
                this instance records nothing more for it and leaves it to the other instance, so that it does not
                overwrite the results of the other instance or end its lease
                """
            ) {
                otherClaim?.id shouldBe stored().id
                with(stored()) {
                    status shouldBe ReceivedNotificationStatus.TE_VERWERKEN
                    attempts shouldBe 0
                    handlers.single { it.name == ChangeEventHandlerName.INDEXING }.attempts shouldBe 0
                }
                flowableHandler.handledChangeEvents.shouldBeEmpty()
                repository.renewLease(otherClaim!!, NotificationProcessor.LEASE) shouldBe true
            }

            and("the lost lease is logged as a warning") {
                with(records.single()) {
                    level shouldBe Level.WARNING
                    eventFields("NotificationLeaseLost")["receivedNotificationId"] shouldBe stored().id
                }
            }
        }
    }

    given(
        """
        A stored notification whose indexing handler failed its last allowed attempt, while ZAC stopped before it
        ended that attempt
        """
    ) {
        stubHandlers()
        storeZaakDeleted()
        indexingHandler.failuresLeft = Int.MAX_VALUE
        repeat(maxAttempts - 1) {
            notificationProcessor.processDue()
            repository.now = repository.now.plus(Duration.ofHours(1))
        }
        repository.finishAttemptFailuresLeft = 1
        notificationProcessor.processDue()
        repository.now = repository.now.plus(NotificationProcessor.LEASE).plusSeconds(1)

        `when`("the due notifications are processed after the lease expired") {
            notificationProcessor.processDue()

            then("the indexing handler is not run again, and the notification failed for good") {
                indexingHandler.attempts shouldBe maxAttempts
                stored().status shouldBe ReceivedNotificationStatus.MISLUKT
            }
        }
    }
})
