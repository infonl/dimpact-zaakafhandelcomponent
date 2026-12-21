/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Service } from "@angular/core";
import { ZacQueryClient } from "../shared/http/zac-query-client";

@Service()
export class SignaleringenSettingsBeheerService {
  private readonly zacQueryClient = inject(ZacQueryClient);

  list(groupId: string) {
    return this.zacQueryClient.GET(
      "/rest/signaleringen/group/{groupId}/instellingen",
      { path: { groupId } },
    );
  }

  put(groupId: string) {
    return this.zacQueryClient.PUT(
      "/rest/signaleringen/group/{groupId}/instellingen",
      { path: { groupId } },
    );
  }
}
