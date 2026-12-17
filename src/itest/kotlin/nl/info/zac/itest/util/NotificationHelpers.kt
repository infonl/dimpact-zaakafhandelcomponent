/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest.util

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.assertions.nondeterministic.eventuallyConfig
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Waits until ZAC handled every notification it stored for the resource, because ZAC answers a notification
 * before it handles it.
 */
suspend fun awaitNotificationsHandled(resourceUrl: String, timeout: Duration = 30.seconds) =
    eventually(timeout) {
        val statuses = queryZacDatabase(
            "SELECT status FROM zaakafhandelcomponent.ontvangen_notificatie WHERE resource_url = '$resourceUrl'"
        ).map { it.trim() }
        statuses.shouldNotBeEmpty()
        (statuses - setOf("VERWERKT", "TWEELING")).shouldBeEmpty()
    }

/**
 * For a test that sends a notification again until its effect shows, such as a screen event on a websocket that may
 * still be opening. ZAC stores and handles every notification it receives, so a resend on every attempt of a tight
 * loop floods its queue and delays the notifications of the other tests.
 */
val resendNotificationEveryFewSeconds = eventuallyConfig {
    duration = 30.seconds
    interval = 3.seconds
}
