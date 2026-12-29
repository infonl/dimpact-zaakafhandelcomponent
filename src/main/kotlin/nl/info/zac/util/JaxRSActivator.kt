/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.util

import jakarta.ws.rs.ApplicationPath
import jakarta.ws.rs.core.Application
import nl.info.zac.search.model.FilterVeld
import nl.info.zac.search.model.ZoekVeld
import nl.info.zac.websocket.event.FixedScreenEventResourceId
import nl.info.zac.websocket.event.ScreenEvent
import org.eclipse.microprofile.openapi.annotations.Components
import org.eclipse.microprofile.openapi.annotations.OpenAPIDefinition
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType
import org.eclipse.microprofile.openapi.annotations.info.Info
import org.eclipse.microprofile.openapi.annotations.media.Schema

@ApplicationPath("rest")
@AllOpen
@OpenAPIDefinition(
    info = Info(title = "Zaakafhandelcomponent backend API", version = "1.0"),
    // The websocket messages are not part of any REST operation, and the search fields are only the keys of a map,
    // which the OpenAPI spec describes as strings. They are added explicitly to generate the frontend types from them.
    components = Components(
        schemas = [
            Schema(name = "ScreenEvent", implementation = ScreenEvent::class),
            Schema(name = "ZoekVeld", implementation = ZoekVeld::class),
            Schema(name = "FilterVeld", implementation = FilterVeld::class),
            Schema(
                name = "FixedScreenEventResourceId",
                type = SchemaType.STRING,
                enumeration = [
                    FixedScreenEventResourceId.ZAAKTYPE_CONFIGURATIES,
                    FixedScreenEventResourceId.MAIL_TEMPLATES,
                    FixedScreenEventResourceId.REFERENTIETABELLEN,
                    FixedScreenEventResourceId.BPMN_PROCESS_DEFINITIONS,
                    FixedScreenEventResourceId.INBOX_DOCUMENTEN,
                    FixedScreenEventResourceId.ONTKOPPELDE_DOCUMENTEN,
                    FixedScreenEventResourceId.INBOX_PRODUCTAANVRAGEN
                ]
            )
        ]
    )
)
class JaxRSActivator : Application()
