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
  documentenVanZaak,
  geautoriseerdeMedewerkers,
  mailtemplateKoppelingen,
  mailtemplates,
  opschorting,
  planItems,
  processDefinitions,
  takenVanZaak,
  zaak,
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
];

const zaaktypeConfiguraties = (zaaktypeUuid: string | null) => [
  read("/rest/zaakafhandelparameters"),
  read("/rest/zaaktypen"),
  ...(zaaktypeUuid
    ? [
        read("/rest/zaakafhandelparameters/{zaaktypeUUID}", {
          path: { zaaktypeUUID: zaaktypeUuid },
        }),
        read(
          "/rest/zaakafhandelparameters/{zaakafhandelUUID}/smartdocuments-templates-mapping",
          { path: { zaakafhandelUUID: zaaktypeUuid } },
        ),
        read("/rest/zaaktypen/{zaaktypeUuid}", { path: { zaaktypeUuid } }),
      ]
    : [
        read("/rest/zaakafhandelparameters/{zaaktypeUUID}"),
        read(
          "/rest/zaakafhandelparameters/{zaakafhandelUUID}/smartdocuments-templates-mapping",
        ),
        read("/rest/zaaktypen/{zaaktypeUuid}"),
      ]),
];

const besluitenVanZaak = (zaakUuid: string) =>
  read("/rest/zaken/besluit/zaakUuid/{zaakUuid}", { path: { zaakUuid } });

/**
 * What each screen event invalidates, for every event type, so that the cache follows the changes of other users and
 * of the user's other tabs. The events of the user's own writes in this tab do not arrive; `INVALIDATION_MAP`
 * covers those.
 */
export const SCREEN_EVENT_MAP: ScreenEventMap = {
  ZAAK: {
    // the plan items of the action menu follow the status and the opschorting of the zaak
    refresh: ({ id }) => [
      ...zaak(id),
      opschorting(id),
      ...bagObjecten(id),
      ...planItems(id),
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
  },
  ZAAK_BESLUITEN: {
    refresh: ({ id }) => [
      besluitenVanZaak(id),
      ...zaak(id),
      ...documentenVanZaak(id),
    ],
    notice: true,
  },
  ZAAK_INFORMATIEOBJECTEN: {
    refresh: ({ id }) => [
      ...documentenVanZaak(id),
      // a taak's historie lists the documents created from it, also those SmartDocuments adds later
      read("/rest/taken/{taskId}/historie"),
    ],
    notice: true,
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
  BESLUIT: {
    refresh: ({ id }) => [
      ...besluitHistorie(id),
      read("/rest/zaken/besluit/zaakUuid/{zaakUuid}"),
    ],
  },
  BESLUIT_INFORMATIEOBJECTEN: {
    refresh: ({ id }) => [
      ...besluitHistorie(id),
      read("/rest/zaken/besluit/zaakUuid/{zaakUuid}"),
    ],
  },
  ENKELVOUDIG_INFORMATIEOBJECT: {
    refresh: ({ id }) => [
      ...document(id),
      search("/rest/informatieobjecten/informatieobjectenList"),
    ],
    notice: true,
  },
  SIGNALERINGEN: { refresh: signaleringen },
  ZAAKTYPE_CONFIGURATIES: {
    refresh: ({ detail }) => zaaktypeConfiguraties(detail),
  },
  MAIL_TEMPLATES: {
    refresh: () => [...mailtemplates(), ...mailtemplateKoppelingen()],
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
      ...(id === "ZAAK" ? [read("/rest/zaken/waarschuwing")] : []),
    ],
  },
  ZAKEN_VERDELEN: { none: BATCH_PROGRESS },
  ZAKEN_VRIJGEVEN: { none: BATCH_PROGRESS },
  TAKEN_VERDELEN: { none: BATCH_PROGRESS },
  TAKEN_VRIJGEVEN: { none: BATCH_PROGRESS },
  ANY: { none: "a subscription wildcard, never sent by the server" },
};
