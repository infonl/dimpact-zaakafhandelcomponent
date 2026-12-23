/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.zrc.jsonb

import jakarta.json.JsonObject
import jakarta.json.JsonValue
import jakarta.json.bind.JsonbException
import jakarta.json.bind.serializer.DeserializationContext
import jakarta.json.bind.serializer.JsonbDeserializer
import jakarta.json.stream.JsonParser
import nl.info.client.zgw.util.JSONB
import nl.info.client.zgw.zrc.model.Rol
import nl.info.client.zgw.zrc.model.ZaakWithRelations
import nl.info.client.zgw.zrc.model.generated.Resultaat
import nl.info.client.zgw.zrc.model.generated.Status
import nl.info.client.zgw.zrc.model.generated.Zaak
import nl.info.client.zgw.zrc.model.generated.ZaakEigenschap
import nl.info.client.zgw.zrc.model.generated.ZaakInformatieObject
import nl.info.client.zgw.zrc.model.zaakobjecten.Zaakobject
import java.lang.reflect.Type

/**
 * Refuses a zaak of which a relation that it refers to is not expanded. Such a relation would otherwise look absent,
 * and a zaakspecifiek geautoriseerde zaak without its eigenschappen would look like a zaak that everyone may see.
 */
class ZaakWithRelationsJsonbDeserializer : JsonbDeserializer<ZaakWithRelations> {
    companion object {
        private const val EXPAND = "_expand"
    }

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

    private fun <T> JsonObject.expandedList(relation: String, type: Class<T>): List<T> {
        val references = this[relation]?.asJsonArray() ?: throw notExpandedException(relation)
        val expanded = expand()?.get(relation)?.takeIf { it.valueType == JsonValue.ValueType.ARRAY }?.asJsonArray().orEmpty()
        if (expanded.size != references.size) throw notExpandedException(relation)
        return expanded.map { it.toModel(type) }
    }

    private fun <T> JsonObject.expandedObject(relation: String, type: Class<T>): T? {
        if (!containsKey(relation)) throw notExpandedException(relation)
        if (isNull(relation)) return null
        return expand()?.get(relation)?.takeIf { it.valueType == JsonValue.ValueType.OBJECT }?.toModel(type)
            ?: throw notExpandedException(relation)
    }

    private fun JsonObject.expand() = this[EXPAND]?.takeIf { it.valueType == JsonValue.ValueType.OBJECT }?.asJsonObject()

    private fun <T> JsonValue.toModel(type: Class<T>): T = JSONB.fromJson(toString(), type)

    private fun notExpandedException(relation: String) =
        JsonbException("The Zaken API did not expand every '$relation' of a zaak")
}
