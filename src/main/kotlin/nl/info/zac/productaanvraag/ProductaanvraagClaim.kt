/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.productaanvraag

enum class ProductaanvraagClaim {
    /**
     * Claimed by this handling, which must handle the productaanvraag.
     */
    CLAIMED,

    /**
     * Handled before: its zaak exists.
     */
    DONE,

    /**
     * Claimed by another handling that is not stale yet: it may still be running, or ZAC stopped in the middle of it.
     */
    HELD
}
