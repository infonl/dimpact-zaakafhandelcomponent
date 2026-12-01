/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TestBed } from "@angular/core/testing";
import { provideRouter } from "@angular/router";
import { TranslateService } from "@ngx-translate/core";
import {
  provideQueryClient,
  QueryObserver,
} from "@tanstack/angular-query-experimental";
import { of, Subject } from "rxjs";
import { clearQueryClient } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { InformatieObjectenService } from "../../informatie-objecten/informatie-objecten.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { UtilService } from "../service/util.service";
import { ScreenEventStreamService } from "./screen-event-stream.service";
import { NOTICE_WINDOW_MS, ScreenEventSync } from "./screen-event-sync";

const ZAAK_KEY = ["/rest/zaken/zaak/{uuid}", { path: { uuid: "zaak-1" } }];
const MAIL_TEMPLATES_KEY = ["/rest/beheer/mailtemplates"];

const zaakEvent = (overrides: Partial<GeneratedType<"ScreenEvent">> = {}) =>
  ({
    opcode: "UPDATED",
    objectType: "ZAAK",
    objectId: { resource: "zaak-1", detail: null },
    timestamp: 0,
    ...overrides,
  }) as GeneratedType<"ScreenEvent">;

describe(ScreenEventSync.name, () => {
  let sync: ScreenEventSync;
  let openSnackbar: jest.Mock;
  let openSnackbarAction: jest.Mock;
  let zaakVersion: number;
  let stopObserving: () => void;
  let failingDocumentLinks: Set<string>;

  const observeZaak = () => {
    const observer = new QueryObserver(testQueryClient, {
      queryKey: ZAAK_KEY,
      queryFn: () => Promise.resolve({ version: zaakVersion }),
      staleTime: Infinity,
    });
    stopObserving = observer.subscribe(() => {});
    return testQueryClient.query({ queryKey: ZAAK_KEY, staleTime: "static" });
  };

  let reconnected$: Subject<void>;
  let disconnected$: Subject<void>;

  beforeEach(() => {
    reconnected$ = new Subject<void>();
    disconnected$ = new Subject<void>();
    clearQueryClient();
    zaakVersion = 1;
    failingDocumentLinks = new Set(["removed-link"]);
    openSnackbar = jest.fn();
    openSnackbarAction = jest.fn(() => of());
    TestBed.configureTestingModule({
      providers: [
        provideQueryClient(testQueryClient),
        {
          provide: ScreenEventStreamService,
          useValue: { messages$: new Subject(), reconnected$, disconnected$ },
        },
        {
          provide: TranslateService,
          useValue: { get: jest.fn((key: string) => of(key + " ")) },
        },
        {
          provide: UtilService,
          useValue: { openSnackbar, openSnackbarAction },
        },
        {
          provide: InformatieObjectenService,
          useValue: {
            readEnkelvoudigInformatieobjectByZaakInformatieobjectUUID: (
              uuid: string,
            ) => ({
              queryKey: ["document-of", uuid],
              queryFn: () =>
                failingDocumentLinks.has(uuid)
                  ? Promise.reject(new Error("404"))
                  : Promise.resolve({ uuid: "document-1", titel: "Besluit" }),
              retry: false,
            }),
          },
        },
        provideRouter([]),
      ],
    });
    sync = TestBed.inject(ScreenEventSync);
  });

  afterEach(() => {
    stopObserving?.();
    jest.useRealTimers();
  });

  it("reads the zaak on screen again when another user changes it, and announces the change", async () => {
    await observeZaak();
    zaakVersion = 2;

    await sync.apply(zaakEvent());

    expect(testQueryClient.getQueryData(ZAAK_KEY)).toEqual({ version: 2 });
    expect(openSnackbar).toHaveBeenCalledTimes(1);
  });

  it("does not announce a change that the user made in another tab", async () => {
    await observeZaak();
    zaakVersion = 2;

    await sync.apply(zaakEvent({ byYou: true }));

    expect(testQueryClient.getQueryData(ZAAK_KEY)).toEqual({ version: 2 });
    expect(openSnackbar).not.toHaveBeenCalled();
  });

  it("does not announce an event whose data did not change, such as the echo of a change", async () => {
    await observeZaak();

    await sync.apply(zaakEvent());

    expect(openSnackbar).not.toHaveBeenCalled();
  });

  it("announces a burst of events about one zaak once", async () => {
    await observeZaak();
    zaakVersion = 2;
    await sync.apply(zaakEvent());
    zaakVersion = 3;
    await sync.apply(zaakEvent({ objectType: "ZAAK_ROLLEN" }));

    expect(openSnackbar).toHaveBeenCalledTimes(1);
  });

  it("announces the next change after the notice window", async () => {
    const now = jest.spyOn(Date, "now").mockReturnValue(0);
    await observeZaak();
    zaakVersion = 2;
    await sync.apply(zaakEvent());
    now.mockReturnValue(NOTICE_WINDOW_MS + 1);
    zaakVersion = 3;
    await sync.apply(zaakEvent());

    expect(openSnackbar).toHaveBeenCalledTimes(2);
    now.mockRestore();
  });

  it("does not announce a change of a zaak that no screen shows", async () => {
    await sync.apply(zaakEvent());

    expect(openSnackbar).not.toHaveBeenCalled();
  });

  it("marks a cached read that no screen shows as stale, so the next screen reads it again", async () => {
    testQueryClient.setQueryData(MAIL_TEMPLATES_KEY, []);

    await sync.apply(
      zaakEvent({
        objectType: "MAIL_TEMPLATES",
        objectId: { resource: "mail-templates", detail: null },
      }),
    );

    expect(
      testQueryClient.getQueryState(MAIL_TEMPLATES_KEY)?.isInvalidated,
    ).toBe(true);
    expect(openSnackbar).not.toHaveBeenCalled();
  });

  describe("a document added to a zaak on screen", () => {
    const DOCUMENTEN_KEY = [
      "/rest/informatieobjecten/informatieobjectenList",
      { zaakUUID: "zaak-1" },
    ];
    let documenten: string[];

    const observeDocumenten = () => {
      const observer = new QueryObserver(testQueryClient, {
        queryKey: DOCUMENTEN_KEY,
        queryFn: () => Promise.resolve([...documenten]),
        staleTime: Infinity,
      });
      stopObserving = observer.subscribe(() => {});
      return testQueryClient.query({
        queryKey: DOCUMENTEN_KEY,
        staleTime: "static",
      });
    };

    const documentEvent = (detail: string, byYou = false) =>
      zaakEvent({
        objectType: "ZAAK_INFORMATIEOBJECTEN",
        objectId: { resource: "zaak-1", detail },
        byYou,
      });

    const settle = () => new Promise((resolve) => setTimeout(resolve));

    beforeEach(() => {
      documenten = [];
    });

    it("is announced with a link to the document, also when SmartDocuments added it for this user", async () => {
      await observeDocumenten();
      documenten = ["document-1"];

      await sync.apply(documentEvent("link-1", true));
      await settle();

      expect(openSnackbarAction).toHaveBeenCalledWith(
        "msg.document.toegevoegd.aan.zaak",
        "actie.document.bekijken",
        { document: "Besluit" },
        expect.any(Number),
      );
    });

    it("is announced also when an earlier event about the document already put it in the list on screen", async () => {
      await observeDocumenten();
      documenten = ["document-1"];
      await sync.apply(
        zaakEvent({
          objectType: "ENKELVOUDIG_INFORMATIEOBJECT",
          objectId: { resource: "document-1", detail: null },
        }),
      );

      await sync.apply(documentEvent("link-1"));
      await settle();

      expect(openSnackbarAction).toHaveBeenCalledTimes(1);
    });

    it("is announced once, however many events name its link", async () => {
      await observeDocumenten();
      documenten = ["document-1"];

      await sync.apply(documentEvent("link-1"));
      jest.useFakeTimers({ now: Date.now() + NOTICE_WINDOW_MS + 1 });
      await sync.apply(documentEvent("link-1"));
      jest.useRealTimers();
      await settle();

      expect(openSnackbarAction).toHaveBeenCalledTimes(1);
    });

    it("is not announced when no screen shows the documents of the zaak", async () => {
      await sync.apply(documentEvent("link-1"));
      await settle();

      expect(openSnackbarAction).not.toHaveBeenCalled();
    });

    it("is not announced when only the historie of a taak of another zaak is on screen", async () => {
      const historieKey = [
        "/rest/taken/{taskId}/historie",
        { path: { taskId: "taak-of-zaak-2" } },
      ];
      const observer = new QueryObserver(testQueryClient, {
        queryKey: historieKey,
        queryFn: () => Promise.resolve([]),
        staleTime: Infinity,
      });
      stopObserving = observer.subscribe(() => {});
      await testQueryClient.query({
        queryKey: historieKey,
        staleTime: "static",
      });

      await sync.apply(documentEvent("link-1"));
      await settle();

      expect(openSnackbarAction).not.toHaveBeenCalled();
    });

    it("is not announced when its link was removed, because the removed link cannot be read", async () => {
      await observeDocumenten();
      documenten = ["document-2"];

      await sync.apply(documentEvent("removed-link"));
      await settle();

      expect(openSnackbarAction).not.toHaveBeenCalled();
      expect(openSnackbar).not.toHaveBeenCalled();
    });

    it("is announced by a later event that names its link after the lookup of the document failed", async () => {
      await observeDocumenten();
      documenten = ["document-1"];
      failingDocumentLinks.add("link-1");
      await sync.apply(documentEvent("link-1"));
      await settle();
      failingDocumentLinks.delete("link-1");

      jest.useFakeTimers({ now: Date.now() + NOTICE_WINDOW_MS + 1 });
      await sync.apply(documentEvent("link-1"));
      jest.useRealTimers();
      await settle();

      expect(openSnackbarAction).toHaveBeenCalledTimes(1);
    });

    it("reads the documents again without a toast when another user changes a listed document", async () => {
      await observeDocumenten();
      documenten = ["document-1"];

      await sync.apply(
        zaakEvent({
          objectType: "ENKELVOUDIG_INFORMATIEOBJECT",
          objectId: { resource: "document-1", detail: null },
        }),
      );

      expect(testQueryClient.getQueryData(DOCUMENTEN_KEY)).toEqual([
        "document-1",
      ]);
      expect(openSnackbar).not.toHaveBeenCalled();
      expect(openSnackbarAction).not.toHaveBeenCalled();
    });

    it("reads the documents again without a toast when the documents of the zaak change without an added document", async () => {
      await observeDocumenten();
      documenten = ["document-1"];

      await sync.apply(
        zaakEvent({
          objectType: "ZAAK_INFORMATIEOBJECTEN",
          objectId: { resource: "zaak-1", detail: null },
        }),
      );

      expect(testQueryClient.getQueryData(DOCUMENTEN_KEY)).toEqual([
        "document-1",
      ]);
      expect(openSnackbar).not.toHaveBeenCalled();
      expect(openSnackbarAction).not.toHaveBeenCalled();
    });
  });

  it("ignores an event type that this frontend does not know, such as one of a newer ZAC", async () => {
    await expect(
      sync.apply(
        zaakEvent({
          objectType:
            "NIEUW_TYPE" as GeneratedType<"ScreenEvent">["objectType"],
        }),
      ),
    ).resolves.toBeUndefined();
  });

  it("reads every cached read again after a lost connection, because the events sent in between are lost", () => {
    testQueryClient.setQueryData(ZAAK_KEY, { version: 1 });
    testQueryClient.setQueryData(MAIL_TEMPLATES_KEY, []);

    reconnected$.next();

    expect(
      [ZAAK_KEY, MAIL_TEMPLATES_KEY].map(
        (queryKey) => testQueryClient.getQueryState(queryKey)?.isInvalidated,
      ),
    ).toEqual([true, true]);
  });

  it("marks the logged-in user stale when the connection is lost without reading it, so the login check before the next connection asks the server", () => {
    const loggedInUserKey = ["/rest/identity/loggedInUser"];
    testQueryClient.setQueryData(loggedInUserKey, { id: "fakeUserId" });
    testQueryClient.setQueryData(MAIL_TEMPLATES_KEY, []);

    disconnected$.next();

    expect(
      [loggedInUserKey, MAIL_TEMPLATES_KEY].map(
        (queryKey) => testQueryClient.getQueryState(queryKey)?.isInvalidated,
      ),
    ).toEqual([true, false]);
    expect(testQueryClient.getQueryState(loggedInUserKey)?.fetchStatus).toBe(
      "idle",
    );
  });

  it("leaves batch progress events to BatchProcessService", async () => {
    const invalidateQueries = jest.spyOn(testQueryClient, "invalidateQueries");

    await sync.apply(
      zaakEvent({
        objectType: "ZAKEN_VERDELEN",
        objectId: { resource: "batch-1", detail: null },
      }),
    );

    expect(invalidateQueries).not.toHaveBeenCalled();
    invalidateQueries.mockRestore();
  });
});
