/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.productaanvraag

/**
 * The outcome of claiming a productaanvraag, with the [token] of the claim when it is [ProductaanvraagClaim.CLAIMED].
 */
data class ProductaanvraagClaimResult(val claim: ProductaanvraagClaim, val token: ProductaanvraagClaimToken? = null) {
    companion object {
        fun claimed(token: ProductaanvraagClaimToken) = ProductaanvraagClaimResult(ProductaanvraagClaim.CLAIMED, token)
    }

    init {
        require((claim == ProductaanvraagClaim.CLAIMED) == (token != null)) { "Only a made claim has a token" }
    }
}
