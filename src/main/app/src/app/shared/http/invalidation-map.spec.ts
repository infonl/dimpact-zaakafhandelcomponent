/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  QueryClient,
  type QueryKey,
} from "@tanstack/angular-query-experimental";
import { testQueryClient } from "../../../../setupJest";
import { fromPartial } from "../../../test-helpers";
import { applyRule } from "./invalidation";
import { INVALIDATION_MAP } from "./invalidation-map";

const OTHER_UUID = "fakeOtherUuid";
const UUID = "fakeUuid";

describe("INVALIDATION_MAP", () => {
  function cached(...queryKeys: QueryKey[]) {
    queryKeys.forEach((queryKey) =>
      testQueryClient.setQueryData(queryKey, "fakeData"),
    );
  }

  const isInvalidated = (queryKey: QueryKey) =>
    testQueryClient.getQueryState(queryKey)?.isInvalidated;

  function write(
    endpoint: keyof typeof INVALIDATION_MAP,
    context: { parameters?: unknown; body?: unknown; response?: unknown },
  ) {
    const rule = INVALIDATION_MAP[endpoint] as Parameters<
      typeof applyRule<typeof context>
    >[1];
    void applyRule(testQueryClient, rule, context);
  }

  const documentList = (zaakUUID: string) => [
    "/rest/informatieobjecten/informatieobjectenList",
    { zaakUUID, shouldIncludeGekoppeldeZaakDocumenten: false },
  ];
  const historie = (uuid: string) => [
    "/rest/zaken/zaak/{uuid}/historie",
    { path: { uuid } },
  ];

  it("lists a document that is linked from an inbox in neither inbox", () => {
    const inbox = ["/rest/inboxdocumenten", { page: 0 }];
    const ontkoppeld = ["/rest/ontkoppeldedocumenten", { page: 0 }];
    cached(inbox, ontkoppeld);

    write("POST /rest/informatieobjecten/informatieobject/verplaats", {});

    expect([inbox, ontkoppeld].map(isInvalidated)).toEqual([true, true]);
  });

  it("refreshes the documents and historie of only the zaak of a deleted document", () => {
    cached(
      documentList(UUID),
      historie(UUID),
      documentList(OTHER_UUID),
      historie(OTHER_UUID),
    );

    write("DELETE /rest/informatieobjecten/informatieobject/{uuid}", {
      body: { zaakUuid: UUID },
    });

    expect(
      [
        documentList(UUID),
        historie(UUID),
        documentList(OTHER_UUID),
        historie(OTHER_UUID),
      ].map(isInvalidated),
    ).toEqual([true, true, false, false]);
  });

  it("never reads a deleted document again, because that read would fail", () => {
    const document = [
      "/rest/informatieobjecten/informatieobject/{uuid}",
      { path: { uuid: UUID } },
    ];
    cached(document);

    write("DELETE /rest/informatieobjecten/informatieobject/{uuid}", {
      parameters: { path: { uuid: UUID } },
      body: { zaakUuid: OTHER_UUID },
    });

    expect(isInvalidated(document)).toBe(false);
  });

  it("shows signed documents after a taak is completed", () => {
    cached(documentList(UUID));

    write("PATCH /rest/taken/complete", { body: { zaakUuid: UUID } });

    expect(isInvalidated(documentList(UUID))).toBe(true);
  });

  it.each([
    "PATCH /rest/taken/complete",
    "PUT /rest/taken/taakdata",
    "PATCH /rest/taken/toekennen",
    "PATCH /rest/taken/toekennen/mij",
    "PATCH /rest/taken/lijst/toekennen/mij",
    "PUT /rest/taken/lijst/verdelen",
    "PUT /rest/taken/lijst/vrijgeven",
    "POST /rest/planitems/doUserEventListenerPlanItem",
    "PATCH /rest/zaken/zaak/{uuid}/afsluiten",
    "PATCH /rest/zaken/zaak/{uuid}/suspend",
  ] as const)(
    "marks every taak stale after %s without reading it, so the open taak form stays and the next visit reads it",
    (endpoint) => {
      const client = new QueryClient();
      const invalidateQueries = jest.spyOn(client, "invalidateQueries");
      const rule = INVALIDATION_MAP[endpoint] as Parameters<
        typeof applyRule<unknown>
      >[1];

      void applyRule(
        client,
        rule,
        fromPartial({
          parameters: { path: { uuid: UUID } },
          body: { taakId: "fakeTaskId", zaakUuid: UUID },
        }),
      );

      const taakCalls = invalidateQueries.mock.calls.filter(
        ([filters]) => filters?.queryKey?.[0] === "/rest/taken/{taskId}",
      );
      expect(taakCalls).toEqual([
        [{ queryKey: ["/rest/taken/{taskId}"], refetchType: "none" }],
      ]);
    },
  );

  it.each([
    "POST /rest/planitems/doHumanTaskPlanItem",
    "PATCH /rest/zaken/zaak/{uuid}/afsluiten",
  ] as const)(
    "reads the human task plan item that the action menu opens again after %s",
    (endpoint) => {
      const planItem = [
        "/rest/planitems/humanTaskPlanItem/{id}",
        { path: { id: "fakePlanItemId" } },
      ];
      cached(planItem);

      write(endpoint, {
        parameters: { path: { uuid: UUID } },
        body: { zaakUuid: UUID },
      });

      expect(isInvalidated(planItem)).toBe(true);
    },
  );

  it.each([
    "POST /rest/informatieobjecten/informatieobject/verplaats",
    "PUT /rest/ontkoppeldedocumenten/lijst/koppelen",
    "PUT /rest/zaken/zaakinformatieobjecten/ontkoppel",
    "DELETE /rest/informatieobjecten/informatieobject/{uuid}",
  ] as const)(
    "reads the zaken of a document again after %s, as the document is linked to other zaken now",
    (endpoint) => {
      const zakenVanDocument = [
        "/rest/informatieobjecten/informatieobject/{informatieObjectUuid}/zaakidentificaties",
        { path: { informatieObjectUuid: "fakeDocumentUuid" } },
      ];
      cached(zakenVanDocument);

      write(endpoint, {
        parameters: { path: { uuid: "fakeDocumentUuid" } },
        body: { zaakUuid: UUID, zaakUUID: UUID },
      });

      expect(isInvalidated(zakenVanDocument)).toBe(true);
    },
  );

  it("reads the document of every link of a document to a zaak again when the document changes", () => {
    const documentOfLink = [
      "/rest/informatieobjecten/zaakinformatieobject/{uuid}/informatieobject",
      { path: { uuid: "fakeZaakinformatieobjectUuid" } },
    ];
    cached(documentOfLink);

    write("POST /rest/informatieobjecten/informatieobject/{uuid}/convert", {
      parameters: { path: { uuid: UUID }, query: { zaak: OTHER_UUID } },
    });

    expect(isInvalidated(documentOfLink)).toBe(true);
  });

  it("reads the documents to send of the zaak again after they are sent", () => {
    const teVerzenden = (zaakUuid: string) => [
      "/rest/informatieobjecten/informatieobjecten/zaak/{zaakUuid}/teVerzenden",
      { path: { zaakUuid } },
    ];
    cached(teVerzenden(UUID), teVerzenden(OTHER_UUID));

    write("POST /rest/informatieobjecten/informatieobjecten/verzenden", {
      body: { zaakUuid: UUID },
    });

    expect(
      [teVerzenden(UUID), teVerzenden(OTHER_UUID)].map(isInvalidated),
    ).toEqual([true, false]);
  });

  it.each([
    "POST /rest/bpmn-process-definitions",
    "DELETE /rest/bpmn-process-definitions/{key}",
  ] as const)(
    "reads the BPMN model that a download reads again after %s",
    (endpoint) => {
      const download = [
        "/rest/bpmn-process-definitions/{key}/download",
        { path: { key: "fakeKey" } },
      ];
      cached(download);

      write(endpoint, { parameters: { path: { key: "fakeKey" } } });

      expect(isInvalidated(download)).toBe(true);
    },
  );

  it("reads the inrichtingscheck of the zaaktypes again when a zaaktype configuration is saved", () => {
    const check = ["/rest/health-check/zaaktypes", { query: {} }];
    cached(check);

    write("PUT /rest/zaakafhandelparameters/{zaaktypeUUID}", {
      parameters: { path: { zaaktypeUUID: UUID } },
    });

    expect(isInvalidated(check)).toBe(true);
  });

  it.each([
    "POST /rest/referentietabellen",
    "PUT /rest/referentietabellen/{id}",
    "DELETE /rest/referentietabellen/{id}",
  ] as const)(
    "reads the inrichtingscheck of the referentietabellen again after %s",
    (endpoint) => {
      const check = ["/rest/health-check/referentietabellen"];
      cached(check);

      write(endpoint, { parameters: { path: { id: 1 } }, body: {} });

      expect(isInvalidated(check)).toBe(true);
    },
  );

  it.each([
    "PUT /rest/gebruikersvoorkeuren/zoekopdracht/actief",
    "DELETE /rest/gebruikersvoorkeuren/zoekopdracht/{werklijst}/actief",
  ] as const)(
    "marks the saved searches stale after %s, so the next visit shows the active one",
    (endpoint) => {
      const zoekopdrachten = [
        "/rest/gebruikersvoorkeuren/zoekopdracht/{lijstID}",
        { path: { lijstID: "ZAKEN_WERKVOORRAAD" } },
      ];
      cached(zoekopdrachten);

      write(endpoint, {
        parameters: { path: { werklijst: "ZAKEN_WERKVOORRAAD" } },
      });

      expect(isInvalidated(zoekopdrachten)).toBe(true);
    },
  );

  it.each([
    "PATCH /rest/zaken/zaak/koppel",
    "PATCH /rest/zaken/zaak/ontkoppel",
  ] as const)(
    "searches the zaken that can be linked again after %s",
    (endpoint) => {
      const koppelbareZaken = [
        "/rest/zaken/gekoppelde-zaken/{zaakUuid}/zoek-koppelbare-zaken",
        { relationType: "DEELZAAK" },
        { path: { zaakUuid: UUID } },
      ];
      cached(koppelbareZaken);

      write(endpoint, {
        body: { zaakUuid: UUID, teKoppelenZaakUuid: OTHER_UUID },
      });

      expect(isInvalidated(koppelbareZaken)).toBe(true);
    },
  );

  it("changes no read when it opens a document in the editor, which only creates a WebDAV token", () => {
    expect(
      INVALIDATION_MAP[
        "POST /rest/informatieobjecten/informatieobject/{uuid}/edit"
      ].none,
    ).toBeDefined();
  });

  it.each([
    "PUT /rest/informatieobjecten/informatieobject/{uuid}",
    "POST /rest/informatieobjecten/informatieobject/{uuid}/convert",
    "POST /rest/informatieobjecten/informatieobject/{uuid}/onderteken",
  ] as const)(
    "refreshes the document and the documents and historie of its zaak after %s",
    (endpoint) => {
      const document = [
        "/rest/informatieobjecten/informatieobject/{uuid}",
        { path: { uuid: UUID } },
      ];
      cached(document, documentList(OTHER_UUID), historie(OTHER_UUID));

      write(endpoint, {
        parameters: { path: { uuid: UUID }, query: { zaak: OTHER_UUID } },
      });

      expect(
        [document, documentList(OTHER_UUID), historie(OTHER_UUID)].map(
          isInvalidated,
        ),
      ).toEqual([true, true, true]);
    },
  );

  it("refreshes the documents of every zaak that shows the documents of its related zaken, after a document of a zaak changes", () => {
    const linkedDocumentList = [
      "/rest/informatieobjecten/informatieobjectenList",
      { zaakUUID: OTHER_UUID, shouldIncludeGekoppeldeZaakDocumenten: true },
    ];
    cached(linkedDocumentList, documentList(OTHER_UUID));

    write("DELETE /rest/informatieobjecten/informatieobject/{uuid}", {
      body: { zaakUuid: UUID },
    });

    expect(
      [linkedDocumentList, documentList(OTHER_UUID)].map(isInvalidated),
    ).toEqual([true, false]);
  });

  it.each([
    "PUT /rest/informatieobjecten/informatieobject/{uuid}",
    "POST /rest/informatieobjecten/informatieobject/{uuid}/convert",
    "POST /rest/informatieobjecten/informatieobject/{uuid}/onderteken",
  ] as const)(
    "marks the search stale after %s, because the search shows the changed document",
    (endpoint) => {
      const searchResults = ["/rest/zoeken/list", { type: "DOCUMENT" }];
      cached(searchResults);

      write(endpoint, {
        parameters: { path: { uuid: UUID }, query: { zaak: OTHER_UUID } },
      });

      expect(isInvalidated(searchResults)).toBe(true);
    },
  );

  it("offers a saved zaaktype configuration when a zaak is created", () => {
    const zaaktypen = ["/rest/zaaktypen"];
    const zaaktype = [
      "/rest/zaaktypen/{zaaktypeUuid}",
      { path: { zaaktypeUuid: UUID } },
    ];
    cached(zaaktypen, zaaktype);

    write("PUT /rest/zaakafhandelparameters/{zaaktypeUUID}", {
      parameters: { path: { zaaktypeUUID: UUID } },
    });

    expect([zaaktypen, zaaktype].map(isInvalidated)).toEqual([true, true]);
  });

  it("offers an uploaded BPMN process as a procesmodel", () => {
    const options = ["/rest/zaakafhandelparameters/process-definitions"];
    cached(options);

    write("POST /rest/bpmn-process-definitions", {});

    expect(isInvalidated(options)).toBe(true);
  });

  it("offers a new afzender as reply-to, and new values by code", () => {
    const replyTo = ["/rest/zaakafhandelparameters/replyTo"];
    const byCode = [
      "/rest/referentietabellen/code/{code}",
      { path: { code: "AFZENDER" } },
    ];
    cached(replyTo, byCode);

    write("PUT /rest/referentietabellen/{id}", {
      parameters: { path: { id: 1 } },
      body: { code: "AFZENDER" },
    });

    expect([replyTo, byCode].map(isInvalidated)).toEqual([true, true]);
  });

  it("marks the zaak that a route or a document read by its identificatie stale when the zaak changes", () => {
    const zaakByIdentificatie = [
      "/rest/zaken/zaak/id/{identificatie}",
      { path: { identificatie: "fakeIdentificatie" } },
    ];
    cached(zaakByIdentificatie);

    write("PATCH /rest/zaken/zaak/{uuid}", {
      parameters: { path: { uuid: UUID } },
    });

    expect(isInvalidated(zaakByIdentificatie)).toBe(true);
  });

  it.each([
    "PATCH /rest/taken/toekennen",
    "PATCH /rest/taken/complete",
    "PUT /rest/taken/lijst/verdelen",
  ] as const)(
    "marks the historie of every taak stale after %s, as the taak view reads it on its next visit",
    (endpoint) => {
      const taakHistorie = [
        "/rest/taken/{taskId}/historie",
        { path: { taskId: "fakeTaskId" } },
      ];
      cached(taakHistorie);

      write(endpoint, { body: { taakId: "fakeTaskId", zaakUuid: UUID } });

      expect(isInvalidated(taakHistorie)).toBe(true);
    },
  );

  it("removes a finished plan item from the menu", () => {
    const planItems = [
      "/rest/planitems/zaak/{uuid}/userEventListenerPlanItems",
      { path: { uuid: UUID } },
    ];
    cached(planItems);

    write("POST /rest/planitems/doUserEventListenerPlanItem", {
      body: { zaakUuid: UUID },
    });

    expect(isInvalidated(planItems)).toBe(true);
  });

  it("reads the documents of both zaken again when they are linked, because each lists the documents of the zaken linked to it", () => {
    cached(documentList(UUID), documentList(OTHER_UUID));

    write("PATCH /rest/zaken/zaak/koppel", {
      body: { zaakUuid: UUID, teKoppelenZaakUuid: OTHER_UUID },
    });

    expect(
      [documentList(UUID), documentList(OTHER_UUID)].map(isInvalidated),
    ).toEqual([true, true]);
  });

  it("reads the documents of the zaak again when a linked zaak is unlinked", () => {
    cached(documentList(UUID), documentList(OTHER_UUID));

    write("PATCH /rest/zaken/zaak/ontkoppel", { body: { zaakUuid: UUID } });

    expect(
      [documentList(UUID), documentList(OTHER_UUID)].map(isInvalidated),
    ).toEqual([true, false]);
  });

  it("reads the historie of a changed besluit again", () => {
    const besluitHistorie = (uuid: string) => [
      "/rest/zaken/besluit/{uuid}/historie",
      { path: { uuid } },
    ];
    cached(besluitHistorie(UUID), besluitHistorie(OTHER_UUID));

    write("PUT /rest/zaken/besluit/intrekken", {
      body: { besluitUuid: UUID },
      response: { zaakUuid: "fakeZaakUuid" },
    });

    expect(
      [besluitHistorie(UUID), besluitHistorie(OTHER_UUID)].map(isInvalidated),
    ).toEqual([true, false]);
  });

  it("reads the historie of the taak again when its data is saved", () => {
    const taakHistorie = [
      "/rest/taken/{taskId}/historie",
      { path: { taskId: "fakeTaskId" } },
    ];
    cached(taakHistorie);

    write("PUT /rest/taken/taakdata", { body: { zaakUuid: UUID } });

    expect(isInvalidated(taakHistorie)).toBe(true);
  });

  it("marks searches stale without reading them, because Solr has not committed yet", () => {
    const client = new QueryClient();
    const invalidateQueries = jest.spyOn(client, "invalidateQueries");

    void applyRule(
      client,
      INVALIDATION_MAP["PUT /rest/zaken/lijst/verdelen"],
      fromPartial({}),
    );

    expect(invalidateQueries).toHaveBeenCalledWith({
      queryKey: ["/rest/zoeken/list"],
      refetchType: "none",
    });
  });

  it("gives every write a rule that names a read or a reason", () => {
    const empty = Object.entries(INVALIDATION_MAP).filter(
      ([, rule]) => !rule.none && !rule.refresh && !rule.markStale,
    );

    expect(empty).toEqual([]);
  });
});
