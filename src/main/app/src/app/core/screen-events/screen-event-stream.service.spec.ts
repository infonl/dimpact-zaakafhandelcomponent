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
import { fromPartial, useQueryClientDefaults } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { InformatieObjectenService } from "../../informatie-objecten/informatie-objecten.service";
import { UtilService } from "../service/util.service";
import { EVENT_SOURCE_FACTORY } from "./event-source-factory";
import {
  LIVENESS_TIMEOUT_MS,
  LOGIN_CHECK_DELAY_MS,
  MAX_LOGIN_CHECK_DELAY_MS,
  MAX_LOGIN_CHECK_RETRY_DELAY_MS,
  ScreenEventStreamService,
} from "./screen-event-stream.service";
import { ScreenEventSync } from "./screen-event-sync";
import { TAB_ID } from "./tab-id";

const LONGEST_LOGIN_CHECK_DELAY_MS = LOGIN_CHECK_DELAY_MS * 1.5;
const LOGGED_IN_USER_QUERY_KEY = ["/rest/identity/loggedInUser"];

/** The `readyState` values of an `EventSource`, which jsdom does not define. */
const CONNECTING = 0;
const OPEN = 1;
const CLOSED = 2;

/**
 * An `EventSource` that the spec drives the way a browser does: it opens once the server answers, reconnects by itself
 * after a dropped stream, and gives up after a refused one.
 */
class FakeEventSource extends EventTarget {
  readyState = CONNECTING;

  constructor(readonly url: string) {
    super();
  }

  close() {
    this.readyState = CLOSED;
  }

  open() {
    this.readyState = OPEN;
    this.dispatchEvent(new Event("open"));
  }

  receive(type: string, data: string) {
    this.dispatchEvent(new MessageEvent(type, { data }));
  }

  /** The stream broke or the server ended it; the browser will reconnect it. */
  drop() {
    this.readyState = CONNECTING;
    this.dispatchEvent(new Event("error"));
  }

  /** The server answered something other than a stream, such as a 403; the browser gives up. */
  refuse() {
    this.readyState = CLOSED;
    this.dispatchEvent(new Event("error"));
  }
}

describe(ScreenEventStreamService.name, () => {
  let service: ScreenEventStreamService;
  let streams: FakeEventSource[];
  let readLoggedInUser: jest.Mock;
  let foutAfhandelen: jest.Mock;

  const latestStream = () => streams[streams.length - 1];

  beforeEach(() => {
    jest.useFakeTimers();
    jest.spyOn(Math, "random").mockReturnValue(1);
    streams = [];
    readLoggedInUser = jest.fn().mockResolvedValue({});
    foutAfhandelen = jest.fn().mockReturnValue(of());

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
        {
          provide: EVENT_SOURCE_FACTORY,
          useValue: (url: string) => {
            const stream = new FakeEventSource(url);
            streams.push(stream);
            return stream as unknown as EventSource;
          },
        },
        { provide: TAB_ID, useValue: "fake-tab-id" },
        { provide: TranslateService, useValue: fromPartial({}) },
        { provide: UtilService, useValue: fromPartial({}) },
        { provide: InformatieObjectenService, useValue: fromPartial({}) },
        provideRouter([]),
      ],
    });

    service = TestBed.inject(ScreenEventStreamService);
    TestBed.inject(ScreenEventSync);
    streams[0].open();
  });

  afterEach(() => {
    jest.useRealTimers();
    jest.restoreAllMocks();
  });

  it("opens one stream for this tab, so that the server can tell this tab from the user's other tabs", () => {
    expect(streams.map((stream) => stream.url)).toEqual([
      "/rest/screen-events?tabId=fake-tab-id",
    ]);
  });

  it("passes every screen event on to its readers", () => {
    const messages = jest.fn();
    service.messages$.subscribe(messages);

    streams[0].receive("message", JSON.stringify({ objectType: "ZAAK" }));

    expect(messages).toHaveBeenCalledWith({ objectType: "ZAAK" });
  });

  it("passes neither a heartbeat nor an unreadable event on as a screen event", () => {
    const messages = jest.fn();
    service.messages$.subscribe(messages);

    streams[0].receive("heartbeat", "1");
    streams[0].receive("message", "fakeNotJson");

    expect(messages).not.toHaveBeenCalled();
  });

  describe("after a dropped stream, which the browser reconnects by itself", () => {
    it("keeps the same EventSource and announces once that the stream opened again", () => {
      const reconnected = jest.fn();
      service.reconnected$.subscribe(reconnected);

      streams[0].drop();
      streams[0].drop();
      streams[0].open();

      expect(streams.length).toBe(1);
      expect(reconnected).toHaveBeenCalledTimes(1);
    });

    it("reads everything on screen again, because the events sent in between are lost", () => {
      const invalidateQueries = jest.spyOn(
        testQueryClient,
        "invalidateQueries",
      );

      streams[0].drop();
      streams[0].open();

      expect(invalidateQueries).toHaveBeenCalledWith();
    });

    it("does not check the login", async () => {
      streams[0].drop();
      await jest.advanceTimersByTimeAsync(LONGEST_LOGIN_CHECK_DELAY_MS);

      expect(readLoggedInUser).not.toHaveBeenCalled();
    });
  });

  it("does not announce a reconnect when the first stream opens", () => {
    const reconnected = jest.fn();
    service.reconnected$.subscribe(reconnected);

    expect(reconnected).not.toHaveBeenCalled();
  });

  describe("liveness", () => {
    it("keeps a stream that receives heartbeats", () => {
      jest.advanceTimersByTime(LIVENESS_TIMEOUT_MS - 1);
      streams[0].receive("heartbeat", "1");
      jest.advanceTimersByTime(LIVENESS_TIMEOUT_MS - 1);

      expect(streams.length).toBe(1);
    });

    it("replaces a stream that received nothing, not even a heartbeat, which a dead network never reports, and reads everything again once the new one opens", () => {
      const reconnected = jest.fn();
      service.reconnected$.subscribe(reconnected);

      jest.advanceTimersByTime(LIVENESS_TIMEOUT_MS);
      latestStream().open();

      expect(streams[0].readyState).toBe(CLOSED);
      expect(streams.length).toBe(2);
      expect(reconnected).toHaveBeenCalledTimes(1);
    });
  });

  describe("after the server refuses the stream", () => {
    const refuseAndWait = async (streamIndex = 0) => {
      streams[streamIndex].refuse();
      await jest.advanceTimersByTimeAsync(LONGEST_LOGIN_CHECK_DELAY_MS);
    };
    let restoreQueryClientDefaults = () => {};

    afterEach(() => {
      restoreQueryClientDefaults();
    });

    it("checks the login after a while, spread over the tabs, and then opens a new stream", async () => {
      streams[0].refuse();
      await jest.advanceTimersByTimeAsync(LONGEST_LOGIN_CHECK_DELAY_MS - 1);

      expect(readLoggedInUser).not.toHaveBeenCalled();

      await jest.advanceTimersByTimeAsync(1);

      expect(readLoggedInUser).toHaveBeenCalledTimes(1);
      expect(streams.length).toBe(2);
    });

    it("stops and hands the failure to the error handling once when the user is no longer logged in", async () => {
      const loggedOutError = new HttpErrorResponse({ status: 0 });
      readLoggedInUser.mockRejectedValue(loggedOutError);

      await refuseAndWait();
      await jest.advanceTimersByTimeAsync(LONGEST_LOGIN_CHECK_DELAY_MS * 3);

      expect(foutAfhandelen).toHaveBeenCalledTimes(1);
      expect(foutAfhandelen).toHaveBeenCalledWith(loggedOutError);
      expect(streams.length).toBe(1);
    });

    it("checks the login again later, without reporting an error, when ZAC does not answer", async () => {
      readLoggedInUser.mockRejectedValueOnce(
        new HttpErrorResponse({ status: 502 }),
      );

      await refuseAndWait();
      await jest.advanceTimersByTimeAsync(LONGEST_LOGIN_CHECK_DELAY_MS * 2);

      expect(foutAfhandelen).not.toHaveBeenCalled();
      expect(readLoggedInUser).toHaveBeenCalledTimes(2);
      expect(streams.length).toBe(2);
    });

    it("opens a stream within the longest retry wait after ZAC answers again, however long ZAC was down", async () => {
      const zacDownMs = 5 * 60_000;
      readLoggedInUser.mockRejectedValue(
        new HttpErrorResponse({ status: 503 }),
      );

      streams[0].refuse();
      await jest.advanceTimersByTimeAsync(zacDownMs);
      readLoggedInUser.mockResolvedValue({});
      await jest.advanceTimersByTimeAsync(MAX_LOGIN_CHECK_RETRY_DELAY_MS);

      expect(streams.length).toBe(2);
    });

    it("doubles the wait for each stream refused after a login check that succeeded, not for each login check that failed", async () => {
      readLoggedInUser.mockRejectedValueOnce(
        new HttpErrorResponse({ status: 503 }),
      );

      await refuseAndWait();
      await jest.advanceTimersByTimeAsync(LONGEST_LOGIN_CHECK_DELAY_MS);
      streams[1].refuse();
      await jest.advanceTimersByTimeAsync(LONGEST_LOGIN_CHECK_DELAY_MS * 2);

      expect(readLoggedInUser).toHaveBeenCalledTimes(3);
    });

    it("checks the login on the server when the logged-in user is cached, and keeps the user it reads", async () => {
      testQueryClient.setQueryData(LOGGED_IN_USER_QUERY_KEY, {
        username: "fakeCachedUsername",
      });
      readLoggedInUser.mockResolvedValue({ username: "fakeOtherUsername" });

      await refuseAndWait();

      expect(readLoggedInUser).toHaveBeenCalled();
      expect(testQueryClient.getQueryData(LOGGED_IN_USER_QUERY_KEY)).toEqual({
        username: "fakeOtherUsername",
      });
    });

    it("checks the login on the server again when the next stream is refused too, after twice the wait", async () => {
      await refuseAndWait();
      streams[1].refuse();
      await jest.advanceTimersByTimeAsync(LONGEST_LOGIN_CHECK_DELAY_MS * 2 - 1);

      expect(readLoggedInUser).toHaveBeenCalledTimes(1);

      await jest.advanceTimersByTimeAsync(1);

      expect(readLoggedInUser).toHaveBeenCalledTimes(2);
    });

    it("waits at most the longest wait between login checks while the server keeps refusing the stream", async () => {
      for (let refusal = 0; refusal < 10; refusal++) {
        latestStream().refuse();
        await jest.advanceTimersByTimeAsync(MAX_LOGIN_CHECK_DELAY_MS);
      }

      expect(readLoggedInUser).toHaveBeenCalledTimes(10);
    });

    it("waits the first wait again after a stream opened", async () => {
      await refuseAndWait();
      latestStream().open();
      await refuseAndWait(1);

      expect(readLoggedInUser).toHaveBeenCalledTimes(2);
    });

    it("does not retry a failed login check, so that a blocked login redirect is reported at once", async () => {
      restoreQueryClientDefaults = useQueryClientDefaults({
        queries: { retry: 3, retryDelay: 0 },
      });
      readLoggedInUser.mockRejectedValue(new HttpErrorResponse({ status: 0 }));

      await refuseAndWait();

      expect(readLoggedInUser).toHaveBeenCalledTimes(1);
      expect(foutAfhandelen).toHaveBeenCalledTimes(1);
    });
  });

  it("closes its stream and opens no other when it is destroyed", async () => {
    const childInjector = createEnvironmentInjector(
      [ScreenEventStreamService],
      TestBed.inject(EnvironmentInjector),
    );
    childInjector.get(ScreenEventStreamService);
    const scopedStream = latestStream();

    childInjector.destroy();
    scopedStream.refuse();
    await jest.advanceTimersByTimeAsync(LONGEST_LOGIN_CHECK_DELAY_MS);

    expect(scopedStream.readyState).toBe(CLOSED);
    expect(streams.length).toBe(2);
  });
});
