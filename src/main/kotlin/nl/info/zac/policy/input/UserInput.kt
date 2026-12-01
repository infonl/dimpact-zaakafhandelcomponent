/*
 * SPDX-FileCopyrightText: 2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.policy.input

import jakarta.json.bind.annotation.JsonbProperty
import nl.info.zac.authentication.LoggedInUser

open class UserInput(
    loggedInUser: LoggedInUser,
    zaaktype: String? = null,
) {
    @field:JsonbProperty("user")
    val user = userData(loggedInUser, zaaktype)
}

/**
 * The user as the policies see it: the application roles for [zaaktype], or for any zaaktype when it is `null`.
 */
fun userData(loggedInUser: LoggedInUser, zaaktype: String? = null) =
    UserData(
    id = loggedInUser.username,
    overallRoles = loggedInUser.overallRoles,
    rollen = if (zaaktype != null) {
        loggedInUser.applicationRolesPerZaaktype[zaaktype].orEmpty().plus(loggedInUser.overallRoles)
    } else {
        // No zaaktype is specified so this concerns a policy check that is zaaktype-independent.
        // In that case the authorized application roles are those for which at least one zaaktype is authorized.
        loggedInUser.applicationRolesPerZaaktype.values.flatten().toSet().plus(loggedInUser.overallRoles)
    },
    // this can only ever be a single zaaktype, because zaaktype-specific policy
    // checks are always evaluated in the context of a single specific zaaktype
    // we should refactor this variable to 'zaaktype'
    zaaktypen = zaaktype?.let { setOf(it) },
    brpGemeenteCodes = loggedInUser.brpGemeenten.map { it.key }.toSet(),
)
