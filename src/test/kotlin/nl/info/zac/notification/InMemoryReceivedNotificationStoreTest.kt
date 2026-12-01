/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import java.net.URI
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime

class InMemoryReceivedNotificationStoreTest : BehaviorSpec({
    val start = Instant.parse("2026-11-29T12:00:00Z")
    val notification = createNotificatie(
        channel = Channel.ZAKEN,
        resource = Resource.ZAAK,
        action = Action.UPDATE,
        resourceUrl = URI("https://example.com/zaken/api/v1/zaken/fakeZaakUuid"),
        creationDateTime = ZonedDateTime.ofInstant(start, ZoneOffset.UTC)
    )

    fun storeAt(instant: Instant) = InMemoryReceivedNotificationStore().apply {
        clock = Clock.fixed(instant, ZoneOffset.UTC)
    }

    given("a notification that was received") {
        val store = storeAt(start)
        store.register(notification) shouldBe NotificationReceipt.FIRST
        store.markHandled(notification)

        `when`("Open Notificaties delivers it again 30 seconds later") {
            store.clock = Clock.fixed(start.plusSeconds(30), ZoneOffset.UTC)
            val receipt = store.register(notification.copy())

            then("it is known as handled") {
                receipt shouldBe NotificationReceipt.HANDLED
            }
        }

        `when`("Open Notificaties delivers it again 2 minutes later") {
            store.clock = Clock.fixed(start.plusSeconds(120), ZoneOffset.UTC)
            val receipt = store.register(notification.copy())

            then("it is received again, because the store keeps notifications for one minute only") {
                receipt shouldBe NotificationReceipt.FIRST
            }
        }
    }

    given("a notification that was received and is still being handled") {
        val store = storeAt(start)
        store.register(notification)

        `when`("Open Notificaties delivers it again") {
            val receipt = store.register(notification.copy())

            then("it is known as in progress, not as handled, because its handling can still fail") {
                receipt shouldBe NotificationReceipt.IN_PROGRESS
            }
        }
    }

    given("a notification that was received and then forgotten") {
        val store = storeAt(start)
        store.register(notification)
        store.forget(notification)

        `when`("Open Notificaties delivers it again") {
            val receipt = store.register(notification.copy())

            then("it is handled again") {
                receipt shouldBe NotificationReceipt.FIRST
            }
        }
    }

    given("another notification about the same resource with another aanmaakdatum") {
        val store = storeAt(start)
        store.register(notification)

        `when`("it is received") {
            val receipt = store.register(notification.copy(creationDateTime = notification.creationDateTime.plusSeconds(1)))

            then("it is received for the first time") {
                receipt shouldBe NotificationReceipt.FIRST
            }
        }
    }
})
