/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest.util

/**
 * A handler of a received notification as ZAC stored it: the form of that notification, and the status and number of
 * attempts of the handler.
 */
data class HandlerRun(val form: String, val handler: String, val status: String, val attempts: Int)
