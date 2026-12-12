/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest.util

import io.kotest.assertions.nondeterministic.eventually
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
