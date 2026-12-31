/*
 * SPDX-FileCopyrightText: 2023 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.itest.config

import nl.info.zac.itest.util.ZAC_ZONE
import nl.info.zac.itest.util.nowInZac
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.ZonedDateTime
import java.util.UUID

/**
 * These values need to correspond to the test data in the databases of the various services
 * used in the entire integration test flow such as: Keycloak, Objecten, Objecttypen, Open Zaak, ZAC.
 */
object ItestConfiguration {
    private val ZAC_PORT = ItestKindStack.hostPort("zac", 8080)
    private val ZAC_MANAGEMENT_PORT = ItestKindStack.hostPort("zac-management", 9990)
    private val GREENMAIL_API_PORT = ItestKindStack.hostPort("greenmail-api", 18083)

    /**
     * Temporarily increase the HTTP read timeout to 60 seconds to allow for
     * the slow 'document-creation/create-document-attended' endpoint to complete on slower computers.
     * In the long run, we should change this endpoint to be asynchronous.
     */
    const val HTTP_READ_TIMEOUT_SECONDS = 60L

    const val ACTIE_INTAKE_AFRONDEN = "INTAKE_AFRONDEN"
    const val ACTIE_ZAAK_AFHANDELEN = "ZAAK_AFHANDELEN"

    const val BAG_MOCK_BASE_URI = "http://bag-wiremock.local:8080"
    const val BAG_TEST_ADRES_1_IDENTIFICATION = "0363200003761447"
    const val BETROKKENE_TYPE_NATUURLIJK_PERSOON = "NATUURLIJK_PERSOON"
    const val BETROKKENE_IDENTIFICATION_TYPE_BSN = "BSN"
    const val BETROKKENE_IDENTIFICATION_TYPE_VESTIGING = "VN"
    const val BETROKKENE_IDENTIFICATION_TYPE_KVK = "RSIN"
    const val BETROKKENE_ROL_TOEVOEGEN_REDEN = "Toegekend door de medewerker tijdens het behandelen van de zaak"
    const val BRON_ORGANISATIE = "123443210"

    /**
     * The bronorganisatie of the zaken whose changes Open Notificaties sends to ZAC in the itests, as a classic
     * notification and as a CloudEvent. See `scripts/kind/charts/zac-dev/files/opennotificaties/data.yaml`.
     */
    const val NOTIFICATION_CHAIN_BRONORGANISATIE = "100000009"
    const val CONFIG_MAX_FILE_SIZE_IN_MB = 500L
    const val CONFIG_MAX_IN_MEMORY_FILE_SIZE_IN_MB = 10L
    const val CONFIG_GEMEENTE_CODE = "9999"
    const val CONFIG_GEMEENTE_NAAM = "FakeZacGemeente"
    const val COMMUNICATIEKANAAL_TEST_1 = "fakeCommunicatiekanaal1"
    const val COMMUNICATIEKANAAL_TEST_2 = "fakeCommunicatiekanaal2"
    const val FAKE_AUTHOR_NAME = "fakeAuthorName"
    const val FORMULIER_DEFINITIE_AANVULLENDE_INFORMATIE = "AANVULLENDE_INFORMATIE"
    const val HUMAN_TASK_AANVULLENDE_INFORMATIE_NAAM = "Aanvullende informatie"
    const val HUMAN_TASK_TYPE = "HUMAN_TASK"
    const val INFORMATIE_OBJECT_TYPE_BIJLAGE_OMSCHRIJVING = "bijlage"
    const val INFORMATIE_OBJECT_TYPE_BIJLAGE_UUID = "b1933137-94d6-49bc-9e12-afe712512276"
    const val INFORMATIE_OBJECT_TYPE_FACTUUR_OMSCHRIJVING = "factuur"
    const val INFORMATIE_OBJECT_TYPE_FACTUUR_UUID = "eca3ae33-c9f1-4136-a48a-47dc3f4aaaf5"
    val KEYCLOAK_HOSTNAME_URL = "http://localhost:${ItestKindStack.hostPort("keycloak", 8081)}"
    val KEYCLOAK_HEALTH_READY_URL = "http://localhost:${ItestKindStack.hostPort("keycloak-management", 9001)}/health/ready"
    const val KEYCLOAK_REALM = "zaakafhandelcomponent"
    const val KEYCLOAK_CLIENT = "zaakafhandelcomponent"
    const val KEYCLOAK_CLIENT_SECRET = "keycloakZaakafhandelcomponentClientSecret"
    const val KVK_MOCK_BASE_URI = "http://kvk-wiremock:8080"
    const val OBJECT_PRODUCTAANVRAAG_1_UUID = "9dbed186-89ca-48d7-8c6c-f9995ceb8e27"
    const val OBJECT_PRODUCTAANVRAAG_1_BRON_KENMERK = "f8534f13-0669-4d4d-a364-6b6c4ad3d243"
    const val OBJECT_PRODUCTAANVRAAG_2_UUID = "f1f6f670-fda8-4e98-81a6-6528937f10ee"
    const val OBJECT_PRODUCTAANVRAAG_3_UUID = "5658d286-9a84-4cde-b9af-6771bd599a06"
    const val OBJECT_PRODUCTAANVRAAG_3_BRON_KENMERK = "testFormulierKenmerkRequestSpecificEmailAddress1"
    const val OBJECT_PRODUCTAANVRAAG_4_UUID = "ce567a95-8b3b-4a14-8cba-122e450e1c57"
    const val OBJECT_PRODUCTAANVRAAG_4_BRON_KENMERK = "testFormulierKenmerkRequestSpecificEmailAddress2"
    const val OBJECT_PRODUCTAANVRAAG_5_UUID = "b1c2d3e4-f5a6-7890-bcde-f12345678901"
    const val OBJECT_PRODUCTAANVRAAG_5_BRON_KENMERK = "testFormulierKenmerkSavedPreferredAddress"
    const val OBJECT_PRODUCTAANVRAAG_BPMN_1_UUID = "fb6b2c0e-f745-4725-ae27-2317f0cfbfc4"
    const val OBJECT_PRODUCTAANVRAAG_BPMN_1_BRON_KENMERK = "c7e9e087-853d-4b16-9750-fddd7c0b9b0d"
    const val OBJECT_PRODUCTAANVRAAG_VESTIGINGS_ONLY_UUID = "0403f494-7804-4b6a-a2a7-41fdcc8ad5fc"
    const val OBJECT_PRODUCTAANVRAAG_COMBO_UUID = "225da1ce-f528-4a2c-b87d-c8c58fd2aca1"
    const val OBJECT_PRODUCTAANVRAAG_COMBO_BRON_KENMERK = "kvk-vestiging-combo-12345678-000012345678"
    const val OBJECT_PRODUCTAANVRAAG_INBOX_ONLY_1_UUID = "b2f6c1d4-a5e7-4890-bcde-f01234567890"
    const val OBJECT_PRODUCTAANVRAAG_INBOX_ONLY_2_UUID = "c3d7e2f5-b6f8-5901-cdef-012345678901"
    const val PRODUCTAANVRAAG_TYPE_INBOX_ONLY = "inbox-only-productaanvraag-type"
    const val OBJECT_PRODUCTAANVRAAG_CONCURRENT_UUID = "d4e8f3a6-c7a9-6012-def0-123456789012"
    const val PRODUCTAANVRAAG_TYPE_CONCURRENT_NOTIFICATIONS = "concurrent-notifications-productaanvraag-type"
    const val OBJECTS_BASE_URI = "http://open-object.local:8000"
    const val OBJECTTYPE_UUID_PRODUCTAANVRAAG_DIMPACT = "021f685e-9482-4620-b157-34cd4003da6b"
    const val OFFICE_CONVERTER_BASE_URI = "http://office-converter:3000"
    const val OPEN_FORMULIEREN_PRODUCTAANVRAAG_FORMULIER_2_BRON_KENMERK = "dca40822-5eb3-4acc-b915-7b020041ad55"
    const val OPEN_FORMULIEREN_FORMULIER_BRON_NAAM = "open-forms"
    const val OPEN_NOTIFICATIONS_API_SECRET_KEY = "openNotificatiesApiSecretKey"
    const val OPEN_ZAAK_BASE_URI = "http://openzaak.local:8000"
    val OPEN_ZAAK_EXTERNAL_PORT = ItestKindStack.hostPort("openzaak", 8001)
    val OPEN_ZAAK_EXTERNAL_URI = "http://localhost:$OPEN_ZAAK_EXTERNAL_PORT"
    const val OPEN_ZAAK_CLIENT_ID = "zac-client"
    const val OPEN_ZAAK_CLIENT_SECRET = "openzaakZaakafhandelcomponentClientSecret"
    const val PABC_CLIENT_BASE_URI = "http://pabc-api:8000"
    const val PABC_API_KEY = "zac-test-api-key"
    const val PRODUCTAANVRAAG_TYPE_1 = "productaanvraag-type-1"
    const val PRODUCTAANVRAAG_TYPE_2 = "productaanvraag-type-2"
    const val PRODUCTAANVRAAG_TYPE_3 = "productaanvraag-type-3"
    const val PRODUCTAANVRAAG_TYPE_4 = "productaanvraag-type-4"
    const val PRODUCTAANVRAAG_ZAAKGEGEVENS_GEOMETRY_LATITUDE = 52.08968250760225
    const val PRODUCTAANVRAAG_ZAAKGEGEVENS_GEOMETRY_LONGITUDE = 5.114358701512936
    const val REFERENCE_TABLE_ADVIES_CODE = "ADVIES"
    const val REFERENCE_TABLE_ADVIES_NAME = "Advies"
    const val REFERENCE_TABLE_AFZENDER_CODE = "AFZENDER"
    const val REFERENCE_TABLE_AFZENDER_NAME = "Afzender"
    const val REFERENCE_TABLE_COMMUNICATIEKANAAL_CODE = "COMMUNICATIEKANAAL"
    const val REFERENCE_TABLE_COMMUNICATIEKANAAL_NAME = "Communicatiekanaal"
    const val REFERENCE_TABLE_SERVER_ERROR_ERROR_PAGINA_TEKST_CODE = "SERVER_ERROR_ERROR_PAGINA_TEKST"
    const val REFERENCE_TABLE_SERVER_ERROR_ERROR_PAGINA_TEKST_NAME = "Server error error pagina tekst"
    const val REFERENCE_TABLE_BRP_DOELBINDING_ZOEK_WAARDE_CODE = "BRP_DOELBINDING_ZOEK_WAARDE"
    const val REFERENCE_TABLE_BRP_DOELBINDING_ZOEK_WAARDE_NAAM = "BRP Doelbinding Zoekwaarde"
    const val REFERENCE_TABLE_BRP_DOELBINDING_RAADPLEEG_WAARDE_CODE = "BRP_DOELBINDING_RAADPLEEG_WAARDE"
    const val REFERENCE_TABLE_BRP_DOELBINDING_RAADPLEEG_WAARDE_NAAM = "BRP Doelbinding Raadpleegwaarde"
    const val REFERENCE_TABLE_BRP_VERWERKINGSREGISTER_WAARDE_CODE = "BRP_VERWERKINGSREGISTER_WAARDE"
    const val REFERENCE_TABLE_BRP_VERWERKINGSREGISTER_WAARDE_NAAM = "BRP Verwerkingsregister Waarde"
    const val RESULTAAT_TYPE_GEWEIGERD_UUID = "dd2bcd87-ed7e-4b23-a8e3-ea7fe7ef00c6"
    const val ZAAKTYPE_CMMN_TEST_2_RESULTAATTYPE_GEWEIGERD_UUID = "d47f2f3b-b169-4dc3-a6d6-3fb615de42f3"
    const val ROLTYPE_NAME_BEHANDELAAR = "Behandelaar"
    const val ROLTYPE_NAME_BELANGHEBBENDE = "Belanghebbende"
    const val ROLTYPE_NAME_MEDEAANVRAGER = "Medeaanvrager"
    const val ROLTYPE_NAME_ZAAKSPECIFIEK_GEAUTORISEERDE_MEDEWERKER = "Zaakspecifiek geautoriseerde medewerker"
    const val ROLTYPE_UUID_BELANGHEBBENDE = "4c4cd850-8332-4bb9-adc4-dd046f0614ad"
    const val ROLTYPE_UUID_MEDEAANVRAGER = "b14cf056-0480-4060-a376-1dd522a50431"
    const val ROLTYPE_COUNT = 54
    const val SCREEN_EVENT_TYPE_TAKEN_VERDELEN = "TAKEN_VERDELEN"
    const val SCREEN_EVENT_TYPE_TAKEN_VRIJGEVEN = "TAKEN_VRIJGEVEN"
    const val SCREEN_EVENT_TYPE_ZAKEN_VERDELEN = "ZAKEN_VERDELEN"
    const val SCREEN_EVENT_TYPE_ZAKEN_VRIJGEVEN = "ZAKEN_VRIJGEVEN"
    const val SCREEN_EVENT_TYPE_ZAAK_ROLLEN = "ZAAK_ROLLEN"
    const val STATUSTYPE_OMSCHRIJVING_AANVULLENDE_INFORMATIE = "Wacht op aanvullende informatie"
    const val VERTROUWELIJKHEIDAANDUIDING_ZAAKVERTROUWELIJK = "ZAAKVERTROUWELIJK"
    const val VERTROUWELIJKHEIDAANDUIDING_OPENBAAR = "OPENBAAR"
    const val VERTROUWELIJKHEIDAANDUIDING_ZEER_GEHEIM = "ZEER_GEHEIM"

    const val TEST_GEMEENTE_EMAIL_ADDRESS = "gemeente-zac-test@example.com"
    const val TEST_GEMEENTE_CODE_LEIDSCHENDAM_VOORBURG = "1916"
    const val TEST_GEMEENTE_CODE_VOORSCHOTEN = "0626"
    const val TEST_INFORMATIE_OBJECT_TYPE_1_UUID = "efc332f2-be3b-4bad-9e3c-49a6219c92ad"

    /**
     * Test person that exists in both the BRP and the Klanten API databases
     */
    const val TEST_PERSON_HENDRIKA_JANSE_BSN = "999993896"
    const val TEST_PERSON_HENDRIKA_JANSE_EMAIL = "hendrika.janse@example.com"
    const val TEST_PERSON_HENDRIKA_JANSE_BIRTHDATE = "1965-01-01"
    const val TEST_PERSON_HENDRIKA_JANSE_GENDER = "vrouw"
    const val TEST_PERSON_HENDRIKA_JANSE_GEMEENTE_CODE = "1999"
    const val TEST_PERSON_HENDRIKA_JANSE_FULLNAME = "Héndrika Janse"
    const val TEST_PERSON_HENDRIKA_JANSE_PHONE_NUMBER = "0612345678"
    const val TEST_PERSON_HENDRIKA_JANSE_PLACE_OF_RESIDENCE =
        "Street\u00A0#\u00A038\u00A0&\u00A0House\u00A0#\u00A010,\u00A0Baghdad," +
            "\u00A0Park\u00A0Al-Sadoum,\u00A0Hay\u00A0Al-Nidhal\u00A0103,\u00A0Irak"
    const val TEST_PDF_FILE_NAME = "fäkeTestDocument.pdf"
    const val TEST_TXT_FILE_NAME = "tëstTextDocument.txt"
    const val TEST_TXT_CONVERTED_TO_PDF_FILE_NAME = "tëstTextDocument.pdf"
    const val TEST_TXT_FILE_SIZE = 62
    const val TEST_VESTIGING_EMAIL = "fake.vestiging@example.com"
    const val TEST_KVK_EMAIL = "fake.kvk@example.com"
    const val TEST_AANVULLENDE_INFORMATIE_EMAIL = "aanvullende-informatie@example.com"
    const val TEST_AANVULLENDE_INFORMATIE_MAIL_BODY = "fakeAanvullendeInformatieMailBody"
    const val TEST_VESTIGING_TELEPHONE_NUMBER = "0201234567"
    const val TEST_RECHTSPERSOON_TELEPHONE_NUMBER = "0101234567"
    const val TEST_WORD_FILE_NAME = "fakeWordDocument.docx"

    /**
     * Second test person that exists in both the BRP and the Klanten API databases
     */
    const val TEST_PERSON_ANITA_VAN_BUREN_BSN = "999992958"
    const val TEST_PERSON_ANITA_VAN_BUREN_EMAIL = "anita.van.buren@example.com"

    /**
     * Third test person that exists in the BRP with a gemeentecode that exists in PABC
     */
    const val TEST_PERSON_DIRK_JANSSEN_BSN = "999991206"
    const val TEST_PERSON_DIRK_JANSSEN_GEMEENTE_CODE = TEST_GEMEENTE_CODE_LEIDSCHENDAM_VOORBURG

    /**
     * Constants used in the Informatieobjecten tests
     */
    const val DOCUMENT_FILE_TITLE = "fakeTitel"
    const val WORD_DOCUMENT_FILE_TITLE = "fakeWordTitel"
    const val DOCUMENT_UPDATED_FILE_TITLE = "updated title with Špëcîål characters"

    const val DOCUMENT_STATUS_DEFINITIEF = "DEFINITIEF"
    const val DOCUMENT_STATUS_IN_BEWERKING = "IN_BEWERKING"
    const val OPEN_ZAAK_DOCUMENT_STATUS_IN_BEWERKING = "in_bewerking"
    const val TEXT_MEDIA_TYPE = "text/plain"
    const val PDF_MEDIA_TYPE = "application/pdf"
    const val DOCX_MEDIA_TYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

    /**
     * Constants used in the KVK WireMock template response
     */
    const val TEST_KVK_ADRES_1 = "fakeStraatnaam1"
    const val TEST_KVK_EERSTE_HANDELSNAAM_1 = "fakeEersteHandelsnaam1"
    const val TEST_KVK_NAAM_1 = "fakeNaam1"
    const val TEST_KVK_NUMMER_1 = "12345678"
    const val TEST_KVK_PLAATS_1 = "fakePlaats1"
    const val TEST_KVK_RSIN_1 = "123456789"
    const val TEST_KVK_VESTIGINGSNUMMER_1 = "000012345678"
    const val TEST_KVK_VESTIGINGSTYPE_HOOFDVESTIGING = "HOOFDVESTIGING"
    const val TEST_KVK_TYPE_RECHTSPERSOON = "RECHTSPERSOON"
    const val TEST_KVK_VESTIGING1_TOTAAL_WERKZAME_PERSONEN = 3
    const val TEST_KVK_VESTIGING1_VOLTIJD_WERKZAME_PERSONEN = 2
    const val TEST_KVK_VESTIGING1_HOOFDACTIVITEIT = "fakesbiOmschrijving1"
    const val TEST_KVK_VESTIGING1_NEVENACTIVITEIT1 = "fakesbiOmschrijving2"
    const val TEST_KVK_VESTIGING1_NEVENACTIVITEIT2 = "fakesbiOmschrijving3"
    const val TEST_KVK_VESTIGING1_PROFIEL_VOLLEDIG_ADRES = "fakeStraatnaam1\u00A017M, 1034WL\u00A0fakePlaats1"
    const val TEST_KVK_BASISPROFIEL_TOTAAL_WERKZAME_PERSONEN = 42
    const val TEST_KVK_BASISPROFIEL_STATUTAIRE_NAAM = "fakeStatutaireNaam1"
    const val TEST_KVK_BASISPROFIEL_RECHTSVORM = "BeslotenVennootschap"
    const val TEST_KVK_BASISPROFIEL_UITGEBREIDE_RECHTSVORM = "Besloten Vennootschap met beperkte aansprakelijkheid"
    const val TEST_KVK_BASISPROFIEL_HOOFDACTIVITEIT = "fakeBasisprofielHoofdactiviteit1"
    const val TEST_KVK_BASISPROFIEL_NEVENACTIVITEIT1 = "fakeBasisprofielNevenactiviteit1"
    const val TEST_KVK_BASISPROFIEL_WEBSITE = "https://fakebedrijf.nl"
    const val TEST_KVK_BASISPROFIEL_VOLLEDIG_ADRES = "fakeStraatnaam1\u00A017, 1034WL\u00A0fakePlaats1"

    // Vestiging 2: two bezoekadresses and two correspondentieadresses
    const val TEST_KVK_VESTIGINGSNUMMER_2 = "000012345679"
    const val TEST_KVK_NUMMER_2 = "12345679"
    const val TEST_KVK_NAAM_2 = "testMeerdereAdressen"
    const val TEST_KVK_VESTIGING2_ADRES = "fakeStraatnaam2a\u00A0100, 1234AB\u00A0fakePlaats2"
    const val TEST_KVK_VESTIGING2_BEZOEKADRES_1 = "fakeStraatnaam2a\u00A0100, 1234AB\u00A0fakePlaats2"
    const val TEST_KVK_VESTIGING2_BEZOEKADRES_2 = "fakeStraatnaam2b\u00A0200, 5678CD\u00A0fakePlaats2"
    const val TEST_KVK_VESTIGING2_CORRESPONDENTIEADRES_1 = "Postbus 1000, 1234AB\u00A0fakePlaats2"
    const val TEST_KVK_VESTIGING2_CORRESPONDENTIEADRES_2 = "Postbus 2000, 5678CD\u00A0fakePlaats2"

    // Vestiging 3: foreign (buitenlands) address
    const val TEST_KVK_VESTIGINGSNUMMER_3 = "000012345680"
    const val TEST_KVK_NUMMER_3 = "12345680"
    const val TEST_KVK_NAAM_3 = "testBuitenlands"
    const val TEST_KVK_VESTIGING3_ADRES = "fakeStraatnaam3\u00A012, 12345\u00A0fakePlaats3, fakeLand3"
    const val TEST_KVK_VESTIGING3_PROFIEL_ADRES =
        "fakeStraatnaam3\u00A012\u00A0fakeToevoeging3, 12345\u00A0fakePlaats3, fakeLand3"

    // Vestiging 4: full Dutch address with huisnummerToevoeging
    const val TEST_KVK_VESTIGINGSNUMMER_4 = "000012345681"
    const val TEST_KVK_NUMMER_4 = "12345681"
    const val TEST_KVK_NAAM_4 = "testVolledigBinnenlands"
    const val TEST_KVK_VESTIGING4_ADRES = "fakeStraatnaam4\u00A042B, 4321DC\u00A0fakePlaats4"
    const val TEST_KVK_VESTIGING4_PROFIEL_ADRES = "fakeStraatnaam4\u00A042B\u00A0achter, 4321DC\u00A0fakePlaats4"

    const val SMTP_SERVER_PORT = 25
    const val VERANTWOORDELIJKE_ORGANISATIE = "316245124"
    const val VESTIGINGTYPE_NEVENVESTIGING = "NEVENVESTIGING"
    const val ZAC_INTERNAL_ENDPOINTS_API_KEY = "zacItestInternalEndpointsApiKey"

    const val ZAAK_DESCRIPTION_1 = "fakeZaakDescription1"
    const val ZAAK_DESCRIPTION_2 = "fakeZaakDescription2"
    const val ZAAK_EXPLANATION_1 = "fakeZaakExplanation1"
    const val ZAAK_OMSCHRIJVING = "fakeOmschrijving"

    /**
     * First zaak created from a productaanvraag.
     * Currently, the zaak identification is not set by ZAC but generated by OpenZaak using the format:
     * 'ZAAK-YYYY-SEQUENCE_NUMBER' where the year is taken from the start date of the zaak.
     */
    const val ZAAK_PRODUCTAANVRAAG_1_IDENTIFICATION = "ZAAK-1970-0000000001"
    const val ZAAK_PRODUCTAANVRAAG_1_UITERLIJKE_EINDDATUM_AFDOENING = "1971-01-01"
    const val ZAAK_PRODUCTAANVRAAG_1_OMSCHRIJVING = "fakeZaakOmschrijving"
    const val ZAAK_PRODUCTAANVRAAG_1_TOELICHTING = "fakeZaakToelichting"

    /**
     * Second zaak created from a productaanvraag.
     * Currently, the zaak identification is not set by ZAC but generated by OpenZaak using the format:
     * 'ZAAK-YYYY-SEQUENCE_NUMBER' where the year is taken from the start date of the zaak.
     */
    const val ZAAK_PRODUCTAANVRAAG_2_IDENTIFICATION = "ZAAK-1999-0000000001"

    const val ZAAK_PRODUCTAANVRAAG_3_IDENTIFICATION = "ZAAK-1973-0000000001"
    const val ZAAK_PRODUCTAANVRAAG_3_OMSCHRIJVING = "fakeZaakOmschrijving-request-specific-1"
    const val ZAAK_PRODUCTAANVRAAG_3_TOELICHTING = "fakeZaakToelichting-request-specific-1"
    const val ZAAK_PRODUCTAANVRAAG_3_REQUEST_SPECIFIC_EMAIL = "test-request-specific-1@example.com"

    const val ZAAK_PRODUCTAANVRAAG_4_IDENTIFICATION = "ZAAK-1976-0000000001"
    const val ZAAK_PRODUCTAANVRAAG_4_OMSCHRIJVING = "fakeZaakOmschrijving-request-specific-2"
    const val ZAAK_PRODUCTAANVRAAG_4_TOELICHTING = "fakeZaakToelichting-request-specific-2-email"
    const val ZAAK_PRODUCTAANVRAAG_4_REQUEST_SPECIFIC_EMAIL = "test-request-specific-2@example.com"
    const val ZAAK_PRODUCTAANVRAAG_4_REQUEST_SPECIFIC_TELEPHONE_NUMBER = "06-11118888"

    const val ZAAK_PRODUCTAANVRAAG_5_IDENTIFICATION = "ZAAK-1977-0000000001"
    const val ZAAK_PRODUCTAANVRAAG_5_OMSCHRIJVING = "fakeZaakOmschrijving-saved-preferred-address"
    const val ZAAK_PRODUCTAANVRAAG_5_TOELICHTING = "fakeZaakToelichting-saved-preferred-address"

    const val ZAAK_PRODUCTAANVRAAG_BPMN_IDENTIFICATION = "ZAAK-1998-0000000001"
    const val ZAAK_PRODUCTAANVRAAG_BPMN_UITERLIJKE_EINDDATUM_AFDOENING = "1998-01-31"

    /**
     * Invalid zaak that should not be created due to only vestigingsNummer (no kvkNummer).
     */
    const val ZAAK_PRODUCTAANVRAAG_INVALID_IDENTIFICATION = "ZAAK-1997-0000000001"

    /**
     * Zaak created from productaanvraag with both kvkNummer and vestigingsNummer.
     */
    const val ZAAK_PRODUCTAANVRAAG_COMBO_IDENTIFICATION = "ZAAK-1996-0000000001"

    /**
     * The default ZAC Docker image used when running the integration tests locally.
     * When running the tests in our GitHub pipeline, a different Docker image specific for the pipeline is used.
     */
    const val ZAC_DEFAULT_DOCKER_IMAGE = "ghcr.io/infonl/zaakafhandelcomponent:dev"

    val ZAC_BASE_URI = "http://localhost:$ZAC_PORT"

    /**
     * The ZAC API URI from outside the kind cluster.
     */
    val ZAC_API_URI = "$ZAC_BASE_URI/rest"

    /**
     * The ZAC websocket base URI from outside the kind cluster.
     */
    val ZAC_WEBSOCKET_BASE_URI = "ws://localhost:$ZAC_PORT/websocket"

    /**
     * GreenMail API base URI for testing sent mail
     */
    val GREENMAIL_API_URI = "http://localhost:$GREENMAIL_API_PORT/api"

    /**
     * The ZAC management URI from outside the kind cluster.
     */
    val ZAC_MANAGEMENT_URI = "http://localhost:$ZAC_MANAGEMENT_PORT"
    val ZAC_HEALTH_READY_URL = "$ZAC_MANAGEMENT_URI/health/ready"

    // Zaak beeindig constants
    const val ZAAK_BEEINDIG_VERZOEK_IS_DOOR_INITIATOR_INGETROKKEN_ID = "-1"
    const val ZAAK_BEEINDIG_VERZOEK_IS_DOOR_INITIATOR_INGETROKKEN_NAME = "Verzoek is door initiator ingetrokken"
    const val ZAAK_BEEINDIG_ZAAK_IS_EEN_DUPLICAAT_ID = "-2"
    const val ZAAK_BEEINDIG_ZAAK_IS_EEN_DUPLICAAT_NAME = "Zaak is een duplicaat"
    const val ZAAK_BEEINDIG_VERZOEK_IS_BIJ_VERKEERDE_ORGANISATIE_INGEDIEND_ID = "-3"
    const val ZAAK_BEEINDIG_VERZOEK_IS_BIJ_VERKEERDE_ORGANISATIE_INGEDIEND_NAME =
        "Verzoek is bij verkeerde organisatie ingediend"

    @Suppress("MagicNumber")
    val DATE_2000_01_01: LocalDate = LocalDate.of(2000, Month.JANUARY, 1)

    @Suppress("MagicNumber")
    val DATE_2020_01_01: LocalDate = LocalDate.of(2020, Month.JANUARY, 1)

    @Suppress("MagicNumber")
    val DATE_2021_01_01: LocalDate = LocalDate.of(2021, Month.JANUARY, 1)

    @Suppress("MagicNumber")
    val DATE_2023_09_21: LocalDate = LocalDate.of(2023, Month.SEPTEMBER, 21)

    @Suppress("MagicNumber")
    val DATE_2023_10_01: LocalDate = LocalDate.of(2023, Month.OCTOBER, 1)

    @Suppress("MagicNumber")
    val DATE_2024_01_01: LocalDate = LocalDate.of(2024, Month.JANUARY, 1)

    @Suppress("MagicNumber")
    val DATE_2024_01_31: LocalDate = LocalDate.of(2024, Month.JANUARY, 31)

    @Suppress("MagicNumber")
    val DATE_2025_07_01: LocalDate = LocalDate.of(2025, Month.JULY, 1)

    @Suppress("MagicNumber")
    val DATE_2025_01_01: LocalDate = LocalDate.of(2025, Month.JANUARY, 1)

    @Suppress("MagicNumber")
    val DATE_2026_07_23: LocalDate = LocalDate.of(2026, Month.JULY, 23)

    val DATE_TIME_2000_01_01: ZonedDateTime = DATE_2000_01_01.atStartOfDay(ZAC_ZONE)
    val DATE_TIME_2020_01_01: ZonedDateTime = DATE_2020_01_01.atStartOfDay(ZAC_ZONE)
    val DATE_TIME_2024_01_01: ZonedDateTime = DATE_2024_01_01.atStartOfDay(ZAC_ZONE)
    val DATE_TIME_2024_01_31: ZonedDateTime = DATE_2024_01_31.atStartOfDay(ZAC_ZONE)

    val ZAAKTYPE_CMMN_TEST_1_UUID: UUID = UUID.fromString("8f24ad2f-ef2d-47fc-b2d9-7325d4922d9a")
    const val ZAAKTYPE_CMMN_TEST_1_BEGIN_GELDIGHEID = "2025-07-01"
    val ZAAKTYPE_CMMN_TEST_1_VERSION_2_UUID: UUID = UUID.fromString("ffa8a2a5-44ab-4644-ae6e-1d3c6d122e5a")
    const val ZAAKTYPE_CMMN_TEST_1_VERSION_2_RESULTAATTYPE_GEWEIGERD_UUID = "19d9ad5d-d341-4179-a0e3-52b3d53e8965"
    const val ZAAKTYPE_CMMN_TEST_1_VERSION_2_RESULTAATTYPE_AFGEBROKEN_UUID = "4132de6c-ed50-496e-a22e-536d9c03feba"
    const val ZAAKTYPE_CMMN_TEST_1_IDENTIFICATIE = "zaaktype-test-1"
    const val ZAAKTYPE_CMMN_TEST_1_DESCRIPTION = "Test zaaktype 1"

    val ZAAKTYPE_CMMN_TEST_2_UUID: UUID = UUID.fromString("fd2bf643-c98a-4b00-b2b3-9ae0c41ed425")
    const val ZAAKTYPE_CMMN_TEST_2_IDENTIFICATIE = "test-zaaktype-2"
    const val ZAAKTYPE_CMMN_TEST_2_DESCRIPTION = "Test zaaktype 2"
    const val ZAAKTYPE_CMMN_TEST_2_DESCRIPTION_GENERIC = "Generieke omschrijving van test zaaktype 2"
    const val ZAAKTYPE_CMMN_TEST_2_BETROKKENE_BELANGHEBBENDE = "3bb6928b-76de-4716-ac5f-fa3d7d6eca36"
    const val ZAAKTYPE_CMMN_TEST_2_BETROKKENE_BEWINDVOERDER = "966ddb36-6989-4635-8a37-d7af980a37a6"
    const val ZAAKTYPE_CMMN_TEST_2_BETROKKENE_CONTACTPERSOON = "ca31355e-abbf-4675-8700-9d167b194db1"
    const val ZAAKTYPE_CMMN_TEST_2_BETROKKENE_GEMACHTIGDE = "4b473a85-5516-441f-8d7d-57512c6b6833"
    const val ZAAKTYPE_CMMN_TEST_2_BETROKKENE_MEDEAANVRAGER = "e49a634b-731c-4460-93f4-e919686811aa"
    const val ZAAKTYPE_CMMN_TEST_2_BETROKKENE_PLAATSVERVANGER = "74799b20-0350-457d-8773-a0f1ab16b299"

    val ZAAKTYPE_CMMN_TEST_3_UUID: UUID = UUID.fromString("448356ff-dcfb-4504-9501-7fe929077c4f")
    const val ZAAKTYPE_CMMN_TEST_3_IDENTIFICATIE = "test-zaaktype-3"
    const val ZAAKTYPE_CMMN_TEST_3_DESCRIPTION = "Test zaaktype 3"
    const val ZAAKTYPE_CMMN_TEST_3_REFERENTIEPROCES = "Test zaaktype 3"

    val ZAAKTYPE_CMMN_TEST_4_UUID: UUID = UUID.fromString("4f46d270-c4d8-4cfe-a3a1-cb86ae102656")
    const val ZAAKTYPE_CMMN_TEST_4_IDENTIFICATIE = "test-zaaktype-4"
    const val ZAAKTYPE_CMMN_TEST_4_DESCRIPTION = "Test zaaktype 4"
    const val ZAAKTYPE_CMMN_TEST_4_DOEL = "Testen afhandelwijze brondatum"

    val START_DATE: LocalDateTime = nowInZac().toLocalDateTime()

    // BPMN tests constants
    val ZAAKTYPE_BPMN_TEST_1_UUID: UUID = UUID.fromString("26076928-ce07-4d5d-8638-c2d276f6caca")
    const val ZAAKTYPE_BPMN_TEST_1_IDENTIFICATIE = "bpmn-test-zaaktype-1"
    const val ZAAKTYPE_BPMN_TEST_1_DESCRIPTION = "BPMN test zaaktype 1"
    const val ZAAKTYPE_BPMN_TEST_1_PRODUCTAANVRAAG_TYPE = "bpmn-test-1-productaanvraagtype"
    val ZAAKTYPE_BPMN_TEST_1_VERSION_2_UUID: UUID = UUID.fromString("dd8744be-0f6e-4f0b-b017-f5fbf02be0dd")
    const val ZAAKTYPE_BPMN_TEST_1_VERSION_2_RESULTAATTYPE_AFGEBROKEN_UUID = "2b92903a-2cb9-4028-b0f8-f034b3ee9bed"
    const val ZAAKTYPE_BPMN_TEST_1_VERSION_2_RESULTAATTYPE_VERLEEND_UUID = "7749ad06-f1b3-41f5-abe9-789960af0fbc"
    val ZAAKTYPE_BPMN_TEST_1_RESULTAATTYPE_AFGEBROKEN_UUID: UUID = UUID.fromString(
        "82442c7f-05f2-4e9d-a0ae-c038344809af"
    )
    val ZAAKTYPE_BPMN_TEST_1_RESULTAATTYPE_VERLEEND_UUID: UUID = UUID.fromString(
        "538fa40d-3b83-4b32-8e03-d5e0b8fa0e8b"
    )

    val ZAAKTYPE_BPMN_TEST_2_UUID: UUID = UUID.fromString("7c27a4ae-4a2a-4eb2-9db9-6cda578ce56e")
    const val ZAAKTYPE_BPMN_TEST_2_IDENTIFICATIE = "bpmn-test-zaaktype-2"
    const val ZAAKTYPE_BPMN_TEST_2_DESCRIPTION = "BPMN test zaaktype 2"
    const val ZAAKTYPE_BPMN_TEST_2_PRODUCTAANVRAAG_TYPE = "bpmn-test-2-productaanvraagtype"
    val ZAAKTYPE_BPMN_TEST_2_RESULTAATTYPE_AFGEBROKEN_UUID: UUID = UUID.fromString(
        "4f9da4cd-a910-4f85-98ca-adb33e215f43"
    )

    val ZAAKTYPE_BPMN_TEST_3_UUID: UUID = UUID.fromString("e2b2d4f9-3b02-4b3e-b3d5-d26b85a7f37c")
    const val ZAAKTYPE_BPMN_TEST_3_IDENTIFICATIE = "bpmn-test-zaaktype-3"
    const val ZAAKTYPE_BPMN_TEST_3_DESCRIPTION = "BPMN test zaaktype 3"
    const val ZAAKTYPE_BPMN_TEST_3_PRODUCTAANVRAAG_TYPE = "bpmn-test-3-productaanvraagtype"
    val ZAAKTYPE_BPMN_TEST_3_RESULTAATTYPE_AFGEBROKEN_UUID: UUID = UUID.fromString(
        "c1d2e3f4-5678-9abc-def0-1234567890ab"
    )

    val ZAAKTYPE_BPMN_TEST_4_UUID: UUID = UUID.fromString("f5a7b8c9-d0e1-2345-f012-345678901bcd")
    const val ZAAKTYPE_BPMN_TEST_4_IDENTIFICATIE = "bpmn-test-zaaktype-4"
    const val ZAAKTYPE_BPMN_TEST_4_DESCRIPTION = "BPMN test zaaktype 4"
    const val ZAAKTYPE_BPMN_TEST_4_PRODUCTAANVRAAG_TYPE = "bpmn-test-4-productaanvraagtype"
    const val ZAAKTYPE_BPMN_TEST_4_DOORLOOPTIJD_DAYS = 30L
    const val ZAAKTYPE_BPMN_TEST_4_SERVICENORM_DAYS = 10L
    val ZAAKTYPE_BPMN_TEST_4_RESULTAATTYPE_AFGEBROKEN_UUID: UUID = UUID.fromString(
        "a1b2c3d4-e5f6-7890-abcd-ef1234567890"
    )

    val ZAAKTYPE_BPMN_TEST_5_UUID: UUID = UUID.fromString("7941c3b9-e4a2-4444-b2cb-c211f035cecd")
    const val ZAAKTYPE_BPMN_TEST_5_IDENTIFICATIE = "bpmn-test-zaaktype-5"
    const val ZAAKTYPE_BPMN_TEST_5_DESCRIPTION = "BPMN test zaaktype 5"
    const val ZAAKTYPE_BPMN_TEST_5_PRODUCTAANVRAAG_TYPE = "bpmn-test-5-productaanvraagtype"
    val ZAAKTYPE_BPMN_TEST_5_RESULTAATTYPE_AFGEBROKEN_UUID: UUID = UUID.fromString(
        "7af7b0a9-2dfe-4ac6-9a33-4c0acf49c75a"
    )
    val ZAAKTYPE_BPMN_TEST_5_RESULTAATTYPE_AFGEROND_UUID: UUID = UUID.fromString(
        "88e40d49-0e9d-4e1a-855f-ecc3c8ca66a8"
    )

    val ZAAKTYPE_BPMN_TEST_6_UUID: UUID = UUID.fromString("338f0ea0-f401-4766-a910-396717f1d87d")
    const val ZAAKTYPE_BPMN_TEST_6_IDENTIFICATIE = "bpmn-test-zaaktype-6"
    const val ZAAKTYPE_BPMN_TEST_6_DESCRIPTION = "BPMN test zaaktype 6"
    const val ZAAKTYPE_BPMN_TEST_6_PRODUCTAANVRAAG_TYPE = "bpmn-test-6-productaanvraagtype"
    val ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_AFGEBROKEN_UUID: UUID = UUID.fromString(
        "fd23b4e0-6c93-43c3-945b-41cf3c5a1d96"
    )
    const val ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_AFGEHANDELD_OMSCHRIJVING = "Niet opgelegd"
    const val ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_AFGEHANDELD_ARCHIEFACTIETERMIJN_YEARS = 5L
    const val ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_OMSCHRIJVING = "Opgelegd - Eigenschap"
    const val ZAAKTYPE_BPMN_TEST_6_RESULTAATTYPE_EIGENSCHAP_ARCHIEFACTIETERMIJN_YEARS = 5L

    const val BPMN_TEST_PROCESS_DEFINITION_KEY = "itProcessDefinition"
    const val BPMN_TEST_PROCESS_DEFINITION_NAME = "Integration Tests BPMN Process Definition"
    const val BPMN_TEST_PROCESS_RESOURCE_PATH = "bpmn/$BPMN_TEST_PROCESS_DEFINITION_KEY.bpmn"
    const val BPMN_TEST_FORM_RESOURCE_PATH = "bpmn/testForm.json"
    const val BPMN_SUMMARY_FORM_RESOURCE_PATH = "bpmn/summaryForm.json"

    const val BPMN_TEST_USER_MANAGEMENT_PROCESS_DEFINITION_KEY = "userManagement"
    const val BPMN_TEST_USER_MANAGEMENT_PROCESS_RESOURCE_PATH =
        "bpmn/user-management/$BPMN_TEST_USER_MANAGEMENT_PROCESS_DEFINITION_KEY.bpmn"
    const val BPMN_TEST_USER_MANAGEMENT_DEFAULT_FORM_RESOURCE_PATH = "bpmn/user-management/zaakDefaults.json"
    const val BPMN_TEST_USER_MANAGEMENT_HARDCODED_FORM_RESOURCE_PATH = "bpmn/user-management/hardCoded.json"
    const val BPMN_TEST_USER_MANAGEMENT_USER_GROUP_SELECTION_FORM_RESOURCE_PATH = "bpmn/user-management/userGroupSelection.json"
    const val BPMN_TEST_USER_MANAGEMENT_NEW_ZAAK_DEFAULTS_FORM_RESOURCE_PATH = "bpmn/user-management/newZaakDefaults.json"
    const val BPMN_TEST_USER_MANAGEMENT_COPY_USER_GROUP_FORM_RESOURCE_PATH = "bpmn/user-management/copyUserGroup.json"

    const val BPMN_DOCUMENT_SIGN_PROCESS_DEFINITION_KEY = "sendConfirmationEmailAndSignDocumentsProcess"
    const val BPMN_DOCUMENT_SIGN_PROCESS_RESOURCE_PATH = "bpmn/document-sign/sendConfirmationEmailAndSignDocumentsProcess.bpmn"
    const val BPMN_DOCUMENT_SIGN_SELECT_FORM_RESOURCE_PATH = "bpmn/document-sign/selectDocumentsForm.json"
    const val BPMN_DOCUMENT_SIGN_SUMMARY_FORM_RESOURCE_PATH = "bpmn/document-sign/signDocumentsForm.json"
    const val BPMN_DOCUMENT_SIGN_SELECT_TASK_NAME = "Select documents to sign"
    const val BPMN_DOCUMENT_SIGN_SUMMARY_TASK_NAME = "Summary of selected documents to sign"

    const val BPMN_SUSPEND_RESUME_PROCESS_DEFINITION_KEY = "suspendResume"
    const val BPMN_SUSPEND_RESUME_PROCESS_RESOURCE_PATH = "bpmn/suspend-resume-extend/suspendResumeExtend.bpmn"
    const val BPMN_SUSPEND_RESUME_SUSPEND_FORM_RESOURCE_PATH = "bpmn/suspend-resume-extend/suspendForm.json"
    const val BPMN_SUSPEND_RESUME_RESUME_FORM_RESOURCE_PATH = "bpmn/suspend-resume-extend/resumeForm.json"
    const val BPMN_SUSPEND_RESUME_EXTEND_FORM_RESOURCE_PATH = "bpmn/suspend-resume-extend/extendForm.json"
    const val BPMN_SUSPEND_RESUME_SUSPEND_TASK_NAME = "Suspend parameters"
    const val BPMN_SUSPEND_RESUME_RESUME_TASK_NAME = "Resume parameters"
    const val BPMN_SUSPEND_RESUME_EXTEND_TASK_NAME = "Extend parameters"

    const val BPMN_PERMISSION_CHECK_PROCESS_DEFINITION_KEY = "permissionCheckProcess"
    const val BPMN_PERMISSION_CHECK_PROCESS_RESOURCE_PATH = "bpmn/permission-check/permissionCheckProcess.bpmn"
    const val BPMN_PERMISSION_CHECK_PROCESS_CHOOSE_FORM_RESOURCE_PATH = "bpmn/permission-check/chooseTestProcess.json"

    const val BPMN_BRONDATUM_PROCESS_DEFINITION_KEY = "closeZaakWithBrondatum"
    const val BPMN_BRONDATUM_PROCESS_RESOURCE_PATH = "bpmn/brondatum/closeZaakWithBrondatum.bpmn"
    const val BPMN_BRONDATUM_CLOSE_ZAAK_FORM_RESOURCE_PATH = "bpmn/brondatum/closeZaakForm.json"

    val OBJECT_PRODUCTAANVRAAG_SEND_CONFIRMATION_EMAIL_UUID: UUID =
        UUID.fromString("9b0c1d2e-f3a4-5678-9b0c-1d2ef3a45678")
    const val OBJECT_PRODUCTAANVRAAG_SEND_CONFIRMATION_EMAIL_BRON_KENMERK =
        "d4e5f6a7-b8c9-0123-d4e5-f6a7b8c90123"
    const val ZAAK_PRODUCTAANVRAAG_SEND_CONFIRMATION_EMAIL_IDENTIFICATION = "ZAAK-2001-0000000001"
    const val ZAAK_PRODUCTAANVRAAG_SEND_CONFIRMATION_EMAIL_UITERLIJKE_EINDDATUM_AFDOENING = "2001-01-31"

    const val BPMN_TEST_TASK_NAME = "Test"
    const val BPMN_SUMMARY_TASK_NAME = "Summary"

    const val BPMN_USER_MANAGEMENT_DEFAULT_TASK_NAME = "Zaak defaults"
    const val BPMN_USER_MANAGEMENT_HARDCODED_TASK_NAME = "Hard coded"
    const val BPMN_USER_MANAGEMENT_NEW_ZAAK_DEFAULTS_TASK_NAME = "New zaak defaults"
    const val BPMN_USER_MANAGEMENT_COPY_FUNCTIONS_TASK_NAME = "Copy user and group"

    val BRP_WIREMOCK_API = "http://localhost:${ItestKindStack.hostPort("brp-personen-wiremock", 18084)}/__admin"

    // Mail template constants
    const val MAIL_TEMPLATE_ZAAK_ALGEMEEN_MAIL = "ZAAK_ALGEMEEN"
    const val MAIL_TEMPLATE_ZAAK_ALGEMEEN_NAME = "Algemene e-mail"
    const val MAIL_TEMPLATE_TAAK_ONTVANGSTBEVESTIGING_MAIL = "TAAK_ONTVANGSTBEVESTIGING"
    const val MAIL_TEMPLATE_TAAK_ONTVANGSTBEVESTIGING_NAME = "Ontvangstbevestiging"
    const val MAIL_TEMPLATE_SIGNALERING_TAAK_AFGEROND_MAIL = "SIGNALERING_TAAK_AFGEROND"
    const val MAIL_TEMPLATE_SIGNALERING_TAAK_AFGEROND_NAME = "Signalering taak afgerond"
    const val MAIL_TEMPLATE_SIGNALERING_TAAK_OP_NAAM_MAIL = "SIGNALERING_TAAK_OP_NAAM"
    const val MAIL_TEMPLATE_SIGNALERING_TAAK_OP_NAAM_NAME = "Signalering taak op naam"
    const val MAIL_TEMPLATE_SIGNALERING_TAAK_VERLOPEN_MAIL = "SIGNALERING_TAAK_VERLOPEN"
    const val MAIL_TEMPLATE_SIGNALERING_TAAK_VERLOPEN_NAME = "Signalering taak verlopen"
    const val MAIL_TEMPLATE_SIGNALERING_ZAAK_DOCUMENT_TOEGEVOEGD_MAIL = "SIGNALERING_ZAAK_DOCUMENT_TOEGEVOEGD"
    const val MAIL_TEMPLATE_SIGNALERING_ZAAK_DOCUMENT_TOEGEVOEGD_NAME = "Signalering zaak document toegevoegd"
    const val MAIL_TEMPLATE_SIGNALERING_ZAAK_OP_NAAM_MAIL = "SIGNALERING_ZAAK_OP_NAAM"
    const val MAIL_TEMPLATE_SIGNALERING_ZAAK_OP_NAAM_NAME = "Signalering zaak op naam"
    const val MAIL_TEMPLATE_SIGNALERING_ZAAK_VERLOPEND_FATALE_DATUM_MAIL = "SIGNALERING_ZAAK_VERLOPEND_FATALE_DATUM"
    const val MAIL_TEMPLATE_SIGNALERING_ZAAK_VERLOPEND_FATALE_DATUM_NAME = "Signalering zaak verlopend fatale datum"
    const val MAIL_TEMPLATE_SIGNALERING_ZAAK_VERLOPEND_STREEFDATUM_MAIL = "SIGNALERING_ZAAK_VERLOPEND_STREEFDATUM"
    const val MAIL_TEMPLATE_SIGNALERING_ZAAK_VERLOPEND_STREEFDATUM_NAME = "Signalering zaak verlopend streefdatum"
    const val MAIL_TEMPLATE_TAAK_AANVULLENDE_INFORMATIE_MAIL = "TAAK_AANVULLENDE_INFORMATIE"
    const val MAIL_TEMPLATE_TAAK_AANVULLENDE_INFORMATIE_NAME = "Taak formulierdefinitie: Aanvullende informatie"
    const val MAIL_TEMPLATE_TAAK_ADVIES_EXTERN_MAIL = "TAAK_ADVIES_EXTERN"
    const val MAIL_TEMPLATE_TAAK_ADVIES_EXTERN_NAME = "Taak formulierdefinitie: Extern advies (met e-mail)"
    const val MAIL_TEMPLATE_ZAAK_AFGEHANDELD_MAIL = "ZAAK_AFGEHANDELD"
    const val MAIL_TEMPLATE_ZAAK_AFGEHANDELD_NAME = "Zaak afgehandeld"
    const val MAIL_TEMPLATE_ZAAK_NIET_ONTVANKELIJK_BODY = "<p>Beste {ZAAK_INITIATOR},</p><p></p>" +
        "<p>Uw verzoek over {ZAAKTYPE_OMSCHRIJVING} met zaaknummer {ZAAK_NUMMER} wordt niet in behandeling genomen. " +
        "Voor meer informatie gaat u naar Mijn Loket.</p><p></p>" +
        "<p>Met vriendelijke groet,</p><p></p><p>Gemeente Dommeldam</p>"
    const val MAIL_TEMPLATE_ZAAK_NIET_ONTVANKELIJK_SUBJECT = "<p>Wij hebben uw verzoek niet in behandeling genomen (zaaknummer: " +
        "{ZAAK_NUMMER})</p>"
    const val MAIL_TEMPLATE_ZAAK_NIET_ONTVANKELIJK_MAIL = "ZAAK_NIET_ONTVANKELIJK"
    const val MAIL_TEMPLATE_ZAAK_NIET_ONTVANKELIJK_NAME = "Zaak niet ontvankelijk"
    const val MAIL_TEMPLATE_ZAAK_ONTVANKELIJK_MAIL = "ZAAK_ONTVANKELIJK"
    const val MAIL_TEMPLATE_ZAAK_ONTVANKELIJK_NAME = "Zaak ontvankelijk"
}
