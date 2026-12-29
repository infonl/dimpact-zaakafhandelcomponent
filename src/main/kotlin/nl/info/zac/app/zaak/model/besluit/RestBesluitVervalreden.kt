/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.zaak.model.besluit

import nl.info.client.zgw.brc.model.generated.VervalredenEnum
import nl.info.zac.app.shared.toEnumWithSameName

enum class RestBesluitVervalreden {
    TIJDELIJK,
    INGETROKKEN_OVERHEID,
    INGETROKKEN_BELANGHEBBENDE
}

fun VervalredenEnum.toRestBesluitVervalreden(): RestBesluitVervalreden? =
    takeUnless { it == VervalredenEnum.EMPTY }?.toEnumWithSameName()
