/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { DOCUMENT, DestroyRef, Injectable, inject } from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { QueryClient } from "@tanstack/angular-query-experimental";
import {
  EMPTY,
  Subject,
  Subscription,
  fromEvent,
  merge,
  race,
  timer,
} from "rxjs";
import { filter, switchMap, take } from "rxjs/operators";
import { WebSocketSubject } from "rxjs/webSocket";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { reconnectDelay } from "./reconnect-delay";
import { TAB_ID } from "./tab-id";
import { WEBSOCKET_FACTORY } from "./websocket-factory";

/** Sent by `WebSocketServerEndPoint` when the handshake carries no logged-in user. */
const POLICY_VIOLATION_CLOSE_CODE = 1008;

/** Sent by `WebSocketHeartbeatScheduler` every 30 seconds; it is no screen event. */
type Heartbeat = { heartbeat: true };

/** Two heartbeats missed, plus time for a slow network. */
export const LIVENESS_TIMEOUT_MS = 75_000;

type SocketMessage = GeneratedType<"ScreenEvent"> | Heartbeat;

const isHeartbeat = (message: SocketMessage): message is Heartbeat =>
  "heartbeat" in message && message.heartbeat === true;

@Injectable({
  providedIn: "root",
})
export class WebsocketService {
  private readonly tabId = inject(TAB_ID);
  private readonly destroyRef = inject(DestroyRef);
  private readonly queryClient = inject(QueryClient);
  private readonly identityService = inject(IdentityService);
  private readonly foutAfhandelingService = inject(FoutAfhandelingService);
  private readonly webSocketFactory = inject(WEBSOCKET_FACTORY);
  private readonly document = inject(DOCUMENT);

  private readonly PROTOCOL: string = window.location.protocol.replace(
    /^http/,
    "ws",
  );

  private readonly HOST: string = window.location.host.replace(
    "localhost:4200",
    "localhost:8080",
  );

  private readonly URL: string =
    this.PROTOCOL +
    "//" +
    this.HOST +
    "/websocket?clientId=" +
    encodeURIComponent(this.tabId);

  /** Every screen event as it arrives; `ScreenEventSync` and `BatchProcessService` read it. */
  readonly messages$ = new Subject<GeneratedType<"ScreenEvent">>();

  /** A connection that closed; the events sent until the next one opens are lost. */
  readonly disconnected$ = new Subject<void>();

  /** A connection opened again after it was lost; the events sent in between are lost too. */
  readonly reconnected$ = new Subject<void>();

  private reconnectAttempt = 0;
  private closeCode: number | null = null;

  private connection$: WebSocketSubject<SocketMessage> | null = null;
  private subscription: Subscription | null = null;
  private lastFrameAt: number | null = null;
  private readonly liveness$ = new Subject<boolean>();

  private readonly tabBecameVisible$ = fromEvent(
    this.document,
    "visibilitychange",
  ).pipe(filter(() => this.document.visibilityState === "visible"));

  constructor() {
    this.receive(this.URL);
    this.liveness$
      .pipe(
        switchMap((alive) => (alive ? timer(LIVENESS_TIMEOUT_MS) : EMPTY)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => this.dropDeadConnection());
    // a background tab runs its timers late, and a network change can leave a connection dead without a close
    merge(this.tabBecameVisible$, fromEvent(window, "online"))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.checkLiveness());
    this.destroyRef.onDestroy(() => this.close());
  }

  private open(url: string): WebSocketSubject<SocketMessage> {
    if (!this.connection$) {
      this.closeCode = null;
      const connection: WebSocketSubject<SocketMessage> = this.webSocketFactory(
        {
          url,
          openObserver: {
            next: () => {
              console.log("Websocket opened: " + url);
              this.markAlive();
              if (this.reconnectAttempt > 0) this.reconnected$.next();
              this.reconnectAttempt = 0;
            },
          },
          closeObserver: {
            next: (closeEvent) => {
              // a dropped connection closes after the next one was opened
              if (this.connection$ === connection)
                this.closeCode = closeEvent.code;
            },
          },
        },
      );
      this.connection$ = connection;
    }
    return this.connection$;
  }

  private receive(url: string) {
    this.subscription = this.open(url)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (message) => {
          this.markAlive();
          if (!isHeartbeat(message)) this.onMessage(message);
        },
        error: (error) => {
          this.onError(error);
          this.onClose(url);
        },
        complete: () => this.onClose(url),
      });
  }

  private markAlive() {
    this.lastFrameAt = Date.now();
    this.liveness$.next(true);
  }

  private checkLiveness() {
    if (
      this.lastFrameAt !== null &&
      Date.now() - this.lastFrameAt >= LIVENESS_TIMEOUT_MS
    )
      this.dropDeadConnection();
  }

  private dropDeadConnection() {
    if (!this.connection$) return;
    console.warn("Websocket received nothing, not even a heartbeat");
    this.subscription?.unsubscribe();
    this.closeCode = null;
    this.onClose(this.URL);
  }

  private onClose(url: string) {
    this.connection$ = null;
    this.subscription = null;
    this.lastFrameAt = null;
    this.liveness$.next(false);
    this.disconnected$.next();
    if (this.closeCode === POLICY_VIOLATION_CLOSE_CODE) {
      this.reconnectIfLoggedIn(url);
      return;
    }
    this.reconnect(url);
  }

  // A websocket cannot follow the login redirect; a REST call can.
  private reconnectIfLoggedIn(url: string) {
    this.queryClient
      .query({
        ...this.identityService.readLoggedInUser(),
        // a retry would delay telling the user about a blocked login redirect
        retry: false,
        meta: { reportErrors: false },
      })
      .then(
        () => this.reconnect(url),
        (error: unknown) => {
          // Status 0 = blocked login redirect; anything else is retried.
          if (error instanceof HttpErrorResponse && error.status === 0) {
            this.foutAfhandelingService.foutAfhandelen(error);
            return;
          }
          this.reconnect(url);
        },
      );
  }

  private reconnect(url: string) {
    const delay = reconnectDelay(this.reconnectAttempt++);
    console.warn(
      `Websocket connection closed, reconnecting in ${Math.round(delay)}ms`,
    );
    race(timer(delay), this.tabBecameVisible$)
      .pipe(take(1), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.receive(url));
  }

  private close() {
    if (this.connection$) {
      this.connection$.complete();
      console.warn("Websocket closed");
      this.connection$ = null;
    }
  }

  private onMessage = (message: GeneratedType<"ScreenEvent">) => {
    this.messages$.next(message);
  };

  private onError = (error: unknown) => {
    console.error("Websocket error:");
    console.error(error);
  };
}
