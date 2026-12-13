/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.util

import java.security.MessageDigest
import java.util.HexFormat

/**
 * The SHA-256 hash, in hexadecimal, of the [parts] joined by a NUL character; a `null` part counts as empty.
 */
fun sha256Hex(vararg parts: String?): String =
    HexFormat.of().formatHex(
        MessageDigest.getInstance("SHA-256").digest(parts.joinToString("\u0000") { it.orEmpty() }.toByteArray())
    )
