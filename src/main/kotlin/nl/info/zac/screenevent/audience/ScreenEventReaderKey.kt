/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

import nl.info.zac.authentication.LoggedInUser

/**
 * What decides whether a logged-in user may receive a screen event. Two logins of one user with the same key get
 * the same events.
 */
data class ScreenEventReaderKey(
    val username: String,
    val roles: Set<String>,
    val groupIds: Set<String>,
    val applicationRolesPerZaaktype: Map<String, Set<String>>,
    val overallRoles: Set<String>,
    val hasReadApplicationRole: Boolean
)

fun LoggedInUser.screenEventReaderKey() = ScreenEventReaderKey(
    username = username,
    roles = roles,
    groupIds = groupIds,
    applicationRolesPerZaaktype = applicationRolesPerZaaktype,
    overallRoles = overallRoles,
    hasReadApplicationRole = hasReadApplicationRole
)
