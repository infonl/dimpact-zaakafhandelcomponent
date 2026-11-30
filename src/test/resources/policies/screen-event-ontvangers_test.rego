#
# SPDX-FileCopyrightText: 2026 INFO.nl
# SPDX-License-Identifier: EUPL-1.2+
#
package net.atos.zac.screenevent

import rego.v1

import data.net.atos.zac.screenevent.ontvangers

raadpleger := {"id": "raadpleger", "rollen": ["raadpleger"], "zaaktypen": ["fakeZaaktype"]}

andere_zaaktype := {"id": "andere_zaaktype", "rollen": ["raadpleger"], "zaaktypen": ["otherZaaktype"]}

zonder_rol := {"id": "zonder_rol", "rollen": [], "zaaktypen": ["fakeZaaktype"]}

zaakspecifiek := {"id": "zaakspecifiek", "rollen": ["raadpleger", "zaakspecifiek_geautoriseerd"], "zaaktypen": ["fakeZaaktype"]}

geautoriseerde_medewerker := {"id": "geautoriseerde_medewerker", "rollen": ["raadpleger"], "zaaktypen": ["fakeZaaktype"]}

coordinator := {"id": "coordinator", "rollen": ["coordinator"]}

users := [raadpleger, andere_zaaktype, zonder_rol, zaakspecifiek, geautoriseerde_medewerker, coordinator]

gewone_zaak := {"zaaktype": "fakeZaaktype", "zaakspecifiekGeautoriseerd": false}

zaakspecifieke_zaak := {"zaaktype": "fakeZaaktype", "zaakspecifiekGeautoriseerd": true}

zaak_vraag(soort, zaak_object, geautoriseerde_medewerkers) := {
    "soort": soort,
    "object": zaak_object,
    "geautoriseerdeMedewerkers": geautoriseerde_medewerkers,
    "users": users,
}

test_zaak_reaches_the_users_who_may_read_it if {
    ontvangers == {"raadpleger", "zaakspecifiek", "geautoriseerde_medewerker", "coordinator"} with input as {
        "vragen": [zaak_vraag("ZAAK", gewone_zaak, [])],
    }
}

test_zaakspecifiek_geautoriseerde_zaak_reaches_only_authorised_users if {
    ontvangers == {"zaakspecifiek", "geautoriseerde_medewerker"} with input as {
        "vragen": [zaak_vraag("ZAAK", zaakspecifieke_zaak, ["geautoriseerde_medewerker"])],
    }
}

test_zaak_reaches_systeemrol_behandelaar_alle_zaaktypen if {
    ontvangers == {"systeem"} with input as {"vragen": [{
        "soort": "ZAAK",
        "object": zaakspecifieke_zaak,
        "geautoriseerdeMedewerkers": [],
        "users": [{"id": "systeem", "rollen": ["systeemrol_behandelaar_alle_zaaktypen"]}],
    }]}
}

test_taak_reaches_the_users_who_may_read_its_zaak if {
    ontvangers == {"zaakspecifiek", "geautoriseerde_medewerker"} with input as {
        "vragen": [zaak_vraag("TAAK", zaakspecifieke_zaak, ["geautoriseerde_medewerker"])],
    }
}

test_document_reaches_the_users_who_may_read_its_zaak if {
    ontvangers == {"raadpleger", "zaakspecifiek", "geautoriseerde_medewerker", "coordinator"} with input as {
        "vragen": [zaak_vraag("DOCUMENT", gewone_zaak, [])],
    }
}

test_werklijst_event_reaches_the_users_with_the_right if {
    ontvangers == {"coordinator"} with input as {"vragen": [{
        "soort": "WERKLIJST",
        "werklijstRecht": "inbox",
        "users": users,
    }]}
}

test_several_vragen_reach_the_users_of_any_vraag if {
    ontvangers == {"zaakspecifiek", "geautoriseerde_medewerker", "andere_zaaktype"} with input as {"vragen": [
        zaak_vraag("DOCUMENT", zaakspecifieke_zaak, ["geautoriseerde_medewerker"]),
        {
            "soort": "DOCUMENT",
            "object": {"zaaktype": "otherZaaktype", "zaakspecifiekGeautoriseerd": false},
            "geautoriseerdeMedewerkers": [],
            "users": [andere_zaaktype, zonder_rol],
        },
    ]}
}

test_geautoriseerde_medewerkers_of_one_vraag_do_not_open_another_vraag if {
    ontvangers == {"zaakspecifiek"} with input as {"vragen": [
        zaak_vraag("ZAAK", zaakspecifieke_zaak, []),
        {
            "soort": "ZAAK",
            "object": zaakspecifieke_zaak,
            "geautoriseerdeMedewerkers": ["geautoriseerde_medewerker"],
            "users": [zaakspecifiek],
        },
    ]}
}

test_no_users_no_ontvangers if {
    count(ontvangers) == 0 with input as {"vragen": [{
        "soort": "ZAAK",
        "object": gewone_zaak,
        "geautoriseerdeMedewerkers": [],
        "users": [],
    }]}
}

test_no_vragen_no_ontvangers if {
    count(ontvangers) == 0 with input as {"vragen": []}
}

test_unknown_soort_no_ontvangers if {
    count(ontvangers) == 0 with input as {"vragen": [{"soort": "fakeSoort", "users": users}]}
}
