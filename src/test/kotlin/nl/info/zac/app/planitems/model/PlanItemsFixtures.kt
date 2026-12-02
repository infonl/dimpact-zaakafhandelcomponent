/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

package nl.info.zac.app.planitems.model

import nl.info.zac.app.identity.model.RestGroup
import nl.info.zac.app.identity.model.RestUser
import nl.info.zac.app.mail.model.RestMailGegevens
import nl.info.zac.app.zaak.model.createRestGroup
import java.time.LocalDate
import java.util.UUID

@Suppress("LongParameterList")
fun createRestHumanTaskData(
    planItemInstanceId: String = "fakePlanItemInstanceId",
    groep: RestGroup = createRestGroup(),
    medewerker: RestUser? = null,
    fataledatum: LocalDate? = null,
    toelichting: String? = null,
    taakdata: Map<String, String>? = null
) = RestHumanTaskData(
    planItemInstanceId = planItemInstanceId,
    groep = groep,
    medewerker = medewerker,
    fataledatum = fataledatum,
    toelichting = toelichting,
    taakdata = taakdata?.toMutableMap()
)

fun createRestUserEventListenerData(
    zaakUuid: UUID,
    actie: UserEventListenerActie,
    restMailGegevens: RestMailGegevens? = null,
    resultaattypeUuid: UUID = UUID.randomUUID(),
    brondatum: String? = null
) = RestUserEventListenerData(
    zaakUuid = zaakUuid,
    actie = actie,
    restMailGegevens = restMailGegevens,
    resultaattypeUuid = resultaattypeUuid,
    brondatum = brondatum
)

fun createRestPlanItem(
    id: String = "fakePlanItemId",
    naam: String = "fakePlanItemNaam",
    type: PlanItemType = PlanItemType.HUMAN_TASK,
    zaakUuid: UUID = UUID.randomUUID(),
    isActief: Boolean = true
) = RestPlanItem(
    id = id,
    naam = naam,
    type = type,
    zaakUuid = zaakUuid,
    isActief = isActief
)
