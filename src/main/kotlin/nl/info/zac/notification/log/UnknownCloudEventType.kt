/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent

/**
 * A CloudEvent whose type is not `nl.overheid.<kanaal>.<resource>.<actie>` with codes that ZAC knows. ZAC
 * acknowledges it and does not handle it.
 */
class UnknownCloudEventType(val type: String) : LogEvent("Unknown CloudEvent type")
