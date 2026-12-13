/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.productaanvraag

import java.util.UUID

/**
 * Another handling holds the claim of the productaanvraag, so this handling must be tried again later: once that
 * handling is done, or its claim is stale.
 */
class ProductaanvraagClaimHeldException(productaanvraagObjectUUID: UUID) :
    RuntimeException("The productaanvraag with object UUID $productaanvraagObjectUUID is claimed by another handling")
