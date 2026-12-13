/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

/**
 * A stored notification whose row holds a value that this version of ZAC cannot map, such as a handler code or an enum
 * constant that a later release removed.
 */
class UnreadableReceivedNotificationException(id: Long, cause: Throwable) :
    RuntimeException("Received notification $id cannot be read", cause)
