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

test_zaak_reaches_the_users_who_may_read_it if {
    ontvangers == {"raadpleger", "zaakspecifiek", "geautoriseerde_medewerker", "coordinator"} with input as {
        "soort": "zaak",
        "object": gewone_zaak,
        "geautoriseerdeMedewerkers": [],
        "users": users,
    }
}

test_zaakspecifiek_geautoriseerde_zaak_reaches_only_authorised_users if {
    ontvangers == {"zaakspecifiek", "geautoriseerde_medewerker"} with input as {
        "soort": "zaak",
        "object": zaakspecifieke_zaak,
        "geautoriseerdeMedewerkers": ["geautoriseerde_medewerker"],
        "users": users,
    }
}

test_zaak_reaches_systeemrol_behandelaar_alle_zaaktypen if {
    ontvangers == {"systeem"} with input as {
        "soort": "zaak",
        "object": zaakspecifieke_zaak,
        "geautoriseerdeMedewerkers": [],
        "users": [{"id": "systeem", "rollen": ["systeemrol_behandelaar_alle_zaaktypen"]}],
    }
}

test_taak_reaches_the_users_who_may_read_its_zaak if {
    ontvangers == {"zaakspecifiek", "geautoriseerde_medewerker"} with input as {
        "soort": "taak",
        "object": zaakspecifieke_zaak,
        "geautoriseerdeMedewerkers": ["geautoriseerde_medewerker"],
        "users": users,
    }
}

test_document_reaches_the_users_who_may_read_its_zaak if {
    ontvangers == {"raadpleger", "zaakspecifiek", "geautoriseerde_medewerker", "coordinator"} with input as {
        "soort": "document",
        "object": gewone_zaak,
        "geautoriseerdeMedewerkers": [],
        "users": users,
    }
}

test_werklijst_event_reaches_the_users_with_the_right if {
    ontvangers == {"coordinator"} with input as {
        "soort": "werklijst",
        "werklijstRecht": "inbox",
        "users": users,
    }
}

test_no_users_no_ontvangers if {
    count(ontvangers) == 0 with input as {
        "soort": "zaak",
        "object": gewone_zaak,
        "geautoriseerdeMedewerkers": [],
        "users": [],
    }
}

test_unknown_soort_no_ontvangers if {
    count(ontvangers) == 0 with input as {"soort": "fakeSoort", "users": users}
}
