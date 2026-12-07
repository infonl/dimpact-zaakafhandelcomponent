/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification

import java.net.URI
import java.time.Instant

internal data class NotificationIdentity(
    val channel: Channel,
    val resourceUrl: URI,
    val action: Action,
    val creationDateTime: Instant
)
