/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { DOCUMENT, DestroyRef, Injectable, inject } from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { TranslateService } from "@ngx-translate/core";
import { QueryClient } from "@tanstack/angular-query-experimental";
import {
  Observable,
  Subject,
  forkJoin,
  fromEvent,
  race,
  throwError,
  timer,
} from "rxjs";
import { catchError, filter, switchMap, take, timeout } from "rxjs/operators";
import { WebSocketSubject } from "rxjs/webSocket";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { LOAD_PER_VISIT } from "../../shared/http/zac-query-client";
import { GeneratedType } from "../../shared/utils/generated-types";
import { toI18nKey } from "../../shared/utils/i18n-key";
import { UtilService } from "../service/util.service";
import { isCausedByCurrentUser } from "./is-caused-by-current-user";
import { EventCallback } from "./model/event-callback";
import { EventSuspension } from "./model/event-suspension";
import { ScreenEvent } from "./model/screen-event";
import { ScreenEventId } from "./model/screen-event-id";
import {
  SubscriptionMessage,
  subscriptionMessage,
} from "./model/subscription-message";
import { WebsocketListener } from "./model/websocket-listener";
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
  private static DEFAULT_SUSPENSION_TIMEOUT = 5; // seconds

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

  private reconnectAttempt = 0;
  private closeCode: number | null = null;

  private connection$: WebSocketSubject<
    SocketMessage | SubscriptionMessage
  > | null = null;

  private readonly destroyRef = inject(DestroyRef);

  private listeners: Record<string, Record<string, EventCallback>> = {};

  private subscribedEvents: Record<string, ScreenEvent> = {};

  private suspended: Record<string, EventSuspension> = {};

  private readonly queryClient = inject(QueryClient);
  private readonly identityService = inject(IdentityService);
  private readonly foutAfhandelingService = inject(FoutAfhandelingService);
  private readonly webSocketFactory = inject(WEBSOCKET_FACTORY);
  private readonly document = inject(DOCUMENT);
  private readonly translate = inject(TranslateService);
  private readonly utilService = inject(UtilService);
  private readonly tabBecameVisible$ = fromEvent(
    this.document,
    "visibilitychange",
  ).pipe(filter(() => this.document.visibilityState === "visible"));

  constructor() {
    this.receive(this.URL);
    this.destroyRef.onDestroy(() => this.close());
  }

  private open(
    url: string,
  ): WebSocketSubject<SocketMessage | SubscriptionMessage> {
    if (!this.connection$) {
      this.closeCode = null;
      this.connection$ = this.webSocketFactory({
        url,
        openObserver: {
          next: () => {
            console.log("Websocket opened: " + url);
            if (this.reconnectAttempt > 0)
              void this.queryClient.invalidateQueries();
            this.reconnectAttempt = 0;
            this.resubscribeAll();
          },
        },
        closeObserver: {
          next: (closeEvent) => (this.closeCode = closeEvent.code),
        },
      });
    }
    return this.connection$;
  }

  private resubscribeAll() {
    Object.values(this.subscribedEvents).forEach((event) => {
      this.send(subscriptionMessage("CREATE", event));
    });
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

  private send(data: SubscriptionMessage) {
    if (this.connection$) {
      this.connection$.next(data);
    } else {
      console.error("Websocket is not open");
    }
  }

  private close() {
    if (this.connection$) {
      this.connection$.complete();
      console.warn("Websocket closed");
      this.connection$ = null;
    }
  }

  private onMessage = (message: SocketMessage) => {
    const event = new ScreenEvent(
      message.opcode,
      message.objectType,
      message.objectId,
      message.timestamp,
      message.actorUsername,
    );
    this.dispatch(event, event.key);
    this.dispatch(event, event.keyAnyOpcode);
    this.dispatch(event, event.keyAnyObjectType);
    this.dispatch(event, event.keyAnyOpcodeAndObjectType);
  };

  private dispatch(event: ScreenEvent, key: string) {
    const callbacks = this.getCallbacks(key);
    for (const listenerId in callbacks) {
      try {
        if (!this.isSuspended(listenerId)) {
          console.log("listener call: " + key);
          callbacks[listenerId](event);
        }
      } catch (error) {
        console.warn("Websocket callback error: ");
        console.error(error);
      }
    }
  }

  private onError = (error: unknown) => {
    console.error("Websocket error:");
    console.error(error);
  };

  public addListener(
    opcode: GeneratedType<"Opcode">,
    objectType: GeneratedType<"ScreenEventType">,
    objectId: string,
    callback: EventCallback,
  ) {
    const event = new ScreenEvent(
      opcode,
      objectType,
      new ScreenEventId(objectId),
    );
    const listener = this.addCallback(event, callback);
    this.send(subscriptionMessage("CREATE", event));
    console.log("listener added: " + listener.key);
    return listener;
  }

  public addListenerWithSnackbar(
    opcode: GeneratedType<"Opcode">,
    objectType: GeneratedType<"ScreenEventType">,
    objectId: string,
    callback: EventCallback,
  ) {
    return this.addListener(opcode, objectType, objectId, (event) => {
      // a screen refreshes on its own change as well, it just does not announce it as somebody else's
      if (isCausedByCurrentUser(event, this.currentUsername())) {
        callback(event);
        return;
      }

      forkJoin({
        msgPart1: this.translate.get(
          toI18nKey("msg.gewijzigd.objecttype." + event.objectType),
        ),
        msgPart2: this.translate.get(
          event.objectType.indexOf("_") < 0
            ? "msg.gewijzigd.2"
            : "msg.gewijzigd.2.details",
        ),
        msgPart3: this.translate.get(
          toI18nKey("msg.gewijzigd.operatie." + event.opcode),
        ),
        msgPart4: this.translate.get("msg.gewijzigd.4"),
      }).subscribe((result) => {
        callback(event);
        this.utilService.openSnackbar(
          result.msgPart1 + result.msgPart2 + result.msgPart3 + result.msgPart4,
        );
      });
    });
  }

  private currentUsername() {
    return this.queryClient.getQueryData(
      this.identityService.readLoggedInUser().queryKey,
    )?.username;
  }

  public suspendListener(
    listener?: WebsocketListener,
    timeout: number = WebsocketService.DEFAULT_SUSPENSION_TIMEOUT,
  ): void {
    if (!listener) return;

    const suspension: EventSuspension = this.suspended[listener.id];
    if (suspension) {
      suspension.increment();
    } else {
      this.suspended[listener.id] = new EventSuspension(timeout);
    }
    console.log("listener suspended: " + listener.key);
  }

  public doubleSuspendListener(listener: WebsocketListener) {
    this.suspendListener(listener);
    this.suspendListener(listener);
  }

  public removeListener(listener?: WebsocketListener) {
    if (!listener) return;

    this.removeCallback(listener);
    this.send(subscriptionMessage("DELETE", listener.event));
    console.log("listener removed: " + listener.key);
  }

  public removeListeners(listeners: WebsocketListener[]): void {
    listeners.forEach((listener) => {
      this.removeListener(listener);
    });
  }

  public longRunningOperation<T = void>(
    opcode: GeneratedType<"Opcode">,
    objectType: GeneratedType<"ScreenEventType">,
    objectId: string,
    operation: () => Observable<void>,
  ): Observable<T> {
    /**
     * In the unlikely scenario that the back end never responds with an event,
     * we want to eventually clean up the websocket connection to prevent memory leaks
     * The back end process can take quite a while, so we chose a timeout of one hour.
     */
    const ARBITRARY_ONE_HOUR_TIMEOUT_TO_PREVENT_MEMORY_LEAKS_IN_EDGE_CASES =
      60 * 60 * 1000;

    const subject = new Subject<T>();

    const subscription = this.addListener(opcode, objectType, objectId, (e) => {
      this.removeListener(subscription);
      const response = e.objectId.detail && JSON.parse(e.objectId.detail);
      subject.next(response);
      subject.complete();
    });

    return operation().pipe(
      switchMap(() => subject),
      timeout(ARBITRARY_ONE_HOUR_TIMEOUT_TO_PREVENT_MEMORY_LEAKS_IN_EDGE_CASES),
      catchError((e) => {
        this.removeListener(subscription);
        return throwError(() => e);
      }),
    );
  }

  private addCallback(event: ScreenEvent, callback: EventCallback) {
    const listener: WebsocketListener = new WebsocketListener(event, callback);
    const callbacks: Record<string, EventCallback> = this.getCallbacks(
      event.key,
    );

    callbacks[listener.id] = callback;
    this.subscribedEvents[event.key] = event;
    return listener;
  }

  private removeCallback(listener: WebsocketListener): void {
    const key = listener.event.key;
    const callbacks: Record<string, EventCallback> = this.getCallbacks(key);
    delete callbacks[listener.id];
    delete this.suspended[listener.id];
    if (Object.keys(callbacks).length === 0) {
      delete this.subscribedEvents[key];
    }
  }

  private getCallbacks(key: string): Record<string, EventCallback> {
    if (!this.listeners[key]) {
      this.listeners[key] = {};
    }
    return this.listeners[key];
  }

  private isSuspended(listenerId: string): boolean {
    const suspension: EventSuspension = this.suspended[listenerId];
    if (suspension) {
      const expired: boolean = suspension.isExpired();
      const done = suspension.isDone(); // Do not short circuit calling this method (here be side effects)
      if (done || expired) {
        delete this.suspended[listenerId];
      }
      return !expired;
    }
    return false;
  }
}
