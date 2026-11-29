/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.audience

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.policy.PolicyService
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

@ApplicationScoped
@AllOpen
@NoArgConstructor
class ScreenEventAudienceService @Inject constructor(
    private val policyService: PolicyService
) {
    /**
     * The usernames among [users] that belong to [audience], with at most one OPA call per zaak or werklijst
     * right in it.
     */
    fun recipients(audience: ScreenEventAudience, users: Collection<LoggedInUser>): Set<String> =
        when (audience) {
            ScreenEventAudience.Everyone -> users.map { it.username }.toSet()
            ScreenEventAudience.Nobody -> emptySet()
            is ScreenEventAudience.User -> users.map { it.username }.filter { it == audience.username }.toSet()
            is ScreenEventAudience.GroupMembers ->
                users.filter { audience.groupId in it.groupIds }.map { it.username }.toSet()
            is ScreenEventAudience.ZaakReaders -> policyService.readScreenEventReaders(
                kind = audience.kind,
                zaaktypeOmschrijving = audience.zaaktypeOmschrijving,
                zaakAutorisatieGegevens = audience.zaakAutorisatieGegevens,
                users = users
            )
            is ScreenEventAudience.WerklijstReaders ->
                policyService.readScreenEventWerklijstReaders(audience.werklijstRecht, users)
            is ScreenEventAudience.AnyOf -> audience.audiences.flatMap { recipients(it, users) }.toSet()
        }
}
