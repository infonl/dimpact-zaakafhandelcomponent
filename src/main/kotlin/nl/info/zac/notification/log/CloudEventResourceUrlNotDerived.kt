/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent

/**
 * A CloudEvent without `dataref` and `data.resourceUrl` whose resource URL ZAC cannot derive from its `subject`, for
 * example an `objecten` event when no Objects API is configured. ZAC acknowledges it and does not handle it.
 */
class CloudEventResourceUrlNotDerived(val type: String) : LogEvent("CloudEvent resource URL not derived")
