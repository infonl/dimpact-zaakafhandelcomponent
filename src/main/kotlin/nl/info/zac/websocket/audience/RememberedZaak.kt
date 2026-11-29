/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.audience

import nl.info.zac.search.model.ZaakAutorisatieGegevens
import java.time.Instant

internal class RememberedZaak(
    val zaaktypeOmschrijving: String,
    val zaakAutorisatieGegevens: ZaakAutorisatieGegevens,
    val validUntil: Instant
)
