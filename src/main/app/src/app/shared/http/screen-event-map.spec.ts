/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { GeneratedType } from "../utils/generated-types";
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

  it("reads the searches of the object type that Solr now shows, and the global search, again", () => {
    expect(refreshed("ZOEKINDEX", "TAAK")).toEqual([
      ["/rest/zoeken/list", { type: "TAAK" }],
      ["/rest/zoeken/list", { type: undefined }],
    ]);
    expect(refreshed("ZOEKINDEX", "DOCUMENT")).toEqual([
      ["/rest/zoeken/list", { type: "DOCUMENT" }],
      ["/rest/zoeken/list", { type: undefined }],
    ]);
  });

  it("also reads the zaak waarschuwingen again when Solr shows changed zaken", () => {
    expect(refreshed("ZOEKINDEX", "ZAAK")).toEqual([
      ["/rest/zoeken/list", { type: "ZAAK" }],
      ["/rest/zoeken/list", { type: undefined }],
      ["/rest/zaken/waarschuwing"],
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

  it("leaves batch progress to BatchProcessService", () => {
    expect(SCREEN_EVENT_MAP.ZAKEN_VERDELEN.none).toBeDefined();
    expect(SCREEN_EVENT_MAP.TAKEN_VRIJGEVEN.none).toBeDefined();
  });
});
