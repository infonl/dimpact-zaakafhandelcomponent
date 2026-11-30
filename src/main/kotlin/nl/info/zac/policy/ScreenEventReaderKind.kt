/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.policy

import nl.info.zac.policy.input.ScreenEventOntvangersSoort

/**
 * Whose lezen rule decides who may read a screen event about a zaak: the zaak, taak or document policy.
 */
enum class ScreenEventReaderKind(val soort: ScreenEventOntvangersSoort) {
    ZAAK(ScreenEventOntvangersSoort.ZAAK),
    TAAK(ScreenEventOntvangersSoort.TAAK),
    DOCUMENT(ScreenEventOntvangersSoort.DOCUMENT)
}
