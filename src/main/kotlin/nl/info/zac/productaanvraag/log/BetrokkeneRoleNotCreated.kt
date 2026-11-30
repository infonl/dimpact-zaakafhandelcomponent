/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.productaanvraag.log

import nl.info.zac.log.LogEvent
import java.net.URI

class BetrokkeneRoleNotCreated(
    val zaakIdentificatie: String?,
    val roltypeOmschrijving: String?,
    val isGenericRole: Boolean,
    val skipReason: BetrokkeneSkipReason,
    val zaaktypeUri: URI? = null
) : LogEvent("No betrokkene role created for the zaak")
