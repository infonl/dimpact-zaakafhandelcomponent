/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent
import java.net.URI

class BesluitOfNotificationNotRead(
    val besluitUrl: URI
) : LogEvent("Could not read the besluit of a notification to find its zaak")
