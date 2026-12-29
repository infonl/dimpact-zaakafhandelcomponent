/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.zrc.model

import jakarta.json.bind.annotation.JsonbTypeDeserializer
import nl.info.client.zgw.zrc.jsonb.ZaakWithRelationsJsonbDeserializer
import nl.info.client.zgw.zrc.model.generated.Resultaat
import nl.info.client.zgw.zrc.model.generated.Status
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakEigenschap
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObject
import nl.info.client.zgw.zrc.model.zaakobjecten.Zaakobject

/**
 * A zaak together with the resources that refer to it, read in one call through the `expand` parameter of the
 * Zaken API.
 */
@JsonbTypeDeserializer(ZaakWithRelationsJsonbDeserializer::class)
data class ZaakWithRelations(
    val zaak: Zaak,
    val rollen: List<Rol<*>>,
    val status: Status?,
    val resultaat: Resultaat?,
    val zaakobjecten: List<Zaakobject>,
    val zaakeigenschappen: List<ZaakEigenschap>,
    val zaakinformatieobjecten: List<ZaakInformatieObject>
) {
    companion object {
        const val EXPAND = "rollen,status,resultaat,zaakobjecten,eigenschappen,zaakinformatieobjecten"
    }
}
