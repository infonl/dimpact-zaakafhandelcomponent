/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.util

import jakarta.annotation.Priority
import jakarta.json.bind.Jsonb
import jakarta.json.bind.JsonbBuilder
import jakarta.json.bind.JsonbConfig
import jakarta.ws.rs.Priorities
import jakarta.ws.rs.ext.ContextResolver
import nl.info.client.zgw.zrc.jsonb.DeleteGeoJsonGeometryJsonbSerializer
import nl.info.client.zgw.zrc.jsonb.RolJsonbDeserializer
import nl.info.client.zgw.zrc.jsonb.ZaakObjectJsonbDeserializer

/**
 * JAX-RS provider that configures the Jsonb instance used to (de)serialize ZGW REST client entities,
 * registering the custom serializers/deserializers required for polymorphic types such as `Rol` and `ZaakObject`.
 *
 * A REST client that is built during a request of the REST API of ZAC can inherit the providers of that API, among
 * them the JSON-B configuration of the app. Of two context resolvers with the same priority the inherited one wins,
 * so this one has a higher priority.
 */
@Priority(Priorities.USER - 1)
class JsonbConfiguration : ContextResolver<Jsonb> {
    override fun getContext(type: Class<*>): Jsonb = jsonb

    private val jsonb: Jsonb = JsonbBuilder.create(
        JsonbConfig()
            .withDeserializers(
                RolJsonbDeserializer(),
                ZaakObjectJsonbDeserializer(),
                UriJsonbDeserializer()
            )
            .withSerializers(
                DeleteGeoJsonGeometryJsonbSerializer()
            )
    )
}
