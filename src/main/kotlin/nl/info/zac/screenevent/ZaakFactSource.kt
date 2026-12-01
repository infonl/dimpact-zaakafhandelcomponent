/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent

/**
 * Where the facts about a zaak that decide the audience of a screen event came from.
 */
enum class ZaakFactSource {
    PRODUCER,
    REMEMBERED,
    OPEN_ZAAK
}
