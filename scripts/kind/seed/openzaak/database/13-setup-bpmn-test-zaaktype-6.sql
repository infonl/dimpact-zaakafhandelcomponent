-- SQL script that creates the 'BPMN test zaaktype 6' zaaktype in the Open Zaak database.
-- This zaaktype is used for the BPMN brondatum integration tests: it has resultaattypes with the brondatum
-- afleidingswijzen 'afgehandeld' and 'eigenschap'.

INSERT INTO catalogi_zaaktype
(
  id,
  datum_begin_geldigheid,
  datum_einde_geldigheid,
  concept,
  uuid,
  identificatie,
  zaaktype_omschrijving,
  zaaktype_omschrijving_generiek,
  vertrouwelijkheidaanduiding,
  doel,
  aanleiding,
  toelichting,
  indicatie_intern_of_extern,
  handeling_initiator,
  onderwerp,
  handeling_behandelaar,
  doorlooptijd_behandeling,
  servicenorm_behandeling,
  opschorting_en_aanhouding_mogelijk,
  verlenging_mogelijk,
  verlengingstermijn,
  trefwoorden,
  publicatie_indicatie,
  publicatietekst,
  verantwoordingsrelatie,
  versiedatum,
  producten_of_diensten,
  selectielijst_procestype,
  referentieproces_naam,
  referentieproces_link,
  catalogus_id,
  selectielijst_procestype_jaar,
  _etag,
  verantwoordelijke,
  broncatalogus_domein,
  broncatalogus_rsin,
  broncatalogus_url,
  bronzaaktype_identificatie,
  bronzaaktype_omschrijving,
  bronzaaktype_url
)
VALUES
(
    (SELECT COALESCE(MAX(id),0) FROM catalogi_zaaktype) + 1,
    '2025-01-01',
    NULL,
    false,
    '338f0ea0-f401-4766-a910-396717f1d87d',
    'bpmn-test-zaaktype-6',
    'BPMN test zaaktype 6',
    'Generieke omschrijving van BPMN test zaaktype 6',
    'openbaar',
    'BPMN test zaaktype 6',
    'BPMN test zaaktype 6',
    '',
    'extern',
    'Indienen',
    'Schade en aansprakelijkheid',
    'Behandelen',
    'P30D',
    NULL,
    true,
    true,
    'P1M',
    '{}',
    false,
    '',
    '{}',
    '2025-01-01',
    '{}',
    'https://selectielijst.openzaak.nl/api/v1/procestypen/c844637e-6393-4202-b030-e1bffb08a9b0',
    'BPMN test zaaktype 6',
    '',
    1,
    2020,
    '_etag',
    '002564440',
    '',
    '',
    '',
    '',
    '',
    ''
);


-- RESULTAATTYPES

INSERT INTO catalogi_resultaattype
(
    id,
    uuid,
    omschrijving,
    resultaattypeomschrijving,
    omschrijving_generiek,
    selectielijstklasse,
    archiefnominatie,
    archiefactietermijn,
    brondatum_archiefprocedure_afleidingswijze,
    brondatum_archiefprocedure_datumkenmerk,
    brondatum_archiefprocedure_einddatum_bekend,
    brondatum_archiefprocedure_objecttype,
    brondatum_archiefprocedure_registratie,
    brondatum_archiefprocedure_procestermijn,
    toelichting,
    zaaktype_id,
    _etag,
    indicatie_specifiek,
    procesobjectaard,
    procestermijn,
    datum_begin_geldigheid,
    datum_einde_geldigheid
)
VALUES
(
    (SELECT COALESCE(MAX(id),0) FROM catalogi_resultaattype) + 1,
    'fd23b4e0-6c93-43c3-945b-41cf3c5a1d96',
    'Afgebroken',
    'https://selectielijst.openzaak.nl/api/v1/resultaattypeomschrijvingen/ce8cf476-0b59-496f-8eee-957a7c6e2506',
    'Afgebroken',
    'https://selectielijst.openzaak.nl/api/v1/resultaten/f3fa6648-6cfe-47c5-916f-669e18ea9113',
    'vernietigen',
    'P1Y',
    'afgehandeld',
    '',
    false,
    '',
    '',
    NULL,
    '',
    (SELECT id FROM catalogi_zaaktype WHERE uuid = '338f0ea0-f401-4766-a910-396717f1d87d'),
    '_etag',
    NULL,
    '',
    NULL,
    NULL,
    NULL
);

INSERT INTO catalogi_resultaattype
(
    id,
    uuid,
    omschrijving,
    resultaattypeomschrijving,
    omschrijving_generiek,
    selectielijstklasse,
    archiefnominatie,
    archiefactietermijn,
    brondatum_archiefprocedure_afleidingswijze,
    brondatum_archiefprocedure_datumkenmerk,
    brondatum_archiefprocedure_einddatum_bekend,
    brondatum_archiefprocedure_objecttype,
    brondatum_archiefprocedure_registratie,
    brondatum_archiefprocedure_procestermijn,
    toelichting,
    zaaktype_id,
    _etag,
    indicatie_specifiek,
    procesobjectaard,
    procestermijn,
    datum_begin_geldigheid,
    datum_einde_geldigheid
)
VALUES
(
    (SELECT COALESCE(MAX(id),0) FROM catalogi_resultaattype) + 1,
    '695a2cc6-5e72-4b9d-a4ac-2f3ad944753e',
    'Niet opgelegd',
    'https://selectielijst.openzaak.nl/api/v1/resultaattypeomschrijvingen/7cb315fb-4f7b-4a43-aca1-e4522e4c73b3',
    'Afgehandeld',
    'https://selectielijst.openzaak.nl/api/v1/resultaten/f3fa6648-6cfe-47c5-916f-669e18ea9113',
    'vernietigen',
    'P5Y',
    'afgehandeld',
    '',
    false,
    '',
    '',
    NULL,
    '',
    (SELECT id FROM catalogi_zaaktype WHERE uuid = '338f0ea0-f401-4766-a910-396717f1d87d'),
    '_etag',
    NULL,
    '',
    NULL,
    NULL,
    NULL
);

INSERT INTO catalogi_resultaattype
(
    id,
    uuid,
    omschrijving,
    resultaattypeomschrijving,
    omschrijving_generiek,
    selectielijstklasse,
    archiefnominatie,
    archiefactietermijn,
    brondatum_archiefprocedure_afleidingswijze,
    brondatum_archiefprocedure_datumkenmerk,
    brondatum_archiefprocedure_einddatum_bekend,
    brondatum_archiefprocedure_objecttype,
    brondatum_archiefprocedure_registratie,
    brondatum_archiefprocedure_procestermijn,
    toelichting,
    zaaktype_id,
    _etag,
    indicatie_specifiek,
    procesobjectaard,
    procestermijn,
    datum_begin_geldigheid,
    datum_einde_geldigheid
)
VALUES
(
    (SELECT COALESCE(MAX(id),0) FROM catalogi_resultaattype) + 1,
    '4fcadc1a-1b25-481b-8689-4513ec5764fc',
    'Opgelegd - Eigenschap',
    'https://selectielijst.openzaak.nl/api/v1/resultaattypeomschrijvingen/ce8cf476-0b59-496f-8eee-957a7c6e2506',
    'Verleend',
    'https://selectielijst.openzaak.nl/api/v1/resultaten/7a2728e6-3d77-4b67-9b6d-13e19d39455e',
    'vernietigen',
    'P5Y',
    'eigenschap',
    'brondatum',
    false,
    '',
    '',
    NULL,
    '',
    (SELECT id FROM catalogi_zaaktype WHERE uuid = '338f0ea0-f401-4766-a910-396717f1d87d'),
    '_etag',
    NULL,
    '',
    NULL,
    NULL,
    NULL
);


-- STATUSTYPES

INSERT INTO catalogi_statustype
(
  id,
  uuid,
  statustype_omschrijving,
  statustype_omschrijving_generiek,
  statustypevolgnummer,
  informeren,
  statustekst,
  toelichting,
  zaaktype_id,
  _etag,
  doorlooptijd,
  datum_begin_geldigheid,
  datum_einde_geldigheid
)
VALUES
(
  (SELECT COALESCE(MAX(id),0) FROM catalogi_statustype) + 1,
  'f538bb92-d6b3-4142-ae74-4de260b48d88',
  'Afgerond',
  '',
  12,
  false,
  '',
  '',
  (SELECT id FROM catalogi_zaaktype WHERE uuid = '338f0ea0-f401-4766-a910-396717f1d87d'),
  '_etag',
  NULL,
  NULL,
  NULL
);


-- ROLTYPEN

INSERT INTO catalogi_roltype
(
  id,
  uuid,
  omschrijving,
  omschrijving_generiek,
  zaaktype_id,
  _etag,
  datum_begin_geldigheid,
  datum_einde_geldigheid
)
VALUES
(
  (SELECT COALESCE(MAX(id),0) FROM catalogi_roltype) + 1,
  '54482486-fb05-4875-a7cc-70de8a1a9918',
  'Melder',
  'initiator',
  (SELECT id FROM catalogi_zaaktype WHERE uuid = '338f0ea0-f401-4766-a910-396717f1d87d'),
  '_etag',
  NULL,
  NULL
);

INSERT INTO catalogi_roltype
(
  id,
  uuid,
  omschrijving,
  omschrijving_generiek,
  zaaktype_id,
  _etag,
  datum_begin_geldigheid,
  datum_einde_geldigheid
)
VALUES
(
  (SELECT COALESCE(MAX(id),0) FROM catalogi_roltype) + 1,
  'fd0ff2e8-d8f6-4511-9c4e-d058221df67a',
  'Behandelaar',
  'behandelaar',
  (SELECT id FROM catalogi_zaaktype WHERE uuid = '338f0ea0-f401-4766-a910-396717f1d87d'),
  '_etag',
  NULL,
  NULL
);


-- ZAAKTYPEN INFORMATIEOBJECTTYPE

-- bijlage
INSERT INTO catalogi_zaaktypeinformatieobjecttype
(id, uuid, volgnummer, richting, informatieobjecttype_id, statustype_id, zaaktype_id, _etag)
VALUES
(
  (SELECT COALESCE(MAX(id),0) FROM catalogi_zaaktypeinformatieobjecttype) + 1,
  '1b2a4572-e4dc-4709-b145-8d15db217a1b',
  (SELECT COALESCE(MAX(volgnummer),0) FROM catalogi_zaaktypeinformatieobjecttype) + 1,
  'inkomend',
  (SELECT id FROM catalogi_informatieobjecttype WHERE uuid = 'b1933137-94d6-49bc-9e12-afe712512276'),
  NULL,
  (SELECT id FROM catalogi_zaaktype WHERE uuid = '338f0ea0-f401-4766-a910-396717f1d87d'),
  '_etag'
);

-- EIGENSCHAPPEN

INSERT INTO catalogi_eigenschapspecificatie (id, groep, formaat, lengte, kardinaliteit, waardenverzameling)
VALUES((SELECT COALESCE(MAX(id),0) FROM catalogi_eigenschapspecificatie) + 1, 'datum', 'datum', '8', '1', '{}');

INSERT INTO catalogi_eigenschap
(
    id,
    uuid,
    eigenschapnaam,
    definitie,
    toelichting,
    specificatie_van_eigenschap_id,
    zaaktype_id,
    _etag,
    statustype_id,
    datum_begin_geldigheid,
    datum_einde_geldigheid
)
VALUES
(
    (SELECT COALESCE(MAX(id),0) FROM catalogi_eigenschap) + 1,
    '0de3bf9e-1a6e-4a22-a51a-3e1431618515',
    'brondatum',
    'Startdatum van de bewaartermijn',
    '',
    (SELECT MAX(id) FROM catalogi_eigenschapspecificatie),
    (SELECT id FROM catalogi_zaaktype WHERE uuid = '338f0ea0-f401-4766-a910-396717f1d87d'),
    '_etag',
    NULL,
    NULL,
    NULL
);
