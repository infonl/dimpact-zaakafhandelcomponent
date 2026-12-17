/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.productaanvraag

import java.util.UUID

/**
 * The zaak of the productaanvraag exists, but its claim could not be marked as done. The claim must not be released,
 * because the next try would create a second zaak.
 */
class ProductaanvraagNotMarkedDoneException(productaanvraagObjectUUID: UUID, cause: Throwable) :
    RuntimeException("Productaanvraag object '$productaanvraagObjectUUID' has a zaak but is not marked as done", cause)
