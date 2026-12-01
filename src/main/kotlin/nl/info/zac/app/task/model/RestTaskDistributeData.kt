/*
 * SPDX-FileCopyrightText: 2021 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.task.model

import jakarta.validation.constraints.NotBlank
import nl.info.zac.task.model.TaskDistribution
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

@AllOpen
@NoArgConstructor
data class RestTaskDistributeData(
    var taken: List<RestTaskDistributeTask>,

    @field:NotBlank
    var groepId: String,

    var behandelaarGebruikersnaam: String? = null,

    var reden: String? = null,

    /**
     * Unique screen event resource ID which can be used
     * to track the progress of the 'assign taken from list' asynchronous job
     * through the screen event stream.
     */
    var screenEventResourceId: String? = null
)

fun RestTaskDistributeData.toTaskDistribution() = TaskDistribution(
    taskIds = taken.map { it.taakId },
    groupId = groepId,
    username = behandelaarGebruikersnaam,
    reason = reden
)
