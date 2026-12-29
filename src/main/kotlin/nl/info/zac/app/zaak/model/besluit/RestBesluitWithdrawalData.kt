/*
 * SPDX-FileCopyrightText: 2023 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.zaak.model.besluit

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import java.time.LocalDate
import java.util.UUID

@AllOpen
@NoArgConstructor
data class RestBesluitWithdrawalData(
    @field:NotNull
    var besluitUuid: UUID,

    @field:NotBlank
    var reden: String,

    var vervaldatum: LocalDate? = null,

    @field:NotNull
    var vervalreden: RestBesluitVervalreden
)
