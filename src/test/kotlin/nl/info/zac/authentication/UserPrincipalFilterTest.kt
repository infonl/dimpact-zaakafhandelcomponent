/*
 * SPDX-FileCopyrightText: 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.authentication

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import io.mockk.checkUnnecessaryStub
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.servlet.http.HttpSession
import nl.info.client.pabc.APPLICATION_NAME_ZAC
import nl.info.client.pabc.ENTITY_TYPE_GEMEENTE
import nl.info.client.pabc.ENTITY_TYPE_ZAAKTYPE
import nl.info.client.pabc.PabcClientService
import nl.info.client.pabc.ROLE_NAME_BRP_ZOEKEN
import nl.info.client.pabc.ROLE_NAME_SYSTEEMROL_BEHANDELAAR_ALLE_ZAAKTYPEN
import nl.info.client.pabc.model.createApplicationRolesResponseModel
import nl.info.client.pabc.model.generated.GetApplicationRolesResponse
import nl.info.zac.identity.model.getFullName
import nl.info.zac.log.CapturedLogRecord
import nl.info.zac.log.EmployeeKeycloakUserIds
import nl.info.zac.log.FakeGroupLookup
import nl.info.zac.log.LogCapture
import nl.info.zac.log.UNKNOWN_EMPLOYEE
import nl.info.zac.log.UnitOfWork
import nl.info.zac.log.ZacLogger
import nl.info.zac.policy.PolicyService
import org.jose4j.jwt.JwtClaims
import org.wildfly.security.http.oidc.AccessToken
import org.wildfly.security.http.oidc.OidcPrincipal
import org.wildfly.security.http.oidc.OidcSecurityContext
import org.wildfly.security.http.oidc.RefreshableOidcSecurityContext
import java.util.Optional
import java.util.logging.Level

private val UUID_PATTERN = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

@Suppress("LargeClass")
class UserPrincipalFilterTest : BehaviorSpec({
    val filterChainLogger = ZacLogger.getLogger(UserPrincipalFilterTest::class)
    val pabcClientService = mockk<PabcClientService>()
    val policyService = mockk<PolicyService>()
    val httpServletRequest = mockk<HttpServletRequest>()
    val servletResponse = mockk<HttpServletResponse>()
    val filterChain = mockk<FilterChain>()
    val httpSession = mockk<HttpSession>()
    val newHttpSession = mockk<HttpSession>()
    val leesrollen = setOf("raadpleger", "behandelaar", "coordinator", "recordmanager", "beheerder")

    fun stubRequestWithoutLoggedInUser(functionalRoles: List<String>) {
        val accessToken = AccessToken(
            JwtClaims.parse(
                """
                {
                    "preferred_username": "fakeUserName",
                    "realm_access": {
                        "roles": [ ${functionalRoles.joinToString(separator = ", ") { "\"$it\"" }} ]
                    }
                }
                """.trimMargin(),
                null
            )
        )
        val oidcSecurityContext = OidcSecurityContext("fakeTokenString", accessToken, null, null)
        every { httpSession.getAttribute("logged-in-user") } returns null
        every { httpServletRequest.userPrincipal } returns OidcPrincipal("fakeUsername", oidcSecurityContext)
        every { httpServletRequest.getSession(true) } returns httpSession
        every { httpSession.setAttribute(any(), any()) } just runs
        every { filterChain.doFilter(any(), any()) } just runs
    }

    afterEach {
        checkUnnecessaryStub()
    }

    afterSpec {
        EmployeeKeycloakUserIds.reset()
    }

    context("PABC integration is enabled") {
        val userPrincipalFilter = UserPrincipalFilter(
            pabcClientService = pabcClientService,
            policyService = policyService,
            versionNumber = Optional.of("fakeVersionNumber")
        )

        given(
            """
            A logged-in user is present in the HTTP session and a servlet request containing a user 
            principal with the same id as the logged-in user in the HTTP session
            """
        ) {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val username = "fakeId"
            val loggedInUser = createLoggedInUser(
                username = username,
                applicationRolesPerZaaktype = mapOf("testZaaktype" to setOf("fakeAppRole1"))
            )
            val oidcSecurityContext = OidcSecurityContext()
            val oidcPrincipal = OidcPrincipal(username, oidcSecurityContext)
            every { httpServletRequest.userPrincipal } returns oidcPrincipal
            every { httpServletRequest.getSession(true) } returns httpSession
            every { httpSession.getAttribute("logged-in-user") } returns loggedInUser
            every { filterChain.doFilter(any(), any()) } answers {
                filterChainLogger.info(FakeGroupLookup(groupId = "fakeGroupIdDuringFilterChain"))
            }

            `when`("doFilter is called") {
                val filterChainRecords = LogCapture(UserPrincipalFilterTest::class).use { logCapture ->
                    userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)
                    logCapture.records
                }

                then("filterChain is invoked; no invalidate; no PABC call triggered by this branch") {
                    verify(exactly = 1) { filterChain.doFilter(httpServletRequest, servletResponse) }
                    verify(exactly = 0) { httpSession.invalidate() }
                }

                and("a record of the filter chain has a request ID but no employee, as the token has no subject") {
                    with(filterChainRecords.single().fields) {
                        keys shouldNotContain "employee"
                        this["requestId"].toString() shouldMatch UUID_PATTERN
                    }
                }
            }
        }

        given(
            """A logged-in user is present in the HTTP session with a token containing functional roles
                as realm roles and a servlet request containing a user principal with a different id 
                as the logged-in user"""
        ) {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val functionalRoles = listOf("fakeFunctionalRole1", "fakeFunctionalRole2")
            val loggedInUser = createLoggedInUser()
            val entityTypeId = "fakeZaaktypeOmschrijving1"
            val pabcRoleNames = listOf("applicationRoleA", "applicationRoleB")
            val accessToken = AccessToken(
                JwtClaims.parse(
                    """
                    {
                        "sub": "fakeKeycloakUserId",
                        "name": "fakeFullName",
                        "given_name": "fakeGivenName",
                        "family_name": "fakeFamilyName",
                        "preferred_username": "fakeUserName",
                        "realm_access": {
                            "roles": [ "${functionalRoles.joinToString(separator = "\", \"")}" ]
                        }
                    }                    
                    """.trimMargin(),
                    null
                )
            )
            val capturedLoggedInUser = slot<LoggedInUser>()
            val oidcSecurityContext = OidcSecurityContext("fakeTokenString", accessToken, null, null)
            val oidcPrincipal = OidcPrincipal("aDifferentUsername", oidcSecurityContext)
            every { httpServletRequest.userPrincipal } returns oidcPrincipal
            every { httpServletRequest.getSession(true) } returns httpSession andThen newHttpSession
            every { httpSession.getAttribute("logged-in-user") } returns loggedInUser
            every { httpSession.invalidate() } just runs
            every { filterChain.doFilter(any(), any()) } answers {
                filterChainLogger.info(FakeGroupLookup(groupId = "fakeGroupIdDuringFilterChain"))
            }
            every {
                pabcClientService.getApplicationRoles(functionalRoles)
            } returns GetApplicationRolesResponse().apply {
                results = listOf(
                    createApplicationRolesResponseModel(
                        entityTypeId = entityTypeId,
                        roleNames = pabcRoleNames
                    )
                )
            }
            every { newHttpSession.setAttribute("logged-in-user", capture(capturedLoggedInUser)) } just runs

            `when`("doFilter is called") {
                lateinit var filterChainRecords: List<CapturedLogRecord>
                val records = LogCapture(UserPrincipalFilter::class).use { logCapture ->
                    filterChainRecords = LogCapture(UserPrincipalFilterTest::class).use { filterChainLogCapture ->
                        userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)
                        filterChainLogger.info(FakeGroupLookup(groupId = "fakeGroupIdAfterRequest"))
                        filterChainLogCapture.records
                    }
                    logCapture.records
                }

                then("the existing HTTP session is invalidated and the user is added to a new HTTP session") {
                    verify(exactly = 1) {
                        filterChain.doFilter(httpServletRequest, servletResponse)
                        httpSession.invalidate()
                        newHttpSession.setAttribute("logged-in-user", any())
                        pabcClientService.getApplicationRoles(functionalRoles)
                    }
                    with(capturedLoggedInUser.captured) {
                        this.roles shouldContainAll functionalRoles
                        this.applicationRolesPerZaaktype[entityTypeId]?.shouldContainAll(pabcRoleNames)
                    }
                }

                then(
                    "a record of the filter chain has the Keycloak user ID from the token subject as employee and a new " +
                        "request ID, which the login record also has, and a record after the request has neither"
                ) {
                    val (recordDuringFilterChain, recordAfterRequest) = filterChainRecords
                    recordDuringFilterChain.fields["employee"] shouldBe "fakeKeycloakUserId"
                    recordDuringFilterChain.fields["requestId"].toString() shouldMatch UUID_PATTERN
                    records.single().fields["requestId"] shouldBe recordDuringFilterChain.fields["requestId"]
                    recordAfterRequest.fields.keys shouldNotContain "employee"
                    recordAfterRequest.fields.keys shouldNotContain "requestId"
                }

                then(
                    "one record is logged with the Keycloak user ID of the request and the previous employee, " +
                        "without the usernames"
                ) {
                    with(records.single()) {
                        message shouldBe "User logged in"
                        fields["employee"] shouldBe "fakeKeycloakUserId"
                        fields["previousSessionEmployee"] shouldBe UNKNOWN_EMPLOYEE
                        fields["roles"] shouldBe listOf("fakeFunctionalRole1", "fakeFunctionalRole2")
                        containsAnywhere("fakeUserName") shouldBe false
                        containsAnywhere(loggedInUser.username) shouldBe false
                    }
                }
            }
        }
        given(
            """
            No logged-in user is present in the HTTP session and an OIDC security context is present with a token that 
            contains user information and PABC authorisation mappings exist for the user's functional role. 
        """
        ) {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val userName = "fakeUserName"
            val givenName = "fakeGivenName"
            val familyName = "fakeFamilyName"
            val fullName = "fakeFullName"
            val email = "fake@example.com"
            val groups = listOf("fakeGroup1")
            val functionalRoles = listOf("fakeFunctionalRole")
            val zaaktypeId = "fakeZaaktypeId1"
            val pabcRoleNames = listOf("testApplicationRole1")
            val accessToken = AccessToken(
                JwtClaims.parse(
                    """
                    {
                        "name": "$fullName",
                        "given_name": "$givenName",
                        "family_name": "$familyName",
                        "preferred_username": "$userName",
                        "realm_access": {
                            "roles": [ "${functionalRoles.joinToString(separator = "\", \"")}" ]
                        },
                        "email": "$email",
                        "group_membership": [ "${groups.joinToString(separator = "\", \"")}" ]
                    }                    
                    """.trimMargin(),
                    null
                )
            )
            val refreshableOidcSecurityContext = RefreshableOidcSecurityContext(
                null,
                null,
                "fakeTokenString",
                accessToken,
                "fakeIdTokenString",
                null,
                "test-refresh-token"
            )
            val oidcPrincipal = OidcPrincipal("fakeUsername", refreshableOidcSecurityContext)
            val loggedInUserSlot = slot<LoggedInUser>()
            every { httpServletRequest.getSession(true) } returns httpSession
            every { httpSession.getAttribute("logged-in-user") } returns null
            every { httpSession.setAttribute(any(), any()) } just runs
            every { filterChain.doFilter(any(), any()) } just runs
            every {
                pabcClientService.getApplicationRoles(any())
            } returns GetApplicationRolesResponse().apply {
                results = listOf(
                    createApplicationRolesResponseModel(
                        entityTypeId = zaaktypeId,
                        roleNames = pabcRoleNames
                    )
                )
            }
            every { httpServletRequest.userPrincipal } returns oidcPrincipal

            `when`("doFilter is called") {
                userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                then("the user is created from OIDC and stored on the session") {
                    verify(exactly = 1) {
                        httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot))
                        filterChain.doFilter(httpServletRequest, servletResponse)
                    }
                    with(loggedInUserSlot.captured) {
                        this.username shouldBe userName
                        this.firstName shouldBe givenName
                        this.lastName shouldBe familyName
                        this.getFullName() shouldBe fullName
                        this.email shouldBe email
                        this.roles shouldContainAll functionalRoles
                        this.groupIds shouldContainAll groups
                        this.applicationRolesPerZaaktype[zaaktypeId]?.shouldContainAll(pabcRoleNames)
                    }
                }
            }
        }

        given(
            """
                User details in the OIDC token in the security context and
                PABC authorisation mappings for an application role without an entity type exists for the functional role of this user
                """
        ) {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val loggedInUserSlot = slot<LoggedInUser>()
            val accessToken = AccessToken(
                JwtClaims.parse(
                    """
                    {
                        "preferred_username": "fakeUserName",
                        "realm_access": {
                            "roles": [ "fakeFunctionalRole" ]
                        }
                    }                    
                    """.trimMargin(),
                    null
                )
            )
            val oidcSecurityContext = OidcSecurityContext("fakeTokenString", accessToken, null, null)
            val oidcPrincipal = OidcPrincipal("fakeUsername", oidcSecurityContext)
            every { httpSession.getAttribute("logged-in-user") } returns null
            every { httpServletRequest.userPrincipal } returns oidcPrincipal
            every { httpServletRequest.getSession(true) } returns httpSession
            every { httpSession.setAttribute(any(), any()) } just runs
            every { filterChain.doFilter(any(), any()) } just runs
            every { pabcClientService.getApplicationRoles(any()) } returns GetApplicationRolesResponse().apply {
                results = listOf(
                    createApplicationRolesResponseModel(
                        entityTypeId = null,
                        roleNames = listOf("fakeApplicationRole")
                    )
                )
            }
            every { policyService.readLeesrollen() } returns leesrollen

            `when`("doFilter is called") {
                userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                then("the logged-in user is added to the HTTP session") {
                    verify { httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot)) }
                }

                and("applicationRolesPerZaaktype is empty because the mapping has no entity type") {
                    loggedInUserSlot.captured.applicationRolesPerZaaktype shouldBe emptyMap()
                }

                and("the overall roles contain the application roles without an entity type") {
                    loggedInUserSlot.captured.overallRoles shouldContainAll setOf("fakeApplicationRole")
                }
            }
        }

        given(
            """
            User details in the OIDC token in the security context and
            PABC authorisation mappings contain both entity-type-specific roles and overall roles (without entity type)
            """
        ) {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val loggedInUserSlot = slot<LoggedInUser>()
            val zaaktypeId = "fakeZaaktypeId"
            val entityTypeRoleNames = listOf("fakeEntityTypeRole1", "fakeEntityTypeRole2")
            val overallRoleNames = listOf("fakeOverallRole1", "fakeOverallRole2")
            val accessToken = AccessToken(
                JwtClaims.parse(
                    """
                    {
                        "preferred_username": "fakeUserName",
                        "realm_access": {
                            "roles": [ "fakeFunctionalRole" ]
                        }
                    }
                    """.trimMargin(),
                    null
                )
            )
            val oidcSecurityContext = OidcSecurityContext("fakeTokenString", accessToken, null, null)
            val oidcPrincipal = OidcPrincipal("fakeUsername", oidcSecurityContext)
            every { httpSession.getAttribute("logged-in-user") } returns null
            every { httpServletRequest.userPrincipal } returns oidcPrincipal
            every { httpServletRequest.getSession(true) } returns httpSession
            every { httpSession.setAttribute(any(), any()) } just runs
            every { filterChain.doFilter(any(), any()) } just runs
            every { pabcClientService.getApplicationRoles(any()) } returns GetApplicationRolesResponse().apply {
                results = listOf(
                    createApplicationRolesResponseModel(
                        entityTypeId = zaaktypeId,
                        entityTypeType = ENTITY_TYPE_ZAAKTYPE,
                        roleNames = entityTypeRoleNames
                    ),
                    createApplicationRolesResponseModel(
                        entityTypeId = null,
                        roleNames = overallRoleNames
                    )
                )
            }
            every { policyService.readLeesrollen() } returns leesrollen

            `when`("doFilter is called") {
                userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                then("the entity-type-specific roles are stored in applicationRolesPerZaaktype on the logged-in user") {
                    verify { httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot)) }
                    loggedInUserSlot.captured.applicationRolesPerZaaktype[zaaktypeId]
                        ?.shouldContainAll(entityTypeRoleNames)
                }

                and("the overall roles contain only the roles without an entity type") {
                    with(loggedInUserSlot.captured) {
                        overallRoles shouldContainAll overallRoleNames
                        overallRoles.none { it in entityTypeRoleNames } shouldBe true
                    }
                }
            }
        }

        given(
            """
            User details in the OIDC token in the security context and
            PABC authorisation mappings contain an overall role of 'systeemrol_behandelaar_alle_zaaktypen'
            for a regular user's functional role
            """
        ) {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val loggedInUserSlot = slot<LoggedInUser>()
            val accessToken = AccessToken(
                JwtClaims.parse(
                    """
                    {
                        "preferred_username": "fakeUserName",
                        "realm_access": {
                            "roles": [ "fakeFunctionalRole" ]
                        }
                    }
                    """.trimMargin(),
                    null
                )
            )
            val oidcSecurityContext = OidcSecurityContext("fakeTokenString", accessToken, null, null)
            val oidcPrincipal = OidcPrincipal("fakeUsername", oidcSecurityContext)
            every { httpSession.getAttribute("logged-in-user") } returns null
            every { httpServletRequest.userPrincipal } returns oidcPrincipal
            every { httpServletRequest.getSession(true) } returns httpSession
            every { httpSession.setAttribute(any(), any()) } just runs
            every { filterChain.doFilter(any(), any()) } just runs
            every { pabcClientService.getApplicationRoles(any()) } returns GetApplicationRolesResponse().apply {
                results = listOf(
                    createApplicationRolesResponseModel(
                        entityTypeId = null,
                        roleNames = listOf(ROLE_NAME_SYSTEEMROL_BEHANDELAAR_ALLE_ZAAKTYPEN, "fakeOverallRole")
                    )
                )
            }
            every { policyService.readLeesrollen() } returns leesrollen

            `when`("doFilter is called") {
                userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                then("the systeemrol behandelaar alle zaaktypen role is not added to the overall roles") {
                    verify { httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot)) }
                    with(loggedInUserSlot.captured) {
                        overallRoles shouldContainAll setOf("fakeOverallRole")
                        overallRoles shouldNotContain ROLE_NAME_SYSTEEMROL_BEHANDELAAR_ALLE_ZAAKTYPEN
                    }
                }
            }
        }

        given(
            """
            User details in the OIDC token and PABC authorisation mappings contain
            a GEMEENTE entity type with BRP zoeken application role
            """
        ) {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val loggedInUserSlot = slot<LoggedInUser>()
            val gemeenteCode = "0344"
            val accessToken = AccessToken(
                JwtClaims.parse(
                    """
                    {
                        "preferred_username": "fakeUserName",
                        "realm_access": {
                            "roles": [ "fakeFunctionalRole" ]
                        }
                    }
                    """.trimMargin(),
                    null
                )
            )
            val oidcSecurityContext = OidcSecurityContext("fakeTokenString", accessToken, null, null)
            val oidcPrincipal = OidcPrincipal("fakeUsername", oidcSecurityContext)
            every { httpSession.getAttribute("logged-in-user") } returns null
            every { httpServletRequest.userPrincipal } returns oidcPrincipal
            every { httpServletRequest.getSession(true) } returns httpSession
            every { httpSession.setAttribute(any(), any()) } just runs
            every { filterChain.doFilter(any(), any()) } just runs
            every { pabcClientService.getApplicationRoles(any()) } returns GetApplicationRolesResponse().apply {
                results = listOf(
                    createApplicationRolesResponseModel(
                        entityTypeId = gemeenteCode,
                        entityTypeType = ENTITY_TYPE_GEMEENTE,
                        roleNames = listOf(ROLE_NAME_BRP_ZOEKEN),
                        applicationName = APPLICATION_NAME_ZAC
                    )
                )
            }

            `when`("doFilter is called") {
                userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                then("the logged-in user should have the BRP gemeente in brpGemeenten") {
                    verify { httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot)) }
                    with(loggedInUserSlot.captured) {
                        brpGemeenten.size shouldBe 1
                        brpGemeenten[gemeenteCode] shouldBe gemeenteCode
                    }
                }
            }
        }

        given(
            """
            User details in the OIDC token and PABC authorisation mappings contain
            a GEMEENTE entity type but without the BRP zoeken application role
            """
        ) {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val loggedInUserSlot = slot<LoggedInUser>()
            val gemeenteCode = "0344"
            val accessToken = AccessToken(
                JwtClaims.parse(
                    """
                    {
                        "preferred_username": "fakeUserName",
                        "realm_access": {
                            "roles": [ "fakeFunctionalRole" ]
                        }
                    }
                    """.trimMargin(),
                    null
                )
            )
            val oidcSecurityContext = OidcSecurityContext("fakeTokenString", accessToken, null, null)
            val oidcPrincipal = OidcPrincipal("fakeUsername", oidcSecurityContext)
            every { httpSession.getAttribute("logged-in-user") } returns null
            every { httpServletRequest.userPrincipal } returns oidcPrincipal
            every { httpServletRequest.getSession(true) } returns httpSession
            every { httpSession.setAttribute(any(), any()) } just runs
            every { filterChain.doFilter(any(), any()) } just runs
            every { pabcClientService.getApplicationRoles(any()) } returns GetApplicationRolesResponse().apply {
                results = listOf(
                    createApplicationRolesResponseModel(
                        entityTypeId = gemeenteCode,
                        entityTypeType = ENTITY_TYPE_GEMEENTE,
                        roleNames = listOf("some_other_role"),
                        applicationName = APPLICATION_NAME_ZAC
                    )
                )
            }

            `when`("doFilter is called") {
                userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                then("the logged-in user should have an empty brpGemeenten map") {
                    verify { httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot)) }
                    with(loggedInUserSlot.captured) {
                        brpGemeenten shouldBe emptyMap()
                    }
                }
            }
        }
    }
    context("Determining whether the logged-in user holds a read application role") {
        val userPrincipalFilter = UserPrincipalFilter(
            pabcClientService = pabcClientService,
            policyService = policyService,
            versionNumber = Optional.of("fakeVersionNumber")
        )

        given("PABC returns only the brp_zoeken role, for a zaaktype and as overall role") {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val loggedInUserSlot = slot<LoggedInUser>()
            stubRequestWithoutLoggedInUser(listOf("fakeFunctionalRole"))
            every { pabcClientService.getApplicationRoles(any()) } returns GetApplicationRolesResponse().apply {
                results = listOf(
                    createApplicationRolesResponseModel(
                        entityTypeId = "fakeZaaktype1",
                        entityTypeType = ENTITY_TYPE_ZAAKTYPE,
                        roleNames = listOf(ROLE_NAME_BRP_ZOEKEN)
                    ),
                    createApplicationRolesResponseModel(
                        entityTypeId = null,
                        roleNames = listOf(ROLE_NAME_BRP_ZOEKEN)
                    )
                )
            }
            every { policyService.readLeesrollen() } returns leesrollen

            `when`("doFilter is called") {
                userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                then("the logged-in user does not hold a read application role") {
                    verify { httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot)) }
                    loggedInUserSlot.captured.hasReadApplicationRole shouldBe false
                }
            }
        }

        given("PABC returns the brp_zoeken role for one zaaktype and the raadpleger role for another") {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val loggedInUserSlot = slot<LoggedInUser>()
            stubRequestWithoutLoggedInUser(listOf("fakeFunctionalRole"))
            every { pabcClientService.getApplicationRoles(any()) } returns GetApplicationRolesResponse().apply {
                results = listOf(
                    createApplicationRolesResponseModel(
                        entityTypeId = "fakeZaaktype1",
                        entityTypeType = ENTITY_TYPE_ZAAKTYPE,
                        roleNames = listOf(ROLE_NAME_BRP_ZOEKEN)
                    ),
                    createApplicationRolesResponseModel(
                        entityTypeId = "fakeZaaktype2",
                        entityTypeType = ENTITY_TYPE_ZAAKTYPE,
                        roleNames = listOf("raadpleger")
                    )
                )
            }
            every { policyService.readLeesrollen() } returns leesrollen

            `when`("doFilter is called") {
                userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                then("the logged-in user holds a read application role") {
                    verify { httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot)) }
                    loggedInUserSlot.captured.hasReadApplicationRole shouldBe true
                }
            }
        }

        leesrollen.forEach { leesrol ->
            given("PABC returns only the '$leesrol' role for a zaaktype") {
                every { httpServletRequest.requestURI } returns "/index.html"
                every { httpServletRequest.contextPath } returns ""
                val loggedInUserSlot = slot<LoggedInUser>()
                stubRequestWithoutLoggedInUser(listOf("fakeFunctionalRole"))
                every { pabcClientService.getApplicationRoles(any()) } returns GetApplicationRolesResponse().apply {
                    results = listOf(
                        createApplicationRolesResponseModel(
                            entityTypeId = "fakeZaaktype1",
                            entityTypeType = ENTITY_TYPE_ZAAKTYPE,
                            roleNames = listOf(leesrol)
                        )
                    )
                }
                every { policyService.readLeesrollen() } returns leesrollen

                `when`("doFilter is called") {
                    userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                    then("the logged-in user holds a read application role") {
                        verify { httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot)) }
                        loggedInUserSlot.captured.hasReadApplicationRole shouldBe true
                    }
                }
            }
        }

        given("PABC returns only the behandelaar role as overall role") {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val loggedInUserSlot = slot<LoggedInUser>()
            stubRequestWithoutLoggedInUser(listOf("fakeFunctionalRole"))
            every { pabcClientService.getApplicationRoles(any()) } returns GetApplicationRolesResponse().apply {
                results = listOf(
                    createApplicationRolesResponseModel(
                        entityTypeId = null,
                        roleNames = listOf("behandelaar")
                    )
                )
            }
            every { policyService.readLeesrollen() } returns leesrollen

            `when`("doFilter is called") {
                userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                then("the logged-in user holds a read application role") {
                    verify { httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot)) }
                    loggedInUserSlot.captured.hasReadApplicationRole shouldBe true
                }
            }
        }

        given(
            "PABC is misconfigured to return only the systeemrol for all zaaktypen, for a zaaktype and as overall role"
        ) {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val loggedInUserSlot = slot<LoggedInUser>()
            stubRequestWithoutLoggedInUser(listOf("fakeFunctionalRole"))
            every { pabcClientService.getApplicationRoles(any()) } returns GetApplicationRolesResponse().apply {
                results = listOf(
                    createApplicationRolesResponseModel(
                        entityTypeId = "fakeZaaktype1",
                        entityTypeType = ENTITY_TYPE_ZAAKTYPE,
                        roleNames = listOf(ROLE_NAME_SYSTEEMROL_BEHANDELAAR_ALLE_ZAAKTYPEN)
                    ),
                    createApplicationRolesResponseModel(
                        entityTypeId = null,
                        roleNames = listOf(ROLE_NAME_SYSTEEMROL_BEHANDELAAR_ALLE_ZAAKTYPEN)
                    )
                )
            }
            every { policyService.readLeesrollen() } returns leesrollen

            `when`("doFilter is called") {
                userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                then("the logged-in user does not hold a read application role, because the systeemrol is not one") {
                    verify { httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot)) }
                    loggedInUserSlot.captured.hasReadApplicationRole shouldBe false
                }
            }
        }

        given("A token without any functional role") {
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            val loggedInUserSlot = slot<LoggedInUser>()
            stubRequestWithoutLoggedInUser(emptyList())

            `when`("doFilter is called") {
                userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)

                then("the logged-in user does not hold a read application role, without asking PABC or OPA") {
                    verify { httpSession.setAttribute("logged-in-user", capture(loggedInUserSlot)) }
                    loggedInUserSlot.captured.hasReadApplicationRole shouldBe false
                    verify(exactly = 0) {
                        pabcClientService.getApplicationRoles(any())
                        policyService.readLeesrollen()
                    }
                }
            }
        }
    }

    context("A REST request") {
        val userPrincipalFilter = UserPrincipalFilter(
            pabcClientService = pabcClientService,
            policyService = policyService,
            versionNumber = Optional.of("fakeVersionNumber")
        )

        given("a REST request of a logged-in user that the filter chain answers with status 200") {
            val loggedInUser = createLoggedInUser(username = "fakeId")
            every { httpServletRequest.requestURI } returns "/rest/zaken/zaak/fakeZaakUuid"
            every { httpServletRequest.contextPath } returns ""
            every { httpServletRequest.method } returns "GET"
            every { httpServletRequest.userPrincipal } returns OidcPrincipal("fakeId", OidcSecurityContext())
            every { httpServletRequest.getSession(true) } returns httpSession
            every { httpSession.getAttribute("logged-in-user") } returns loggedInUser
            every { filterChain.doFilter(any(), any()) } just runs
            every { servletResponse.status } returns 200

            `when`("doFilter is called") {
                val records = LogCapture(UnitOfWork::class).use { logCapture ->
                    userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)
                    logCapture.records
                }

                then("one record of the completed unit of work is written, with the request and its outcome") {
                    with(records.single()) {
                        level shouldBe Level.INFO
                        fields["event"] shouldBe "UnitOfWorkCompleted"
                        fields["unitOfWorkType"] shouldBe "REST_REQUEST"
                        fields["httpMethod"] shouldBe "GET"
                        fields["httpStatus"] shouldBe 200
                        fields["outcome"] shouldBe "SUCCESS"
                        fields["zacVersion"] shouldBe "fakeVersionNumber"
                        fields["requestId"].toString() shouldMatch UUID_PATTERN
                    }
                }
            }
        }

        given("the first REST request of a user, without a logged-in user in the HTTP session") {
            every { httpServletRequest.requestURI } returns "/rest/zaken/zaak/fakeZaakUuid"
            every { httpServletRequest.contextPath } returns ""
            every { httpServletRequest.method } returns "GET"
            every { servletResponse.status } returns 200
            stubRequestWithoutLoggedInUser(listOf("fakeFunctionalRole"))
            every { pabcClientService.getApplicationRoles(any()) } returns GetApplicationRolesResponse()

            `when`("doFilter is called") {
                lateinit var loginRecords: List<CapturedLogRecord>
                val unitOfWorkRecords = LogCapture(UnitOfWork::class).use { unitOfWorkLogCapture ->
                    loginRecords = LogCapture(UserPrincipalFilter::class).use { loginLogCapture ->
                        userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)
                        loginLogCapture.records
                    }
                    unitOfWorkLogCapture.records
                }

                then(
                    "the login writes a record of its own, so that a search on logins finds it, and the record of " +
                        "the unit of work of the request does not have it"
                ) {
                    loginRecords.single().fields["event"] shouldBe "UserLoggedIn"
                    with(unitOfWorkRecords.single()) {
                        fields["event"] shouldBe "UnitOfWorkCompleted"
                        fields["events"] shouldBe emptyList<String>()
                    }
                }
            }
        }

        given("a REST request that the filter chain answers with status 404") {
            val loggedInUser = createLoggedInUser(username = "fakeId")
            every { httpServletRequest.requestURI } returns "/rest/zaken/zaak/fakeZaakUuid"
            every { httpServletRequest.contextPath } returns ""
            every { httpServletRequest.method } returns "GET"
            every { httpServletRequest.userPrincipal } returns OidcPrincipal("fakeId", OidcSecurityContext())
            every { httpServletRequest.getSession(true) } returns httpSession
            every { httpSession.getAttribute("logged-in-user") } returns loggedInUser
            every { filterChain.doFilter(any(), any()) } just runs
            every { servletResponse.status } returns 404

            `when`("doFilter is called") {
                val records = LogCapture(UnitOfWork::class).use { logCapture ->
                    userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)
                    logCapture.records
                }

                then("the unit of work is logged at INFO with outcome FAILURE") {
                    with(records.single()) {
                        level shouldBe Level.INFO
                        fields["outcome"] shouldBe "FAILURE"
                        fields["httpStatus"] shouldBe 404
                    }
                }
            }
        }

        given("a request for a static file") {
            val loggedInUser = createLoggedInUser(username = "fakeId")
            every { httpServletRequest.requestURI } returns "/index.html"
            every { httpServletRequest.contextPath } returns ""
            every { httpServletRequest.userPrincipal } returns OidcPrincipal("fakeId", OidcSecurityContext())
            every { httpServletRequest.getSession(true) } returns httpSession
            every { httpSession.getAttribute("logged-in-user") } returns loggedInUser
            every { filterChain.doFilter(any(), any()) } just runs

            `when`("doFilter is called") {
                val records = LogCapture(UnitOfWork::class).use { logCapture ->
                    userPrincipalFilter.doFilter(httpServletRequest, servletResponse, filterChain)
                    logCapture.records
                }

                then("no unit of work is logged, because only a REST request is one") {
                    records.shouldBeEmpty()
                }
            }
        }
    }
})
