/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.informatieobjecten.model

import nl.info.client.zgw.drc.model.generated.StatusEnum
import nl.info.zac.app.shared.toEnumWithSameName

enum class RestInformatieobjectStatus {
    IN_BEWERKING,
    TER_VASTSTELLING,
    DEFINITIEF,
    GEARCHIVEERD
}

fun StatusEnum.toRestInformatieobjectStatus(): RestInformatieobjectStatus? =
    takeUnless { it == StatusEnum.EMPTY }?.toEnumWithSameName()
