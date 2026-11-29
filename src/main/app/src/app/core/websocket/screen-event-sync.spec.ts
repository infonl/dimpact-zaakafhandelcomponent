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
import { testQueryClient } from "../../../../setupJest";
import { InformatieObjectenService } from "../../informatie-objecten/informatie-objecten.service";
import { UtilService } from "../service/util.service";
import { ReceivedScreenEvent } from "./model/received-screen-event";
import { NOTICE_WINDOW_MS, ScreenEventSync } from "./screen-event-sync";
import { WebsocketService } from "./websocket.service";

const ZAAK_KEY = ["/rest/zaken/zaak/{uuid}", { path: { uuid: "zaak-1" } }];
const MAIL_TEMPLATES_KEY = ["/rest/beheer/mailtemplates"];

const zaakEvent = (overrides: Partial<ReceivedScreenEvent> = {}) =>
  ({
    opcode: "UPDATED",
    objectType: "ZAAK",
    objectId: { resource: "zaak-1", detail: null },
    timestamp: 0,
    ...overrides,
  }) as ReceivedScreenEvent;

describe(ScreenEventSync.name, () => {
  let sync: ScreenEventSync;
  let openSnackbar: jest.Mock;
  let zaakVersion: number;
  let stopObserving: () => void;

  const observeZaak = () => {
    const observer = new QueryObserver(testQueryClient, {
      queryKey: ZAAK_KEY,
      queryFn: () => Promise.resolve({ version: zaakVersion }),
      staleTime: Infinity,
    });
    stopObserving = observer.subscribe(() => {});
    return observer.refetch();
  };

  beforeEach(() => {
    testQueryClient.clear();
    zaakVersion = 1;
    openSnackbar = jest.fn();
    TestBed.configureTestingModule({
      providers: [
        provideQueryClient(testQueryClient),
        { provide: WebsocketService, useValue: { messages$: new Subject() } },
        {
          provide: TranslateService,
          useValue: { get: jest.fn((key: string) => of(key + " ")) },
        },
        { provide: UtilService, useValue: { openSnackbar } },
        { provide: InformatieObjectenService, useValue: {} },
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
