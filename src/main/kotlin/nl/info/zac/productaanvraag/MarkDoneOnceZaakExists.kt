/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.productaanvraag

import java.util.UUID

/**
 * Marks the claim as done once the zaak of the productaanvraag exists, and turns a failure to do so into a
 * [ProductaanvraagNotMarkedDoneException].
 */
@Suppress("TooGenericExceptionCaught")
fun ProductaanvraagClaimRepository.markDoneOnceZaakExists(productaanvraagObjectUUID: UUID) =
    try {
        markDone(productaanvraagObjectUUID)
    } catch (runtimeException: RuntimeException) {
        throw ProductaanvraagNotMarkedDoneException(productaanvraagObjectUUID, runtimeException)
    }
