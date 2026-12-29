/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.zaak.model

import nl.info.client.zgw.ztc.model.generated.BrondatumArchiefprocedure
import nl.info.zac.app.shared.toEnumWithSameName
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

@AllOpen
@NoArgConstructor
data class RestBrondatumArchiefprocedure(
    var afleidingswijze: RestAfleidingswijze
)

fun BrondatumArchiefprocedure.toRestBrondatumArchiefprocedure() = afleidingswijze?.let {
    RestBrondatumArchiefprocedure(afleidingswijze = it.toEnumWithSameName())
}
