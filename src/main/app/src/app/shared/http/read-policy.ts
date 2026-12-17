/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import type { PathsWithMethod } from "openapi-typescript-helpers";
import { GeneratedType } from "../utils/generated-types";
import type { Paths } from "./http-client";

/**
 * How a cached read follows a change on the server:
 * - `events`: the screen events whose rule in `SCREEN_EVENT_MAP` reads it again;
 * - `static`: it changes only with a deployment, so the cache never goes stale;
 * - `external`: another system owns it and sends ZAC no notification, so it follows the `staleTime` of a read;
 * - `notCached`: the frontend does not read it through the query cache.
 */
export type ReadPolicy =
  | { events: readonly GeneratedType<"ScreenEventType">[] }
  | { static: string }
  | { external: string }
  | { notCached: string };

export type ReadPolicyMap = {
  readonly [Path in PathsWithMethod<Paths, "get">]: ReadPolicy;
};

const STATIC_DEPLOYMENT = "the configuration of the deployment";
const STATIC_IN_CODE = "a fixed list in the code of ZAC";
const STATIC_MIGRATION = "a list that only a database migration changes";
const EXTERNAL_PERSONS_AND_COMPANIES =
  "the BRP, the KVK, the BAG or Open Klant, which send ZAC no notifications";
const EXTERNAL_SMARTDOCUMENTS =
  "SmartDocuments, which sends ZAC no notifications";
const EXTERNAL_IDENTITY =
  "Keycloak and the PABC, which send ZAC no notifications";
const EXTERNAL_PERMISSIONS =
  "Keycloak and the PABC, which send ZAC no notifications; the server checks every permission again on each request";
const NOT_READ_HERE =
  "read by an administrator or another system, not by the frontend";
const OPENED_AS_LINK =
  "opened by the browser as a link, a download or an image";

/**
 * A decision for every read over `GET`, so that a new endpoint does not compile until it says how its cache follows
 * a change. A spec checks the `events` against `SCREEN_EVENT_MAP`.
 */
export const READ_POLICY: ReadPolicyMap = {
  "/rest/admin/cmmn/completetasksmissingscopeid": { notCached: NOT_READ_HERE },
  "/rest/admin/cmmn/countmissingvariables": { notCached: NOT_READ_HERE },
  "/rest/admin/cmmn/fixexistingzaaktypeuuid/{zaaktypeuuid}": {
    notCached: NOT_READ_HERE,
  },
  "/rest/admin/cmmn/fixmissingzaaktypeuuid/{zaaktypeuuid}": {
    notCached: NOT_READ_HERE,
  },
  "/rest/admin/cmmn/logtasksmissingscopeid": { notCached: NOT_READ_HERE },
  "/rest/admin/cmmn/logzaaktypeuuid": { notCached: NOT_READ_HERE },
  "/rest/admin/notificaties/mislukt": { notCached: NOT_READ_HERE },
  "/rest/admin/util": { notCached: NOT_READ_HERE },
  "/rest/admin/util/cache": { notCached: NOT_READ_HERE },
  "/rest/admin/util/cache/clear": { notCached: NOT_READ_HERE },
  "/rest/admin/util/cache/zhps": { notCached: NOT_READ_HERE },
  "/rest/admin/util/cache/zhps/clear": { notCached: NOT_READ_HERE },
  "/rest/admin/util/cache/ztc": { notCached: NOT_READ_HERE },
  "/rest/admin/util/cache/ztc/clear": { notCached: NOT_READ_HERE },
  "/rest/admin/util/memory": { notCached: NOT_READ_HERE },
  "/rest/admin/util/sensitive-data/clear": { notCached: NOT_READ_HERE },
  "/rest/bag/zaak/{zaakUuid}": { events: ["ZAAK"] },
  "/rest/bag/{type}/{id}": { external: EXTERNAL_PERSONS_AND_COMPANIES },
  "/rest/beheer/mailtemplatekoppeling": {
    events: ["ZAAKTYPE_CONFIGURATIES", "MAIL_TEMPLATES"],
  },
  "/rest/beheer/mailtemplatekoppeling/{id}": { notCached: NOT_READ_HERE },
  "/rest/beheer/mailtemplates": { events: ["MAIL_TEMPLATES"] },
  "/rest/beheer/mailtemplates/koppelbaar": { events: ["MAIL_TEMPLATES"] },
  "/rest/beheer/mailtemplates/variabelen/{mail}": { static: STATIC_IN_CODE },
  "/rest/beheer/mailtemplates/{id}": { events: ["MAIL_TEMPLATES"] },
  "/rest/bpmn-process-definitions": { events: ["BPMN_PROCESS_DEFINITIONS"] },
  "/rest/bpmn-process-definitions/{key}/download": {
    events: ["BPMN_PROCESS_DEFINITIONS"],
  },
  "/rest/configuratie/brp/doelbinding-setup-enabled": {
    static: STATIC_DEPLOYMENT,
  },
  "/rest/configuratie/feature-flags/bpmn-modeler": {
    static: STATIC_DEPLOYMENT,
  },
  "/rest/configuratie/file-types": { static: STATIC_DEPLOYMENT },
  "/rest/configuratie/gemeente": { notCached: NOT_READ_HERE },
  "/rest/configuratie/gemeente/code": { static: STATIC_DEPLOYMENT },
  "/rest/configuratie/max-file-size-mb": { static: STATIC_DEPLOYMENT },
  "/rest/configuratie/max-in-memory-file-size-mb": { notCached: NOT_READ_HERE },
  "/rest/configuratie/talen": { static: STATIC_DEPLOYMENT },
  "/rest/configuratie/talen/default": { static: STATIC_DEPLOYMENT },
  "/rest/gebruikersvoorkeuren/dasboardcard/actief": {
    events: ["GEBRUIKERSVOORKEUREN"],
  },
  "/rest/gebruikersvoorkeuren/tabel-gegevens/{werklijst}": {
    events: ["GEBRUIKERSVOORKEUREN"],
  },
  "/rest/gebruikersvoorkeuren/zoekopdracht/{lijstID}": {
    events: ["GEBRUIKERSVOORKEUREN"],
  },
  "/rest/health-check/build-informatie": { static: STATIC_DEPLOYMENT },
  "/rest/health-check/referentietabellen": { events: ["REFERENTIETABELLEN"] },
  "/rest/health-check/zaaktypes": { events: ["ZAAKTYPE_CONFIGURATIES"] },
  "/rest/identity/groups": { external: EXTERNAL_IDENTITY },
  "/rest/identity/groups/{groupId}/users": { external: EXTERNAL_IDENTITY },
  "/rest/identity/loggedInUser": { external: EXTERNAL_IDENTITY },
  "/rest/identity/users": { external: EXTERNAL_IDENTITY },
  "/rest/identity/zaaktype/{zaaktypeDescription}/behandelaar-groups": {
    external: EXTERNAL_IDENTITY,
  },
  "/rest/inbox-productaanvragen/{uuid}/pdfPreview": {
    notCached: OPENED_AS_LINK,
  },
  "/rest/informatieobjecten/informatieobject/versie/{uuid}/{version}": {
    events: ["ENKELVOUDIG_INFORMATIEOBJECT"],
  },
  "/rest/informatieobjecten/informatieobject/{informatieObjectUuid}/zaakidentificaties":
    {
      events: [
        "ZAAK",
        "ZAAK_BESLUITEN",
        "ZAAK_INFORMATIEOBJECTEN",
        "ENKELVOUDIG_INFORMATIEOBJECT",
      ],
    },
  "/rest/informatieobjecten/informatieobject/{uuid}": {
    events: ["ENKELVOUDIG_INFORMATIEOBJECT"],
  },
  "/rest/informatieobjecten/informatieobject/{uuid}/download": {
    notCached: OPENED_AS_LINK,
  },
  "/rest/informatieobjecten/informatieobject/{uuid}/historie": {
    events: ["ENKELVOUDIG_INFORMATIEOBJECT"],
  },
  "/rest/informatieobjecten/informatieobject/{uuid}/huidigeversie": {
    events: ["ENKELVOUDIG_INFORMATIEOBJECT"],
  },
  "/rest/informatieobjecten/informatieobject/{uuid}/zaakinformatieobjecten": {
    events: ["ENKELVOUDIG_INFORMATIEOBJECT"],
  },
  "/rest/informatieobjecten/informatieobject/{uuid}/{versie}/preview": {
    notCached: OPENED_AS_LINK,
  },
  "/rest/informatieobjecten/informatieobject/{uuid}/{version}/download": {
    notCached: OPENED_AS_LINK,
  },
  "/rest/informatieobjecten/informatieobjecten/zaak/{zaakUuid}/teVerzenden": {
    events: [
      "ZAAK",
      "ZAAK_BESLUITEN",
      "ZAAK_INFORMATIEOBJECTEN",
      "ENKELVOUDIG_INFORMATIEOBJECT",
    ],
  },
  "/rest/informatieobjecten/informatieobjecttypes/zaak/{zaakUuid}": {
    events: ["ZAAKTYPE_CONFIGURATIES"],
  },
  "/rest/informatieobjecten/informatieobjecttypes/{zaakTypeUuid}": {
    events: ["ZAAKTYPE_CONFIGURATIES"],
  },
  "/rest/informatieobjecten/zaakinformatieobject/{uuid}/informatieobject": {
    events: ["ENKELVOUDIG_INFORMATIEOBJECT"],
  },
  "/rest/internal/indexeren/herindexeren": { notCached: NOT_READ_HERE },
  "/rest/internal/indexeren/herindexeren/{type}": { notCached: NOT_READ_HERE },
  "/rest/internal/signaleringen/send-signaleringen": {
    notCached: NOT_READ_HERE,
  },
  "/rest/klanten/basisprofiel/{kvkNummer}": {
    external: EXTERNAL_PERSONS_AND_COMPANIES,
  },
  "/rest/klanten/contactdetails/person/{temporaryPersonId}": {
    external: EXTERNAL_PERSONS_AND_COMPANIES,
  },
  "/rest/klanten/person/{temporaryPersonId}": {
    external: EXTERNAL_PERSONS_AND_COMPANIES,
  },
  "/rest/klanten/personen/gemeenten": { external: EXTERNAL_IDENTITY },
  "/rest/klanten/personen/parameters": { external: EXTERNAL_IDENTITY },
  "/rest/klanten/rechtspersoon/kvknummer/{kvkNummer}": {
    external: EXTERNAL_PERSONS_AND_COMPANIES,
  },
  "/rest/klanten/rechtspersoon/rsin/{rsin}": {
    external: EXTERNAL_PERSONS_AND_COMPANIES,
  },
  "/rest/klanten/roltype": { events: ["ZAAKTYPE_CONFIGURATIES"] },
  "/rest/klanten/roltype/{zaaktypeUuid}/betrokkene": {
    events: ["ZAAKTYPE_CONFIGURATIES"],
  },
  "/rest/klanten/vestiging/{vestigingsnummer}": {
    external: EXTERNAL_PERSONS_AND_COMPANIES,
  },
  "/rest/klanten/vestiging/{vestigingsnummer}/{kvkNummer}": {
    external: EXTERNAL_PERSONS_AND_COMPANIES,
  },
  "/rest/klanten/vestigingsprofiel/{vestigingsnummer}": {
    external: EXTERNAL_PERSONS_AND_COMPANIES,
  },
  "/rest/mailtemplates/{mailtemplateEnum}/{zaakUUID}": {
    events: ["ZAAKTYPE_CONFIGURATIES", "MAIL_TEMPLATES"],
  },
  "/rest/notities/zaken/{uuid}": { events: ["ZAAK_NOTITIES"] },
  "/rest/planitems/humanTaskPlanItem/{id}": { events: ["ZAAK", "ZAAK_TAKEN"] },
  "/rest/planitems/zaak/{uuid}/humanTaskPlanItems": {
    events: ["ZAAK", "ZAAK_TAKEN"],
  },
  "/rest/planitems/zaak/{uuid}/userEventListenerPlanItems": {
    events: ["ZAAK", "ZAAK_TAKEN"],
  },
  "/rest/policy/brpRechten": { external: EXTERNAL_PERMISSIONS },
  "/rest/policy/notitieRechten": { external: EXTERNAL_PERMISSIONS },
  "/rest/policy/overigeRechten": { external: EXTERNAL_PERMISSIONS },
  "/rest/policy/werklijstRechten": { external: EXTERNAL_PERMISSIONS },
  "/rest/referentietabellen": { events: ["REFERENTIETABELLEN"] },
  "/rest/referentietabellen/afzender": { events: ["REFERENTIETABELLEN"] },
  "/rest/referentietabellen/brp-doelbinding-raadpleeg-waarde": {
    events: ["REFERENTIETABELLEN"],
  },
  "/rest/referentietabellen/brp-doelbinding-zoek-waarde": {
    events: ["REFERENTIETABELLEN"],
  },
  "/rest/referentietabellen/brp-verwerkingregister-waarde": {
    events: ["REFERENTIETABELLEN"],
  },
  "/rest/referentietabellen/code/{code}": { events: ["REFERENTIETABELLEN"] },
  "/rest/referentietabellen/communicatiekanaal/{inclusiefEFormulier}": {
    events: ["REFERENTIETABELLEN"],
  },
  "/rest/referentietabellen/server-error-text": {
    events: ["REFERENTIETABELLEN"],
  },
  "/rest/referentietabellen/{id}": { events: ["REFERENTIETABELLEN"] },
  "/rest/signaleringen/group/{groupId}/instellingen": {
    events: ["SIGNALERING_INSTELLINGEN"],
  },
  "/rest/signaleringen/informatieobjecten/{type}": {
    events: ["SIGNALERINGEN", "ZOEKINDEX"],
  },
  "/rest/signaleringen/instellingen": { events: ["SIGNALERING_INSTELLINGEN"] },
  "/rest/signaleringen/latest": { events: ["SIGNALERINGEN"] },
  "/rest/signaleringen/taken/{type}": {
    events: ["SIGNALERINGEN", "ZOEKINDEX"],
  },
  "/rest/signaleringen/typen/dashboard": {
    events: ["SIGNALERING_INSTELLINGEN"],
  },
  "/rest/taken/zaak/{zaakUUID}": { events: ["ZAAK_TAKEN"] },
  "/rest/taken/{taskId}": { events: ["ZAAK_TAKEN", "TAAK"] },
  "/rest/taken/{taskId}/historie": {
    events: ["ZAAK_TAKEN", "ZAAK_INFORMATIEOBJECTEN", "TAAK"],
  },
  "/rest/zaakafhandelparameters": { events: ["ZAAKTYPE_CONFIGURATIES"] },
  "/rest/zaakafhandelparameters/formulierdefinities": {
    events: ["BPMN_PROCESS_DEFINITIONS"],
  },
  "/rest/zaakafhandelparameters/process-definitions": {
    events: ["BPMN_PROCESS_DEFINITIONS"],
  },
  "/rest/zaakafhandelparameters/replyTo": { events: ["REFERENTIETABELLEN"] },
  "/rest/zaakafhandelparameters/resultaattypes/{zaaktypeUUID}": {
    events: ["ZAAKTYPE_CONFIGURATIES"],
  },
  "/rest/zaakafhandelparameters/smartdocuments-templates": {
    external: EXTERNAL_SMARTDOCUMENTS,
  },
  "/rest/zaakafhandelparameters/zaakbeeindigredenen": {
    static: STATIC_MIGRATION,
  },
  "/rest/zaakafhandelparameters/zaakbeeindigredenen/{zaaktypeUUID}": {
    events: ["ZAAKTYPE_CONFIGURATIES"],
  },
  "/rest/zaakafhandelparameters/{zaakafhandelUUID}/smartdocuments-templates-mapping":
    { events: ["ZAAKTYPE_CONFIGURATIES"] },
  "/rest/zaakafhandelparameters/{zaaktypeUUID}": {
    events: ["ZAAKTYPE_CONFIGURATIES"],
  },
  "/rest/zaaktypen": { events: ["ZAAKTYPE_CONFIGURATIES"] },
  "/rest/zaaktypen/{zaaktypeUuid}": { events: ["ZAAKTYPE_CONFIGURATIES"] },
  "/rest/zaken/besluit/zaakUuid/{zaakUuid}": { notCached: NOT_READ_HERE },
  "/rest/zaken/besluit/{uuid}/historie": {
    events: ["BESLUIT", "BESLUIT_INFORMATIEOBJECTEN"],
  },
  "/rest/zaken/besluittypes/{zaaktypeUUID}": {
    events: ["ZAAKTYPE_CONFIGURATIES"],
  },
  "/rest/zaken/gekoppelde-zaken/zaaktypen": {
    events: ["ZAAKTYPE_CONFIGURATIES"],
  },
  "/rest/zaken/procesvariabelen": { static: STATIC_IN_CODE },
  "/rest/zaken/resultaattypes/{zaaktypeUUID}": {
    events: ["ZAAKTYPE_CONFIGURATIES"],
  },
  "/rest/zaken/statustypes/{zaaktypeUUID}": {
    events: ["ZAAKTYPE_CONFIGURATIES"],
  },
  "/rest/zaken/waarschuwing": { events: ["ZOEKINDEX"] },
  "/rest/zaken/zaak/id/{identificatie}": {
    events: ["ZAAK", "ZAAK_ROLLEN", "ZAAK_TAKEN", "ZAAK_BESLUITEN"],
  },
  "/rest/zaken/zaak/{uuid}": {
    events: ["ZAAK", "ZAAK_ROLLEN", "ZAAK_TAKEN", "ZAAK_BESLUITEN"],
  },
  "/rest/zaken/zaak/{uuid}/afzender": { events: ["ZAAKTYPE_CONFIGURATIES"] },
  "/rest/zaken/zaak/{uuid}/afzender/default": { notCached: NOT_READ_HERE },
  "/rest/zaken/zaak/{uuid}/betrokkene": { events: ["ZAAK_ROLLEN"] },
  "/rest/zaken/zaak/{uuid}/historie": {
    events: [
      "ZAAK",
      "ZAAK_ROLLEN",
      "ZAAK_TAKEN",
      "ZAAK_BESLUITEN",
      "ZAAK_INFORMATIEOBJECTEN",
    ],
  },
  "/rest/zaken/zaak/{uuid}/opschorting": { events: ["ZAAK"] },
  "/rest/zaken/zaak/{uuid}/zaakspecifiek-geautoriseerde-medewerkers": {
    events: ["ZAAK_ROLLEN"],
  },
  "/rest/zaken/zaak/{uuid}/zaakspecifiek-geautoriseerde-medewerkers/kandidaten":
    { events: ["ZAAK_ROLLEN"] },
  "/rest/zaken/{uuid}/process-diagram": { notCached: OPENED_AS_LINK },
  "/rest/{job-id}": { notCached: NOT_READ_HERE },
};
