/*
 * SPDX-FileCopyrightText: 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.kotest.assertions.json.shouldEqualJson
import io.kotest.assertions.json.shouldEqualSpecifiedJson
import io.kotest.assertions.json.shouldEqualSpecifiedJsonIgnoringOrder
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.encodeUrlPathSegment
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.BEHANDELAAR_1_EN_BRP_ZOEKER_2
import nl.info.zac.itest.config.BEHANDELAAR_2
import nl.info.zac.itest.config.BEHANDELAAR_BPMN_WAARSCHUWING_1
import nl.info.zac.itest.config.BEHANDELAAR_INACTIVE_GROUP_1
import nl.info.zac.itest.config.BEHANDELAAR_LONG_NAME_TEST
import nl.info.zac.itest.config.BEHEERDER_1
import nl.info.zac.itest.config.COORDINATOR_1
import nl.info.zac.itest.config.COORDINATOR_2
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_LONG_NAME_TEST
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_2
import nl.info.zac.itest.config.GROUP_BEHEERDERS_ELK_DOMEIN
import nl.info.zac.itest.config.GROUP_BRP_ZOEKERS_TEST_2
import nl.info.zac.itest.config.GROUP_COORDINATORS_TEST_1
import nl.info.zac.itest.config.GROUP_COORDINATORS_TEST_2
import nl.info.zac.itest.config.GROUP_INACTIVE_TEST_1
import nl.info.zac.itest.config.GROUP_RAADPLEGERS_TEST_1
import nl.info.zac.itest.config.GROUP_RAADPLEGERS_TEST_2
import nl.info.zac.itest.config.GROUP_RECORDMANAGERS_TEST_1
import nl.info.zac.itest.config.GROUP_RECORDMANAGERS_TEST_2
import nl.info.zac.itest.config.GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_1_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.PABC_ADMIN
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.config.RAADPLEGER_2
import nl.info.zac.itest.config.RAADPLEGER_EN_BEHANDELAAR_1
import nl.info.zac.itest.config.RECORDMANAGER_1
import nl.info.zac.itest.config.RECORDMANAGER_2
import nl.info.zac.itest.config.USER_WITHOUT_ANY_ROLE
import nl.info.zac.itest.config.USER_WITHOUT_READ_ROLE
import nl.info.zac.itest.config.ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_OK

val TEST_GROUPS_ACTIVE =
    """
            [                
                {
                    "id": "${GROUP_RAADPLEGERS_TEST_1.name}",
                    "naam": "${GROUP_RAADPLEGERS_TEST_1.description}",
                    "isActive": true
                },
                {
                    "id": "${GROUP_RAADPLEGERS_TEST_2.name}",
                    "naam": "${GROUP_RAADPLEGERS_TEST_2.description}",
                    "isActive": true
                },
                {
                    "id": "${GROUP_BEHANDELAARS_TEST_1.name}",
                    "naam": "${GROUP_BEHANDELAARS_TEST_1.description}",
                    "isActive": true
                },
                {
                    "id": "${GROUP_BEHANDELAARS_TEST_2.name}",
                    "naam": "${GROUP_BEHANDELAARS_TEST_2.description}",
                    "isActive": true
                },
                {
                    "id": "${GROUP_COORDINATORS_TEST_1.name}",
                    "naam": "${GROUP_COORDINATORS_TEST_1.description}",
                    "isActive": true
                },
                {
                    "id": "${GROUP_COORDINATORS_TEST_2.name}",
                    "naam": "${GROUP_COORDINATORS_TEST_2.description}",
                    "isActive": true
                },
                {
                    "id": "${GROUP_RECORDMANAGERS_TEST_1.name}",
                    "naam": "${GROUP_RECORDMANAGERS_TEST_1.description}",
                    "isActive": true
                },
                {
                    "id": "${GROUP_RECORDMANAGERS_TEST_2.name}",
                    "naam": "${GROUP_RECORDMANAGERS_TEST_2.description}",
                    "isActive": true
                },
                {
                    "id": "${GROUP_BEHEERDERS_ELK_DOMEIN.name}",
                    "naam": "${GROUP_BEHEERDERS_ELK_DOMEIN.description}",
                    "isActive": true
                },
                {
                    "id": "${GROUP_BEHANDELAARS_LONG_NAME_TEST.name}",
                    "naam": "${GROUP_BEHANDELAARS_LONG_NAME_TEST.description}",
                    "isActive": true
                },
                {
                    "id": "${GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1.name}",
                    "naam": "${GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1.description}",
                    "isActive": true
                },
                {
                    "id": "${GROUP_BRP_ZOEKERS_TEST_2.name}",
                    "naam": "${GROUP_BRP_ZOEKERS_TEST_2.description}",
                    "isActive": true
                }
            ]
        """

class IdentityRestServiceTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()

    context("Getting all available groups") {
        given("The ZAC Keycloak realm contains several groups and a logged-in beheerder") {
            `when`("the 'list groups' endpoint is called") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/identity/groups",
                    testUser = BEHEERDER_1
                )
                then("only active groups are returned and the inactive group is absent") {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualSpecifiedJsonIgnoringOrder TEST_GROUPS_ACTIVE.trimIndent()
                    response.bodyAsString shouldNotContain GROUP_INACTIVE_TEST_1.name
                }
            }
        }
    }

    context("Getting authorised behandelaar groups for a zaaktype") {
        given(
            """
            Authorised groups for the application role 'behandelaar' and the given zaaktype,
            using the groups' functional roles and the available PABC mappings (with no implicit role
            hierarchy: a group is only returned if its functional role is itself mapped to the
            'behandelaar' application role, not because it is mapped to 'coordinator', 'recordmanager'
            or 'beheerder'), and a logged-in beheerder
        """
        ) {
            `when`(
                "the 'list behandelaar groups for a zaaktype' endpoint is called for this zaaktype"
            ) {
                val response = itestHttpClient.performGetRequest(
                    url =
                    "$ZAC_API_URI/identity/zaaktype/${ZAAKTYPE_CMMN_TEST_2_DESCRIPTION.encodeUrlPathSegment()}/behandelaar-groups",
                    testUser = BEHEERDER_1
                )
                then(
                    """
                only the groups explicitly authorised for the application role 'behandelaar' and
                zaaktype test 2 (via the PABC mappings and the group's functional roles) are returned,
                and groups only authorised for 'coordinator', 'recordmanager' or 'beheerder' are absent
                """
                ) {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualSpecifiedJson """
                            [
                                {
                                    "id": "${GROUP_BEHANDELAARS_TEST_1.name}",
                                    "naam": "${GROUP_BEHANDELAARS_TEST_1.description}",
                                    "isActive": true
                                },
                                {
                                    "isActive": true,
                                    "id": "${GROUP_BEHANDELAARS_LONG_NAME_TEST.name}",
                                    "naam": "${GROUP_BEHANDELAARS_LONG_NAME_TEST.description}"
                                },
                                {
                                    "isActive": true,
                                    "id": "${GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1.name}",
                                    "naam": "${GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1.description}"
                                }
                            ]
                    """.trimIndent()
                    response.bodyAsString shouldNotContain GROUP_COORDINATORS_TEST_1.name
                    response.bodyAsString shouldNotContain GROUP_RECORDMANAGERS_TEST_1.name
                    response.bodyAsString shouldNotContain GROUP_BEHEERDERS_ELK_DOMEIN.name
                }
            }
        }
    }

    context("Getting all available users") {
        given("Keycloak contains all provisioned test users, and a logged-in beheerder") {
            `when`("the 'list users' endpoint is called") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/identity/users",
                    testUser = BEHEERDER_1
                )
                then("All available users in the Keycloak ZAC realm are returned") {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualSpecifiedJsonIgnoringOrder """
                            [                               
                                {
                                    "username": "${RAADPLEGER_1.username}",
                                    "naam": "${RAADPLEGER_1.displayName}"
                                },
                                {
                                    "username": "${RAADPLEGER_2.username}",
                                    "naam": "${RAADPLEGER_2.displayName}"
                                },
                                {
                                    "username": "${BEHANDELAAR_1.username}",
                                    "naam": "${BEHANDELAAR_1.displayName}"
                                },
                                {
                                    "username": "${BEHANDELAAR_2.username}",
                                    "naam": "${BEHANDELAAR_2.displayName}"
                                },
                                {
                                    "username": "${COORDINATOR_1.username}",
                                    "naam": "${COORDINATOR_1.displayName}"
                                },
                                {
                                    "username": "${COORDINATOR_2.username}",
                                    "naam": "${COORDINATOR_2.displayName}"
                                },
                                {
                                    "username": "${RECORDMANAGER_1.username}",
                                    "naam": "${RECORDMANAGER_1.displayName}"
                                },
                                {
                                    "username": "${RECORDMANAGER_2.username}",
                                    "naam": "${RECORDMANAGER_2.displayName}"
                                },
                                {
                                    "username": "${BEHEERDER_1.username}",
                                    "naam": "${BEHEERDER_1.displayName}"
                                },
                                {
                                    "username": "${RAADPLEGER_EN_BEHANDELAAR_1.username}",
                                    "naam": "${RAADPLEGER_EN_BEHANDELAAR_1.displayName}"
                                },                              
                                {
                                    "username": "${USER_WITHOUT_ANY_ROLE.username}",
                                    "naam": "${USER_WITHOUT_ANY_ROLE.displayName}"
                                },
                                {
                                   "username": "${PABC_ADMIN.username}",
                                    "naam": "${PABC_ADMIN.displayName}"
                                },
                                {
                                    "username": "${BEHANDELAAR_INACTIVE_GROUP_1.username}",
                                    "naam": "${BEHANDELAAR_INACTIVE_GROUP_1.displayName}"
                                },
                                {
                                    "username": "${BEHANDELAAR_LONG_NAME_TEST.username}",
                                    "naam": "${BEHANDELAAR_LONG_NAME_TEST.displayName}"
                                },
                                {
                                    "username": "${ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.username}",
                                    "naam": "${ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.displayName}"
                                },
                                {
                                    "username": "${BEHANDELAAR_1_EN_BRP_ZOEKER_2.username}",
                                    "naam": "${BEHANDELAAR_1_EN_BRP_ZOEKER_2.displayName}"
                                },
                                {
                                    "username": "${USER_WITHOUT_READ_ROLE.username}",
                                    "naam": "${USER_WITHOUT_READ_ROLE.displayName}"
                                },
                                {
                                    "username": "${BEHANDELAAR_BPMN_WAARSCHUWING_1.username}",
                                    "naam": "${BEHANDELAAR_BPMN_WAARSCHUWING_1.displayName}"
                                }
                            ]
                    """.trimIndent()
                }
            }
        }
    }

    context("Getting users in a group") {
        given(
            "Keycloak contains a test group with members, and a logged-in beheerder"
        ) {
            `when`("the 'list users in group' endpoint is called for the group") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/identity/groups/${GROUP_BEHANDELAARS_TEST_1.name}/users",
                    testUser = BEHEERDER_1
                )
                then("the group members are returned") {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualSpecifiedJsonIgnoringOrder """
                        [
                            {
                                "username": "${BEHANDELAAR_1.username}",
                                "naam": "${BEHANDELAAR_1.displayName}"
                            },
                            {
                                "username": "${BEHANDELAAR_1_EN_BRP_ZOEKER_2.username}",
                                "naam": "${BEHANDELAAR_1_EN_BRP_ZOEKER_2.displayName}"
                            },
                            {
                                "username": "${BEHANDELAAR_BPMN_WAARSCHUWING_1.username}",
                                "naam": "${BEHANDELAAR_BPMN_WAARSCHUWING_1.displayName}"
                            }
                        ]
                    """.trimIndent()
                }
            }
        }
    }

    context("Getting users in an inactive group") {
        given(
            "Keycloak contains an inactive group '${GROUP_INACTIVE_TEST_1.name}' with one member, and a logged-in beheerder"
        ) {
            `when`("the 'list users in group' endpoint is called for the inactive group") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/identity/groups/${GROUP_INACTIVE_TEST_1.name}/users",
                    testUser = BEHEERDER_1
                )
                then("the member of the inactive group is returned") {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualJson """
                        [
                            {
                                "username": "${BEHANDELAAR_INACTIVE_GROUP_1.username}",
                                "naam": "${BEHANDELAAR_INACTIVE_GROUP_1.displayName}"
                            }
                        ]
                    """.trimIndent()
                }
            }
        }
    }

    context("Getting authorised behandelaar groups for multiple zaaktypes") {
        given(
            """
            Authorised groups for the application role 'behandelaar' for zaaktype 1 and zaaktype 2,
            with no implicit role hierarchy: 'beheerders-elk-domein' (beheerder_elk_domein functional role)
            is mapped only to the 'beheerder' application role and no longer to 'behandelaar',
            and a logged-in beheerder
        """
        ) {
            `when`(
                """
                the 'list behandelaar groups for multiple zaaktypes'
                endpoint is called for zaaktype 1 and zaaktype 2
                """
            ) {
                val response = itestHttpClient.performJSONPostRequest(
                    url = "$ZAC_API_URI/identity/behandelaar-groups",
                    requestBodyAsString = """
                        {
                            "zaaktypeDescriptions": [
                                "$ZAAKTYPE_CMMN_TEST_1_DESCRIPTION",
                                "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION"
                            ]
                        }
                    """.trimIndent(),
                    testUser = BEHEERDER_1
                )
                then(
                    """
                    no group is authorised as behandelaar for both zaaktypes, since 'beheerders-elk-domein'
                    is no longer authorised for the 'behandelaar' application role
                    """
                ) {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualSpecifiedJson "[]"
                    response.bodyAsString shouldNotContain GROUP_BEHEERDERS_ELK_DOMEIN.name
                }
            }
        }

        given("An empty zaaktype descriptions list and a logged-in beheerder") {
            `when`(
                "the 'list behandelaar groups for multiple zaaktypes' endpoint is called with an empty list"
            ) {
                val response = itestHttpClient.performJSONPostRequest(
                    url = "$ZAC_API_URI/identity/behandelaar-groups",
                    requestBodyAsString = """{"zaaktypeDescriptions": []}""",
                    testUser = BEHEERDER_1
                )
                then("HTTP 400 is returned") {
                    response.code shouldBe HTTP_BAD_REQUEST
                }
            }
        }
    }

    context("Getting the logged-in user") {
        given("A beheerder is logged in to ZAC and is part one or more groups") {
            val expectedGroupsString = "\"${GROUP_BEHEERDERS_ELK_DOMEIN.name}\""

            `when`("the 'get logged in user' endpoint is called") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/identity/loggedInUser",
                    testUser = BEHEERDER_1
                )

                then("the response is OK and the expected group IDs are returned") {
                    response.code shouldBe HTTP_OK
                    response.bodyAsString shouldEqualSpecifiedJsonIgnoringOrder """
                            {
                                "username": "${BEHEERDER_1.username}",
                                "naam": "${BEHEERDER_1.displayName}",
                                "groupIds": [
                                    $expectedGroupsString
                                ]
                            }
                    """.trimIndent()
                }
            }
        }
    }
})
