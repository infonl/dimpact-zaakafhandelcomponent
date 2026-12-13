/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

import jakarta.ws.rs.NotFoundException
import nl.info.zac.log.ZacLogger
import nl.info.zac.notification.ChangeEvent
import nl.info.zac.notification.log.ChangeEventResourceGone

private val LOG = ZacLogger.getLogger(ChangeEventHandler::class)

/**
 * Runs [handling]; a `404` means that the resource of the [changeEvent] was deleted before ZAC handled it. A retry
 * cannot help, so the handler logs a warning and counts as succeeded. Any other failure is thrown. When [handling] also
 * reads other resources, [isResourceGone] tells whether the `404` was for the handler's own resource; a `404` for
 * another resource is thrown too.
 */
fun ChangeEventHandler.skipWhenResourceIsGone(
    changeEvent: ChangeEvent,
    isResourceGone: () -> Boolean = { true },
    handling: () -> Unit
) {
    try {
        handling()
    } catch (notFoundException: NotFoundException) {
        if (!isResourceGone()) throw notFoundException
        LOG.warning(
            ChangeEventResourceGone(
                handler = name.code,
                channel = changeEvent.channel,
                resource = changeEvent.resource,
                resourceUrl = changeEvent.resourceUrl,
                action = changeEvent.action
            ),
            notFoundException
        )
    }
}

/**
 * Whether [read] of a resource gives a `404`.
 */
fun isNotFound(read: () -> Any): Boolean =
    try {
        read()
        false
    } catch (_: NotFoundException) {
        true
    }
