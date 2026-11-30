/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.audience

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.ScreenEventReaders
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

@ApplicationScoped
@AllOpen
@NoArgConstructor
class ScreenEventAudienceService @Inject constructor(
    private val policyService: PolicyService
) {
    /**
     * The usernames among [users] that belong to [audience]. The parts of it that the policies decide on cost one
     * OPA call together; the other parts are resolved here.
     */
    fun recipients(audience: ScreenEventAudience, users: Collection<LoggedInUser>): Set<String> {
        val parts = audience.parts()
        val policyReaders = parts.mapNotNull { it.policyReaders() }
        val usernamesFromPolicy = if (policyReaders.isEmpty()) {
            emptySet()
        } else {
            policyService.readScreenEventReaders(policyReaders, users)
        }
        return parts.flatMap { localRecipients(it, users) }.toSet() + usernamesFromPolicy
    }

    private fun ScreenEventAudience.parts(): List<ScreenEventAudience> =
        if (this is ScreenEventAudience.AnyOf) audiences.flatMap { it.parts() } else listOf(this)

    private fun ScreenEventAudience.policyReaders(): ScreenEventReaders? =
        when (this) {
            is ScreenEventAudience.ZaakReaders -> ScreenEventReaders.OfZaak(kind, zaaktypeOmschrijving, zaakAutorisatieGegevens)
            is ScreenEventAudience.WerklijstReaders -> ScreenEventReaders.WithWerklijstRecht(werklijstRecht)
            else -> null
        }

    private fun localRecipients(audience: ScreenEventAudience, users: Collection<LoggedInUser>): List<String> =
        when (audience) {
            ScreenEventAudience.Everyone -> users.map { it.username }
            is ScreenEventAudience.User -> users.map { it.username }.filter { it == audience.username }
            is ScreenEventAudience.GroupMembers -> users.filter { audience.groupId in it.groupIds }.map { it.username }
            else -> emptyList()
        }
}
