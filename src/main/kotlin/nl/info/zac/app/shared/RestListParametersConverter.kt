/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.app.shared

import nl.info.zac.shared.model.ListParameters
import nl.info.zac.shared.model.Paging
import nl.info.zac.shared.model.SorteerRichting
import nl.info.zac.shared.model.Sorting

fun <LP : ListParameters> RestListParameters.applyCommonParametersTo(listParameters: LP): LP {
    sort?.takeIf { it.isNotBlank() }?.let { listParameters.sorting = Sorting(it, order ?: SorteerRichting.DESC) }
    listParameters.paging = Paging(page, maxResults)
    return listParameters
}
