/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { DOCUMENT, DestroyRef, Injectable, inject } from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { QueryClient } from "@tanstack/angular-query-experimental";
import { Subject, fromEvent, race, timer } from "rxjs";
import { filter, take } from "rxjs/operators";
import { WebSocketSubject } from "rxjs/webSocket";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { LOAD_PER_VISIT } from "../../shared/http/zac-query-client";
import { GeneratedType } from "../../shared/utils/generated-types";
import { reconnectDelay } from "./reconnect-delay";
import { TAB_ID } from "./tab-id";
import { WEBSOCKET_FACTORY } from "./websocket-factory";

/** Sent by `WebSocketServerEndPoint` when the handshake carries no logged-in user. */
const POLICY_VIOLATION_CLOSE_CODE = 1008;

type SocketMessage = GeneratedType<"ScreenEvent">;

@Injectable({
  providedIn: "root",
})
export class WebsocketService {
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
    encodeURIComponent(inject(TAB_ID));

  /** Every screen event as it arrives; `ScreenEventSync` and `BatchProcessService` read it. */
  readonly messages$ = new Subject<GeneratedType<"ScreenEvent">>();

  /** A connection opened again after it was lost; the events sent in between are lost too. */
  readonly reconnected$ = new Subject<void>();

  private reconnectAttempt = 0;
  private closeCode: number | null = null;

  private connection$: WebSocketSubject<SocketMessage> | null = null;

  private readonly destroyRef = inject(DestroyRef);

  private readonly queryClient = inject(QueryClient);
  private readonly identityService = inject(IdentityService);
  private readonly foutAfhandelingService = inject(FoutAfhandelingService);
  private readonly webSocketFactory = inject(WEBSOCKET_FACTORY);
  private readonly document = inject(DOCUMENT);
  private readonly tabBecameVisible$ = fromEvent(
    this.document,
    "visibilitychange",
  ).pipe(filter(() => this.document.visibilityState === "visible"));

  constructor() {
    this.receive(this.URL);
    this.destroyRef.onDestroy(() => this.close());
  }

  private open(url: string): WebSocketSubject<SocketMessage> {
    if (!this.connection$) {
      this.closeCode = null;
      this.connection$ = this.webSocketFactory({
        url,
        openObserver: {
          next: () => {
            console.log("Websocket opened: " + url);
            if (this.reconnectAttempt > 0) this.reconnected$.next();
            this.reconnectAttempt = 0;
          },
        },
        closeObserver: {
          next: (closeEvent) => (this.closeCode = closeEvent.code),
        },
      });
    }
    return this.connection$;
  }

  private receive(url: string) {
    this.open(url)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (message) => this.onMessage(message as SocketMessage),
        error: (error) => {
          this.onError(error);
          this.onClose(url);
        },
        complete: () => this.onClose(url),
      });
  }

  private onClose(url: string) {
    this.connection$ = null;
    if (this.closeCode === POLICY_VIOLATION_CLOSE_CODE) {
      this.reconnectIfLoggedIn(url);
      return;
    }
    this.reconnect(url);
  }

  // A websocket cannot follow the login redirect; a REST call can.
  private reconnectIfLoggedIn(url: string) {
    const { queryKey, queryFn } = this.identityService.readLoggedInUser();
    this.queryClient
      .query({
        // a key of its own, so this check neither reads nor rewrites the cached user
        queryKey: [...queryKey, "websocket-reconnect"],
        queryFn,
        ...LOAD_PER_VISIT,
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

  private onMessage = (message: SocketMessage) => {
    this.messages$.next(message);
  };

  private onError = (error: unknown) => {
    console.error("Websocket error:");
    console.error(error);
  };
}
