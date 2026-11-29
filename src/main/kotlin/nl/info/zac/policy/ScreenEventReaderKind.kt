/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.policy

/**
 * Whose lezen rule decides who may read a screen event about a zaak: the zaak, taak or document policy.
 */
enum class ScreenEventReaderKind(val soort: String) {
    ZAAK("zaak"),
    TAAK("taak"),
    DOCUMENT("document")
}
