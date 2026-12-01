/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

import java.util.UUID

/**
 * A browser tab id as the client sends it, or `null` when it is not a UUID.
 */
fun parseTabId(value: String?): String? =
    value?.let {
        try {
            UUID.fromString(it).toString()
        } catch (_: IllegalArgumentException) {
            null
        }
    }
