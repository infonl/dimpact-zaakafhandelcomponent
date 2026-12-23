/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.zrc.jsonb

import jakarta.json.bind.serializer.DeserializationContext
import jakarta.json.bind.serializer.JsonbDeserializer
import jakarta.json.stream.JsonParser
import nl.info.client.zgw.zrc.model.Rol
import nl.info.client.zgw.zrc.model.ZaakWithRelations
import nl.info.client.zgw.zrc.model.generated.Resultaat
import nl.info.client.zgw.zrc.model.generated.Status
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakEigenschap
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObject
import nl.info.client.zgw.zrc.model.zaakobjecten.Zaakobject
import java.lang.reflect.Type

class ZaakWithRelationsJsonbDeserializer : JsonbDeserializer<ZaakWithRelations> {
    override fun deserialize(parser: JsonParser, ctx: DeserializationContext, rtType: Type): ZaakWithRelations {
        val zaak = parser.getObject()
        return ZaakWithRelations(
            zaak = zaak.toModel(Zaak::class.java),
            rollen = zaak.expandedList("rollen", Rol::class.java),
            status = zaak.expandedObject("status", Status::class.java),
            resultaat = zaak.expandedObject("resultaat", Resultaat::class.java),
            zaakobjecten = zaak.expandedList("zaakobjecten", Zaakobject::class.java),
            zaakeigenschappen = zaak.expandedList("eigenschappen", ZaakEigenschap::class.java),
            zaakinformatieobjecten = zaak.expandedList("zaakinformatieobjecten", ZaakInformatieObject::class.java)
        )
    }
}
