/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.zrc.jsonb

import jakarta.json.bind.serializer.DeserializationContext
import jakarta.json.bind.serializer.JsonbDeserializer
import jakarta.json.stream.JsonParser
import nl.info.client.zgw.zrc.model.ZaakWithEigenschappen
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakEigenschap
import java.lang.reflect.Type

class ZaakWithEigenschappenJsonbDeserializer : JsonbDeserializer<ZaakWithEigenschappen> {
    override fun deserialize(parser: JsonParser, ctx: DeserializationContext, rtType: Type): ZaakWithEigenschappen {
        val zaak = parser.getObject()
        return ZaakWithEigenschappen(
            zaak = zaak.toModel(Zaak::class.java),
            zaakeigenschappen = zaak.expandedList("eigenschappen", ZaakEigenschap::class.java)
        )
    }
}
