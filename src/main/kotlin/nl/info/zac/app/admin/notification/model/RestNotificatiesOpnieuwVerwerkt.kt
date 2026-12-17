/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.admin.notification.model

import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

/**
 * The number of failed notifications that are scheduled to be handled again.
 */
@NoArgConstructor
@AllOpen
data class RestNotificatiesOpnieuwVerwerkt(
    var aantal: Int
)
