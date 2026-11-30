/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { EnvironmentInjector, createEnvironmentInjector } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { TranslateService } from "@ngx-translate/core";
import { Subject, of } from "rxjs";
import type { WebSocketSubjectConfig } from "rxjs/webSocket";
import { flushMicrotasks, fromPartial } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { UtilService } from "../service/util.service";
import { ScreenEvent } from "./model/screen-event";
import { SubscriptionMessage } from "./model/subscription-message";
import {
  FIRST_SPREAD_MS,
  MAX_SPREAD_MS,
  MIN_DELAY_MS,
} from "./reconnect-delay";
import { TAB_ID } from "./tab-id";
import { WEBSOCKET_FACTORY } from "./websocket-factory";
import { WebsocketService } from "./websocket.service";

const LONGEST_FIRST_RECONNECT_DELAY_MS = MIN_DELAY_MS + FIRST_SPREAD_MS;
const LONGEST_SECOND_RECONNECT_DELAY_MS = MIN_DELAY_MS + FIRST_SPREAD_MS * 2;
const LONGEST_RECONNECT_DELAY_MS = MIN_DELAY_MS + MAX_SPREAD_MS;
const POLICY_VIOLATION_CLOSE_CODE = 1008;
const LOGGED_IN_USER_QUERY_KEY = ["/rest/identity/loggedInUser"];

const subscriptionToZaak1: SubscriptionMessage = {
  subscriptionType: "CREATE",
  event: {
    opcode: "UPDATED",
    objectType: "ZAAK",
    objectId: { resource: "zaak-1", detail: null },
  },
};

describe(WebsocketService.name, () => {
  let service: WebsocketService;
  let sockets: Subject<unknown>[];
  let socketConfigs: WebSocketSubjectConfig<unknown>[];
  let isServerReachable: boolean;
  let readLoggedInUser: jest.Mock;
  let invalidateQueries: jest.SpyInstance;
  let foutAfhandelen: jest.Mock;

  const closeWithCode = (socketIndex: number, code: number) => {
    socketConfigs[socketIndex].closeObserver?.next(
      fromPartial<CloseEvent>({ code }),
    );
    sockets[socketIndex].complete();
  };

  const makeTabVisible = (visibilityState: DocumentVisibilityState) => {
    jest
      .spyOn(document, "visibilityState", "get")
      .mockReturnValue(visibilityState);
    document.dispatchEvent(new Event("visibilitychange"));
  };

  beforeEach(() => {
    jest.useFakeTimers();
    jest.spyOn(Math, "random").mockReturnValue(1);
    sockets = [];
    socketConfigs = [];
    isServerReachable = true;
    readLoggedInUser = jest.fn().mockResolvedValue({});
    invalidateQueries = jest.spyOn(testQueryClient, "invalidateQueries");
    foutAfhandelen = jest.fn().mockReturnValue(of());
    const webSocketFactory = jest.fn(
      (config: WebSocketSubjectConfig<unknown>) => {
        const socket = new Subject<unknown>();
        // Unlike a plain Subject, the real WebSocketSubject.next() sends a message to the server and
        // does not deliver it back to this connection's own subscribers, so the spy must not call through.
        jest.spyOn(socket, "next").mockImplementation(() => {});
        sockets.push(socket);
        socketConfigs.push(config);
        // Deferred to a microtask because the real connection opens asynchronously too: `open()` only
        // assigns `this.connection$` after this mock returns, and resubscribing reads that field.
        if (isServerReachable)
          queueMicrotask(() => config.openObserver?.next(new Event("open")));
        return socket;
      },
    );

    TestBed.configureTestingModule({
      providers: [
        {
          provide: TranslateService,
          useValue: { get: jest.fn().mockReturnValue(of("")) },
        },
        { provide: UtilService, useValue: { openSnackbar: jest.fn() } },
        {
          provide: IdentityService,
          useValue: {
            readLoggedInUser: jest.fn().mockReturnValue({
              queryKey: LOGGED_IN_USER_QUERY_KEY,
              queryFn: readLoggedInUser,
            }),
          },
        },
        {
          provide: FoutAfhandelingService,
          useValue: fromPartial<FoutAfhandelingService>({ foutAfhandelen }),
        },
        { provide: WEBSOCKET_FACTORY, useValue: webSocketFactory },
        { provide: TAB_ID, useValue: "fake-tab-id" },
      ],
    });

    service = TestBed.inject(WebsocketService);
  });

  afterEach(() => {
    jest.useRealTimers();
    jest.restoreAllMocks();
  });

  it("opens a single connection on construction", () => {
    expect(sockets.length).toBe(1);
  });

  it("names this tab when it connects, so that the server can tell this tab from the user's other tabs", () => {
    expect(socketConfigs[0].url).toMatch(/\/websocket\?clientId=fake-tab-id$/);
  });

  it("replays an active subscription on the new connection after the connection closes cleanly", async () => {
    service.addListener("UPDATED", "ZAAK", "zaak-1", jest.fn());

    // A clean close (e.g. an idle-timeout proxy) completes the connection instead of erroring it.
    sockets[0].complete();
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    await flushMicrotasks();

    expect(sockets.length).toBe(2);
    expect(sockets[1].next).toHaveBeenCalledWith(subscriptionToZaak1);
  });

  it("replays an active subscription on the new connection after the connection errors", async () => {
    service.addListener("UPDATED", "ZAAK", "zaak-1", jest.fn());

    sockets[0].error(new Error("connection reset"));
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    await flushMicrotasks();

    expect(sockets.length).toBe(2);
    expect(sockets[1].next).toHaveBeenCalledWith(subscriptionToZaak1);
  });

  it("does not refetch any data when the first connection opens", async () => {
    await flushMicrotasks();

    expect(invalidateQueries).not.toHaveBeenCalled();
  });

  it("refetches all data once a connection has opened again, to catch up on events missed while disconnected", async () => {
    await flushMicrotasks();

    sockets[0].complete();
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    await flushMicrotasks();

    expect(invalidateQueries).toHaveBeenCalledTimes(1);
  });

  it("does not replay a subscription that was removed before the reconnect", async () => {
    const listener = service.addListener(
      "UPDATED",
      "ZAAK",
      "zaak-1",
      jest.fn(),
    );
    service.removeListener(listener);

    sockets[0].complete();
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    await flushMicrotasks();

    expect(sockets.length).toBe(2);
    expect(sockets[1].next).not.toHaveBeenCalled();
  });

  it("does not reconnect after the service is destroyed", () => {
    const childInjector = createEnvironmentInjector(
      [WebsocketService],
      TestBed.inject(EnvironmentInjector),
    );
    const scopedSocketIndex = sockets.length;
    const scopedService = childInjector.get(WebsocketService);
    scopedService.addListener("UPDATED", "ZAAK", "zaak-1", jest.fn());

    childInjector.destroy();
    sockets[scopedSocketIndex].complete();
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

    expect(sockets.length).toBe(scopedSocketIndex + 1);
  });

  it("waits longer before each next attempt while the server stays unreachable", () => {
    jest.advanceTimersByTime(0);
    isServerReachable = false;

    sockets[0].error(new Error("connection reset"));
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    sockets[1].error(new Error("connection refused"));
    jest.advanceTimersByTime(LONGEST_SECOND_RECONNECT_DELAY_MS - 1);

    expect(sockets.length).toBe(2);

    jest.advanceTimersByTime(1);

    expect(sockets.length).toBe(3);
  });

  it("starts over at the shortest wait once a connection has opened again", async () => {
    isServerReachable = false;
    sockets[0].error(new Error("connection reset"));
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    sockets[1].error(new Error("connection refused"));
    isServerReachable = true;
    jest.advanceTimersByTime(LONGEST_SECOND_RECONNECT_DELAY_MS);
    await flushMicrotasks();

    sockets[2].error(new Error("connection reset"));
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

    expect(sockets.length).toBe(4);
  });

  it("reconnects immediately when the tab becomes visible while waiting to reconnect", () => {
    sockets[0].error(new Error("connection reset"));

    makeTabVisible("visible");

    expect(sockets.length).toBe(2);
  });

  it("does not reconnect when the tab becomes hidden while waiting to reconnect", () => {
    sockets[0].error(new Error("connection reset"));

    makeTabVisible("hidden");

    expect(sockets.length).toBe(1);
  });

  it("does not open another connection when the tab becomes visible while connected", () => {
    makeTabVisible("visible");

    expect(sockets.length).toBe(1);
  });

  describe("after the server denies the connection", () => {
    const defaultOptions = testQueryClient.getDefaultOptions();
    const settleLoginCheck = () => jest.advanceTimersByTimeAsync(0);

    afterEach(() => {
      testQueryClient.setDefaultOptions(defaultOptions);
    });

    it("checks that the user is still logged in before reconnecting", async () => {
      closeWithCode(0, POLICY_VIOLATION_CLOSE_CODE);
      await settleLoginCheck();

      expect(readLoggedInUser).toHaveBeenCalled();
      expect(sockets.length).toBe(1);

      jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

      expect(sockets.length).toBe(2);
    });

    it("stops reconnecting and hands the failure to the error handling once when the user is no longer logged in", async () => {
      const loggedOutError = new HttpErrorResponse({ status: 0 });
      readLoggedInUser.mockRejectedValue(loggedOutError);

      closeWithCode(0, POLICY_VIOLATION_CLOSE_CODE);
      await settleLoginCheck();
      jest.advanceTimersByTime(LONGEST_RECONNECT_DELAY_MS);

      expect(foutAfhandelen).toHaveBeenCalledTimes(1);
      expect(foutAfhandelen).toHaveBeenCalledWith(loggedOutError);
      expect(sockets.length).toBe(1);
    });

    it("keeps reconnecting without reporting an error when checking the login fails for another reason than being logged out", async () => {
      readLoggedInUser.mockRejectedValue(
        new HttpErrorResponse({ status: 404 }),
      );

      closeWithCode(0, POLICY_VIOLATION_CLOSE_CODE);
      await settleLoginCheck();
      jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

      expect(foutAfhandelen).not.toHaveBeenCalled();
      expect(sockets.length).toBe(2);
    });

    it("checks the login on the server again when the next connection is denied before it opens, instead of reusing the answer of the previous check", async () => {
      jest.advanceTimersByTime(0);
      closeWithCode(0, POLICY_VIOLATION_CLOSE_CODE);
      await settleLoginCheck();
      isServerReachable = false;
      jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

      closeWithCode(1, POLICY_VIOLATION_CLOSE_CODE);
      await settleLoginCheck();

      expect(readLoggedInUser).toHaveBeenCalledTimes(2);
    });

    it("checks the login on the server when the logged-in user is cached, and leaves that cached user as it is", async () => {
      const cachedUser = { username: "fakeCachedUsername" };
      testQueryClient.setQueryData(LOGGED_IN_USER_QUERY_KEY, cachedUser);
      readLoggedInUser.mockResolvedValue({ username: "fakeOtherUsername" });

      closeWithCode(0, POLICY_VIOLATION_CLOSE_CODE);
      await settleLoginCheck();

      expect(readLoggedInUser).toHaveBeenCalled();
      expect(testQueryClient.getQueryData(LOGGED_IN_USER_QUERY_KEY)).toBe(
        cachedUser,
      );
    });

    it("does not retry a failed login check, so that a blocked login redirect is reported at once", async () => {
      testQueryClient.setDefaultOptions({
        queries: { retry: 3, retryDelay: 0 },
      });
      readLoggedInUser.mockRejectedValue(new HttpErrorResponse({ status: 0 }));

      closeWithCode(0, POLICY_VIOLATION_CLOSE_CODE);
      await settleLoginCheck();

      expect(readLoggedInUser).toHaveBeenCalledTimes(1);
      expect(foutAfhandelen).toHaveBeenCalledTimes(1);
    });
  });

  describe("a change announced by the server", () => {
    const receiveChangeOfZaak = (actorUsername: string) =>
      Subject.prototype.next.call(
        sockets[0],
        fromPartial<ScreenEvent>({
          opcode: "UPDATED",
          objectType: "ZAAK",
          objectId: { resource: "fakeZaakUuid" },
          actorUsername,
        }),
      );

    let callback: jest.Mock;
    let openSnackbar: jest.Mock;

    beforeEach(() => {
      testQueryClient.setQueryData(LOGGED_IN_USER_QUERY_KEY, {
        username: "fakeUsername",
      });
      openSnackbar = jest.mocked(TestBed.inject(UtilService).openSnackbar);
      callback = jest.fn();
      service.addListenerWithSnackbar(
        "UPDATED",
        "ZAAK",
        "fakeZaakUuid",
        callback,
      );
    });

    it("refreshes the screen without announcing a change that the logged-in user made", () => {
      receiveChangeOfZaak("fakeUsername");

      expect(callback).toHaveBeenCalled();
      expect(openSnackbar).not.toHaveBeenCalled();
    });

    it("refreshes the screen and announces a change that another user made", () => {
      receiveChangeOfZaak("fakeOtherUsername");

      expect(callback).toHaveBeenCalled();
      expect(openSnackbar).toHaveBeenCalled();
    });
  });
});
