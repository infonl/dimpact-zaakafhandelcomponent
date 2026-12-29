/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.zrc.util

import nl.info.client.zgw.zrc.ZrcClientService
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakEigenschap
import nl.info.client.zgw.ztc.ZtcClientService
import java.util.UUID

/**
 * Marks a zaak as being 'zaakspecifiek geautoriseerd'.
 * The name is abbreviated because Open Zaak caps the length of eigenschap names.
 */
const val ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD = "ZAAK_GEAUTORISEERD"
private const val ZAAKEIGENSCHAP_WAARDE_GEAUTORISEERD = "true"

fun ZrcClientService.isZaakspecifiekGeautoriseerd(zaakUUID: UUID): Boolean =
    listZaakeigenschappen(zaakUUID).isZaakspecifiekGeautoriseerd()

fun List<ZaakEigenschap>.isZaakspecifiekGeautoriseerd() =
    any { it.naam == ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD && it.waarde == ZAAKEIGENSCHAP_WAARDE_GEAUTORISEERD }

fun ZrcClientService.markZaakspecifiekGeautoriseerd(
    zaak: Zaak,
    ztcClientService: ZtcClientService,
    reden: String
) {
    if (isZaakspecifiekGeautoriseerd(zaak.uuid)) return
    ztcClientService.readEigenschap(zaak.zaaktype, ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD).let { eigenschap ->
        createEigenschap(
            zaak.uuid,
            ZaakEigenschap().apply {
                this.eigenschap = eigenschap.url
                this.zaak = zaak.url
                this.waarde = ZAAKEIGENSCHAP_WAARDE_GEAUTORISEERD
            },
            reden = reden
        )
    }
}

fun ZrcClientService.unmarkZaakspecifiekGeautoriseerd(zaakUUID: UUID, auditExplanation: String) =
    listZaakeigenschappen(zaakUUID)
        .filter { it.naam == ZAAKEIGENSCHAP_NAAM_GEAUTORISEERD }
        .forEach { deleteZaakeigenschap(zaakUUID, it.uuid, auditExplanation) }
