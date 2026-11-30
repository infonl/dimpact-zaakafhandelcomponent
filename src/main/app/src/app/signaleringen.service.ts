/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Injectable, signal } from "@angular/core";
import { type DateInput, now } from "./date-time";
import { PutBody } from "./shared/http/http-client";
import { ZacQueryClient } from "./shared/http/zac-query-client";
import { SessionStorageUtil } from "./shared/storage/session-storage.util";
import { GeneratedType } from "./shared/utils/generated-types";

const DASHBOARD_OPENED = "dashboardOpened";

@Injectable({
  providedIn: "root",
})
export class SignaleringenService {
  private readonly zacQueryClient = inject(ZacQueryClient);
  // TODO instead of session storage use userpreferences in a db
  private readonly dashboardOpened = signal<DateInput | null>(
    SessionStorageUtil.getItem(DASHBOARD_OPENED),
  );
  readonly dashboardLastOpened = this.dashboardOpened.asReadonly();

  readLatestSignalering() {
    return this.zacQueryClient.GET("/rest/signaleringen/latest");
  }

  markDashboardOpened() {
    const openedAt = now();
    SessionStorageUtil.setItem(DASHBOARD_OPENED, openedAt);
    this.dashboardOpened.set(openedAt);
  }

  listDashboardSignaleringTypen() {
    return this.zacQueryClient.GET("/rest/signaleringen/typen/dashboard");
  }

  listZakenSignalering(
    type: GeneratedType<"Type">,
    body: PutBody<"/rest/signaleringen/zaken/{type}">,
  ) {
    return this.zacQueryClient.PUT_QUERY(
      "/rest/signaleringen/zaken/{type}",
      body,
      { path: { type } },
    );
  }

  listTakenSignalering(
    signaleringType: GeneratedType<"RestSignaleringInstellingen">["type"],
  ) {
    return this.zacQueryClient.GET("/rest/signaleringen/taken/{type}", {
      path: { type: signaleringType },
    });
  }

  listInformatieobjectenSignalering(
    signaleringType: GeneratedType<"RestSignaleringInstellingen">["type"],
  ) {
    return this.zacQueryClient.GET(
      "/rest/signaleringen/informatieobjecten/{type}",
      { path: { type: signaleringType } },
    );
  }
}
