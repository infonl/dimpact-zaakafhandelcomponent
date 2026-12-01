/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { GeneratedType } from "../utils/generated-types";
import {
  type AfterSuccess,
  type NoInvalidation,
  read,
  search,
} from "./invalidation";
import {
  bagObjecten,
  besluitHistorie,
  document,
  documentenVanElkeZaak,
  documentenVanZaak,
  geautoriseerdeMedewerkers,
  koppelbareZaken,
  mailtemplateKoppelingen,
  mailtemplates,
  opschorting,
  planItems,
  processDefinitions,
  taken,
  takenVanZaak,
  zaak,
  zaaktypeCatalogus,
  zaaktypeConfiguraties,
} from "./invalidation-map";

export type ScreenEventContext = { id: string; detail: string | null };

/** `notice`: a change by someone else is announced with a toast when a refreshed read is on screen. */
export type ScreenEventRule = (
  | NoInvalidation
  | AfterSuccess<ScreenEventContext>
) & { notice?: true };

export type ScreenEventMap = {
  readonly [Type in GeneratedType<"ScreenEventType">]: ScreenEventRule;
};

const BATCH_PROGRESS = "batch progress, read by BatchProcessService";

/** The detail of a signaleringen event is the signalering type, so only the lists of that type are read again. */
const signaleringen = ({ detail }: ScreenEventContext) => {
  const ofType = detail
    ? { path: { type: detail as GeneratedType<"Type"> } }
    : undefined;
  return [
    read("/rest/signaleringen/latest"),
    read("/rest/signaleringen/taken/{type}", ofType),
    read("/rest/signaleringen/informatieobjecten/{type}", ofType),
    search("/rest/signaleringen/zaken/{type}"),
  ];
};

const signaleringLijsten = (objectType: GeneratedType<"ZoekObjectType">) => {
  switch (objectType) {
    case "ZAAK":
      return [search("/rest/signaleringen/zaken/{type}")];
    case "TAAK":
      return [read("/rest/signaleringen/taken/{type}")];
    case "DOCUMENT":
      return [read("/rest/signaleringen/informatieobjecten/{type}")];
    default:
      return [];
  }
};

const referentietabellen = () => [
  read("/rest/referentietabellen"),
  read("/rest/referentietabellen/{id}"),
  read("/rest/referentietabellen/code/{code}"),
  read("/rest/referentietabellen/afzender"),
  read("/rest/referentietabellen/communicatiekanaal/{inclusiefEFormulier}"),
  read("/rest/referentietabellen/server-error-text"),
  read("/rest/referentietabellen/brp-doelbinding-zoek-waarde"),
  read("/rest/referentietabellen/brp-doelbinding-raadpleeg-waarde"),
  read("/rest/referentietabellen/brp-verwerkingregister-waarde"),
  read("/rest/zaakafhandelparameters/replyTo"),
  read("/rest/health-check/referentietabellen"),
];

/**
 * What each screen event invalidates, for every event type, so that the cache follows the changes of other users and
 * of the user's other tabs. The events of the user's own writes in this tab do not arrive; `INVALIDATION_MAP`
 * covers those.
 */
export const SCREEN_EVENT_MAP: ScreenEventMap = {
  ZAAK: {
    // the plan items of the action menu follow the status and the opschorting of the zaak, and the documents
    // include those of the zaken linked to it
    refresh: ({ id }) => [
      ...zaak(id),
      opschorting(id),
      ...bagObjecten(id),
      ...planItems(id),
      ...documentenVanZaak(id),
    ],
    notice: true,
  },
  ZAAK_ROLLEN: {
    refresh: ({ id }) => [
      ...zaak(id),
      read("/rest/zaken/zaak/{uuid}/betrokkene", { path: { uuid: id } }),
      ...geautoriseerdeMedewerkers(id),
    ],
    notice: true,
  },
  ZAAK_TAKEN: {
    refresh: ({ id }) => [...takenVanZaak(id), ...planItems(id), ...zaak(id)],
    // a taak that is not on screen is read again on its next visit, as after a write of the taken of a zaak
    markStale: () => [taken()],
  },
  ZAAK_BESLUITEN: {
    refresh: ({ id }) => [...zaak(id), ...documentenVanZaak(id)],
    notice: true,
  },
  ZAAK_INFORMATIEOBJECTEN: {
    refresh: ({ id }) => [
      ...documentenVanZaak(id),
      // a taak's historie lists the documents created from it, also those SmartDocuments adds later
      read("/rest/taken/{taskId}/historie"),
    ],
  },
  ZAAK_NOTITIES: {
    refresh: ({ id }) => [
      read("/rest/notities/zaken/{uuid}", { path: { uuid: id } }),
    ],
  },
  TAAK: {
    refresh: ({ id }) => [
      read("/rest/taken/{taskId}", { path: { taskId: id } }),
      read("/rest/taken/{taskId}/historie", { path: { taskId: id } }),
    ],
    notice: true,
  },
  BESLUIT: { refresh: ({ id }) => besluitHistorie(id) },
  BESLUIT_INFORMATIEOBJECTEN: { refresh: ({ id }) => besluitHistorie(id) },
  ENKELVOUDIG_INFORMATIEOBJECT: {
    refresh: ({ id }) => [...document(id), ...documentenVanElkeZaak()],
  },
  SIGNALERINGEN: { refresh: signaleringen },
  ZAAKTYPE_CONFIGURATIES: {
    // a notification of the catalogue about a zaaktype comes without a detail, and so reads every zaaktype again
    refresh: ({ detail }) => [
      ...zaaktypeConfiguraties(detail),
      ...zaaktypeCatalogus(detail),
    ],
  },
  MAIL_TEMPLATES: {
    refresh: () => [
      ...mailtemplates(),
      // the event names no template, so every template that is open reads itself again
      read("/rest/beheer/mailtemplates/{id}"),
      ...mailtemplateKoppelingen(),
    ],
  },
  REFERENTIETABELLEN: { refresh: referentietabellen },
  BPMN_PROCESS_DEFINITIONS: {
    refresh: () => [
      ...processDefinitions(),
      read("/rest/zaakafhandelparameters/formulierdefinities"),
    ],
  },
  INBOX_DOCUMENTEN: { refresh: () => [search("/rest/inboxdocumenten")] },
  ONTKOPPELDE_DOCUMENTEN: {
    refresh: () => [search("/rest/ontkoppeldedocumenten")],
  },
  INBOX_PRODUCTAANVRAGEN: {
    refresh: () => [search("/rest/inbox-productaanvragen")],
  },
  GEBRUIKERSVOORKEUREN: {
    refresh: () => [
      read("/rest/gebruikersvoorkeuren/dasboardcard/actief"),
      read("/rest/gebruikersvoorkeuren/tabel-gegevens/{werklijst}"),
      read("/rest/gebruikersvoorkeuren/zoekopdracht/{lijstID}"),
    ],
  },
  SIGNALERING_INSTELLINGEN: {
    refresh: () => [
      read("/rest/signaleringen/instellingen"),
      read("/rest/signaleringen/group/{groupId}/instellingen"),
      read("/rest/signaleringen/typen/dashboard"),
    ],
  },
  ZOEKINDEX: {
    refresh: ({ id }) => [
      search("/rest/zoeken/list", {
        type: id as GeneratedType<"ZoekObjectType">,
      }),
      // the global search, which shows every object type
      search("/rest/zoeken/list", { type: undefined }),
      // a signalering on the dashboard shows the zaak, taak or document itself, which someone else may have changed
      ...signaleringLijsten(id as GeneratedType<"ZoekObjectType">),
      ...(id === "ZAAK"
        ? [read("/rest/zaken/waarschuwing"), koppelbareZaken()]
        : []),
    ],
  },
  ZAKEN_VERDELEN: { none: BATCH_PROGRESS },
  ZAKEN_VRIJGEVEN: { none: BATCH_PROGRESS },
  TAKEN_VERDELEN: { none: BATCH_PROGRESS },
  TAKEN_VRIJGEVEN: { none: BATCH_PROGRESS },
  ANY: { none: "a subscription wildcard, never sent by the server" },
};
