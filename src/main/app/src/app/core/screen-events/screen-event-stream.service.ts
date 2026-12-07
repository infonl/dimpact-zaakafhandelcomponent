/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
import { HttpErrorResponse } from "@angular/common/http";
import { DestroyRef, Injectable, inject } from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { QueryClient } from "@tanstack/angular-query-experimental";
import { EMPTY, Subject, timer } from "rxjs";
import { switchMap } from "rxjs/operators";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { EVENT_SOURCE_FACTORY } from "./event-source-factory";
import { TAB_ID } from "./tab-id";

/** Sent by `ScreenEventHeartbeatScheduler` every 30 seconds; it is no screen event. */
const HEARTBEAT_EVENT = "heartbeat";

/** `EventSource.CLOSED`, which jsdom does not define. */
const EVENT_SOURCE_CLOSED = 2;

/** Two heartbeats missed, plus time for a slow network. */
export const LIVENESS_TIMEOUT_MS = 75_000;

/**
 * The average wait before the login check after a refused stream, spread from half to one and a half times, so that
 * the tabs do not all ask at once after a ZAC restart.
 */
export const LOGIN_CHECK_DELAY_MS = 5_000;

/**
 * The longest wait before the login check after a refused stream. The wait doubles with every stream that the server
 * refuses after a login check that succeeded, so that a stream that the server keeps refusing while the login is fine
 * does not cost two requests every few seconds.
 */
export const MAX_LOGIN_CHECK_DELAY_MS = 300_000;

/**
 * The longest wait before a login check that failed is tried again. While ZAC is down its proxy refuses the stream
 * too, so this wait, not the one after a refused stream, sets how soon the tab reads events after ZAC is back.
 */
export const MAX_LOGIN_CHECK_RETRY_DELAY_MS = 60_000;

/**
 * Receives the screen events of this tab as server-sent events. The `EventSource` reconnects by itself after a
 * dropped stream. It gives up only when the server refuses the stream, usually because the session ended; then this
 * service checks the login and opens a new one.
 */
@Injectable({
  providedIn: "root",
})
export class ScreenEventStreamService {
  private readonly URL =
    "/rest/screen-events?tabId=" + encodeURIComponent(inject(TAB_ID));

  /** Every screen event as it arrives; `ScreenEventSync` and `BatchProcessService` read it. */
  readonly messages$ = new Subject<GeneratedType<"ScreenEvent">>();

  /** The stream opened again; the events sent while it was down are lost. */
  readonly reconnected$ = new Subject<void>();

  /** The server refused the stream, so the login check that follows must ask the server. */
  readonly refused$ = new Subject<void>();

  private eventSource: EventSource | null = null;
  private hasOpened = false;
  private refusalsSinceOpen = 0;
  private failedLoginChecks = 0;
  private readonly liveness$ = new Subject<boolean>();

  private readonly destroyRef = inject(DestroyRef);
  private readonly queryClient = inject(QueryClient);
  private readonly identityService = inject(IdentityService);
  private readonly foutAfhandelingService = inject(FoutAfhandelingService);
  private readonly eventSourceFactory = inject(EVENT_SOURCE_FACTORY);

  constructor() {
    this.connect();
    // a stream that dies without closing, after a network change or a sleeping laptop, never reports an error
    this.liveness$
      .pipe(
        switchMap((alive) => (alive ? timer(LIVENESS_TIMEOUT_MS) : EMPTY)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => {
        console.warn(
          "Screen event stream received nothing, not even a heartbeat",
        );
        this.connect();
      });
    this.destroyRef.onDestroy(() => this.close());
  }

  private connect() {
    this.close();
    const eventSource = this.eventSourceFactory(this.URL);
    this.eventSource = eventSource;
    eventSource.addEventListener("open", () => {
      this.liveness$.next(true);
      if (this.hasOpened) this.reconnected$.next();
      this.hasOpened = true;
      this.refusalsSinceOpen = 0;
    });
    eventSource.addEventListener("message", (event) => {
      this.liveness$.next(true);
      this.onMessage(event.data);
    });
    eventSource.addEventListener(HEARTBEAT_EVENT, () =>
      this.liveness$.next(true),
    );
    eventSource.addEventListener("error", () => {
      if (eventSource.readyState !== EVENT_SOURCE_CLOSED) return;
      this.liveness$.next(false);
      this.refused$.next();
      this.reconnectIfLoggedInLater(
        this.refusalsSinceOpen++,
        MAX_LOGIN_CHECK_DELAY_MS,
      );
    });
  }

  private reconnectIfLoggedInLater(doublings: number, maxDelay: number) {
    const delay = Math.min(
      LOGIN_CHECK_DELAY_MS * 2 ** doublings * (0.5 + Math.random()),
      maxDelay,
    );
    timer(delay)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.reconnectIfLoggedIn());
  }

  // An EventSource cannot follow the login redirect; a REST call can.
  private reconnectIfLoggedIn() {
    this.queryClient
      .query({
        ...this.identityService.readLoggedInUser(),
        // a retry would delay telling the user about a blocked login redirect
        retry: false,
        meta: { reportErrors: false },
      })
      .then(
        () => {
          this.failedLoginChecks = 0;
          this.connect();
        },
        (error: unknown) => {
          // Status 0 = blocked login redirect; anything else, such as a restarting ZAC, is tried again.
          if (error instanceof HttpErrorResponse && error.status === 0) {
            this.foutAfhandelingService.foutAfhandelen(error);
            return;
          }
          this.reconnectIfLoggedInLater(
            this.failedLoginChecks++,
            MAX_LOGIN_CHECK_RETRY_DELAY_MS,
          );
        },
      );
  }

  private close() {
    this.eventSource?.close();
    this.eventSource = null;
  }

  private onMessage(data: string) {
    let message: GeneratedType<"ScreenEvent">;
    try {
      message = JSON.parse(data);
    } catch (error) {
      console.error("Screen event stream sent an unreadable event:", error);
      return;
    }
    this.messages$.next(message);
  }
}
