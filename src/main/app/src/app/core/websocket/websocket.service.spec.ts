/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { EnvironmentInjector, createEnvironmentInjector } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { provideRouter } from "@angular/router";
import { TranslateService } from "@ngx-translate/core";
import { Subject, of } from "rxjs";
import type { WebSocketSubjectConfig } from "rxjs/webSocket";
import {
  flushMicrotasks,
  fromPartial,
  useQueryClientDefaults,
} from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { InformatieObjectenService } from "../../informatie-objecten/informatie-objecten.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { UtilService } from "../service/util.service";
import {
  FIRST_SPREAD_MS,
  MAX_SPREAD_MS,
  MIN_DELAY_MS,
} from "./reconnect-delay";
import { ScreenEventSync } from "./screen-event-sync";
import { TAB_ID } from "./tab-id";
import { WEBSOCKET_FACTORY } from "./websocket-factory";
import { LIVENESS_TIMEOUT_MS, WebsocketService } from "./websocket.service";

const LONGEST_FIRST_RECONNECT_DELAY_MS = MIN_DELAY_MS + FIRST_SPREAD_MS;
const LONGEST_SECOND_RECONNECT_DELAY_MS = MIN_DELAY_MS + FIRST_SPREAD_MS * 2;
const LONGEST_RECONNECT_DELAY_MS = MIN_DELAY_MS + MAX_SPREAD_MS;
const POLICY_VIOLATION_CLOSE_CODE = 1008;
const LOGGED_IN_USER_QUERY_KEY = ["/rest/identity/loggedInUser"];
const RESYNC_CLOSE_CODE = 4000;

describe(WebsocketService.name, () => {
  let service: WebsocketService;
  let sockets: Subject<unknown>[];
  let socketConfigs: WebSocketSubjectConfig<unknown>[];
  let isServerReachable: boolean;
  let readLoggedInUser: jest.Mock;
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
          provide: IdentityService,
          useValue: {
            readLoggedInUser: jest.fn().mockReturnValue({
              queryKey: LOGGED_IN_USER_QUERY_KEY,
              queryFn: readLoggedInUser,
              staleTime: Infinity,
            }),
          },
        },
        {
          provide: FoutAfhandelingService,
          useValue: fromPartial<FoutAfhandelingService>({ foutAfhandelen }),
        },
        { provide: WEBSOCKET_FACTORY, useValue: webSocketFactory },
        { provide: TAB_ID, useValue: "fake-tab-id" },
        { provide: TranslateService, useValue: fromPartial({}) },
        { provide: UtilService, useValue: fromPartial({}) },
        { provide: InformatieObjectenService, useValue: fromPartial({}) },
        provideRouter([]),
      ],
    });

    service = TestBed.inject(WebsocketService);
    TestBed.inject(ScreenEventSync);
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

  it("sends nothing to the server, because the server sends every event this user may read", async () => {
    await flushMicrotasks();

    expect(sockets[0].next).not.toHaveBeenCalled();
  });

  it("passes on the events of the connection that was opened again", async () => {
    const messages = jest.fn();
    service.messages$.subscribe(messages);

    sockets[0].error(new Error("connection reset"));
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    await flushMicrotasks();
    Subject.prototype.next.call(
      sockets[1],
      fromPartial<GeneratedType<"ScreenEvent">>({ objectType: "ZAAK" }),
    );

    expect(messages).toHaveBeenCalledWith(
      expect.objectContaining({ objectType: "ZAAK" }),
    );
  });

  it("does not announce a reconnect when the first connection opens", async () => {
    const reconnected = jest.fn();
    service.reconnected$.subscribe(reconnected);

    await flushMicrotasks();

    expect(reconnected).not.toHaveBeenCalled();
  });

  it("announces once that a connection has opened again, because the events sent while disconnected are lost", async () => {
    const reconnected = jest.fn();
    service.reconnected$.subscribe(reconnected);
    await flushMicrotasks();

    sockets[0].complete();
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    await flushMicrotasks();

    expect(reconnected).toHaveBeenCalledTimes(1);
  });

  it("does not reconnect after the service is destroyed", () => {
    const childInjector = createEnvironmentInjector(
      [WebsocketService],
      TestBed.inject(EnvironmentInjector),
    );
    const scopedSocketIndex = sockets.length;
    const scopedService = childInjector.get(WebsocketService);
    expect(scopedService).toBeDefined();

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

  describe("liveness", () => {
    const receiveHeartbeat = (socketIndex: number) =>
      Subject.prototype.next.call(sockets[socketIndex], { heartbeat: true });

    beforeEach(() => {
      jest.advanceTimersByTime(0);
    });

    it("does not pass a heartbeat on as a screen event", () => {
      const messages = jest.fn();
      service.messages$.subscribe(messages);

      receiveHeartbeat(0);

      expect(messages).not.toHaveBeenCalled();
    });

    it("keeps a connection that receives heartbeats", () => {
      jest.advanceTimersByTime(LIVENESS_TIMEOUT_MS - 1);
      receiveHeartbeat(0);
      jest.advanceTimersByTime(LIVENESS_TIMEOUT_MS - 1);

      expect(sockets.length).toBe(1);
    });

    it("drops a connection that received nothing, not even a heartbeat, and opens a new one", () => {
      const disconnected = jest.fn();
      service.disconnected$.subscribe(disconnected);

      jest.advanceTimersByTime(LIVENESS_TIMEOUT_MS);

      expect(disconnected).toHaveBeenCalledTimes(1);
      expect(sockets[0].observed).toBe(false);

      jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

      expect(sockets.length).toBe(2);
    });

    it.each([
      [
        "the tab becomes visible",
        () => {
          jest
            .spyOn(document, "visibilityState", "get")
            .mockReturnValue("visible");
          document.dispatchEvent(new Event("visibilitychange"));
        },
      ],
      [
        "the network comes back",
        () => window.dispatchEvent(new Event("online")),
      ],
    ])(
      "drops a connection that received nothing for too long as soon as %s, before its late timer fires",
      (_, wakeUp) => {
        jest.setSystemTime(Date.now() + LIVENESS_TIMEOUT_MS);

        wakeUp();
        jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

        expect(sockets.length).toBe(2);
      },
    );

    it("keeps a connection that received a frame recently when the tab becomes visible", () => {
      jest.setSystemTime(Date.now() + LIVENESS_TIMEOUT_MS - 1);

      makeTabVisible("visible");
      window.dispatchEvent(new Event("online"));

      expect(sockets.length).toBe(1);
    });
  });

  describe("refetches what the screens show after a lost connection, because the events sent in between are lost", () => {
    let invalidateQueries: jest.SpyInstance;

    beforeEach(() => {
      jest.advanceTimersByTime(0);
      invalidateQueries = jest.spyOn(testQueryClient, "invalidateQueries");
    });

    const reopen = async () => {
      jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
      await flushMicrotasks();
    };

    it.each([
      [
        "the server asks for a resync",
        () => closeWithCode(0, RESYNC_CLOSE_CODE),
      ],
      ["the connection breaks", () => sockets[0].error(new Error("reset"))],
      [
        "the connection received nothing for too long",
        () => jest.advanceTimersByTime(LIVENESS_TIMEOUT_MS),
      ],
    ])("after %s", async (_, loseConnection) => {
      loseConnection();
      await reopen();

      expect(invalidateQueries).toHaveBeenCalledWith();
    });
  });

  describe("after the server denies the connection", () => {
    const settleLoginCheck = () => jest.advanceTimersByTimeAsync(0);
    let restoreQueryClientDefaults = () => {};

    afterEach(() => {
      restoreQueryClientDefaults();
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

    it("checks the login on the server when the logged-in user is cached, and keeps the user it reads", async () => {
      testQueryClient.setQueryData(LOGGED_IN_USER_QUERY_KEY, {
        username: "fakeCachedUsername",
      });
      readLoggedInUser.mockResolvedValue({ username: "fakeOtherUsername" });

      closeWithCode(0, POLICY_VIOLATION_CLOSE_CODE);
      await settleLoginCheck();

      expect(readLoggedInUser).toHaveBeenCalled();
      expect(testQueryClient.getQueryData(LOGGED_IN_USER_QUERY_KEY)).toEqual({
        username: "fakeOtherUsername",
      });
    });

    it("does not retry a failed login check, so that a blocked login redirect is reported at once", async () => {
      restoreQueryClientDefaults = useQueryClientDefaults({
        queries: { retry: 3, retryDelay: 0 },
      });
      readLoggedInUser.mockRejectedValue(new HttpErrorResponse({ status: 0 }));

      closeWithCode(0, POLICY_VIOLATION_CLOSE_CODE);
      await settleLoginCheck();

      expect(readLoggedInUser).toHaveBeenCalledTimes(1);
      expect(foutAfhandelen).toHaveBeenCalledTimes(1);
    });
  });

  it("passes every message on to its readers", () => {
    const messages = jest.fn();
    service.messages$.subscribe(messages);

    Subject.prototype.next.call(
      sockets[0],
      fromPartial<GeneratedType<"ScreenEvent">>({ objectType: "ZAAK" }),
    );

    expect(messages).toHaveBeenCalledWith(
      expect.objectContaining({ objectType: "ZAAK" }),
    );
  });
});
