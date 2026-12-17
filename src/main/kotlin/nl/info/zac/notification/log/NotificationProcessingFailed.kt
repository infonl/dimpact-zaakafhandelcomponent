/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.log

import nl.info.zac.log.LogEvent

/**
 * The worker could not claim or finish received notifications, for example because the database was not available.
 * It tries again at its next round.
 */
data object NotificationProcessingFailed : LogEvent("Processing received notifications failed")
