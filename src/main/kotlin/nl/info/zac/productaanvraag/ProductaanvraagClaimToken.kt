/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.productaanvraag

import java.util.UUID

/**
 * A claim of the productaanvraag object [productaanvraagObjectUUID], made at [claimedAt] as the database wrote it. A
 * later claim of the same object after this one went stale has another time, so that this claim cannot release it.
 */
data class ProductaanvraagClaimToken(val productaanvraagObjectUUID: UUID, val claimedAt: String)
