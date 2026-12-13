/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent

/**
 * A CloudEvent that ZAC acknowledges and does not handle; each subclass names why.
 */
sealed class CloudEventEvent(description: String, val type: String) : LogEvent(description) {
    /**
     * Its type is not `nl.overheid.<kanaal>.<resource>.<actie>` with codes that ZAC knows.
     */
    class CloudEventOfUnknownTypeIgnored(type: String) :
        CloudEventEvent("Ignored a CloudEvent of an unknown type", type)

    /**
     * It has no `dataref` and no `data.resourceUrl`, and ZAC cannot derive its resource URL from its `subject`, for
     * example an `objecten` event when no Objects API is configured.
     */
    class CloudEventWithoutResourceUrlIgnored(type: String) :
        CloudEventEvent("Ignored a CloudEvent whose resource URL cannot be derived", type)
}
