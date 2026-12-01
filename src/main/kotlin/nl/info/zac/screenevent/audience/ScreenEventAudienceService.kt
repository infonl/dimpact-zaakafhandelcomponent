/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.audience

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.ProcessingException
import jakarta.ws.rs.WebApplicationException
import nl.info.zac.authentication.LoggedInUser
import nl.info.zac.policy.PolicyService
import nl.info.zac.policy.ScreenEventReaders
import nl.info.zac.policy.exception.OpaRuleNotConfiguredException
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor

@ApplicationScoped
@AllOpen
@NoArgConstructor
class ScreenEventAudienceService @Inject constructor(
    private val policyService: PolicyService
) {
    /**
     * The users among [users] that belong to [audience]. The parts of it that the policies decide on cost one OPA
     * call together; the other parts are resolved here. A user can be logged in more than once with different
     * roles, so each of those logins is decided on by its own roles.
     *
     * @throws ScreenEventAudienceUnavailableException when OPA fails in a way that can pass
     */
    fun recipients(audience: ScreenEventAudience, users: Collection<LoggedInUser>): Set<LoggedInUser> {
        val distinctUsers = users.distinctBy { it.screenEventReaderKey() }
        val parts = audience.parts()
        val policyReaders = parts.mapNotNull { it.policyReaders() }
        val usersFromPolicy = if (policyReaders.isEmpty()) emptyList() else policyRecipients(policyReaders, distinctUsers)
        return (parts.flatMap { localRecipients(it, distinctUsers) } + usersFromPolicy).toSet()
    }

    /**
     * OPA answers with usernames, so it is asked once for every login of a user that differs in roles.
     */
    private fun policyRecipients(policyReaders: List<ScreenEventReaders>, users: List<LoggedInUser>): List<LoggedInUser> {
        val loginsPerUsername = users.groupBy { it.username }.values
        val batchCount = loginsPerUsername.maxOf { it.size }
        return (0 until batchCount).flatMap { batchIndex ->
            val batch = loginsPerUsername.mapNotNull { it.getOrNull(batchIndex) }
            val usernames = readScreenEventReaders(policyReaders, batch)
            batch.filter { it.username in usernames }
        }
    }

    private fun readScreenEventReaders(policyReaders: List<ScreenEventReaders>, users: List<LoggedInUser>): Set<String> =
        try {
            policyService.readScreenEventReaders(policyReaders, users)
        } catch (webApplicationException: WebApplicationException) {
            throw unavailableWhenTransient(webApplicationException)
        } catch (processingException: ProcessingException) {
            throw unavailableWhenTransient(processingException)
        } catch (opaRuleNotConfiguredException: OpaRuleNotConfiguredException) {
            throw unavailableWhenTransient(opaRuleNotConfiguredException)
        }

    private fun unavailableWhenTransient(exception: RuntimeException) =
        if (exception.isTransientFailure()) ScreenEventAudienceUnavailableException(exception) else exception

    private fun ScreenEventAudience.parts(): List<ScreenEventAudience> =
        if (this is ScreenEventAudience.AnyOf) audiences.flatMap { it.parts() } else listOf(this)

    private fun ScreenEventAudience.policyReaders(): ScreenEventReaders? =
        when (this) {
            is ScreenEventAudience.ZaakReaders -> ScreenEventReaders.OfZaak(kind, zaaktypeOmschrijving, zaakAutorisatieGegevens)
            is ScreenEventAudience.WerklijstReaders -> ScreenEventReaders.WithWerklijstRecht(werklijstRecht)
            else -> null
        }

    private fun localRecipients(audience: ScreenEventAudience, users: Collection<LoggedInUser>): List<LoggedInUser> =
        when (audience) {
            ScreenEventAudience.Everyone -> users.filter { it.hasReadApplicationRole }
            is ScreenEventAudience.User -> users.filter { it.username == audience.username }
            is ScreenEventAudience.GroupMembers -> users.filter { audience.groupId in it.groupIds }
            else -> emptyList()
        }
}
