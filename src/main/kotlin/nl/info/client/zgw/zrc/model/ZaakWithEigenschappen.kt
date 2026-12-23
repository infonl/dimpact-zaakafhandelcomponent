/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.zrc.model

import jakarta.json.bind.annotation.JsonbTypeDeserializer
import nl.info.client.zgw.zrc.jsonb.ZaakWithEigenschappenJsonbDeserializer
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakEigenschap

/**
 * A zaak together with its eigenschappen, which is enough to know whether it is zaakspecifiek geautoriseerd.
 */
@JsonbTypeDeserializer(ZaakWithEigenschappenJsonbDeserializer::class)
data class ZaakWithEigenschappen(
    val zaak: Zaak,
    val zaakeigenschappen: List<ZaakEigenschap>
)
