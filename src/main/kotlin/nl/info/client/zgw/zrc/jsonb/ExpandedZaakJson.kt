/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.zrc.jsonb

import jakarta.json.JsonObject
import jakarta.json.JsonValue
import jakarta.json.bind.JsonbException
import nl.info.client.zgw.util.JSONB

private const val EXPAND = "_expand"

/**
 * Reads the expanded [relation] of this zaak, and refuses a zaak of which a relation that it refers to is not expanded.
 * Such a relation would otherwise look absent, and a zaakspecifiek geautoriseerde zaak without its eigenschappen would
 * look like a zaak that everyone may see.
 */
internal fun <T> JsonObject.expandedList(relation: String, type: Class<T>): List<T> {
    val references = this[relation]?.asJsonArray() ?: throw notExpandedException(relation)
    val expanded = expand()?.get(relation)?.takeIf { it.valueType == JsonValue.ValueType.ARRAY }?.asJsonArray().orEmpty()
    if (expanded.size != references.size) throw notExpandedException(relation)
    return expanded.map { it.toModel(type) }
}

/**
 * As [expandedList], for a relation to at most one object.
 */
internal fun <T> JsonObject.expandedObject(relation: String, type: Class<T>): T? {
    if (!containsKey(relation)) throw notExpandedException(relation)
    if (isNull(relation)) return null
    return expand()?.get(relation)?.takeIf { it.valueType == JsonValue.ValueType.OBJECT }?.toModel(type)
        ?: throw notExpandedException(relation)
}

private fun JsonObject.expand() = this[EXPAND]?.takeIf { it.valueType == JsonValue.ValueType.OBJECT }?.asJsonObject()

internal fun <T> JsonValue.toModel(type: Class<T>): T = JSONB.fromJson(toString(), type)

private fun notExpandedException(relation: String) =
    JsonbException("The Zaken API did not expand every '$relation' of a zaak")
