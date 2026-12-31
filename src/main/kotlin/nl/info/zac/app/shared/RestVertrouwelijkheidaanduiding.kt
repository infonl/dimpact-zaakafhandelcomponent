/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.shared

import nl.info.client.zgw.drc.model.generated.VertrouwelijkheidaanduidingEnum
enum class RestVertrouwelijkheidaanduiding {
    OPENBAAR,
    BEPERKT_OPENBAAR,
    INTERN,
    ZAAKVERTROUWELIJK,
    VERTROUWELIJK,
    CONFIDENTIEEL,
    GEHEIM,
    ZEER_GEHEIM
}

fun RestVertrouwelijkheidaanduiding?.toDrcVertrouwelijkheidaanduidingEnum(): VertrouwelijkheidaanduidingEnum =
    this?.toEnumWithSameName() ?: VertrouwelijkheidaanduidingEnum.EMPTY
