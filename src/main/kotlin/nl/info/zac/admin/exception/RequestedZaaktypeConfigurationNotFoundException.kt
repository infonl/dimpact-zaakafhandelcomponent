/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.admin.exception

import java.util.UUID

class RequestedZaaktypeConfigurationNotFoundException(zaaktypeUuid: UUID) : RuntimeException(
    "No zaaktype configuration found for zaaktype UUID '$zaaktypeUuid'"
)
