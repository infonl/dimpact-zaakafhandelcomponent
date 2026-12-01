/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { EnvironmentInjector, createEnvironmentInjector } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { provideRouter } from "@angular/router";
import { TranslateService } from "@ngx-translate/core";
import { of } from "rxjs";
import {
  flushMicrotasks,
  fromPartial,
  useQueryClientDefaults,
} from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { InformatieObjectenService } from "../../informatie-objecten/informatie-objecten.service";
import { UtilService } from "../service/util.service";
import { EVENT_SOURCE_FACTORY } from "./event-source-factory";
import {
  FIRST_SPREAD_MS,
  MAX_SPREAD_MS,
  MIN_DELAY_MS,
} from "./reconnect-delay";
import {
  LIVENESS_TIMEOUT_MS,
  ScreenEventStreamService,
} from "./screen-event-stream.service";
import { ScreenEventSync } from "./screen-event-sync";
import { TAB_ID } from "./tab-id";

const LONGEST_FIRST_RECONNECT_DELAY_MS = MIN_DELAY_MS + FIRST_SPREAD_MS;
const LONGEST_SECOND_RECONNECT_DELAY_MS = MIN_DELAY_MS + FIRST_SPREAD_MS * 2;
const LONGEST_RECONNECT_DELAY_MS = MIN_DELAY_MS + MAX_SPREAD_MS;
const LOGGED_IN_USER_QUERY_KEY = ["/rest/identity/loggedInUser"];

/** The `readyState` values of an `EventSource`, which jsdom does not define. */
const CONNECTING = 0;
const CLOSED = 2;

/**
 * An `EventSource` that the spec drives: it opens on its own, as the browser does once the server answers, when the
 * server is reachable.
 */
class FakeEventSource extends EventTarget {
  readyState = CONNECTING;
  closed = false;

  constructor(readonly url: string) {
    super();
  }

  close() {
    this.closed = true;
    this.readyState = CLOSED;
  }

  receive(type: string, data: string) {
    this.dispatchEvent(new MessageEvent(type, { data }));
  }

  /** The stream broke, or the server ended it: the browser would reconnect. */
  fail() {
    this.readyState = CONNECTING;
    this.dispatchEvent(new Event("error"));
  }

  /** The server answered something other than a stream, such as a 403: the browser gives up. */
  deny() {
    this.readyState = CLOSED;
    this.dispatchEvent(new Event("error"));
  }
}

describe(ScreenEventStreamService.name, () => {
  let service: ScreenEventStreamService;
  let streams: FakeEventSource[];
  let isServerReachable: boolean;
  let readLoggedInUser: jest.Mock;
  let foutAfhandelen: jest.Mock;

  const makeTabVisible = (visibilityState: DocumentVisibilityState) => {
    jest
      .spyOn(document, "visibilityState", "get")
      .mockReturnValue(visibilityState);
    document.dispatchEvent(new Event("visibilitychange"));
  };

  beforeEach(() => {
    jest.useFakeTimers();
    jest.spyOn(Math, "random").mockReturnValue(1);
    streams = [];
    isServerReachable = true;
    readLoggedInUser = jest.fn().mockResolvedValue({});
    foutAfhandelen = jest.fn().mockReturnValue(of());
    const eventSourceFactory = (url: string) => {
      const stream = new FakeEventSource(url);
      streams.push(stream);
      if (isServerReachable)
        queueMicrotask(() => {
          if (stream.closed) return;
          stream.readyState = 1;
          stream.dispatchEvent(new Event("open"));
        });
      return stream as unknown as EventSource;
    };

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
        { provide: EVENT_SOURCE_FACTORY, useValue: eventSourceFactory },
        { provide: TAB_ID, useValue: "fake-tab-id" },
        { provide: TranslateService, useValue: fromPartial({}) },
        { provide: UtilService, useValue: fromPartial({}) },
        { provide: InformatieObjectenService, useValue: fromPartial({}) },
        provideRouter([]),
      ],
    });

    service = TestBed.inject(ScreenEventStreamService);
    TestBed.inject(ScreenEventSync);
  });

  afterEach(() => {
    jest.useRealTimers();
    jest.restoreAllMocks();
  });

  it("opens a single connection on construction", () => {
    expect(streams.length).toBe(1);
  });

  it("names this tab when it connects, so that the server can tell this tab from the user's other tabs", () => {
    expect(streams[0].url).toBe("/rest/screen-events?tabId=fake-tab-id");
  });

  it("passes on the events of the connection that was opened again", async () => {
    const messages = jest.fn();
    service.messages$.subscribe(messages);

    streams[0].fail();
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    await flushMicrotasks();
    streams[1].receive("message", JSON.stringify({ objectType: "ZAAK" }));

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

    streams[0].fail();
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    await flushMicrotasks();

    expect(reconnected).toHaveBeenCalledTimes(1);
  });

  it("does not reconnect after the service is destroyed", () => {
    const childInjector = createEnvironmentInjector(
      [ScreenEventStreamService],
      TestBed.inject(EnvironmentInjector),
    );
    const scopedStreamIndex = streams.length;
    const scopedService = childInjector.get(ScreenEventStreamService);
    expect(scopedService).toBeDefined();

    childInjector.destroy();
    streams[scopedStreamIndex].fail();
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

    expect(streams[scopedStreamIndex].closed).toBe(true);
    expect(streams.length).toBe(scopedStreamIndex + 1);
  });

  it("waits longer before each next attempt while the server stays unreachable", () => {
    jest.advanceTimersByTime(0);
    isServerReachable = false;

    streams[0].fail();
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    streams[1].fail();
    jest.advanceTimersByTime(LONGEST_SECOND_RECONNECT_DELAY_MS - 1);

    expect(streams.length).toBe(2);

    jest.advanceTimersByTime(1);

    expect(streams.length).toBe(3);
  });

  it("starts over at the shortest wait once a connection has opened again", async () => {
    isServerReachable = false;
    streams[0].fail();
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);
    streams[1].fail();
    isServerReachable = true;
    jest.advanceTimersByTime(LONGEST_SECOND_RECONNECT_DELAY_MS);
    await flushMicrotasks();

    streams[2].fail();
    jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

    expect(streams.length).toBe(4);
  });

  it("reconnects immediately when the tab becomes visible while waiting to reconnect", () => {
    streams[0].fail();

    makeTabVisible("visible");

    expect(streams.length).toBe(2);
  });

  it("does not reconnect when the tab becomes hidden while waiting to reconnect", () => {
    streams[0].fail();

    makeTabVisible("hidden");

    expect(streams.length).toBe(1);
  });

  it("does not open another connection when the tab becomes visible while connected", () => {
    makeTabVisible("visible");

    expect(streams.length).toBe(1);
  });

  describe("liveness", () => {
    const receiveHeartbeat = (socketIndex: number) =>
      streams[socketIndex].receive("heartbeat", "1");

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

      expect(streams.length).toBe(1);
    });

    it("drops a connection that received nothing, not even a heartbeat, and opens a new one", () => {
      const disconnected = jest.fn();
      service.disconnected$.subscribe(disconnected);

      jest.advanceTimersByTime(LIVENESS_TIMEOUT_MS);

      expect(disconnected).toHaveBeenCalledTimes(1);
      expect(streams[0].closed).toBe(true);

      jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

      expect(streams.length).toBe(2);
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

        expect(streams.length).toBe(2);
      },
    );

    it("keeps a connection that received a frame recently when the tab becomes visible", () => {
      jest.setSystemTime(Date.now() + LIVENESS_TIMEOUT_MS - 1);

      makeTabVisible("visible");
      window.dispatchEvent(new Event("online"));

      expect(streams.length).toBe(1);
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
        "the server ends the stream, for a resync or because it broke",
        () => streams[0].fail(),
      ],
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

  describe.each([
    ["denies the stream", (streamIndex: number) => streams[streamIndex].deny()],
    [
      "says the user signed out",
      (streamIndex: number) => streams[streamIndex].receive("signed-out", "1"),
    ],
  ])("after the server %s", (_, deny) => {
    const settleLoginCheck = () => jest.advanceTimersByTimeAsync(0);
    let restoreQueryClientDefaults = () => {};

    afterEach(() => {
      restoreQueryClientDefaults();
    });

    it("checks that the user is still logged in before reconnecting", async () => {
      deny(0);
      await settleLoginCheck();

      expect(readLoggedInUser).toHaveBeenCalled();
      expect(streams.length).toBe(1);

      jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

      expect(streams.length).toBe(2);
    });

    it("stops reconnecting and hands the failure to the error handling once when the user is no longer logged in", async () => {
      const loggedOutError = new HttpErrorResponse({ status: 0 });
      readLoggedInUser.mockRejectedValue(loggedOutError);

      deny(0);
      await settleLoginCheck();
      jest.advanceTimersByTime(LONGEST_RECONNECT_DELAY_MS);

      expect(foutAfhandelen).toHaveBeenCalledTimes(1);
      expect(foutAfhandelen).toHaveBeenCalledWith(loggedOutError);
      expect(streams.length).toBe(1);
    });

    it("keeps reconnecting without reporting an error when checking the login fails for another reason than being logged out", async () => {
      readLoggedInUser.mockRejectedValue(
        new HttpErrorResponse({ status: 404 }),
      );

      deny(0);
      await settleLoginCheck();
      jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

      expect(foutAfhandelen).not.toHaveBeenCalled();
      expect(streams.length).toBe(2);
    });

    it("checks the login on the server again when the next connection is denied before it opens, instead of reusing the answer of the previous check", async () => {
      jest.advanceTimersByTime(0);
      deny(0);
      await settleLoginCheck();
      isServerReachable = false;
      jest.advanceTimersByTime(LONGEST_FIRST_RECONNECT_DELAY_MS);

      deny(1);
      await settleLoginCheck();

      expect(readLoggedInUser).toHaveBeenCalledTimes(2);
    });

    it("checks the login on the server when the logged-in user is cached, and keeps the user it reads", async () => {
      testQueryClient.setQueryData(LOGGED_IN_USER_QUERY_KEY, {
        username: "fakeCachedUsername",
      });
      readLoggedInUser.mockResolvedValue({ username: "fakeOtherUsername" });

      deny(0);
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

      deny(0);
      await settleLoginCheck();

      expect(readLoggedInUser).toHaveBeenCalledTimes(1);
      expect(foutAfhandelen).toHaveBeenCalledTimes(1);
    });
  });

  it("passes every message on to its readers", () => {
    const messages = jest.fn();
    service.messages$.subscribe(messages);

    streams[0].receive("message", JSON.stringify({ objectType: "ZAAK" }));

    expect(messages).toHaveBeenCalledWith(
      expect.objectContaining({ objectType: "ZAAK" }),
    );
  });

  it("passes no message on when the server sends an event it cannot read", () => {
    const messages = jest.fn();
    service.messages$.subscribe(messages);

    streams[0].receive("message", "fakeNotJson");

    expect(messages).not.toHaveBeenCalled();
  });

  it("ignores an error of a stream it already dropped, so that it opens only one new stream", () => {
    jest.advanceTimersByTime(0);
    jest.advanceTimersByTime(LIVENESS_TIMEOUT_MS);

    streams[0].fail();
    jest.advanceTimersByTime(LONGEST_RECONNECT_DELAY_MS);

    expect(streams.length).toBe(2);
  });
});
