/*
 * SPDX-FileCopyrightText: 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest

import io.github.oshai.kotlinlogging.KotlinLogging
import io.kotest.assertions.json.shouldContainJsonKey
import io.kotest.assertions.json.shouldContainJsonKeyValue
import io.kotest.assertions.json.shouldEqualJson
import io.kotest.assertions.json.shouldNotContainJsonKey
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.assertions.nondeterministic.eventuallyConfig
import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.inspectors.forAtLeastOne
import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import nl.info.zac.itest.client.ItestHttpClient
import nl.info.zac.itest.client.OpenZaakClient
import nl.info.zac.itest.client.ZaakHelper
import nl.info.zac.itest.client.ZacClient
import nl.info.zac.itest.client.createZaakAndRetrieve
import nl.info.zac.itest.config.BEHANDELAAR_1
import nl.info.zac.itest.config.BEHANDELAAR_1_EN_BRP_ZOEKER_2
import nl.info.zac.itest.config.BEHANDELAAR_2
import nl.info.zac.itest.config.BEHANDELAAR_LONG_NAME_TEST
import nl.info.zac.itest.config.BEHEERDER_1
import nl.info.zac.itest.config.COORDINATOR_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_LONG_NAME_TEST
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.GROUP_BEHANDELAARS_TEST_2
import nl.info.zac.itest.config.GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1
import nl.info.zac.itest.config.ItestConfiguration
import nl.info.zac.itest.config.ItestConfiguration.BETROKKENE_IDENTIFICATION_TYPE_BSN
import nl.info.zac.itest.config.ItestConfiguration.BETROKKENE_IDENTIFICATION_TYPE_VESTIGING
import nl.info.zac.itest.config.ItestConfiguration.BETROKKENE_ROL_TOEVOEGEN_REDEN
import nl.info.zac.itest.config.ItestConfiguration.BETROKKENE_TYPE_NATUURLIJK_PERSOON
import nl.info.zac.itest.config.ItestConfiguration.BRON_ORGANISATIE
import nl.info.zac.itest.config.ItestConfiguration.COMMUNICATIEKANAAL_TEST_1
import nl.info.zac.itest.config.ItestConfiguration.COMMUNICATIEKANAAL_TEST_2
import nl.info.zac.itest.config.ItestConfiguration.DATE_2020_01_01
import nl.info.zac.itest.config.ItestConfiguration.DATE_2021_01_01
import nl.info.zac.itest.config.ItestConfiguration.DATE_2023_09_21
import nl.info.zac.itest.config.ItestConfiguration.DATE_TIME_2020_01_01
import nl.info.zac.itest.config.ItestConfiguration.INFORMATIE_OBJECT_TYPE_BIJLAGE_UUID
import nl.info.zac.itest.config.ItestConfiguration.ROLTYPE_NAME_BEHANDELAAR
import nl.info.zac.itest.config.ItestConfiguration.ROLTYPE_NAME_BELANGHEBBENDE
import nl.info.zac.itest.config.ItestConfiguration.ROLTYPE_NAME_MEDEAANVRAGER
import nl.info.zac.itest.config.ItestConfiguration.ROLTYPE_NAME_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER
import nl.info.zac.itest.config.ItestConfiguration.ROLTYPE_UUID_BELANGHEBBENDE
import nl.info.zac.itest.config.ItestConfiguration.ROLTYPE_UUID_MEDEAANVRAGER
import nl.info.zac.itest.config.ItestConfiguration.SCREEN_EVENT_TYPE_ZAKEN_VERDELEN
import nl.info.zac.itest.config.ItestConfiguration.SCREEN_EVENT_TYPE_ZAKEN_VRIJGEVEN
import nl.info.zac.itest.config.ItestConfiguration.TEST_INFORMATIE_OBJECT_TYPE_1_UUID
import nl.info.zac.itest.config.ItestConfiguration.TEST_KVK_NUMMER_1
import nl.info.zac.itest.config.ItestConfiguration.TEST_KVK_VESTIGINGSNUMMER_1
import nl.info.zac.itest.config.ItestConfiguration.TEST_PERSON_HENDRIKA_JANSE_BSN
import nl.info.zac.itest.config.ItestConfiguration.VERANTWOORDELIJKE_ORGANISATIE
import nl.info.zac.itest.config.ItestConfiguration.VERTROUWELIJKHEIDAANDUIDING_OPENBAAR
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_1_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_1_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_2_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_3_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_3_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_4_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_4_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_5_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_5_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_6_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_BPMN_TEST_6_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_1_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_1_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_1_VERSION_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_2_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_IDENTIFICATIE
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_REFERENTIEPROCES
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_3_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_4_DESCRIPTION
import nl.info.zac.itest.config.ItestConfiguration.ZAAKTYPE_CMMN_TEST_4_UUID
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_DESCRIPTION_1
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_DESCRIPTION_2
import nl.info.zac.itest.config.ItestConfiguration.ZAAK_EXPLANATION_1
import nl.info.zac.itest.config.ItestConfiguration.ZAC_API_URI
import nl.info.zac.itest.config.RAADPLEGER_1
import nl.info.zac.itest.config.RECORDMANAGER_1
import nl.info.zac.itest.config.TestGroup
import nl.info.zac.itest.config.TestUser
import nl.info.zac.itest.config.ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1
import nl.info.zac.itest.util.ScreenEventStreamTestListener
import nl.info.zac.itest.util.nowInZac
import nl.info.zac.itest.util.shouldEqualJsonIgnoringOrder
import nl.info.zac.itest.util.shouldEqualJsonIgnoringOrderAndExtraneousFields
import nl.info.zac.itest.util.todayInZac
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

const val ZAAK_OMSCHRIJVING_MAX_LENGTH = 80

private data class OpenZaakRollen(
    val behandelaarIds: Set<String>,
    val geautoriseerdeIds: Set<String>,
    val groepIds: Set<String>
)

@Suppress("LargeClass")
@Isolate
class ZaakRestServiceTest : BehaviorSpec({
    val itestHttpClient = ItestHttpClient()
    val zacClient = ZacClient(itestHttpClient)
    val zaakHelper = ZaakHelper(zacClient)
    val openZaakClient = OpenZaakClient(itestHttpClient)
    val logger = KotlinLogging.logger {}
    val longitude = Random.nextFloat()
    val latitude = Random.nextFloat()
    val startDateNew = todayInZac()
    val fatalDateNew = startDateNew.plusDays(1)
    lateinit var zaak1UUID: UUID
    lateinit var zaak2UUID: UUID

    val temporaryPersonId: UUID = zacClient.getTemporaryPersonId(
        TEST_PERSON_HENDRIKA_JANSE_BSN,
        BEHANDELAAR_1
    )

    fun updateZaak(
        zaakUuid: UUID,
        zaakFields: String,
        testUser: TestUser
    ) = itestHttpClient.performPatchRequest(
        url = "$ZAC_API_URI/zaken/zaak/$zaakUuid",
        requestBodyAsString = """
            {
                "zaak": { $zaakFields },
                "reden": "fakeReason"
            }
        """.trimIndent(),
        testUser = testUser
    )

    fun markZaakspecifiekGeautoriseerd(zaakUuid: UUID, testUser: TestUser) =
        updateZaak(
            zaakUuid = zaakUuid,
            zaakFields = """"omschrijving": "itestOmschrijving", "isZaakspecifiekGeautoriseerd": true""",
            testUser = testUser
        )

    fun findZaakInWerklijst(zaakIdentificatie: String, testUser: TestUser) =
        itestHttpClient.performPutRequest(
            url = "$ZAC_API_URI/zoeken/list",
            requestBodyAsString = """
                {
                    "alleenMijnZaken": false,
                    "alleenOpenstaandeZaken": false,
                    "alleenAfgeslotenZaken": false,
                    "alleenMijnTaken": false,
                    "zoeken": { "ZAAK_IDENTIFICATIE": "$zaakIdentificatie" },
                    "filters": {},
                    "datums": {},
                    "rows": 10,
                    "page": 0,
                    "type": "ZAAK"
                }
            """.trimIndent(),
            testUser = testUser
        )

    fun rollenForZaak(zaakUuid: UUID) =
        JSONObject(openZaakClient.getRolesForZaak(zaakUuid).bodyAsString)
            .getJSONArray("results")
            .let { results -> (0 until results.length()).map(results::getJSONObject) }

    fun behandelaarRolUuid(zaakUuid: UUID): UUID? =
        rollenForZaak(zaakUuid)
            .firstOrNull {
                it.getString("omschrijving") == ROLTYPE_NAME_BEHANDELAAR &&
                    it.getString("betrokkeneType") == "medewerker"
            }
            ?.getString("uuid")
            ?.run(UUID::fromString)

    fun rolIdentificaties(
        rollen: List<JSONObject>,
        omschrijving: String,
        betrokkeneType: String
    ) = rollen
        .filter {
            it.getString("omschrijving") == omschrijving &&
                it.getString("betrokkeneType") == betrokkeneType
        }
        .map { it.getJSONObject("betrokkeneIdentificatie").getString("identificatie") }
        .toSet()

    fun openZaakRollen(zaakUuid: UUID): OpenZaakRollen {
        val rollen = rollenForZaak(zaakUuid)
        return OpenZaakRollen(
            behandelaarIds = rolIdentificaties(rollen, ROLTYPE_NAME_BEHANDELAAR, "medewerker"),
            geautoriseerdeIds = rolIdentificaties(
                rollen,
                ROLTYPE_NAME_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER,
                "medewerker"
            ),
            groepIds = rolIdentificaties(rollen, ROLTYPE_NAME_BEHANDELAAR, "organisatorische_eenheid")
        )
    }

    fun assignZaak(
        zaakUuid: UUID,
        group: TestGroup,
        behandelaar: TestUser,
        reason: String,
        testUser: TestUser
    ) = itestHttpClient.performPatchRequest(
        url = "$ZAC_API_URI/zaken/toekennen",
        requestBodyAsString = """
            {
                "zaakUUID": "$zaakUuid",
                "groepId": "${group.name}",
                "behandelaarGebruikersnaam": "${behandelaar.username}",
                "reden": "$reason"
            }
        """.trimIndent(),
        testUser = testUser
    )

    fun zaakHistoryEntries(zaakUuid: UUID, testUser: TestUser) =
        itestHttpClient.performGetRequest(
            url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/historie",
            testUser = testUser
        ).let { response ->
            response.code shouldBe HTTP_OK
            JSONArray(response.bodyAsString).let { entries ->
                (0 until entries.length()).map(entries::getJSONObject)
            }
        }

    context("Listing zaaktypes for creating zaken") {
        given(
            """
            Zaakafhandelparameters is created and a user with access to all zaaktypes in all domains is logged-in
            """.trimIndent()
        ) {
            `when`("zaak types are listed") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaaktypen",
                    testUser = BEHEERDER_1
                )
                lateinit var responseBody: String

                then("the response should be a 200 HTTP response") {
                    responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                }

                and("the response body should contain the uuid and omschrijving of the zaaktypes in all domains") {
                    responseBody shouldEqualJsonIgnoringOrder """
                    [
                      {
                        "uuid": "$ZAAKTYPE_CMMN_TEST_4_UUID",
                        "omschrijving": "$ZAAKTYPE_CMMN_TEST_4_DESCRIPTION"
                      },
                      {
                        "uuid": "$ZAAKTYPE_CMMN_TEST_1_UUID",
                        "omschrijving": "$ZAAKTYPE_CMMN_TEST_1_DESCRIPTION"
                      },
                      {
                        "uuid": "$ZAAKTYPE_BPMN_TEST_1_UUID",
                        "omschrijving": "$ZAAKTYPE_BPMN_TEST_1_DESCRIPTION"
                      },
                      {
                        "uuid": "$ZAAKTYPE_CMMN_TEST_2_UUID",
                        "omschrijving": "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION"
                      },
                      {
                        "uuid": "$ZAAKTYPE_CMMN_TEST_3_UUID",
                        "omschrijving": "$ZAAKTYPE_CMMN_TEST_3_DESCRIPTION"
                      },
                      {
                        "uuid": "$ZAAKTYPE_BPMN_TEST_2_UUID",
                        "omschrijving": "$ZAAKTYPE_BPMN_TEST_2_DESCRIPTION"
                      },
                      {
                        "uuid": "$ZAAKTYPE_BPMN_TEST_3_UUID",
                        "omschrijving": "$ZAAKTYPE_BPMN_TEST_3_DESCRIPTION"
                      },
                      {
                        "uuid": "$ZAAKTYPE_BPMN_TEST_4_UUID",
                        "omschrijving": "$ZAAKTYPE_BPMN_TEST_4_DESCRIPTION"
                      },
                      {
                        "uuid": "$ZAAKTYPE_BPMN_TEST_5_UUID",
                        "omschrijving": "$ZAAKTYPE_BPMN_TEST_5_DESCRIPTION"
                      },
                      {
                        "uuid": "$ZAAKTYPE_BPMN_TEST_6_UUID",
                        "omschrijving": "$ZAAKTYPE_BPMN_TEST_6_DESCRIPTION"
                      }
                    ]
                    """.trimIndent()
                }
            }
        }

        given(
            """
            ZAC Docker container is running and zaaktypeCmmnConfiguration have been created
            and a behandelaar user that is authorised for zaaktypes in domain test 2 only is logged-in
            """.trimIndent()
        ) {
            lateinit var responseBody: String

            `when`("zaak types for creation are listed") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaaktypen",
                    testUser = BEHANDELAAR_2
                )
                then("the response should be a 200 HTTP response") {
                    responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                }
                and("the response body should contain only the zaaktypes for which the user is authorized") {
                    responseBody shouldEqualJsonIgnoringOrder """
                    [
                      {
                        "uuid": "$ZAAKTYPE_CMMN_TEST_1_UUID",
                        "omschrijving": "$ZAAKTYPE_CMMN_TEST_1_DESCRIPTION"
                      }
                    ]
                    """.trimIndent()
                }
            }
        }

        given("A beheerder who may start a zaak of the '$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION' zaaktype") {
            `when`("the settings of that zaaktype for zaak creation are read") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaaktypen/$ZAAKTYPE_CMMN_TEST_2_UUID",
                    testUser = BEHEERDER_1
                )
                val responseBody = response.bodyAsString
                logger.info { "Response: $responseBody" }

                then("the response should be a 200 HTTP response") {
                    response.code shouldBe HTTP_OK
                }
                and("the response body contains the settings that the Zaak aanmaken form applies") {
                    JSONObject(responseBody).keySet() - setOf(
                        "uuid",
                        "omschrijving",
                        "vertrouwelijkheidaanduiding",
                        "defaultGroepId",
                        "defaultBehandelaarId",
                        "isKvkKoppelenEnabled",
                        "isBrpKoppelenEnabled"
                    ) shouldBe emptySet()
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                    {
                      "uuid": "$ZAAKTYPE_CMMN_TEST_2_UUID",
                      "omschrijving": "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION",
                      "vertrouwelijkheidaanduiding": "$VERTROUWELIJKHEIDAANDUIDING_OPENBAAR",
                      "defaultGroepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                      "isKvkKoppelenEnabled": true,
                      "isBrpKoppelenEnabled": true
                    }
                    """.trimIndent()
                }
            }
        }

        given(
            """
            A behandelaar who may start a zaak of the '$ZAAKTYPE_CMMN_TEST_1_DESCRIPTION' zaaktype only
            """.trimIndent()
        ) {
            `when`("the settings of the '$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION' zaaktype for zaak creation are read") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaaktypen/$ZAAKTYPE_CMMN_TEST_2_UUID",
                    testUser = BEHANDELAAR_2
                )

                then("the request is refused with a 403 HTTP response") {
                    response.code shouldBe HTTP_FORBIDDEN
                }
            }
        }

        given("A beheerder and a zaaktype UUID that does not exist") {
            `when`("the settings of that zaaktype for zaak creation are read") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaaktypen/${UUID.randomUUID()}",
                    testUser = BEHEERDER_1
                )

                then("the response should be a 404 HTTP response") {
                    response.code shouldBe HTTP_NOT_FOUND
                }
            }
        }
    }

    context("Creating a zaak of a zaaktype that is not offered for zaak creation") {
        given(
            """
            The second version of the '$ZAAKTYPE_CMMN_TEST_1_DESCRIPTION' zaaktype, which is not valid until 2099 and so
            is not offered for zaak creation, and a beheerder who may start zaken of that zaaktype
            """.trimIndent()
        ) {
            `when`("the beheerder creates a zaak of it") {
                val zakenCountBefore = openZaakClient.countZakenOfZaaktype(ZAAKTYPE_CMMN_TEST_1_VERSION_2_UUID)

                val response = zacClient.createZaak(
                    zaakTypeUUID = ZAAKTYPE_CMMN_TEST_1_VERSION_2_UUID,
                    groupId = GROUP_BEHANDELAARS_TEST_1.name,
                    groupName = GROUP_BEHANDELAARS_TEST_1.description,
                    startDate = DATE_TIME_2020_01_01,
                    testUser = BEHEERDER_1
                )

                then(
                    "the request fails with the error code that tells the zaaktype is not offered for zaak creation, " +
                        "and no zaak of it is created in Open Zaak"
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_BAD_REQUEST
                    responseBody shouldEqualJson """{ "message": "msg.error.zaaktype.not.offered.for.zaak.creation" }"""
                    openZaakClient.countZakenOfZaaktype(ZAAKTYPE_CMMN_TEST_1_VERSION_2_UUID) shouldBe zakenCountBefore
                }
            }
        }
    }

    context("Creating and retrieving zaken") {
        given(
            """
            zaaktype CMMN configuration has been created for zaaktype test 3 
            and a behandelaar authorised for this zaaktype is logged in
            """
        ) {
            lateinit var responseBody: String
            lateinit var zaakIdentification: String

            `when`("the create zaak endpoint is called and the user has permissions for the zaaktype used") {
                val response = zacClient.createZaak(
                    zaakTypeUUID = ZAAKTYPE_CMMN_TEST_3_UUID,
                    groupId = GROUP_BEHANDELAARS_TEST_1.name,
                    groupName = GROUP_BEHANDELAARS_TEST_1.description,
                    startDate = DATE_TIME_2020_01_01,
                    communicatiekanaal = COMMUNICATIEKANAAL_TEST_1,
                    vertrouwelijkheidaanduiding = VERTROUWELIJKHEIDAANDUIDING_OPENBAAR,
                    description = ZAAK_DESCRIPTION_2,
                    toelichting = ZAAK_EXPLANATION_1,
                    testUser = BEHANDELAAR_1
                )

                then("the response should be a 200 HTTP response containing only the zaak identification") {
                    responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    zaakIdentification = JSONObject(responseBody).getString("identificatie")
                    zaakIdentification shouldNotBe null
                }

                and(
                    """
                the retrieved zaak should contain the created zaak with the 'bekijkenZaakdata' and 'heropenen'
                permissions set to false since these actions are not allowed for the 'behandelaar' role
                """
                ) {
                    // Fetch the full zaak via a separate read, since the create endpoint no longer returns it.
                    val response = zacClient.retrieveZaak(id = zaakIdentification, testUser = BEHANDELAAR_1)
                    response.code shouldBe HTTP_OK
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    // Note that we do not check the contents of the `zaakafhandelparameters` field below, in order to make
                    // this test more manageable.
                    // Also, the `zaakafhandelparameters` are already tested in other integration tests.
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                    {
                      "besluiten": [],
                      "bronorganisatie": "$BRON_ORGANISATIE",
                      "communicatiekanaal": "$COMMUNICATIEKANAAL_TEST_1",
                      "hasEerdereOpschorting": false,
                      "gerelateerdeZaken": [],
                      "groep": {
                        "id": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "naam": "${GROUP_BEHANDELAARS_TEST_1.description}"
                      },
                      "isOntvangstbevestigingVerstuurd": false,
                      "identificatie": "$zaakIdentification",
                      "indicaties": ["ONTVANGSTBEVESTIGING_NIET_VERSTUURD"],
                      "isBesluittypeAanwezig": false,
                      "isDeelzaak": false,
                      "isHeropend": false,
                      "isHoofdzaak": false,
                      "isInIntakeFase": true,
                      "isOpen": true,
                      "isOpgeschort": false,
                      "isProcesGestuurd": false,
                      "isVerlengd": false,
                      "kenmerken": [],
                      "omschrijving": "$ZAAK_DESCRIPTION_2",
                      "rechten": {
                        "canAfbreken": true,
                        "canBehandelen": true,
                        "canBekijkenZaakdata": false,
                        "canCreerenDocument": true,
                        "canHeropenen": false,
                        "canLezen": true,
                        "canToekennen": true,
                        "canToevoegenBagObject": true,
                        "canToevoegenBetrokkeneBedrijf": true,
                        "canToevoegenBetrokkenePersoon": true,
                        "canToevoegenInitiatorBedrijf": true,
                        "canToevoegenInitiatorPersoon": true,
                        "canVersturenEmail": true,
                        "canVersturenOntvangstbevestiging": true,
                        "canVerwijderenBetrokkene": true,
                        "canVerwijderenInitiator": true,
                        "canWijzigen": true,
                        "canWijzigenDoorlooptijd": true,
                        "canWijzigenLocatie": true
                      },
                      "registratiedatum": "${todayInZac()}",
                      "startdatum": "$DATE_2020_01_01",
                      "toelichting": "$ZAAK_EXPLANATION_1",
                      "uiterlijkeEinddatumAfdoening": "$DATE_2021_01_01",
                      "verantwoordelijkeOrganisatie": "$VERANTWOORDELIJKE_ORGANISATIE",
                      "vertrouwelijkheidaanduiding": "$VERTROUWELIJKHEIDAANDUIDING_OPENBAAR",
                      "zaakdata": {
                        "initiator": null,
                        "zaaktypeUUID": "$ZAAKTYPE_CMMN_TEST_3_UUID",
                        "zaaktypeOmschrijving": "$ZAAKTYPE_CMMN_TEST_3_DESCRIPTION"
                      },
                      "zaaktype": {
                        "beginGeldigheid": "$DATE_2023_09_21",
                        "doel": "$ZAAKTYPE_CMMN_TEST_3_DESCRIPTION",
                        "identificatie": "$ZAAKTYPE_CMMN_TEST_3_IDENTIFICATIE",
                        "informatieobjecttypes": [
                          "$TEST_INFORMATIE_OBJECT_TYPE_1_UUID",
                          "$INFORMATIE_OBJECT_TYPE_BIJLAGE_UUID"
                        ],
                        "isNuGeldig": true,
                        "omschrijving": "$ZAAKTYPE_CMMN_TEST_3_DESCRIPTION",
                        "isOpschortingMogelijk": false,
                        "referentieproces": "$ZAAKTYPE_CMMN_TEST_3_REFERENTIEPROCES",
                        "hasServicenorm": false,
                        "uuid": "$ZAAKTYPE_CMMN_TEST_3_UUID",
                        "isVerlengingMogelijk": false,
                        "versiedatum": "$DATE_2023_09_21",
                        "vertrouwelijkheidaanduiding": "$VERTROUWELIJKHEIDAANDUIDING_OPENBAAR",
                        "zaaktypeRelaties": []
                      }
                    }
                    """.trimIndent()
                    zaak2UUID = JSONObject(responseBody).getString("uuid").let(UUID::fromString)
                }
            }

            `when`("the get zaak endpoint is called as a behandelaar") {
                val response = zacClient.retrieveZaak(
                    zaakUUID = zaak2UUID,
                    testUser = BEHANDELAAR_1
                )

                then(
                    """the response should be a 200 HTTP response and contain the created zaak,
                     and the permissions should be those of a behandelaar (e.g. 'bekijkenZaakdata' should be false)"""
                ) {
                    with(response) {
                        code shouldBe HTTP_OK
                        val responseBody = response.bodyAsString
                        logger.info { "Response: $responseBody" }
                        with(JSONObject(responseBody)) {
                            getString("identificatie") shouldNotBe null
                            getJSONObject("zaaktype").getString("identificatie") shouldBe ZAAKTYPE_CMMN_TEST_3_IDENTIFICATIE
                            getJSONObject("rechten").toString() shouldEqualJsonIgnoringOrderAndExtraneousFields """
                             {
                              "canVersturenOntvangstbevestiging" : true,
                              "canWijzigenDoorlooptijd" : true,
                              "canHeropenen" : false,
                              "canToevoegenBetrokkeneBedrijf" : true,
                              "canVerwijderenInitiator" : true,
                              "canLezen" : true,
                              "canWijzigen" : true,
                              "canToevoegenInitiatorPersoon" : true,
                              "canVersturenEmail" : true,
                              "canVerwijderenBetrokkene" : true,
                              "canToevoegenBetrokkenePersoon" : true,
                              "canCreerenDocument" : true,
                              "canToevoegenBagObject" : true,
                              "canBekijkenZaakdata" : false,
                              "canWijzigenLocatie" : true,
                              "canToevoegenInitiatorBedrijf" : true,
                              "canAfbreken" : true,
                              "canBehandelen" : true,
                              "canToekennen" : true
                            }
                            """.trimIndent()
                        }
                    }
                }
            }

            `when`("the get zaak endpoint is called as a beheerder") {
                val response = zacClient.retrieveZaak(
                    zaakUUID = zaak2UUID,
                    testUser = BEHEERDER_1
                )

                then(
                    """the response should be a 200 HTTP response and contain the created zaak,
                     and the permissions should be those of a beheerder (e.g. 'bekijkenZaakdata' should be true)"""
                ) {
                    with(response) {
                        code shouldBe HTTP_OK
                        val responseBody = response.bodyAsString
                        logger.info { "Response: $responseBody" }
                        with(JSONObject(responseBody)) {
                            getJSONObject("zaaktype").getString("identificatie") shouldBe ZAAKTYPE_CMMN_TEST_3_IDENTIFICATIE
                            getJSONObject("rechten").toString() shouldEqualJsonIgnoringOrderAndExtraneousFields """
                            {
                              "canVersturenOntvangstbevestiging" : true,
                              "canWijzigenDoorlooptijd" : true,
                              "canHeropenen" : true,
                              "canToevoegenBetrokkeneBedrijf" : true,
                              "canVerwijderenInitiator" : true,
                              "canLezen" : true,
                              "canWijzigen" : true,
                              "canToevoegenInitiatorPersoon" : true,
                              "canVersturenEmail" : true,
                              "canVerwijderenBetrokkene" : true,
                              "canToevoegenBetrokkenePersoon" : true,
                              "canCreerenDocument" : true,
                              "canToevoegenBagObject" : true,
                              "canBekijkenZaakdata" : true,
                              "canWijzigenLocatie" : true,
                              "canToevoegenInitiatorBedrijf" : true,
                              "canAfbreken" : true,
                              "canBehandelen" : true,
                              "canToekennen" : true
                            }
                            """.trimIndent()
                        }
                    }
                }
            }

            `when`("the create zaak endpoint is called with a due date for a zaaktype without a servicenorm") {
                val response = itestHttpClient.performJSONPostRequest(
                    url = "$ZAC_API_URI/zaken/zaak",
                    requestBodyAsString = """
                    {
                        "zaak": {
                            "zaaktype": { "uuid": "$ZAAKTYPE_CMMN_TEST_3_UUID" },
                            "startdatum": "$DATE_TIME_2020_01_01",
                            "einddatumGepland": "$DATE_2021_01_01",
                            "groep": {
                                "id": "${GROUP_BEHANDELAARS_TEST_1.name}",
                                "naam": "${GROUP_BEHANDELAARS_TEST_1.description}"
                            },
                            "communicatiekanaal": "$COMMUNICATIEKANAAL_TEST_1",
                            "vertrouwelijkheidaanduiding": "$VERTROUWELIJKHEIDAANDUIDING_OPENBAAR",
                            "omschrijving": "$ZAAK_DESCRIPTION_2"
                        },
                        "bagObjecten": []
                    }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )

                then("the response should be a 400 HTTP response with the 'case cannot have due date' error") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_BAD_REQUEST
                    JSONObject(responseBody).getString("message") shouldBe "msg.error.case.cannot.have.due.date"
                }
            }
        }
    }

    context("Updating zaken and adding betrokkenen") {
        given("A zaak has been created and a behandelaar authorised for this zaaktype is logged in") {
            zaak2UUID = zacClient.createZaakAndRetrieve(
                zaakTypeUUID = ZAAKTYPE_CMMN_TEST_3_UUID,
                groupId = GROUP_BEHANDELAARS_TEST_1.name,
                groupName = GROUP_BEHANDELAARS_TEST_1.description,
                startDate = DATE_TIME_2020_01_01,
                communicatiekanaal = COMMUNICATIEKANAAL_TEST_1,
                vertrouwelijkheidaanduiding = VERTROUWELIJKHEIDAANDUIDING_OPENBAAR,
                description = ZAAK_DESCRIPTION_2,
                toelichting = ZAAK_EXPLANATION_1,
                testUser = BEHANDELAAR_1
            ).let { JSONObject(it.bodyAsString).getString("uuid").let(UUID::fromString) }
            `when`(
                "the add betrokkene to zaak endpoint is called with a natuurlijk persoon without a 'rol toelichting'"
            ) {
                val response = itestHttpClient.performJSONPostRequest(
                    url = "$ZAC_API_URI/zaken/betrokkene",
                    requestBodyAsString = """
                    {
                        "zaakUUID": "$zaak2UUID",
                        "roltypeUUID": "$ROLTYPE_UUID_BELANGHEBBENDE",
                        "betrokkeneIdentificatie": {
                            "bsn": "$TEST_PERSON_HENDRIKA_JANSE_BSN",
                            "temporaryPersonId": "$temporaryPersonId",
                            "type": "$BETROKKENE_IDENTIFICATION_TYPE_BSN"
                        }
                    }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )
                then("the response should be a 200 OK HTTP response") {
                    response.code shouldBe HTTP_OK
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    with(responseBody) {
                        shouldContainJsonKeyValue("uuid", zaak2UUID.toString())
                    }
                }
            }

            `when`(
                """"
            the 'update zaak' endpoint is called where the communication channel and description are changed
            """
            ) {
                val response = itestHttpClient.performPatchRequest(
                    url = "$ZAC_API_URI/zaken/zaak/$zaak2UUID",
                    requestBodyAsString = """
                    { 
                        "zaak": {
                            "startdatum": "$startDateNew",
                            "uiterlijkeEinddatumAfdoening": "$fatalDateNew",
                            "communicatiekanaal": "$COMMUNICATIEKANAAL_TEST_2",
                            "omschrijving": "$ZAAK_DESCRIPTION_1"
                        },
                        "reden": "fakeReason"
                    }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )

                then("the response should be a 200 HTTP response with the changed zaak data") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    with(responseBody) {
                        shouldContainJsonKeyValue("uuid", zaak2UUID.toString())
                        shouldContainJsonKeyValue("communicatiekanaal", COMMUNICATIEKANAAL_TEST_2)
                        shouldContainJsonKeyValue("omschrijving", ZAAK_DESCRIPTION_1)
                    }
                }
            }

            `when`(
                """
            the 'update zaak' endpoint is called with a description field that is longer than allowed
            """
            ) {
                val descriptionThatIsTooLong = "x".repeat(ZAAK_OMSCHRIJVING_MAX_LENGTH + 1)
                val response = itestHttpClient.performPatchRequest(
                    url = "$ZAC_API_URI/zaken/zaak/$zaak2UUID",
                    requestBodyAsString = """
                    { 
                        "zaak": {
                            "communicatiekanaal": "$COMMUNICATIEKANAAL_TEST_2",
                            "omschrijving": "$descriptionThatIsTooLong"
                        },
                        "reden": "fakeReason"
                    }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )

                then("the response should be a 400 HTTP response with the validation error message") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_BAD_REQUEST
                    response.bodyAsString shouldEqualJson """
                   {
                      "classViolations" : [ ],
                      "parameterViolations" : [ {
                        "constraintType" : "PARAMETER",
                        "message" : "size must be between 0 and $ZAAK_OMSCHRIJVING_MAX_LENGTH",
                        "path" : "updateZaak.arg1.zaak.omschrijving",
                        "value" : "$descriptionThatIsTooLong"
                      } ],
                      "propertyViolations" : [ ],
                      "returnValueViolations" : [ ]
                    }
                    """.trimIndent()
                }
            }

            `when`("the 'update zaak' endpoint is called with a due date for a zaaktype without a servicenorm") {
                val response = updateZaak(
                    zaakUuid = zaak2UUID,
                    zaakFields = """"einddatumGepland": "$fatalDateNew"""",
                    testUser = BEHANDELAAR_1
                )

                then("the response should be a 400 HTTP response with the 'case cannot have due date' error") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_BAD_REQUEST
                    JSONObject(responseBody).getString("message") shouldBe "msg.error.case.cannot.have.due.date"
                }
            }

            `when`("the 'assign to zaak' endpoint is called with a group") {
                val response = itestHttpClient.performPatchRequest(
                    url = "$ZAC_API_URI/zaken/toekennen",
                    requestBodyAsString = """
                    {
                        "zaakUUID": "$zaak2UUID",
                        "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "reden": "fakeReason"
                    }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )

                then("the zaak should be assigned to the group") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK

                    with(responseBody) {
                        shouldContainJsonKeyValue("uuid", zaak2UUID.toString())
                        shouldContainJsonKey("groep")
                        JSONObject(this).getJSONObject("groep").apply {
                            getString("id") shouldBe GROUP_BEHANDELAARS_TEST_1.name
                            getString("naam") shouldBe GROUP_BEHANDELAARS_TEST_1.description
                        }
                    }
                }
            }

            `when`(
                """
            the add betrokkene to zaak endpoint is called with a role type and betrokkene identification 
            that are not already added to the zaak
            """
            ) {
                val response = itestHttpClient.performJSONPostRequest(
                    url = "$ZAC_API_URI/zaken/betrokkene",
                    requestBodyAsString = """
                    {
                        "zaakUUID": "$zaak2UUID",
                        "roltypeUUID": "$ROLTYPE_UUID_MEDEAANVRAGER",
                        "roltoelichting": "fakeToelichting",
                        "betrokkeneIdentificatie": {
                            "bsn": "$TEST_PERSON_HENDRIKA_JANSE_BSN",
                            "temporaryPersonId": "$temporaryPersonId",
                            "type": "$BETROKKENE_IDENTIFICATION_TYPE_BSN"
                        }
                    }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )

                then("the response should be a 200 OK HTTP response") {
                    response.code shouldBe HTTP_OK
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    with(responseBody) {
                        shouldContainJsonKeyValue("uuid", zaak2UUID.toString())
                    }
                }
            }

            `when`("the 'update Zaak Locatie' endpoint is called with a valid location") {
                val response = itestHttpClient.performPatchRequest(
                    url = "$ZAC_API_URI/zaken/$zaak2UUID/zaaklocatie",
                    requestBodyAsString = """
                        {
                            "geometrie": {
                                "point": {
                                    "longitude": $longitude,
                                    "latitude": $latitude
                                },
                                "type": "POINT"
                            },
                            "reden": "fakeReason"
                        }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )

                then("the response should be a 200 HTTP response with the changed zaak data") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    with(responseBody) {
                        shouldContainJsonKey("zaakgeometrie")
                        val geometrie = JSONObject(responseBody)["zaakgeometrie"].toString()
                        with(geometrie) {
                            shouldContainJsonKeyValue("type", "POINT")
                            shouldContainJsonKey("point")
                            with(JSONObject(geometrie)["point"].toString()) {
                                shouldContainJsonKeyValue("longitude", longitude)
                                shouldContainJsonKeyValue("latitude", latitude)
                            }
                        }
                    }
                }
            }

            `when`("the update zaak endpoint is called with a changed zaak description") {
                val response = itestHttpClient.performPatchRequest(
                    url = "$ZAC_API_URI/zaken/zaak/$zaak2UUID",
                    requestBodyAsString = """
                    { 
                        "zaak": {
                            "startdatum": "$startDateNew",
                            "uiterlijkeEinddatumAfdoening": "$fatalDateNew",
                            "omschrijving": "changedDescription"
                        },
                        "reden": "fakeReason"
                    }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )

                then(
                    "the response should be a 200 HTTP response with only the changed zaak description and no other changes"
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                    {
                      "besluiten": [],
                      "bronorganisatie": "$BRON_ORGANISATIE",
                      "communicatiekanaal": "$COMMUNICATIEKANAAL_TEST_2",
                      "gerelateerdeZaken": [],
                      "groep": {
                        "id": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "naam": "${GROUP_BEHANDELAARS_TEST_1.description}"
                      },
                      "indicaties": ["ONTVANGSTBEVESTIGING_NIET_VERSTUURD"],
                      "isBesluittypeAanwezig": false,
                      "isDeelzaak": false,
                      "isHeropend": false,
                      "isHoofdzaak": false,
                      "isInIntakeFase": true,
                      "isOpen": true,
                      "isOpgeschort": false,
                      "hasEerdereOpschorting": false,
                      "isProcesGestuurd": false,
                      "isVerlengd": false,
                      "kenmerken": [],
                      "omschrijving": "changedDescription",         
                      "registratiedatum": "${todayInZac()}",
                      "startdatum": "$startDateNew",
                      "toelichting": "$ZAAK_EXPLANATION_1",
                      "uiterlijkeEinddatumAfdoening": "$fatalDateNew",
                      "uuid" : "$zaak2UUID",
                      "verantwoordelijkeOrganisatie" : "$VERANTWOORDELIJKE_ORGANISATIE",
                      "vertrouwelijkheidaanduiding" : "$VERTROUWELIJKHEIDAANDUIDING_OPENBAAR",
                      "zaakgeometrie" : {
                        "point" : {
                            "latitude" : $latitude,
                            "longitude" : $longitude
                         },
                         "type" : "POINT"
                      }
                   }
                    """.trimIndent()
                }
            }

            `when`("the 'update Zaak Locatie' endpoint is called with a null value as location") {
                val response = itestHttpClient.performPatchRequest(
                    url = "$ZAC_API_URI/zaken/$zaak2UUID/zaaklocatie",
                    requestBodyAsString = """
                        {
                            "geometrie": null,
                            "reden": "fakeReason"
                        }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )
                then("the response should be a 200 HTTP response with the changed zaak data without zaakgeometrie") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    with(responseBody) {
                        shouldNotContainJsonKey("zaakgeometrie")
                    }
                }
            }

            `when`("an initiator is added to the zaak with a vestigingsnummer") {
                val vestigingsnummer = TEST_KVK_VESTIGINGSNUMMER_1
                val response = itestHttpClient.performPatchRequest(
                    url = "$ZAC_API_URI/zaken/initiator",
                    requestBodyAsString = """
                        {
                            "betrokkeneIdentificatie": {
                                "kvkNummer": "$TEST_KVK_NUMMER_1",
                                "type": "$BETROKKENE_IDENTIFICATION_TYPE_VESTIGING",
                                "vestigingsnummer": "$vestigingsnummer"
                            },
                            "zaakUUID": "$zaak2UUID"
                        }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )
                then("the response should be a 200 HTTP response and the initiator should be added") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    with(JSONObject(responseBody).getJSONObject("initiatorIdentificatie").toString()) {
                        shouldContainJsonKeyValue("type", "VN")
                        shouldContainJsonKeyValue("vestigingsnummer", vestigingsnummer)
                    }
                }
            }

            `when`("the get betrokkene endpoint is called for a zaak") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaken/zaak/$zaak2UUID/betrokkene",
                    testUser = BEHANDELAAR_1
                )
                then("the response should be a 200 HTTP response with a list consisting of the betrokkenen") {
                    response.code shouldBe HTTP_OK
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    with(JSONArray(responseBody)) {
                        length() shouldBe 2
                        getJSONObject(0).apply {
                            getString("rolid") shouldNotBe null
                            getString("roltype") shouldBe ROLTYPE_NAME_MEDEAANVRAGER
                            getString("roltoelichting") shouldBe "fakeToelichting"
                            getString("type") shouldBe BETROKKENE_TYPE_NATUURLIJK_PERSOON
                            getString("bsn") shouldBe TEST_PERSON_HENDRIKA_JANSE_BSN
                            getString("temporaryPersonId") shouldBe temporaryPersonId.toString()
                            getString("identificatieType") shouldBe "BSN"
                        }
                        getJSONObject(1).apply {
                            getString("rolid") shouldNotBe null
                            getString("roltype") shouldBe ROLTYPE_NAME_BELANGHEBBENDE
                            // if no toelichting was provided, the default value should be used
                            getString("roltoelichting") shouldBe BETROKKENE_ROL_TOEVOEGEN_REDEN
                            getString("type") shouldBe BETROKKENE_TYPE_NATUURLIJK_PERSOON
                            getString("bsn") shouldBe TEST_PERSON_HENDRIKA_JANSE_BSN
                            getString("temporaryPersonId") shouldBe temporaryPersonId.toString()
                            getString("identificatieType") shouldBe "BSN"
                        }
                    }
                }
            }
        }
    }

    context("Updating the due date of a zaak") {
        given("a zaak of a zaaktype with a servicenorm") {
            val zaakUuid = zacClient.createZaakAndRetrieve(
                zaakTypeUUID = ZAAKTYPE_BPMN_TEST_4_UUID,
                groupId = GROUP_BEHANDELAARS_TEST_1.name,
                groupName = GROUP_BEHANDELAARS_TEST_1.description,
                startDate = DATE_TIME_2020_01_01,
                testUser = BEHANDELAAR_1
            ).let { JSONObject(it.bodyAsString).getString("uuid").let(UUID::fromString) }
            val newDueDate = DATE_2021_01_01

            `when`("the 'update zaak' endpoint is called with a new due date") {
                val response = updateZaak(
                    zaakUuid = zaakUuid,
                    zaakFields = """"einddatumGepland": "$newDueDate"""",
                    testUser = BEHANDELAAR_1
                )

                then("the response should be a 200 HTTP response with the new due date") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    responseBody.shouldContainJsonKeyValue("einddatumGepland", newDueDate.toString())
                }
            }
        }
    }

    context("Assigning zaken from the list") {
        given(
            """
            Two zaken have been created, and a coordinator authorized for the zaaktypes of these zaken is logged in
            and has a screen event stream that receives the 'zaken verdelen' screen events which the asynchronous
            'assign zaken from list' job sends to the coordinator who started it
        """
        ) {
            zaak1UUID = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_3_UUID,
                testUser = COORDINATOR_1
            ).second
            val uniqueResourceId = UUID.randomUUID()
            val zakenVerdelenScreenEventStreamListener = ScreenEventStreamTestListener()
            val screenEventStream = itestHttpClient.connectNewScreenEventStream(
                url = ItestConfiguration.ZAC_SCREEN_EVENTS_URI,
                listener = zakenVerdelenScreenEventStreamListener,
                testUser = COORDINATOR_1
            )
            eventually(10.seconds) { zakenVerdelenScreenEventStreamListener.isOpen shouldBe true }
            logger.info { "screen event stream created: '$screenEventStream'" }

            `when`(
                """the 'assign zaken from list' endpoint is called to start an asynchronous process 
                to assign the two zaken to a group and a user using a unique resource ID"""
            ) {
                val lijstVerdelenResponse = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zaken/lijst/verdelen",
                    requestBodyAsString = """
                    {
                        "uuids": [ "$zaak1UUID", "$zaak2UUID" ],
                        "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "behandelaarGebruikersnaam": "${BEHANDELAAR_1.username}",
                        "reden": "fakeLijstVerdelenReason",
                        "screenEventResourceId": "$uniqueResourceId"
                    }
                    """.trimIndent(),
                    testUser = COORDINATOR_1
                )

                then(
                    """the response should be a 204 HTTP response, eventually a 'zaken verdelen' screen event
                    should be received for each zaak and for the batch without failed zaken,
                    and the two zaken should be assigned correctly"""
                ) {
                    lijstVerdelenResponse.code shouldBe HTTP_NO_CONTENT
                    // the backend process is asynchronous, so we need to wait a bit until the zaken are assigned
                    eventually(10.seconds) {
                        with(zakenVerdelenScreenEventStreamListener) {
                            listOf(zaak1UUID, zaak2UUID).forEach { zaakUuid ->
                                screenEventsFor(SCREEN_EVENT_TYPE_ZAKEN_VERDELEN, zaakUuid).single().apply {
                                    getString("opcode") shouldBe "UPDATED"
                                    getString("objectType") shouldBe "ZAKEN_VERDELEN"
                                }
                            }
                            screenEventsFor(SCREEN_EVENT_TYPE_ZAKEN_VERDELEN, uniqueResourceId).single().apply {
                                getString("opcode") shouldBe "UPDATED"
                                getString("objectType") shouldBe "ZAKEN_VERDELEN"
                                getJSONObject("objectId").getString("detail") shouldBe "0"
                            }
                        }
                        zacClient.retrieveZaak(
                            zaakUUID = zaak1UUID,
                            testUser = RAADPLEGER_1
                        ).let { response ->
                            response.code shouldBe HTTP_OK
                            with(JSONObject(response.bodyAsString)) {
                                getJSONObject("groep").getString("id") shouldBe GROUP_BEHANDELAARS_TEST_1.name
                                getJSONObject("behandelaar").getString("username") shouldBe BEHANDELAAR_1.username
                            }
                        }
                        zacClient.retrieveZaak(
                            zaakUUID = zaak2UUID,
                            testUser = RAADPLEGER_1
                        ).let { response ->
                            response.code shouldBe HTTP_OK
                            with(JSONObject(response.bodyAsString)) {
                                getJSONObject("groep").getString("id") shouldBe GROUP_BEHANDELAARS_TEST_1.name
                                getJSONObject("behandelaar").getString("username") shouldBe BEHANDELAAR_1.username
                            }
                        }
                    }
                }
            }
        }

        given(
            """A zaak of a zaaktype for which the group behandelaars-test-1 has no behandelaar rol in the PABC,
            and a logged-in coordinator with a screen event stream"""
        ) {
            val (_, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_1_UUID,
                group = GROUP_BEHANDELAARS_TEST_2,
                testUser = BEHANDELAAR_2
            )
            val uniqueResourceId = UUID.randomUUID()
            val zakenVerdelenScreenEventStreamListener = ScreenEventStreamTestListener()
            itestHttpClient.connectNewScreenEventStream(
                url = ItestConfiguration.ZAC_SCREEN_EVENTS_URI,
                listener = zakenVerdelenScreenEventStreamListener,
                testUser = COORDINATOR_1
            )
            eventually(10.seconds) { zakenVerdelenScreenEventStreamListener.isOpen shouldBe true }

            `when`(
                """the 'assign zaken from list' endpoint is called to start an asynchronous process 
                to assign the zaak to a group which is not authorised for the zaaktype of the zaak"""
            ) {
                val lijstVerdelenResponse = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zaken/lijst/verdelen",
                    requestBodyAsString = """{
                        "uuids": [ "$zaakUuid" ],
                        "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "reden": "fakeLijstVerdelenReason",
                        "screenEventResourceId": "$uniqueResourceId"                 
                    }
                    """.trimIndent(),
                    testUser = COORDINATOR_1
                )
                then(
                    """a 204 HTTP response, a 'zaken verdelen' screen event that reports the zaak as skipped,
                    a final one without failed zaken, and the zaak should not be reassigned"""
                ) {
                    val lijstVerdelenResponseBody = lijstVerdelenResponse.bodyAsString
                    logger.info { "Response: $lijstVerdelenResponseBody" }
                    lijstVerdelenResponse.code shouldBe HTTP_NO_CONTENT
                    // the backend process is asynchronous, so we need to wait a bit until the zaken are assigned
                    eventually(10.seconds) {
                        with(zakenVerdelenScreenEventStreamListener) {
                            screenEventsFor(SCREEN_EVENT_TYPE_ZAKEN_VERDELEN, zaakUuid).single().getString("opcode") shouldBe "SKIPPED"
                            screenEventsFor(SCREEN_EVENT_TYPE_ZAKEN_VERDELEN, uniqueResourceId).single().apply {
                                getString("opcode") shouldBe "UPDATED"
                                getJSONObject("objectId").getString("detail") shouldBe "0"
                            }
                        }
                        zacClient.retrieveZaak(
                            zaakUUID = zaakUuid,
                            testUser = BEHANDELAAR_2
                        ).let { response ->
                            response.code shouldBe HTTP_OK
                            with(JSONObject(response.bodyAsString)) {
                                getJSONObject("groep").getString("id") shouldBe GROUP_BEHANDELAARS_TEST_2.name
                            }
                        }
                    }
                }
            }
        }
    }

    context("Assigning zaken from the list when one of the zaken does not exist in Open Zaak") {
        given("a zaak, a zaak UUID that does not exist in Open Zaak, and a coordinator with a screen event stream") {
            val (_, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_3_UUID,
                testUser = COORDINATOR_1
            )
            val unknownZaakUuid = UUID.randomUUID()
            val uniqueResourceId = UUID.randomUUID()
            val zakenVerdelenScreenEventStreamListener = ScreenEventStreamTestListener()
            itestHttpClient.connectNewScreenEventStream(
                url = ItestConfiguration.ZAC_SCREEN_EVENTS_URI,
                listener = zakenVerdelenScreenEventStreamListener,
                testUser = COORDINATOR_1
            )
            eventually(10.seconds) { zakenVerdelenScreenEventStreamListener.isOpen shouldBe true }

            `when`("the 'assign zaken from list' endpoint is called for both zaak UUIDs") {
                val lijstVerdelenResponse = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zaken/lijst/verdelen",
                    requestBodyAsString = """
                    {
                        "uuids": [ "$unknownZaakUuid", "$zaakUuid" ],
                        "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "behandelaarGebruikersnaam": "${BEHANDELAAR_1.username}",
                        "reden": "fakeLijstVerdelenReason",
                        "screenEventResourceId": "$uniqueResourceId"
                    }
                    """.trimIndent(),
                    testUser = COORDINATOR_1
                )

                then(
                    """the existing zaak is still assigned and reported as updated, the unknown zaak gets no event,
                    and the final 'zaken verdelen' screen event reports one failed zaak"""
                ) {
                    lijstVerdelenResponse.code shouldBe HTTP_NO_CONTENT
                    eventually(10.seconds) {
                        with(zakenVerdelenScreenEventStreamListener) {
                            screenEventsFor(SCREEN_EVENT_TYPE_ZAKEN_VERDELEN, zaakUuid).single().getString("opcode") shouldBe "UPDATED"
                            screenEventsFor(SCREEN_EVENT_TYPE_ZAKEN_VERDELEN, unknownZaakUuid) shouldBe emptyList()
                            screenEventsFor(SCREEN_EVENT_TYPE_ZAKEN_VERDELEN, uniqueResourceId).single()
                                .getJSONObject("objectId").getString("detail") shouldBe "1"
                        }
                        with(zacClient.retrieveZaak(zaakUUID = zaakUuid, testUser = RAADPLEGER_1)) {
                            code shouldBe HTTP_OK
                            JSONObject(bodyAsString).getJSONObject("behandelaar").getString("username") shouldBe
                                BEHANDELAAR_1.username
                        }
                    }
                }
            }
        }
    }

    context("Assigning a zaak to the logged-in user from the list") {
        given(
            """
        A zaak which has not been assigned to the currently logged in user, 
        and a behandelaar authorised for this zaaktype is logged in
        """
        ) {
            val (_, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                testUser = BEHANDELAAR_1
            )

            `when`("the 'assign to logged-in user from list' endpoint is called for the zaak") {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zaken/lijst/toekennen/mij",
                    requestBodyAsString = """{
                        "zaakUUID": "$zaakUuid",
                        "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                        "reden": "fakeAssignToMeFromListReason"
                    }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )
                then(
                    "the response should be a 200 HTTP response with the expected zaak data"
                ) {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    with(responseBody) {
                        shouldContainJsonKeyValue("uuid", zaakUuid.toString())
                        JSONObject(this).getJSONObject("behandelaar").apply {
                            getString("username") shouldBe BEHANDELAAR_1.username
                            getString("naam") shouldBe BEHANDELAAR_1.displayName
                        }
                    }
                }
                and("the zaak should be assigned to the user") {
                    with(
                        zacClient.retrieveZaak(
                            zaakUUID = zaakUuid,
                            testUser = RAADPLEGER_1
                        )
                    ) {
                        code shouldBe HTTP_OK
                        JSONObject(bodyAsString).getJSONObject("behandelaar").apply {
                            getString("username") shouldBe BEHANDELAAR_1.username
                            getString("naam") shouldBe BEHANDELAAR_1.displayName
                        }
                    }
                }
            }
        }
    }

    context("Releasing zaken from the list") {
        given(
            """Two zaken that have been assigned, and a coordinator authorized for the zaaktypes of these zaken
            who is logged in and has a screen event stream that receives the 'zaken vrijgeven' screen events which the
            asynchronous 'release zaken from list' job sends to the coordinator who started it"""
        ) {
            val uniqueResourceId = UUID.randomUUID()
            val screenEventStreamTestListener = ScreenEventStreamTestListener()
            itestHttpClient.connectNewScreenEventStream(
                url = ItestConfiguration.ZAC_SCREEN_EVENTS_URI,
                listener = screenEventStreamTestListener,
                testUser = COORDINATOR_1
            )
            eventually(10.seconds) { screenEventStreamTestListener.isOpen shouldBe true }

            `when`("the 'lijst vrijgeven' endpoint is called for the zaken") {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zaken/lijst/vrijgeven",
                    requestBodyAsString = """{
                        "uuids": [ "$zaak1UUID", "$zaak2UUID"],
                        "reden": "fakeLijstVrijgevenReason",
                        "screenEventResourceId": "$uniqueResourceId"
                    }""",
                    testUser = COORDINATOR_1
                )
                then(
                    """the response should be a 204 HTTP response, eventually a 'zaken vrijgeven' screen event
                    should be received for each zaak and for the batch without failed zaken, and the zaken should be
                    released from the user but should still be assigned to the previously assigned groups"""
                ) {
                    response.code shouldBe HTTP_NO_CONTENT
                    // the backend process is asynchronous, so we need to wait a bit until the zaken are assigned
                    eventually(20.seconds) {
                        with(screenEventStreamTestListener) {
                            listOf(zaak1UUID, zaak2UUID).forEach { zaakUuid ->
                                screenEventsFor(SCREEN_EVENT_TYPE_ZAKEN_VRIJGEVEN, zaakUuid).single().getString("opcode") shouldBe "UPDATED"
                            }
                            screenEventsFor(SCREEN_EVENT_TYPE_ZAKEN_VRIJGEVEN, uniqueResourceId).single()
                                .getJSONObject("objectId").getString("detail") shouldBe "0"
                        }
                        with(
                            zacClient.retrieveZaak(
                                zaakUUID = zaak1UUID,
                                testUser = RAADPLEGER_1
                            )
                        ) {
                            code shouldBe HTTP_OK
                            JSONObject(bodyAsString).apply {
                                getJSONObject("groep").apply {
                                    getString("id") shouldBe GROUP_BEHANDELAARS_TEST_1.name
                                    getString("naam") shouldBe GROUP_BEHANDELAARS_TEST_1.description
                                }
                                has("behandelaar") shouldBe false
                            }
                        }
                        with(
                            zacClient.retrieveZaak(
                                zaakUUID = zaak2UUID,
                                testUser = RAADPLEGER_1
                            )
                        ) {
                            code shouldBe HTTP_OK
                            JSONObject(bodyAsString).apply {
                                getJSONObject("groep").apply {
                                    getString("id") shouldBe GROUP_BEHANDELAARS_TEST_1.name
                                    getString("naam") shouldBe GROUP_BEHANDELAARS_TEST_1.description
                                }
                                has("behandelaar") shouldBe false
                            }
                        }
                    }
                }
            }
        }
    }

    context("Releasing the behandelaar of a zaak with the 'update zaak' endpoint") {
        given("a zaak that is assigned to a group and a behandelaar") {
            val (_, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_3_UUID,
                group = GROUP_BEHANDELAARS_TEST_1,
                testUser = BEHANDELAAR_1,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName
            )
            val groupFields = """
                "groep": {
                    "id": "${GROUP_BEHANDELAARS_TEST_1.name}",
                    "naam": "${GROUP_BEHANDELAARS_TEST_1.description}"
                }
            """.trimIndent()

            `when`("the 'update zaak' endpoint is called with the group but without a behandelaar") {
                val response = updateZaak(zaakUuid = zaakUuid, zaakFields = groupFields, testUser = BEHANDELAAR_1)

                then("the zaak keeps its behandelaar") {
                    logger.info { "Response: ${response.bodyAsString}" }
                    response.code shouldBe HTTP_OK
                    with(zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1)) {
                        code shouldBe HTTP_OK
                        JSONObject(bodyAsString).getJSONObject("behandelaar")
                            .getString("username") shouldBe BEHANDELAAR_1.username
                    }
                }
            }

            `when`("the 'update zaak' endpoint is called with the group and with the behandelaar released") {
                val response = itestHttpClient.performPatchRequest(
                    url = "$ZAC_API_URI/zaken/zaak/$zaakUuid",
                    requestBodyAsString = """
                        {
                            "zaak": { $groupFields },
                            "reden": "fakeReason",
                            "isBehandelaarVrijgegeven": true
                        }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )

                then("the zaak no longer has a behandelaar and is still assigned to the group") {
                    logger.info { "Response: ${response.bodyAsString}" }
                    response.code shouldBe HTTP_OK
                    with(zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1)) {
                        code shouldBe HTTP_OK
                        JSONObject(bodyAsString).apply {
                            has("behandelaar") shouldBe false
                            getJSONObject("groep").getString("id") shouldBe GROUP_BEHANDELAARS_TEST_1.name
                        }
                    }
                }
            }
        }
    }

    context("Listing afzenders for a zaak") {
        given(
            """
            A CMMN zaak has been created and a behandelaar authorized for this zaaktype is logged in
            """
        ) {
            `when`("the list afzenders voor zaak endpoint is called by an authorized behandelaar") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaken/zaak/$zaak2UUID/afzender",
                    testUser = BEHANDELAAR_1
                )
                then("the response should be a 200 HTTP response with the list of afzenders") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                }
            }
            `when`("the list afzenders voor zaak endpoint is called by a user not authorized for the zaaktype") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaken/zaak/$zaak2UUID/afzender",
                    testUser = BEHANDELAAR_2
                )
                then("the response should be a 403 HTTP response") {
                    response.code shouldBe HTTP_FORBIDDEN
                }
            }
        }
    }

    context("Downloading a BPMN process diagram") {
        given(
            """
            A BPMN zaak has been created and a behandelaar authorized for this zaaktype is logged in
            """
        ) {
            val (_, bpmnZaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_BPMN_TEST_1_UUID,
                testUser = BEHANDELAAR_1
            )

            `when`("the download process diagram endpoint is called by an authorized behandelaar") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaken/$bpmnZaakUuid/process-diagram",
                    testUser = BEHANDELAAR_1
                )
                then("the response should be a 200 HTTP response with the process diagram") {
                    response.code shouldBe HTTP_OK
                }
            }
            `when`("the download process diagram endpoint is called by a user not authorized for the zaaktype") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaken/$bpmnZaakUuid/process-diagram",
                    testUser = BEHANDELAAR_2
                )
                then("the response should be a 403 HTTP response") {
                    response.code shouldBe HTTP_FORBIDDEN
                }
            }
        }
    }

    context("Reading a zaakspecifiek geautoriseerde zaak") {
        given(
            """
            A CMMN zaak of a zaaktype that supports zaakspecifieke autorisatie has been marked
            as zaakspecifiek geautoriseerd
            """
        ) {
            val (_, geautoriseerdeZaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                testUser = BEHANDELAAR_1
            )
            openZaakClient.createZaakeigenschap(
                zaakUUID = geautoriseerdeZaakUuid,
                zaaktypeUUID = ZAAKTYPE_CMMN_TEST_2_UUID,
                eigenschapNaam = "ZAAK_GEAUTORISEERD",
                waarde = "true"
            )

            `when`(
                "the zaak is read by a behandelaar authorized for the zaaktype but without the " +
                    "zaakspecifiek_geautoriseerd application role"
            ) {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaken/zaak/$geautoriseerdeZaakUuid",
                    testUser = BEHANDELAAR_1
                )
                then("the response should be a 403 HTTP response") {
                    response.code shouldBe HTTP_FORBIDDEN
                }
            }
            `when`("the zaak is read by a user holding the zaakspecifiek_autorisatie_behandelaar role") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaken/zaak/$geautoriseerdeZaakUuid",
                    testUser = ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1
                )
                then("the response should be a 200 HTTP response") {
                    response.code shouldBe HTTP_OK
                }
            }
        }
    }

    context("Activating zaakspecifieke autorisatie on a zaak") {
        given("a zaak of a zaakspecifiek autoriseerbaar zaaktype with the logged-in user as behandelaar") {
            val (zaakIdentificatie, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                group = GROUP_BEHANDELAARS_TEST_1,
                indexZaak = true,
                testUser = BEHANDELAAR_1,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName
            )

            `when`("the behandelaar marks the zaak as zaakspecifiek geautoriseerd") {
                val response = markZaakspecifiekGeautoriseerd(zaakUuid, BEHANDELAAR_1)

                then("the zaak is marked and reports itself as zaakspecifiek geautoriseerd") {
                    logger.info { "Response: ${response.bodyAsString}" }
                    response.code shouldBe HTTP_OK
                    JSONObject(response.bodyAsString).getBoolean("isZaakspecifiekGeautoriseerd") shouldBe true
                }

                and("the behandelaar still reads the zaak without holding the zaakspecifiek_geautoriseerd role") {
                    with(zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1)) {
                        code shouldBe HTTP_OK
                        JSONObject(bodyAsString).getJSONObject("rechten").getBoolean("canLezen") shouldBe true
                    }
                }

                and("the behandelaar still finds the zaak in a werklijst, because activation reindexes it") {
                    eventually(30.seconds) {
                        with(findZaakInWerklijst(zaakIdentificatie, BEHANDELAAR_1)) {
                            code shouldBe HTTP_OK
                            JSONObject(bodyAsString).getInt("totaal") shouldBe 1
                        }
                    }
                }

                and("a colleague with an application role for the zaaktype but no flag cannot open or find it") {
                    zacClient.retrieveZaak(zaakUuid, COORDINATOR_1).code shouldBe HTTP_FORBIDDEN
                    eventually(30.seconds) {
                        with(findZaakInWerklijst(zaakIdentificatie, COORDINATOR_1)) {
                            code shouldBe HTTP_OK
                            JSONObject(bodyAsString).getInt("totaal") shouldBe 0
                        }
                    }
                }

                and("an employee holding the zaakspecifiek_geautoriseerd role reaches it") {
                    zacClient.retrieveZaak(zaakUuid, ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1).code shouldBe HTTP_OK
                }

                and("a recordmanager granted that role through the PABC mapping reaches and finds it too") {
                    zacClient.retrieveZaak(zaakUuid, RECORDMANAGER_1).code shouldBe HTTP_OK
                    eventually(30.seconds) {
                        with(findZaakInWerklijst(zaakIdentificatie, RECORDMANAGER_1)) {
                            code shouldBe HTTP_OK
                            JSONObject(bodyAsString).getInt("totaal") shouldBe 1
                        }
                    }
                }

                and("the zaak history shows the marking under the label 'zaakspecifiekGeautoriseerd' with the reden") {
                    val response = itestHttpClient.performGetRequest(
                        url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/historie",
                        testUser = BEHANDELAAR_1
                    )
                    response.code shouldBe HTTP_OK
                    val markingEntry = JSONArray(response.bodyAsString)
                        .run { (0 until length()).map(::getJSONObject) }
                        .single { it.getString("attribuutLabel") == "zaakspecifiekGeautoriseerd" }
                    markingEntry.getString("actie") shouldBe "GEKOPPELD"
                    markingEntry.isNull("oudeWaarde") shouldBe true
                    markingEntry.isNull("nieuweWaarde") shouldBe true
                    markingEntry.getString("toelichting") shouldBe "fakeReason"
                }

                and("marking the already marked zaak again is accepted and creates no second marking") {
                    markZaakspecifiekGeautoriseerd(zaakUuid, BEHANDELAAR_1).code shouldBe HTTP_OK
                    val zaakeigenschappen = JSONArray(
                        openZaakClient.getZaakeigenschappenForZaak(zaakUuid).bodyAsString
                    )
                    (0 until zaakeigenschappen.length())
                        .map(zaakeigenschappen::getJSONObject)
                        .count { it.getString("naam") == "ZAAK_GEAUTORISEERD" } shouldBe 1
                }
            }

            `when`("an attempt is made to release the zaak") {
                val response = itestHttpClient.performPatchRequest(
                    url = "$ZAC_API_URI/zaken/toekennen",
                    requestBodyAsString = """
                        {
                            "zaakUUID": "$zaakUuid",
                            "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                            "reden": "fakeReason"
                        }
                    """.trimIndent(),
                    testUser = BEHANDELAAR_1
                )

                then("the request is refused with its own error code and the zaak keeps its behandelaar") {
                    response.code shouldBe HTTP_BAD_REQUEST
                    JSONObject(response.bodyAsString).getString("message") shouldBe
                        "msg.error.zaakspecifiek.geautoriseerde.zaak.cannot.be.released"
                    behandelaarRolUuid(zaakUuid).shouldNotBeNull()
                }
            }
        }

        given("a zaak of a zaaktype that is not zaakspecifiek autoriseerbaar") {
            val (_, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_3_UUID,
                group = GROUP_BEHANDELAARS_TEST_1,
                testUser = BEHANDELAAR_1,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName
            )

            `when`("the behandelaar tries to mark the zaak as zaakspecifiek geautoriseerd") {
                val response = markZaakspecifiekGeautoriseerd(zaakUuid, BEHANDELAAR_1)

                then("the request is refused with its own error code and the zaak is left unmarked") {
                    response.code shouldBe HTTP_BAD_REQUEST
                    JSONObject(response.bodyAsString).getString("message") shouldBe
                        "msg.error.zaaktype.not.zaakspecifiek-autoriseerbaar"
                    JSONObject(zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1).bodyAsString)
                        .getBoolean("isZaakspecifiekGeautoriseerd") shouldBe false
                }
            }
        }

        given("a zaak of a zaakspecifiek autoriseerbaar zaaktype without a behandelaar") {
            val (_, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                group = GROUP_BEHANDELAARS_TEST_1,
                testUser = BEHANDELAAR_1
            )

            `when`("an employee tries to mark the zaak as zaakspecifiek geautoriseerd") {
                val response = markZaakspecifiekGeautoriseerd(zaakUuid, BEHANDELAAR_1)

                then("the request is refused with its own error code and the zaak is left unmarked") {
                    response.code shouldBe HTTP_BAD_REQUEST
                    JSONObject(response.bodyAsString).getString("message") shouldBe
                        "msg.error.zaak.without.behandelaar.cannot.be.marked"
                    JSONObject(zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1).bodyAsString)
                        .getBoolean("isZaakspecifiekGeautoriseerd") shouldBe false
                }
            }
        }

        given("a zaak of a zaakspecifiek autoriseerbaar zaaktype whose behandelaar is someone else") {
            val (_, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                group = GROUP_BEHANDELAARS_TEST_1,
                testUser = BEHANDELAAR_1,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName
            )

            `when`(
                "an employee who is neither the behandelaar nor a flag holder tries to mark the zaak"
            ) {
                val response = markZaakspecifiekGeautoriseerd(zaakUuid, COORDINATOR_1)

                then("the request is refused, either by the policy or by the activation rule") {
                    response.code shouldBeIn listOf(HTTP_BAD_REQUEST, HTTP_FORBIDDEN)
                    JSONObject(zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1).bodyAsString)
                        .getBoolean("isZaakspecifiekGeautoriseerd") shouldBe false
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak whose behandelaar is removed outside ZAC") {
            val (_, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                group = GROUP_BEHANDELAARS_TEST_1,
                testUser = BEHANDELAAR_1,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName
            )
            markZaakspecifiekGeautoriseerd(zaakUuid, BEHANDELAAR_1).code shouldBe HTTP_OK
            behandelaarRolUuid(zaakUuid)?.let(openZaakClient::deleteRol)

            `when`("a recordmanager who holds the flag through the PABC mapping opens the zaak") {
                val response = zacClient.retrieveZaak(zaakUuid, RECORDMANAGER_1)

                then("the zaak is reachable, so it is not lost") {
                    response.code shouldBe HTTP_OK
                }

                and("the recordmanager can assign a new behandelaar, who then reaches it without the flag") {
                    itestHttpClient.performPatchRequest(
                        url = "$ZAC_API_URI/zaken/toekennen",
                        requestBodyAsString = """
                            {
                                "zaakUUID": "$zaakUuid",
                                "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}",
                                "behandelaarGebruikersnaam": "${BEHANDELAAR_1.username}",
                                "reden": "fakeReason"
                            }
                        """.trimIndent(),
                        testUser = RECORDMANAGER_1
                    ).code shouldBe HTTP_OK

                    with(zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1)) {
                        code shouldBe HTTP_OK
                        JSONObject(bodyAsString).getJSONObject("rechten").getBoolean("canLezen") shouldBe true
                    }
                }
            }
        }
    }

    context("Removing the zaakspecifieke autorisatie of a zaak") {
        given(
            """
            a zaakspecifiek geautoriseerde zaak with behandelaar BEHANDELAAR_1 and BEHANDELAAR_1_EN_BRP_ZOEKER_2 as
            zaakspecifiek geautoriseerde medewerker
            """
        ) {
            val (zaakIdentificatie, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                group = GROUP_BEHANDELAARS_TEST_1,
                indexZaak = true,
                testUser = BEHANDELAAR_1,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName
            )
            markZaakspecifiekGeautoriseerd(zaakUuid, BEHANDELAAR_1).code shouldBe HTTP_OK
            itestHttpClient.performJSONPostRequest(
                url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/zaakspecifiek-geautoriseerde-medewerkers",
                requestBodyAsString = """
                    { "groepId": "${GROUP_BEHANDELAARS_TEST_1.name}", "medewerkerId": "${BEHANDELAAR_1_EN_BRP_ZOEKER_2.username}" }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            ).code shouldBe HTTP_OK

            `when`("the zaakspecifiek geautoriseerde medewerker removes the marking") {
                val response = updateZaak(
                    zaakUuid = zaakUuid,
                    zaakFields = """"omschrijving": "itestOmschrijving", "isZaakspecifiekGeautoriseerd": false""",
                    testUser = BEHANDELAAR_1_EN_BRP_ZOEKER_2
                )

                then("the zaak reports itself as no longer zaakspecifiek geautoriseerd") {
                    logger.info { "Response: ${response.bodyAsString}" }
                    response.code shouldBe HTTP_OK
                    JSONObject(response.bodyAsString).getBoolean("isZaakspecifiekGeautoriseerd") shouldBe false
                }

                and("the marking and the zaakspecifiek geautoriseerde medewerker rol are gone, the behandelaar stays") {
                    val zaakeigenschappen = JSONArray(openZaakClient.getZaakeigenschappenForZaak(zaakUuid).bodyAsString)
                    (0 until zaakeigenschappen.length())
                        .map(zaakeigenschappen::getJSONObject)
                        .count { it.getString("naam") == "ZAAK_GEAUTORISEERD" } shouldBe 0
                    rolIdentificaties(
                        rollenForZaak(zaakUuid),
                        ROLTYPE_NAME_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER,
                        "medewerker"
                    ) shouldBe emptySet()
                    rolIdentificaties(rollenForZaak(zaakUuid), ROLTYPE_NAME_BEHANDELAAR, "medewerker") shouldBe
                        setOf(BEHANDELAAR_1.username)
                }

                and("a colleague with an application role for the zaaktype opens and finds the zaak again") {
                    zacClient.retrieveZaak(zaakUuid, COORDINATOR_1).code shouldBe HTTP_OK
                    eventually(30.seconds) {
                        with(findZaakInWerklijst(zaakIdentificatie, COORDINATOR_1)) {
                            code shouldBe HTTP_OK
                            JSONObject(bodyAsString).getInt("totaal") shouldBe 1
                        }
                    }
                }

                and("the zaakhistorie shows that the zaakspecifiek geautoriseerde medewerker was ontkoppeld with the reden") {
                    itestHttpClient.performGetRequest(
                        url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/historie",
                        testUser = BEHANDELAAR_1
                    ).let { historieResponse ->
                        historieResponse.code shouldBe HTTP_OK
                        JSONArray(historieResponse.bodyAsString).let { lines ->
                            (0 until lines.length())
                                .map(lines::getJSONObject)
                                .filter { it.getString("attribuutLabel") == ROLTYPE_NAME_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER }
                                .map { listOf(it.getString("actie"), it.optString("oudeWaarde"), it.optString("toelichting")) }
                        } shouldContain listOf("ONTKOPPELD", BEHANDELAAR_1_EN_BRP_ZOEKER_2.displayName, "fakeReason")
                    }
                }
            }

            `when`("the behandelaar marks the zaak again") {
                val response = markZaakspecifiekGeautoriseerd(zaakUuid, BEHANDELAAR_1)

                then("the earlier zaakspecifiek geautoriseerde medewerker does not get access back") {
                    response.code shouldBe HTTP_OK
                    rolIdentificaties(
                        rollenForZaak(zaakUuid),
                        ROLTYPE_NAME_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER,
                        "medewerker"
                    ) shouldBe emptySet()
                    zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1_EN_BRP_ZOEKER_2).code shouldBe HTTP_FORBIDDEN
                }
            }
        }
    }

    context("Handing a zaakspecifiek geautoriseerde zaak over to another behandelaar") {
        given(
            """
            a zaakspecifiek geautoriseerde zaak whose behandelaar does not hold the
            zaakspecifiek_geautoriseerd application role
            """
        ) {
            val handoverReason = "fakeHandoverReason"
            val handBackReason = "fakeHandBackReason"
            val (zaakIdentificatie, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                group = GROUP_BEHANDELAARS_TEST_1,
                indexZaak = true,
                testUser = BEHANDELAAR_1,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName
            )
            markZaakspecifiekGeautoriseerd(zaakUuid, BEHANDELAAR_1).code shouldBe HTTP_OK

            `when`("the behandelaar hands the zaak over to a behandelaar of another group") {
                val response = assignZaak(
                    zaakUuid = zaakUuid,
                    group = GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1,
                    behandelaar = ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1,
                    reason = handoverReason,
                    testUser = BEHANDELAAR_1
                )

                then("the zaak is assigned to the new behandelaar, who can read it") {
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    response.code shouldBe HTTP_OK
                    JSONObject(responseBody).getJSONObject("behandelaar").getString("username") shouldBe
                        ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.username
                    zacClient.retrieveZaak(zaakUuid, ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1).code shouldBe HTTP_OK
                }

                and("the previous behandelaar keeps reading it as a zaakspecifiek geautoriseerde medewerker") {
                    openZaakRollen(zaakUuid) shouldBe OpenZaakRollen(
                        behandelaarIds = setOf(ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.username),
                        geautoriseerdeIds = setOf(BEHANDELAAR_1.username),
                        groepIds = setOf(GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1.name)
                    )
                    with(zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1)) {
                        code shouldBe HTTP_OK
                        JSONObject(bodyAsString).getJSONObject("rechten").getBoolean("canLezen") shouldBe true
                    }
                }

                and("the previous behandelaar still finds the reindexed zaak in a werklijst") {
                    eventually(30.seconds) {
                        with(findZaakInWerklijst(zaakIdentificatie, BEHANDELAAR_1)) {
                            code shouldBe HTTP_OK
                            with(JSONObject(bodyAsString)) {
                                getInt("totaal") shouldBe 1
                                getJSONArray("resultaten").getJSONObject(0)
                                    .getString("behandelaarGebruikersnaam") shouldBe
                                    ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.username
                            }
                        }
                    }
                }

                and("neither the previous nor the new behandelaar is listed as a betrokkene") {
                    with(
                        itestHttpClient.performGetRequest(
                            url = "$ZAC_API_URI/zaken/zaak/$zaakUuid/betrokkene",
                            testUser = BEHANDELAAR_1
                        )
                    ) {
                        code shouldBe HTTP_OK
                        val responseBody = bodyAsString
                        logger.info { "Response: $responseBody" }
                        responseBody shouldNotContain BEHANDELAAR_1.username
                        responseBody shouldNotContain ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.username
                        responseBody shouldNotContain ROLTYPE_NAME_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER
                    }
                }

                and("the zaak history records the rol changes that together make up the handover") {
                    val handoverHistory = zaakHistoryEntries(zaakUuid, BEHANDELAAR_1)
                        .filter { it.optString("toelichting") == handoverReason }
                        .map {
                            listOf(
                                it.optString("actie"),
                                it.optString("attribuutLabel"),
                                it.optString("oudeWaarde"),
                                it.optString("nieuweWaarde")
                            )
                        }
                    logger.info { "Handover history entries: $handoverHistory" }

                    handoverHistory shouldContainAll listOf(
                        listOf(
                            "GEKOPPELD",
                            ROLTYPE_NAME_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER,
                            "",
                            BEHANDELAAR_1.displayName
                        ),
                        listOf("ONTKOPPELD", ROLTYPE_NAME_BEHANDELAAR, BEHANDELAAR_1.displayName, ""),
                        listOf(
                            "GEKOPPELD",
                            ROLTYPE_NAME_BEHANDELAAR,
                            "",
                            ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.displayName
                        )
                    )
                }
            }

            `when`("the new behandelaar hands the zaak back to the original behandelaar") {
                val response = assignZaak(
                    zaakUuid = zaakUuid,
                    group = GROUP_BEHANDELAARS_TEST_1,
                    behandelaar = BEHANDELAAR_1,
                    reason = handBackReason,
                    testUser = ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1
                )

                then("the original behandelaar is the behandelaar again") {
                    response.code shouldBe HTTP_OK
                    JSONObject(response.bodyAsString).getJSONObject("behandelaar").getString("username") shouldBe
                        BEHANDELAAR_1.username
                }

                and(
                    """
                    the behandelaar that is replaced is granted an individual authorisation in turn,
                    while the original behandelaar gives up theirs
                    """
                ) {
                    openZaakRollen(zaakUuid) shouldBe OpenZaakRollen(
                        behandelaarIds = setOf(BEHANDELAAR_1.username),
                        geautoriseerdeIds = setOf(ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.username),
                        groepIds = setOf(GROUP_BEHANDELAARS_TEST_1.name)
                    )
                }
            }

            `when`("the zaak is handed over to the other behandelaar a second time") {
                val response = assignZaak(
                    zaakUuid = zaakUuid,
                    group = GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1,
                    behandelaar = ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1,
                    reason = handoverReason,
                    testUser = BEHANDELAAR_1
                )

                then("each behandelaar holds either the behandelaar rol or an individual authorisation, never both") {
                    response.code shouldBe HTTP_OK
                    openZaakRollen(zaakUuid) shouldBe OpenZaakRollen(
                        behandelaarIds = setOf(ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.username),
                        geautoriseerdeIds = setOf(BEHANDELAAR_1.username),
                        groepIds = setOf(GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1.name)
                    )
                }
            }
        }
    }

    context("Open Zaak rollen after switching behandelaars of a zaakspecifiek geautoriseerde zaak") {
        data class Switch(
            val behandelaar: TestUser,
            val group: TestGroup
        )

        data class HandoverCase(
            val description: String,
            val switches: List<Switch>,
            val expected: List<OpenZaakRollen>
        )

        fun rollen(
            behandelaar: TestUser,
            group: TestGroup,
            vararg geautoriseerd: TestUser
        ) = OpenZaakRollen(
            behandelaarIds = setOf(behandelaar.username),
            geautoriseerdeIds = geautoriseerd.map { it.username }.toSet(),
            groepIds = setOf(group.name)
        )

        val behandelaarA = BEHANDELAAR_1
        val groepA = GROUP_BEHANDELAARS_TEST_1
        val behandelaarB = ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1
        val groepB = GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1
        val behandelaarC = BEHANDELAAR_LONG_NAME_TEST
        val groepC = GROUP_BEHANDELAARS_LONG_NAME_TEST

        listOf(
            HandoverCase(
                description = "A → A leaves Open Zaak unchanged",
                switches = listOf(Switch(behandelaarA, groepA)),
                expected = listOf(rollen(behandelaarA, groepA))
            ),
            HandoverCase(
                description = "A → B → B does not grant B a zaakspecifiek geautoriseerde rol",
                switches = listOf(
                    Switch(behandelaarB, groepB),
                    Switch(behandelaarB, groepB)
                ),
                expected = listOf(
                    rollen(behandelaarB, groepB, behandelaarA),
                    rollen(behandelaarB, groepB, behandelaarA)
                )
            ),
            HandoverCase(
                description = "A → B → A: A is behandelaar again and gives up the geautoriseerde rol to B",
                switches = listOf(
                    Switch(behandelaarB, groepB),
                    Switch(behandelaarA, groepA)
                ),
                expected = listOf(
                    rollen(behandelaarB, groepB, behandelaarA),
                    rollen(behandelaarA, groepA, behandelaarB)
                )
            ),
            HandoverCase(
                description = "A → B → C: C is behandelaar, A and B are zaakspecifiek geautoriseerd",
                switches = listOf(
                    Switch(behandelaarB, groepB),
                    Switch(behandelaarC, groepC)
                ),
                expected = listOf(
                    rollen(behandelaarB, groepB, behandelaarA),
                    rollen(behandelaarC, groepC, behandelaarA, behandelaarB)
                )
            ),
            HandoverCase(
                description = "A → B → C → A: A is behandelaar again and no longer zaakspecifiek geautoriseerd",
                switches = listOf(
                    Switch(behandelaarB, groepB),
                    Switch(behandelaarC, groepC),
                    Switch(behandelaarA, groepA)
                ),
                expected = listOf(
                    rollen(behandelaarB, groepB, behandelaarA),
                    rollen(behandelaarC, groepC, behandelaarA, behandelaarB),
                    rollen(behandelaarA, groepA, behandelaarB, behandelaarC)
                )
            ),
            HandoverCase(
                description = "A → B → C → B: B is behandelaar again and no longer zaakspecifiek geautoriseerd",
                switches = listOf(
                    Switch(behandelaarB, groepB),
                    Switch(behandelaarC, groepC),
                    Switch(behandelaarB, groepB)
                ),
                expected = listOf(
                    rollen(behandelaarB, groepB, behandelaarA),
                    rollen(behandelaarC, groepC, behandelaarA, behandelaarB),
                    rollen(behandelaarB, groepB, behandelaarA, behandelaarC)
                )
            )
        ).forEach { handoverCase ->
            given(handoverCase.description) {
                val (_, zaakUuid) = zaakHelper.createZaak(
                    zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                    group = groepA,
                    testUser = behandelaarA,
                    behandelaarId = behandelaarA.username,
                    behandelaarName = behandelaarA.displayName
                )
                markZaakspecifiekGeautoriseerd(zaakUuid, behandelaarA).code shouldBe HTTP_OK

                `when`("the behandelaar is switched according to the case") {
                    then("Open Zaak has the expected behandelaar, geautoriseerde medewerkers and groep after every switch") {
                        var actor = behandelaarA
                        handoverCase.switches.zip(handoverCase.expected).forEach { (switch, expectedRollen) ->
                            assignZaak(
                                zaakUuid = zaakUuid,
                                group = switch.group,
                                behandelaar = switch.behandelaar,
                                reason = "fakeHandoverReason",
                                testUser = actor
                            ).code shouldBe HTTP_OK
                            openZaakRollen(zaakUuid) shouldBe expectedRollen
                            actor = switch.behandelaar
                        }
                    }
                }
            }
        }
    }

    context("Assigning and releasing a zaakspecifiek geautoriseerde zaak from the werkvoorraad") {
        val skippedEventPolling = eventuallyConfig {
            duration = 30.seconds
            interval = 1.seconds
        }

        fun coordinatorScreenEventStreamListener() =
            ScreenEventStreamTestListener().also {
                itestHttpClient.connectNewScreenEventStream(
                    url = ItestConfiguration.ZAC_SCREEN_EVENTS_URI,
                    listener = it,
                    testUser = COORDINATOR_1
                )
            }

        suspend fun createZaakspecifiekGeautoriseerdeZaak(): UUID {
            val (_, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                group = GROUP_BEHANDELAARS_TEST_1,
                testUser = BEHANDELAAR_1,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName
            )
            markZaakspecifiekGeautoriseerd(zaakUuid, BEHANDELAAR_1).code shouldBe HTTP_OK
            return zaakUuid
        }

        given("a zaakspecifiek geautoriseerde zaak with a behandelaar, and a logged-in coordinator") {
            val zaakUuid = createZaakspecifiekGeautoriseerdeZaak()

            `when`("the 'assign zaken from list' endpoint is called with both a group and a behandelaar") {
                val response = itestHttpClient.performPutRequest(
                    url = "$ZAC_API_URI/zaken/lijst/verdelen",
                    requestBodyAsString = """
                        {
                            "uuids": [ "$zaakUuid" ],
                            "groepId": "${GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1.name}",
                            "behandelaarGebruikersnaam": "${ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.username}",
                            "reden": "fakeLijstVerdelenReason"
                        }
                    """.trimIndent(),
                    testUser = COORDINATOR_1
                )

                then("the zaak is assigned to the new behandelaar") {
                    response.code shouldBe HTTP_NO_CONTENT
                    eventually(30.seconds) {
                        with(zacClient.retrieveZaak(zaakUuid, ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1)) {
                            code shouldBe HTTP_OK
                            JSONObject(bodyAsString).getJSONObject("behandelaar").getString("username") shouldBe
                                ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.username
                        }
                    }
                }

                and("the previous behandelaar keeps access as a zaakspecifiek geautoriseerde medewerker") {
                    eventually(30.seconds) {
                        openZaakRollen(zaakUuid) shouldBe OpenZaakRollen(
                            behandelaarIds = setOf(ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAAR_1.username),
                            geautoriseerdeIds = setOf(BEHANDELAAR_1.username),
                            groepIds = setOf(GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1.name)
                        )
                    }
                    zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1).code shouldBe HTTP_OK
                }
            }
        }

        given("a zaakspecifiek geautoriseerde zaak with a behandelaar, and a screen event stream listening for 'zaken verdelen'") {
            val zaakUuid = createZaakspecifiekGeautoriseerdeZaak()
            val screenEventStreamTestListener = coordinatorScreenEventStreamListener()

            `when`("the 'assign zaken from list' endpoint is called with a group but without a behandelaar") {
                then(
                    "the zaak is reported as skipped and keeps both its behandelaar and its group, where the call is " +
                        "repeated until ZAC has registered the screen event stream, because a skipped zaak does not change"
                ) {
                    eventually(skippedEventPolling) {
                        itestHttpClient.performPutRequest(
                            url = "$ZAC_API_URI/zaken/lijst/verdelen",
                            requestBodyAsString = """
                                {
                                    "uuids": [ "$zaakUuid" ],
                                    "groepId": "${GROUP_ZAAKSPECIFIEK_AUTORISATIE_BEHANDELAARS_TEST_1.name}",
                                    "reden": "fakeLijstVerdelenReason"
                                }
                            """.trimIndent(),
                            testUser = COORDINATOR_1
                        ).code shouldBe HTTP_NO_CONTENT
                        screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAKEN_VERDELEN, zaakUuid).forAtLeastOne {
                            it.getString("opcode") shouldBe "SKIPPED"
                        }
                    }
                    with(zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1)) {
                        code shouldBe HTTP_OK
                        JSONObject(bodyAsString).apply {
                            getJSONObject("behandelaar").getString("username") shouldBe BEHANDELAAR_1.username
                            getJSONObject("groep").getString("id") shouldBe GROUP_BEHANDELAARS_TEST_1.name
                        }
                    }
                }
            }
        }

        given(
            """
            another zaakspecifiek geautoriseerde zaak with a behandelaar, and a screen event stream listening for
            'zaken vrijgeven'
            """
        ) {
            val zaakUuid = createZaakspecifiekGeautoriseerdeZaak()
            val screenEventStreamTestListener = coordinatorScreenEventStreamListener()

            `when`("the 'release zaken from list' endpoint is called for the zaak") {
                then("the zaak is reported as skipped and keeps its behandelaar") {
                    // as above, releasing a zaak that is skipped changes nothing, so the call is repeated
                    eventually(skippedEventPolling) {
                        itestHttpClient.performPutRequest(
                            url = "$ZAC_API_URI/zaken/lijst/vrijgeven",
                            requestBodyAsString = """
                                {
                                    "uuids": [ "$zaakUuid" ],
                                    "reden": "fakeLijstVrijgevenReason"
                                }
                            """.trimIndent(),
                            testUser = COORDINATOR_1
                        ).code shouldBe HTTP_NO_CONTENT
                        screenEventStreamTestListener.screenEventsFor(SCREEN_EVENT_TYPE_ZAKEN_VRIJGEVEN, zaakUuid).forAtLeastOne {
                            it.getString("opcode") shouldBe "SKIPPED"
                        }
                    }
                    with(zacClient.retrieveZaak(zaakUuid, BEHANDELAAR_1)) {
                        code shouldBe HTTP_OK
                        JSONObject(bodyAsString).getJSONObject("behandelaar").getString("username") shouldBe
                            BEHANDELAAR_1.username
                    }
                }
            }
        }
    }

    context("Listing zaak warnings") {
        given(
            """
            A zaak that is assigned to myself, with an planned fatal date set on tomorrow 
            which is before today plus the 'fatal date warning window' of the related zaaktype plus one day
            """
        ) {
            val today = nowInZac()
            val yesterday = today.minusDays(1)
            val tomorrow = today.plusDays(1)
            val zaakDescription = "itestZaakDescription-${System.currentTimeMillis()}"
            val (zaakIdentification, zaakUuid) = zaakHelper.createZaak(
                zaaktypeUuid = ZAAKTYPE_CMMN_TEST_2_UUID,
                zaakDescription = zaakDescription,
                startDate = yesterday,
                group = GROUP_BEHANDELAARS_TEST_1,
                testUser = BEHANDELAAR_1,
                behandelaarId = BEHANDELAAR_1.username,
                behandelaarName = BEHANDELAAR_1.displayName
            )
            val response = itestHttpClient.performPatchRequest(
                url = "$ZAC_API_URI/zaken/zaak/$zaakUuid",
                requestBodyAsString = """
                    { 
                        "zaak": {
                            "uiterlijkeEinddatumAfdoening": "$tomorrow"                
                        },
                        "reden": "fakeReason"
                    }
                """.trimIndent(),
                testUser = BEHANDELAAR_1
            )
            response.code shouldBe HTTP_OK

            `when`("the 'list zaak warnings' endpoint is called for the zaak") {
                val response = itestHttpClient.performGetRequest(
                    url = "$ZAC_API_URI/zaken/waarschuwing",
                    testUser = BEHANDELAAR_1
                )
                then("the response should be a 200 HTTP response with the expected zaak") {
                    response.code shouldBe HTTP_OK
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                        [ {
                          "behandelaar" : {
                            "username" : "${BEHANDELAAR_1.username}",
                            "naam" : "${BEHANDELAAR_1.displayName}"
                          },
                          "groep" : {
                            "id" : "${GROUP_BEHANDELAARS_TEST_1.name}",
                            "naam" : "${GROUP_BEHANDELAARS_TEST_1.description}"
                          },
                          "identificatie" : "$zaakIdentification",
                          "omschrijving" : "$zaakDescription",
                          "openstaandeTaken" : {
                            "aantalOpenstaandeTaken" : 0,
                            "taakNamen" : [ ]
                          },
                          "rechten" : {
                            "canAfbreken" : true,
                            "canBehandelen" : true,
                            "canBekijkenZaakdata" : false,
                            "canCreerenDocument" : true,
                            "canHeropenen" : false,
                            "canLezen" : true,
                            "canToekennen" : true,
                            "canToevoegenBagObject" : true,
                            "canToevoegenBetrokkeneBedrijf" : true,
                            "canToevoegenBetrokkenePersoon" : true,
                            "canToevoegenInitiatorBedrijf" : true,
                            "canToevoegenInitiatorPersoon" : true,
                            "canVersturenEmail" : true,
                            "canVersturenOntvangstbevestiging" : true,
                            "canVerwijderenBetrokkene" : true,
                            "canVerwijderenInitiator" : true,
                            "canWijzigen" : true,
                            "canWijzigenDoorlooptijd" : true,
                            "canWijzigenLocatie" : true
                          },
                          "startdatum" : "${yesterday.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))}",
                          "status" : "Intake",
                          "uiterlijkeEinddatumAfdoening" : "${tomorrow.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))}",
                          "zaaktype" : "$ZAAKTYPE_CMMN_TEST_2_DESCRIPTION"
                        } ]                                               
                    """
                }
            }
        }
    }

    context("Creating a zaak with a group and behandelaar whose names are longer than 24 characters") {
        given(
            """
            a Keycloak group with a name of 50 characters and a behandelaar user with a username of 33 characters
            both exist in Keycloak, and an authorised behandelaar is logged in
            """
        ) {
            lateinit var zaakIdentification: String

            `when`("the create zaak endpoint is called with the long-name group and the long-name user as behandelaar") {
                val response = zacClient.createZaak(
                    zaakTypeUUID = ZAAKTYPE_CMMN_TEST_3_UUID,
                    groupId = GROUP_BEHANDELAARS_LONG_NAME_TEST.name,
                    groupName = GROUP_BEHANDELAARS_LONG_NAME_TEST.description,
                    startDate = DATE_TIME_2020_01_01,
                    testUser = BEHANDELAAR_1,
                    behandelaarId = BEHANDELAAR_LONG_NAME_TEST.username,
                    behandelaarName = BEHANDELAAR_LONG_NAME_TEST.displayName
                )
                then("the create response is a 200 HTTP response containing only the zaak identification") {
                    response.code shouldBe HTTP_OK
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    zaakIdentification = JSONObject(responseBody).getString("identificatie")
                    zaakIdentification shouldNotBe null
                }
            }

            `when`("the get zaak endpoint is called for the created zaak") {
                val response = zacClient.retrieveZaak(id = zaakIdentification, testUser = BEHANDELAAR_1)

                then("the response contains the full long group name and behandelaar name") {
                    response.code shouldBe HTTP_OK
                    val responseBody = response.bodyAsString
                    logger.info { "Response: $responseBody" }
                    responseBody shouldEqualJsonIgnoringOrderAndExtraneousFields """
                        {
                          "groep": {
                            "id": "${GROUP_BEHANDELAARS_LONG_NAME_TEST.name}",
                            "naam": "${GROUP_BEHANDELAARS_LONG_NAME_TEST.description}"
                          },
                          "behandelaar": {
                            "username": "${BEHANDELAAR_LONG_NAME_TEST.username}",
                            "naam": "${BEHANDELAAR_LONG_NAME_TEST.displayName}"
                          },
                          "isOpen": true
                        }
                    """.trimIndent()
                }
            }
        }
    }
})
