/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Location } from "@angular/common";
import { inject, Injectable } from "@angular/core";
import { Router } from "@angular/router";
import { mutationOptions } from "@tanstack/angular-query-experimental";
import { UtilService } from "../core/service/util.service";
import { ZacQueryClient } from "../shared/http/zac-query-client";
import {
  findOrigin,
  navigateToBreadcrumb,
} from "../shared/navigation/navigation-origin";
import { GeneratedType } from "../shared/utils/generated-types";

@Injectable({
  providedIn: "root",
})
export class TakenService {
  private readonly zacQueryClient = inject(ZacQueryClient);
  private readonly utilService = inject(UtilService);
  private readonly router = inject(Router);
  private readonly location = inject(Location);

  readTaak(taskId: string) {
    return {
      ...this.zacQueryClient.GET("/rest/taken/{taskId}", {
        path: { taskId },
      }),
      meta: { reportFailedRefetch: true },
    };
  }

  listTakenVoorZaak(zaakUUID: string) {
    return this.zacQueryClient.GET("/rest/taken/zaak/{zaakUUID}", {
      path: { zaakUUID },
    });
  }

  listHistorieVoorTaak(taskId: string) {
    return {
      ...this.zacQueryClient.GET("/rest/taken/{taskId}/historie", {
        path: { taskId },
      }),
      meta: { reportFailedRefetch: true },
    };
  }

  toekennen() {
    return this.zacQueryClient.PATCH("/rest/taken/toekennen");
  }

  toekennenAanIngelogdeMedewerker() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PATCH("/rest/taken/toekennen/mij"),
      { onSuccess: (taak) => this.reportToegekend(taak) },
    );
  }

  toekennenAanIngelogdeMedewerkerVanuitLijst() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PATCH("/rest/taken/lijst/toekennen/mij"),
      { onSuccess: (taak) => this.reportToegekend(taak) },
    );
  }

  private reportToegekend({ behandelaar }: GeneratedType<"RestTask">) {
    this.utilService.openSnackbar("msg.taak.toegekend", {
      behandelaar: behandelaar?.naam,
    });
  }

  updateTaakdata() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PUT("/rest/taken/taakdata"),
      {
        onSuccess: () => {
          this.utilService.openSnackbar("msg.taak.opgeslagen");
        },
        onSettled: (_taak, error) => {
          if (!error) void this.leaveTaak();
        },
      },
    );
  }

  complete() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PATCH("/rest/taken/complete"),
      {
        onSuccess: () => {
          this.utilService.openSnackbar("msg.taak.afgerond");
        },
        onSettled: (_taak, error) => {
          if (!error) void this.leaveTaak();
        },
      },
    );
  }

  private leaveTaak() {
    if (this.router.parseUrl(this.router.url).queryParams["bron"] === "email")
      return;

    // A crumb without a history key is the parent route of a taak opened directly or from search, not a visited page
    const origin = findOrigin(this.location);
    return origin?.key
      ? navigateToBreadcrumb(origin, this.router)
      : this.router.navigateByUrl("/");
  }

  verdelenVanuitLijst() {
    return this.zacQueryClient.PUT("/rest/taken/lijst/verdelen");
  }

  vrijgevenVanuitLijst() {
    return this.zacQueryClient.PUT("/rest/taken/lijst/vrijgeven");
  }
}
