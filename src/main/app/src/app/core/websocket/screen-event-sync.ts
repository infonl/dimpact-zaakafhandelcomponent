/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { DestroyRef, inject, Service } from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { Router } from "@angular/router";
import { TranslateService } from "@ngx-translate/core";
import { Query, QueryClient } from "@tanstack/angular-query-experimental";
import { forkJoin } from "rxjs";
import { InformatieObjectenService } from "../../informatie-objecten/informatie-objecten.service";
import { read, ReadTarget, search } from "../../shared/http/invalidation";
import { SCREEN_EVENT_MAP } from "../../shared/http/screen-event-map";
import { GeneratedType } from "../../shared/utils/generated-types";
import { toI18nKey } from "../../shared/utils/i18n-key";
import { UtilService } from "../service/util.service";
import { WebsocketService } from "./websocket.service";

/** Events about the same entity within this time give one toast, e.g. ZAAK + ZAAK_ROLLEN + ZAAK_TAKEN. */
export const NOTICE_WINDOW_MS = 2000;

const DOCUMENT_NOTICE_SECONDS = 7;

/**
 * Applies `SCREEN_EVENT_MAP` to every screen event, and shows the change toast for changes by others.
 * After a lost connection it reads every cached read again, because the events of that gap are lost.
 */
@Service()
export class ScreenEventSync {
  private readonly queryClient = inject(QueryClient);
  private readonly translate = inject(TranslateService);
  private readonly utilService = inject(UtilService);
  private readonly informatieObjectenService = inject(
    InformatieObjectenService,
  );
  private readonly router = inject(Router);
  private readonly lastNotice = new Map<string, number>();
  private readonly announcedDocuments = new Set<string>();

  constructor() {
    const websocketService = inject(WebsocketService);
    const destroyRef = inject(DestroyRef);
    websocketService.messages$
      .pipe(takeUntilDestroyed(destroyRef))
      .subscribe((event) => void this.apply(event));
    // the server denies a connection without a logged-in user, so the login check before the next one asks the server
    websocketService.disconnected$
      .pipe(takeUntilDestroyed(destroyRef))
      .subscribe(
        () =>
          void this.queryClient.invalidateQueries({
            queryKey: read("/rest/identity/loggedInUser"),
            refetchType: "none",
          }),
      );
    websocketService.reconnected$
      .pipe(takeUntilDestroyed(destroyRef))
      .subscribe(() => void this.queryClient.invalidateQueries());
  }

  async apply(event: GeneratedType<"ScreenEvent">) {
    // an event type of a newer ZAC, sent to a tab that was opened before the deploy
    const rules: Partial<typeof SCREEN_EVENT_MAP> = SCREEN_EVENT_MAP;
    const rule = rules[event.objectType];
    if (!rule || rule.none) return;
    const context = {
      id: event.objectId.resource,
      detail: event.objectId.detail ?? null,
    };
    const markStale = rule.markStale?.(context) ?? [];
    const refresh = rule.refresh?.(context) ?? [];
    const before = this.dataOnScreen(refresh);
    const zaakinformatieobjectUuid = addedDocument(event);
    const isDocumentListOnScreen =
      !!zaakinformatieobjectUuid &&
      this.dataOnScreen(documentListOf(context.id)).size > 0;
    markStale.forEach(
      (queryKey) =>
        void this.queryClient.invalidateQueries({
          queryKey,
          refetchType: "none",
        }),
    );
    await Promise.all(
      refresh.map((queryKey) =>
        this.queryClient.invalidateQueries(
          { queryKey },
          // a burst of events about one zaak shares one refetch instead of aborting the previous one
          { cancelRefetch: false },
        ),
      ),
    );
    if (zaakinformatieobjectUuid) {
      // an earlier event about the document may already have put it in the list on screen
      if (isDocumentListOnScreen)
        this.announceAddedDocument(zaakinformatieobjectUuid);
      return;
    }
    if (rule.notice && !event.byYou && this.hasChanged(before)) {
      this.announce(event);
    }
  }

  private dataOnScreen(targets: readonly ReadTarget[]) {
    return new Map<Query, unknown>(
      targets
        .flatMap((queryKey) =>
          this.queryClient.getQueryCache().findAll({ queryKey }),
        )
        .filter((query) => query.getObserversCount() > 0)
        .map((query) => [query, query.state.data]),
    );
  }

  // Structural sharing keeps the data of an unchanged refetch identical, so the echo of a change is silent.
  private hasChanged(before: Map<Query, unknown>) {
    return [...before].some(
      ([query, data]) =>
        query.state.status === "error" || query.state.data !== data,
    );
  }

  private announce(event: GeneratedType<"ScreenEvent">) {
    const notice = event.objectId.resource;
    const now = Date.now();
    const last = this.lastNotice.get(notice);
    if (last !== undefined && now - last < NOTICE_WINDOW_MS) return;
    this.lastNotice.forEach((at, key) => {
      if (now - at >= NOTICE_WINDOW_MS) this.lastNotice.delete(key);
    });
    this.lastNotice.set(notice, now);
    this.announceChange(event);
  }

  private announceChange(event: GeneratedType<"ScreenEvent">) {
    forkJoin({
      objectType: this.translate.get(
        toI18nKey("msg.gewijzigd.objecttype." + event.objectType),
      ),
      verb: this.translate.get(
        !event.objectType.includes("_")
          ? "msg.gewijzigd.2"
          : "msg.gewijzigd.2.details",
      ),
      operation: this.translate.get(
        toI18nKey("msg.gewijzigd.operatie." + event.opcode),
      ),
      end: this.translate.get("msg.gewijzigd.4"),
    }).subscribe(
      ({
        objectType,
        verb,
        operation,
        end,
      }: Record<"objectType" | "verb" | "operation" | "end", string>) =>
        this.utilService.openSnackbar(objectType + verb + operation + end),
    );
  }

  private announceAddedDocument(zaakinformatieobjectUuid: string) {
    if (this.announcedDocuments.has(zaakinformatieobjectUuid)) return;
    this.announcedDocuments.add(zaakinformatieobjectUuid);
    void this.queryClient
      .query(
        this.informatieObjectenService.readEnkelvoudigInformatieobjectByZaakInformatieobjectUUID(
          zaakinformatieobjectUuid,
        ),
      )
      .then((document) =>
        this.utilService
          .openSnackbarAction(
            "msg.document.toegevoegd.aan.zaak",
            "actie.document.bekijken",
            { document: document.titel },
            DOCUMENT_NOTICE_SECONDS,
          )
          .subscribe(
            () =>
              void this.router.navigate([
                "/informatie-objecten",
                document.uuid,
              ]),
          ),
      )
      // a removed document also arrives as an update with the removed link as detail
      .catch(() => this.announcedDocuments.delete(zaakinformatieobjectUuid));
  }
}

const documentListOf = (zaakUuid: string) => [
  search("/rest/informatieobjecten/informatieobjectenList", {
    zaakUUID: zaakUuid,
  }),
];

/** The link of the document to the zaak, which the server sends as the detail when a document is added. */
const addedDocument = (event: GeneratedType<"ScreenEvent">) =>
  event.objectType === "ZAAK_INFORMATIEOBJECTEN"
    ? event.objectId.detail
    : undefined;
