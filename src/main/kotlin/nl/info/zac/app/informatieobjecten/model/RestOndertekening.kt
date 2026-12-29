/*
 * SPDX-FileCopyrightText: 2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.informatieobjecten.model

import nl.info.client.zgw.drc.model.generated.Ondertekening
import nl.info.zac.app.shared.toNullableEnumWithSameName
import java.time.LocalDate

data class RestOndertekening(
    val soort: RestOndertekeningSoort,
    val datum: LocalDate
)

fun Ondertekening.toRestOndertekening() =
    getSoort().toNullableEnumWithSameName<RestOndertekeningSoort>()?.let { RestOndertekening(soort = it, datum = getDatum()) }
