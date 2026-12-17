/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject } from "@angular/core";
import { CanMatchFn, Router } from "@angular/router";
import { QueryClient } from "@tanstack/angular-query-experimental";
import { ConfiguratieService } from "../../configuratie/configuratie.service";

export const bpmnModelerEnabledGuard: CanMatchFn = async () => {
  const queryClient = inject(QueryClient);
  const configuratieService = inject(ConfiguratieService);
  const router = inject(Router);
  const enabled = await queryClient.query(
    configuratieService.readBpmnModelerEnabled(),
  );
  return enabled === true || router.createUrlTree(["/admin"]);
};
