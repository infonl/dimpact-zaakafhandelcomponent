/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.inbox

import nl.info.zac.notification.handler.ChangeEventHandlerName

data class HandlerState(
    val name: ChangeEventHandlerName,
    val status: HandlerStatus,
    val attempts: Int,
    val lastError: String? = null
)
