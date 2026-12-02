/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { GeneratedType } from "../utils/generated-types";
import type { WriteEndpoint } from "./invalidation";
import { INVALIDATION_MAP } from "./invalidation-map";
import { SCREEN_EVENT_MAP } from "./screen-event-map";

const refreshed = (
  objectType: GeneratedType<"ScreenEventType">,
  id: string,
  detail: string | null = null,
) => SCREEN_EVENT_MAP[objectType].refresh?.({ id, detail }) ?? [];

const paths = (keys: readonly unknown[][]) => keys.map(([path]) => path);

describe("SCREEN_EVENT_MAP", () => {
  it("reads a changed zaak again, with its opschorting and BAG objecten, which do not travel with the zaak", () => {
    expect(
      paths(refreshed("ZAAK", "zaak-1") as unknown as unknown[][]),
    ).toEqual(
      expect.arrayContaining([
        "/rest/zaken/zaak/{uuid}",
        "/rest/zaken/zaak/{uuid}/opschorting",
        "/rest/bag/zaak/{zaakUuid}",
      ]),
    );
  });

  it("reads the zaak, its betrokkenen and its geautoriseerde medewerkers again on a rol change", () => {
    expect(
      paths(refreshed("ZAAK_ROLLEN", "zaak-1") as unknown as unknown[][]),
    ).toEqual(
      expect.arrayContaining([
        "/rest/zaken/zaak/{uuid}",
        "/rest/zaken/zaak/{uuid}/betrokkene",
        "/rest/zaken/zaak/{uuid}/zaakspecifiek-geautoriseerde-medewerkers",
        "/rest/zaken/zaak/{uuid}/historie",
      ]),
    );
  });

  it("reads the plan items the action menu is built from again when the taken of a zaak change", () => {
    expect(
      paths(refreshed("ZAAK_TAKEN", "zaak-1") as unknown as unknown[][]),
    ).toEqual(
      expect.arrayContaining([
        "/rest/taken/zaak/{zaakUUID}",
        "/rest/planitems/zaak/{uuid}/humanTaskPlanItems",
        "/rest/planitems/zaak/{uuid}/userEventListenerPlanItems",
      ]),
    );
  });

  it("reads the zaak, which carries its besluiten, and the documents of the zaak again when a besluit is added", () => {
    expect(
      paths(refreshed("ZAAK_BESLUITEN", "zaak-1") as unknown as unknown[][]),
    ).toEqual(
      expect.arrayContaining([
        "/rest/zaken/zaak/{uuid}",
        "/rest/informatieobjecten/informatieobjectenList",
      ]),
    );
  });

  it("reads the notities of the zaak again when they change", () => {
    expect(refreshed("ZAAK_NOTITIES", "zaak-1")).toEqual([
      ["/rest/notities/zaken/{uuid}", { path: { uuid: "zaak-1" } }],
    ]);
  });

  it("refreshes the zaak that a route or a document read by its identificatie, which the event does not carry", () => {
    expect(refreshed("ZAAK", "zaak-1")).toContainEqual([
      "/rest/zaken/zaak/id/{identificatie}",
    ]);
  });

  it("refreshes the taak and its historie when it changes", () => {
    expect(refreshed("TAAK", "taak-1")).toEqual([
      ["/rest/taken/{taskId}", { path: { taskId: "taak-1" } }],
      ["/rest/taken/{taskId}/historie", { path: { taskId: "taak-1" } }],
    ]);
  });

  it("reads the documents and the historie of the zaak and of its taken again when a document is added", () => {
    expect(
      paths(
        refreshed(
          "ZAAK_INFORMATIEOBJECTEN",
          "zaak-1",
        ) as unknown as unknown[][],
      ),
    ).toEqual(
      expect.arrayContaining([
        "/rest/informatieobjecten/informatieobjectenList",
        "/rest/zaken/zaak/{uuid}/historie",
        "/rest/taken/{taskId}/historie",
      ]),
    );
  });

  it("reads only the signalering lists of the type in the event again", () => {
    expect(refreshed("SIGNALERINGEN", "anna", "TAAK_OP_NAAM")).toContainEqual([
      "/rest/signaleringen/taken/{type}",
      { path: { type: "TAAK_OP_NAAM" } },
    ]);
  });

  it("reads the searches and the dashboard signaleringen of the object type that Solr now shows, and the global search, again", () => {
    expect(refreshed("ZOEKINDEX", "TAAK")).toEqual([
      ["/rest/zoeken/list", { type: "TAAK" }],
      ["/rest/zoeken/list", { type: undefined }],
      ["/rest/signaleringen/taken/{type}"],
    ]);
    expect(refreshed("ZOEKINDEX", "DOCUMENT")).toEqual([
      ["/rest/zoeken/list", { type: "DOCUMENT" }],
      ["/rest/zoeken/list", { type: undefined }],
      ["/rest/signaleringen/informatieobjecten/{type}"],
    ]);
  });

  it("also reads the dashboard zaken and the zaak waarschuwingen again when Solr shows changed zaken", () => {
    expect(refreshed("ZOEKINDEX", "ZAAK")).toEqual([
      ["/rest/zoeken/list", { type: "ZAAK" }],
      ["/rest/zoeken/list", { type: undefined }],
      ["/rest/signaleringen/zaken/{type}"],
      ["/rest/zaken/waarschuwing"],
      ["/rest/zaken/gekoppelde-zaken/{zaakUuid}/zoek-koppelbare-zaken"],
    ]);
  });

  it("reads an open mailtemplate again when another user changes a mailtemplate", () => {
    expect(refreshed("MAIL_TEMPLATES", "mail-templates")).toContainEqual([
      "/rest/beheer/mailtemplates/{id}",
    ]);
  });

  it("reads the afzenders, afbreekredenen and mailtemplates of the zaken of a zaaktype again when its configuration changes", () => {
    const targets = refreshed(
      "ZAAKTYPE_CONFIGURATIES",
      "zaaktype-configuraties",
      "zt-1",
    );

    expect(targets).toContainEqual([
      "/rest/zaakafhandelparameters/zaakbeeindigredenen/{zaaktypeUUID}",
      { path: { zaaktypeUUID: "zt-1" } },
    ]);
    expect(targets).toContainEqual(["/rest/zaken/zaak/{uuid}/afzender"]);
    expect(targets).toContainEqual([
      "/rest/mailtemplates/{mailtemplateEnum}/{zaakUUID}",
    ]);
    expect(targets).toContainEqual(["/rest/beheer/mailtemplatekoppeling"]);
  });

  it("reads the catalogue types of every zaaktype again when the catalogue reports a changed zaaktype without naming it", () => {
    const targets = refreshed(
      "ZAAKTYPE_CONFIGURATIES",
      "zaaktype-configuraties",
    );

    expect(targets).toContainEqual(["/rest/zaken/statustypes/{zaaktypeUUID}"]);
    expect(targets).toContainEqual([
      "/rest/informatieobjecten/informatieobjecttypes/{zaakTypeUuid}",
    ]);
    expect(targets).toContainEqual([
      "/rest/zaakafhandelparameters/{zaaktypeUUID}",
    ]);
  });

  it("reads the plan items of the action menu again when the zaak changes, for its status and opschorting", () => {
    expect(
      paths(refreshed("ZAAK", "zaak-1") as unknown as unknown[][]),
    ).toEqual(
      expect.arrayContaining([
        "/rest/planitems/zaak/{uuid}/humanTaskPlanItems",
        "/rest/planitems/zaak/{uuid}/userEventListenerPlanItems",
      ]),
    );
  });

  it("reads the documents of the zaak again when the zaak changes, because they include those of the zaken linked to it", () => {
    expect(refreshed("ZAAK", "zaak-1")).toContainEqual([
      "/rest/informatieobjecten/informatieobjectenList",
      { zaakUUID: "zaak-1" },
    ]);
  });

  it("reads the historie of a besluit again when the besluit or its documents change", () => {
    const historie = [
      "/rest/zaken/besluit/{uuid}/historie",
      { path: { uuid: "besluit-1" } },
    ];

    expect(refreshed("BESLUIT", "besluit-1")).toContainEqual(historie);
    expect(refreshed("BESLUIT_INFORMATIEOBJECTEN", "besluit-1")).toContainEqual(
      historie,
    );
  });

  it("reads a changed document and the lists that show it again, also when no screen shows the document", () => {
    expect(
      paths(
        refreshed(
          "ENKELVOUDIG_INFORMATIEOBJECT",
          "doc-1",
        ) as unknown as unknown[][],
      ),
    ).toEqual(
      expect.arrayContaining([
        "/rest/informatieobjecten/informatieobject/{uuid}",
        "/rest/informatieobjecten/informatieobject/{uuid}/huidigeversie",
        "/rest/informatieobjecten/informatieobject/{uuid}/historie",
        "/rest/informatieobjecten/informatieobject/{uuid}/zaakinformatieobjecten",
      ]),
    );
  });

  it("reads the configuration of the zaaktype in the detail again", () => {
    expect(
      refreshed("ZAAKTYPE_CONFIGURATIES", "zaaktype-configuraties", "zt-1"),
    ).toContainEqual([
      "/rest/zaakafhandelparameters/{zaaktypeUUID}",
      { path: { zaaktypeUUID: "zt-1" } },
    ]);
  });

  it("marks every taak stale without reading it when the taken of a zaak change, so the next visit of a taak reads it again", () => {
    expect(
      SCREEN_EVENT_MAP.ZAAK_TAKEN.markStale?.({ id: "zaak-1", detail: null }),
    ).toEqual([["/rest/taken/{taskId}"]]);
  });

  it("reads the human task plan item that the action menu opens again when the zaak changes", () => {
    expect(refreshed("ZAAK", "zaak-1")).toContainEqual([
      "/rest/planitems/humanTaskPlanItem/{id}",
    ]);
  });

  it("reads the zaken of a changed document, the document of every zaak link and the documents to send again", () => {
    const targets = refreshed("ENKELVOUDIG_INFORMATIEOBJECT", "doc-1");

    expect(targets).toContainEqual([
      "/rest/informatieobjecten/informatieobject/{informatieObjectUuid}/zaakidentificaties",
      { path: { informatieObjectUuid: "doc-1" } },
    ]);
    expect(targets).toContainEqual([
      "/rest/informatieobjecten/zaakinformatieobject/{uuid}/informatieobject",
    ]);
    expect(targets).toContainEqual([
      "/rest/informatieobjecten/informatieobjecten/zaak/{zaakUuid}/teVerzenden",
    ]);
  });

  it("reads the documents to send and the zaken of every document again when the documents of a zaak change", () => {
    const targets = refreshed("ZAAK_INFORMATIEOBJECTEN", "zaak-1");

    expect(targets).toContainEqual([
      "/rest/informatieobjecten/informatieobjecten/zaak/{zaakUuid}/teVerzenden",
      { path: { zaakUuid: "zaak-1" } },
    ]);
    expect(targets).toContainEqual([
      "/rest/informatieobjecten/informatieobject/{informatieObjectUuid}/zaakidentificaties",
    ]);
  });

  it("reads the BPMN models that a download reads again when the process definitions change", () => {
    expect(
      refreshed("BPMN_PROCESS_DEFINITIONS", "bpmn-process-definitions"),
    ).toContainEqual(["/rest/bpmn-process-definitions/{key}/download"]);
  });

  it("reads the inrichtingscheck of the zaaktypes again when a zaaktype configuration changes", () => {
    expect(
      refreshed("ZAAKTYPE_CONFIGURATIES", "zaaktype-configuraties", "zt-1"),
    ).toContainEqual(["/rest/health-check/zaaktypes"]);
  });

  it("reads the inrichtingscheck of the referentietabellen again when a referentietabel changes", () => {
    expect(
      refreshed("REFERENTIETABELLEN", "referentietabellen"),
    ).toContainEqual(["/rest/health-check/referentietabellen"]);
  });

  it("leaves batch progress to BatchProcessService", () => {
    expect(SCREEN_EVENT_MAP.ZAKEN_VERDELEN.none).toBeDefined();
    expect(SCREEN_EVENT_MAP.TAKEN_VRIJGEVEN.none).toBeDefined();
  });

  describe("for a write that sends screen events", () => {
    const UUID = "fakeUuid";
    type Event = [GeneratedType<"ScreenEventType">, string, string?];
    const pairs: {
      write: WriteEndpoint;
      context: { parameters?: unknown; body?: unknown; response?: unknown };
      events: Event[];
    }[] = [
      {
        write: "PUT /rest/zaakafhandelparameters/{zaaktypeUUID}",
        context: { parameters: { path: { zaaktypeUUID: UUID } } },
        events: [["ZAAKTYPE_CONFIGURATIES", "zaaktype-configuraties", UUID]],
      },
      {
        write:
          "POST /rest/zaakafhandelparameters/{zaakafhandelUUID}/smartdocuments-templates-mapping",
        context: { parameters: { path: { zaakafhandelUUID: UUID } } },
        events: [["ZAAKTYPE_CONFIGURATIES", "zaaktype-configuraties", UUID]],
      },
      {
        write: "PUT /rest/beheer/mailtemplates/{id}",
        context: { parameters: { path: { id: 1 } } },
        events: [["MAIL_TEMPLATES", "mail-templates"]],
      },
      {
        write: "POST /rest/beheer/mailtemplates",
        context: {},
        events: [["MAIL_TEMPLATES", "mail-templates"]],
      },
      {
        write: "PUT /rest/beheer/mailtemplatekoppeling",
        context: {},
        events: [["MAIL_TEMPLATES", "mail-templates"]],
      },
      {
        write: "PUT /rest/referentietabellen/{id}",
        context: {
          parameters: { path: { id: 1 } },
          body: { code: "AFZENDER" },
        },
        events: [["REFERENTIETABELLEN", "referentietabellen"]],
      },
      {
        write: "POST /rest/bpmn-process-definitions",
        context: {},
        events: [["BPMN_PROCESS_DEFINITIONS", "bpmn-process-definitions"]],
      },
      {
        write: "PATCH /rest/taken/complete",
        context: { body: { zaakUuid: UUID } },
        events: [
          ["TAAK", "taak-1"],
          ["ZAAK_TAKEN", UUID],
          ["ZAAK", UUID],
          ["ZAAK_INFORMATIEOBJECTEN", UUID],
          ["ZOEKINDEX", "TAAK"],
        ],
      },
      {
        write: "PATCH /rest/taken/toekennen",
        context: { body: { zaakUuid: UUID } },
        events: [
          ["TAAK", "taak-1"],
          ["ZAAK_TAKEN", UUID],
          ["ZOEKINDEX", "TAAK"],
        ],
      },
      {
        write: "PUT /rest/taken/taakdata",
        context: { body: { zaakUuid: UUID } },
        events: [
          ["TAAK", "taak-1"],
          ["ZAAK_TAKEN", UUID],
          ["ZOEKINDEX", "TAAK"],
        ],
      },
      {
        write: "PATCH /rest/zaken/zaak/{uuid}",
        context: { parameters: { path: { uuid: UUID } } },
        events: [
          ["ZAAK", UUID],
          ["ZOEKINDEX", "ZAAK"],
        ],
      },
      {
        write: "PATCH /rest/zaken/zaak/{uuid}/suspend",
        context: { parameters: { path: { uuid: UUID } } },
        events: [
          ["ZAAK", UUID],
          ["ZAAK_TAKEN", UUID],
          ["ZOEKINDEX", "ZAAK"],
        ],
      },
      {
        write: "PATCH /rest/zaken/zaak/{uuid}/afsluiten",
        context: { parameters: { path: { uuid: UUID } } },
        events: [
          ["ZAAK", UUID],
          ["ZAAK_TAKEN", UUID],
          ["ZOEKINDEX", "ZAAK"],
        ],
      },
      {
        write: "PATCH /rest/zaken/toekennen",
        context: { body: { zaakUUID: UUID } },
        events: [
          ["ZAAK_ROLLEN", UUID],
          ["ZOEKINDEX", "ZAAK"],
        ],
      },
      {
        write: "POST /rest/zaken/besluit",
        context: { body: { zaakUuid: UUID } },
        events: [
          ["ZAAK_BESLUITEN", UUID],
          ["BESLUIT", "besluit-1"],
          ["ZOEKINDEX", "ZAAK"],
        ],
      },
      {
        write: "POST /rest/zaken/betrokkene",
        context: { response: { uuid: UUID } },
        events: [
          ["ZAAK_ROLLEN", UUID],
          ["ZOEKINDEX", "ZAAK"],
        ],
      },
      {
        write:
          "POST /rest/zaken/zaak/{uuid}/zaakspecifiek-geautoriseerde-medewerkers",
        context: { parameters: { path: { uuid: UUID } } },
        events: [["ZAAK_ROLLEN", UUID]],
      },
      {
        write: "PUT /rest/signaleringen/instellingen",
        context: {},
        events: [["SIGNALERING_INSTELLINGEN", "signalering-instellingen"]],
      },
      {
        write: "POST /rest/mail/send/{zaakUuid}",
        context: { parameters: { path: { zaakUuid: UUID } } },
        events: [
          ["ZAAK", UUID],
          ["ZAAK_INFORMATIEOBJECTEN", UUID],
          ["ENKELVOUDIG_INFORMATIEOBJECT", "document-1"],
        ],
      },
    ];

    type Targets = (context: unknown) => readonly unknown[][];
    type AnyRule = { refresh?: Targets; markStale?: Targets };
    const targetPaths = (rule: AnyRule, context: unknown) =>
      [
        ...(rule.refresh?.(context) ?? []),
        ...(rule.markStale?.(context) ?? []),
      ].map(([path]) => path);

    it.each(pairs)(
      "lets another user's screen read again what $write reads again for its own user",
      ({ write, context, events }) => {
        const readByEvents = new Set(
          events.flatMap(([objectType, id, detail]) =>
            targetPaths(SCREEN_EVENT_MAP[objectType] as AnyRule, {
              id,
              detail: detail ?? null,
            }),
          ),
        );

        const notReadByEvents = targetPaths(
          INVALIDATION_MAP[write] as AnyRule,
          context,
        ).filter((path) => !readByEvents.has(path));

        expect(notReadByEvents).toEqual([]);
      },
    );
  });
});
