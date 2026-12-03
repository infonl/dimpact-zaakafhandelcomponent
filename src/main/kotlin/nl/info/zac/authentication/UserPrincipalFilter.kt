/*
 * SPDX-FileCopyrightText: 2021 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.authentication

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.servlet.Filter
import jakarta.servlet.FilterChain
import jakarta.servlet.ServletRequest
import jakarta.servlet.ServletResponse
import jakarta.servlet.annotation.WebFilter
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.servlet.http.HttpSession
import nl.info.client.pabc.APPLICATION_NAME_ZAC
import nl.info.client.pabc.ENTITY_TYPE_GEMEENTE
import nl.info.client.pabc.ENTITY_TYPE_ZAAKTYPE
import nl.info.client.pabc.PabcClientService
import nl.info.client.pabc.ROLE_NAME_BRP_ZOEKEN
import nl.info.client.pabc.ROLE_NAME_SYSTEEMROL_BEHANDELAAR_ALLE_ZAAKTYPEN
import nl.info.zac.authentication.log.UserLoggedIn
import nl.info.zac.log.Employee
import nl.info.zac.log.UnitOfWorkType
import nl.info.zac.log.ZacLogger
import nl.info.zac.policy.PolicyService
import nl.info.zac.util.AllOpen
import nl.info.zac.util.NoArgConstructor
import org.eclipse.microprofile.config.inject.ConfigProperty
import org.wildfly.security.http.oidc.OidcPrincipal
import org.wildfly.security.http.oidc.OidcSecurityContext
import java.util.Optional
import java.util.UUID

private data class ApplicationRoleMappings(
    val rolesPerZaaktype: Map<String, Set<String>>,
    val overallRoles: Set<String>,
    val brpGemeenten: Map<String, String>,
)

@ApplicationScoped
@WebFilter(filterName = "UserPrincipalFilter")
@AllOpen
@NoArgConstructor
class UserPrincipalFilter
@Inject
constructor(
    private val pabcClientService: PabcClientService,
    private val policyService: PolicyService,
    @ConfigProperty(name = "VERSION_NUMBER")
    private val versionNumber: Optional<String>
) : Filter {
    companion object {
        private val LOG = ZacLogger.getLogger(UserPrincipalFilter::class)
        private const val GROUP_MEMBERSHIP_CLAIM_NAME = "group_membership"
        private const val REST_PATH = "/rest/"
    }

    override fun doFilter(
        servletRequest: ServletRequest,
        servletResponse: ServletResponse,
        filterChain: FilterChain
    ) {
        servletRequest as HttpServletRequest
        servletResponse as HttpServletResponse

        val keycloakUserId = (servletRequest.userPrincipal as? OidcPrincipal<*>)?.oidcSecurityContext?.token?.subject
        ZacLogger.withRequestId(UUID.randomUUID().toString()) {
            if (keycloakUserId == null) {
                handleRequestAsUnitOfWork(servletRequest, servletResponse, filterChain)
            } else {
                ZacLogger.withLoggedInEmployee(keycloakUserId) {
                    handleRequestAsUnitOfWork(servletRequest, servletResponse, filterChain)
                }
            }
        }
    }

    private fun handleRequestAsUnitOfWork(
        servletRequest: HttpServletRequest,
        servletResponse: HttpServletResponse,
        filterChain: FilterChain
    ) {
        if (!servletRequest.requestURI.startsWith(servletRequest.contextPath + REST_PATH)) {
            handleRequest(servletRequest, servletResponse, filterChain)
            return
        }
        ZacLogger.withUnitOfWork(UnitOfWorkType.REST_REQUEST) { unitOfWork ->
            unitOfWork.zacVersion = versionNumber.orElse(null)
            unitOfWork.httpMethod = servletRequest.method
            handleRequest(servletRequest, servletResponse, filterChain)
            unitOfWork.httpStatus = servletResponse.status
        }
    }

    private fun handleRequest(
        servletRequest: HttpServletRequest,
        servletResponse: HttpServletResponse,
        filterChain: FilterChain
    ) {
        servletRequest.userPrincipal?.let { userPrincipal ->
            val httpSession = servletRequest.getSession(true)

            getLoggedInUser(httpSession)?.let { loggedInUser ->
                if (loggedInUser.username != userPrincipal.name) {
                    httpSession.invalidate()
                    setLoggedInUserOnHttpSession(
                        userPrincipal as OidcPrincipal<*>,
                        servletRequest.getSession(true),
                        previousSessionUsername = loggedInUser.username
                    )
                }
            } ?: run {
                // no logged-in user in session
                setLoggedInUserOnHttpSession(userPrincipal as OidcPrincipal<*>, httpSession)
            }
        }

        filterChain.doFilter(servletRequest, servletResponse)
    }

    fun setLoggedInUserOnHttpSession(
        oidcPrincipal: OidcPrincipal<*>,
        httpSession: HttpSession,
        previousSessionUsername: String? = null
    ) = createLoggedInUser(oidcPrincipal.oidcSecurityContext).let { loggedInUser ->
        setLoggedInUser(httpSession, loggedInUser)
        oidcPrincipal.oidcSecurityContext.token.subject?.let { keycloakUserId ->
            ZacLogger.registerEmployee(loggedInUser.username, keycloakUserId)
        }
        LOG.info(
            UserLoggedIn(
                groupIds = loggedInUser.groupIds,
                roles = loggedInUser.roles,
                applicationRolesPerZaaktype = loggedInUser.applicationRolesPerZaaktype,
                overallRoles = loggedInUser.overallRoles,
                hasReadApplicationRole = loggedInUser.hasReadApplicationRole,
                previousSessionEmployee = previousSessionUsername?.let(::Employee)
            )
        )
    }

    private fun createLoggedInUser(oidcSecurityContext: OidcSecurityContext): LoggedInUser =
        oidcSecurityContext.token.let { accessToken ->
            // functional roles are Keycloak realm roles
            val functionalRoles = accessToken.realmAccessClaim?.roles?.toSet().orEmpty()
            val applicationRoleMappings = if (functionalRoles.isNotEmpty()) {
                buildApplicationRoleMappingsFromPabc(functionalRoles)
            } else {
                ApplicationRoleMappings(
                    rolesPerZaaktype = emptyMap(),
                    overallRoles = emptySet(),
                    brpGemeenten = emptyMap()
                )
            }
            val applicationRolesPerZaaktype: Map<String, Set<String>> = applicationRoleMappings.rolesPerZaaktype

            LoggedInUser(
                username = accessToken.preferredUsername,
                firstName = accessToken.givenName,
                lastName = accessToken.familyName,
                displayName = accessToken.name,
                email = accessToken.email,
                roles = functionalRoles,
                groupIds = accessToken
                    .getStringListClaimValue(GROUP_MEMBERSHIP_CLAIM_NAME)
                    .toSet(),
                applicationRolesPerZaaktype = applicationRolesPerZaaktype,
                overallRoles = applicationRoleMappings.overallRoles,
                brpGemeenten = applicationRoleMappings.brpGemeenten,
                hasReadApplicationRole = hasReadApplicationRole(
                    applicationRolesPerZaaktype.values.flatten().toSet() + applicationRoleMappings.overallRoles
                ),
            )
        }

    private fun hasReadApplicationRole(applicationRoles: Set<String>) =
        applicationRoles.isNotEmpty() && policyService.readLeesrollen().any(applicationRoles::contains)

    /**
     * Builds [ApplicationRoleMappings] from the PABC response for the given functional roles.
     * - [ApplicationRoleMappings.rolesPerZaaktype]: results with a 'ZAAKTYPE' entity type, keyed by entityType.id.
     * - [ApplicationRoleMappings.overallRoles]: results without an entity type (apply to all entity types).
     */
    private fun buildApplicationRoleMappingsFromPabc(
        functionalRoles: Set<String>
    ): ApplicationRoleMappings {
        val applicationRolesResponse = pabcClientService.getApplicationRoles(functionalRoles.toList())
        val rolesPerZaaktype: Map<String, Set<String>> =
            applicationRolesResponse.results
                .filter {
                    it.entityType?.type.equals(ENTITY_TYPE_ZAAKTYPE) &&
                        !it.entityType?.id.isNullOrBlank()
                }.associate { result ->
                    val roles = result.applicationRoles
                        .mapNotNull { it.name?.trim() }
                        .filter { it.isNotEmpty() }
                        .toSet()
                    result.entityType.id to roles
                }

        val overallRoles: Set<String> =
            applicationRolesResponse.results
                // an 'application roles response model' without an entity type means that these application roles
                // apply to all entity types (and hence all zaaktypen)
                .filter { it.entityType == null }
                .flatMap { it.applicationRoles.mapNotNull { applicationRoleModel -> applicationRoleModel.name?.trim() } }
                .filter { it.isNotEmpty() }
                // reserved for the hardcoded FUNCTIONEEL_GEBRUIKER/PRODUCTAANVRAAG_GEBRUIKER system users;
                // never grant it to a real user, even if PABC is misconfigured to hand it out
                .filterNot { it == ROLE_NAME_SYSTEEMROL_BEHANDELAAR_ALLE_ZAAKTYPEN }
                .toSet()

        val brpGemeenten = applicationRolesResponse.results
            .filter {
                it.entityType?.type.equals(ENTITY_TYPE_GEMEENTE) &&
                    !it.entityType.id.isNullOrBlank() &&
                    it.applicationRoles.any { applicationRole ->
                        applicationRole.application.equals(APPLICATION_NAME_ZAC) &&
                            applicationRole.name.equals(ROLE_NAME_BRP_ZOEKEN)
                    }
            }
            .associate { it.entityType.id to it.entityType.name }

        return ApplicationRoleMappings(
            rolesPerZaaktype = rolesPerZaaktype,
            overallRoles = overallRoles,
            brpGemeenten = brpGemeenten,
        )
    }
}
