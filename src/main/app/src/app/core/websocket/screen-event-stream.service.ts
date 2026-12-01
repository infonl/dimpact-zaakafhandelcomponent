/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
import { HttpErrorResponse } from "@angular/common/http";
import { DOCUMENT, DestroyRef, Injectable, inject } from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { QueryClient } from "@tanstack/angular-query-experimental";
import { EMPTY, Subject, fromEvent, merge, race, timer } from "rxjs";
import { filter, switchMap, take } from "rxjs/operators";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { EVENT_SOURCE_FACTORY } from "./event-source-factory";
import { reconnectDelay } from "./reconnect-delay";
import { TAB_ID } from "./tab-id";

/** Sent by `ScreenEventHeartbeatScheduler` every 30 seconds; it is no screen event. */
const HEARTBEAT_EVENT = "heartbeat";

/** Sent by the server before it closes the stream of a user who signed out. */
const SIGNED_OUT_EVENT = "signed-out";

/** `EventSource.CLOSED`: the browser gave up, after an answer other than a 200 stream, such as the 403 without a login. */
const EVENT_SOURCE_CLOSED = 2;

/** Two heartbeats missed, plus time for a slow network. */
export const LIVENESS_TIMEOUT_MS = 75_000;

/**
 * Receives the screen events of this tab as server-sent events. It reconnects itself, with a growing delay, instead
 * of letting the `EventSource` reconnect, so that it can check the login first and can tell when a connection opened
 * again.
 */
@Injectable({
  providedIn: "root",
})
export class ScreenEventStreamService {
  private readonly URL =
    "/rest/screen-events?tabId=" + encodeURIComponent(inject(TAB_ID));

  /** Every screen event as it arrives; `ScreenEventSync` and `BatchProcessService` read it. */
  readonly messages$ = new Subject<GeneratedType<"ScreenEvent">>();

  /** A connection that closed; the events sent until the next one opens are lost. */
  readonly disconnected$ = new Subject<void>();

  /** A connection opened again after it was lost; the events sent in between are lost too. */
  readonly reconnected$ = new Subject<void>();

  private reconnectAttempt = 0;
  private eventSource: EventSource | null = null;
  private lastEventAt: number | null = null;
  private readonly liveness$ = new Subject<boolean>();

  private readonly destroyRef = inject(DestroyRef);
  private readonly queryClient = inject(QueryClient);
  private readonly identityService = inject(IdentityService);
  private readonly foutAfhandelingService = inject(FoutAfhandelingService);
  private readonly eventSourceFactory = inject(EVENT_SOURCE_FACTORY);
  private readonly document = inject(DOCUMENT);
  private readonly tabBecameVisible$ = fromEvent(
    this.document,
    "visibilitychange",
  ).pipe(filter(() => this.document.visibilityState === "visible"));

  constructor() {
    this.connect();
    this.liveness$
      .pipe(
        switchMap((alive) => (alive ? timer(LIVENESS_TIMEOUT_MS) : EMPTY)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => this.dropDeadConnection());
    // a background tab runs its timers late, and a network change can leave a connection dead without an error
    merge(this.tabBecameVisible$, fromEvent(window, "online"))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.checkLiveness());
    this.destroyRef.onDestroy(() => this.close());
  }

  private connect() {
    const eventSource = this.eventSourceFactory(this.URL);
    this.eventSource = eventSource;
    eventSource.addEventListener("open", () => {
      if (this.eventSource !== eventSource) return;
      this.markAlive();
      if (this.reconnectAttempt > 0) this.reconnected$.next();
      this.reconnectAttempt = 0;
    });
    eventSource.addEventListener("message", (event) => {
      this.markAlive();
      this.onMessage(event.data);
    });
    eventSource.addEventListener(HEARTBEAT_EVENT, () => this.markAlive());
    eventSource.addEventListener(SIGNED_OUT_EVENT, () =>
      this.drop(eventSource, { checkLogin: true }),
    );
    eventSource.addEventListener("error", () =>
      this.drop(eventSource, {
        checkLogin: eventSource.readyState === EVENT_SOURCE_CLOSED,
      }),
    );
  }

  private markAlive() {
    this.lastEventAt = Date.now();
    this.liveness$.next(true);
  }

  private checkLiveness() {
    if (
      this.lastEventAt !== null &&
      Date.now() - this.lastEventAt >= LIVENESS_TIMEOUT_MS
    )
      this.dropDeadConnection();
  }

  private dropDeadConnection() {
    if (!this.eventSource) return;
    console.warn("Screen event stream received nothing, not even a heartbeat");
    this.drop(this.eventSource, { checkLogin: false });
  }

  private drop(
    eventSource: EventSource,
    { checkLogin }: { checkLogin: boolean },
  ) {
    // an event of a connection that was already dropped
    if (this.eventSource !== eventSource) return;
    eventSource.close();
    this.eventSource = null;
    this.lastEventAt = null;
    this.liveness$.next(false);
    this.disconnected$.next();
    if (checkLogin) {
      this.reconnectIfLoggedIn();
      return;
    }
    this.reconnect();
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
        () => this.reconnect(),
        (error: unknown) => {
          // Status 0 = blocked login redirect; anything else is retried.
          if (error instanceof HttpErrorResponse && error.status === 0) {
            this.foutAfhandelingService.foutAfhandelen(error);
            return;
          }
          this.reconnect();
        },
      );
  }

  private reconnect() {
    const delay = reconnectDelay(this.reconnectAttempt++);
    console.warn(
      `Screen event stream closed, reconnecting in ${Math.round(delay)}ms`,
    );
    race(timer(delay), this.tabBecameVisible$)
      .pipe(take(1), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.connect());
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
