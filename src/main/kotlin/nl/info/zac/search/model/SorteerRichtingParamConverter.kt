/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search.model

import jakarta.ws.rs.ext.ParamConverter

/**
 * Converts a query parameter to a [SorteerRichting]. An empty value gives [SorteerRichting.ASC], like a missing
 * parameter, because the frontend sends an empty sort order when the user has not chosen a sort direction. Any other
 * value that is not a [SorteerRichting] throws an [IllegalArgumentException], which JAX-RS answers with a 404.
 */
class SorteerRichtingParamConverter : ParamConverter<SorteerRichting> {
    override fun fromString(param: String): SorteerRichting =
        if (param.isEmpty()) SorteerRichting.ASC else SorteerRichting.valueOf(param)

    override fun toString(sorteerRichting: SorteerRichting): String = sorteerRichting.name
}
