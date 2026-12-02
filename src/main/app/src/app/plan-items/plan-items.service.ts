/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Injectable } from "@angular/core";
import { UtilService } from "../core/service/util.service";
import { ZacQueryClient } from "../shared/http/zac-query-client";
import { GeneratedType } from "../shared/utils/generated-types";

const userEventListenerUitgevoerdMessages: Record<
  GeneratedType<"UserEventListenerActie">,
  string
> = {
  INTAKE_AFRONDEN: "msg.planitem.uitgevoerd.intake-afronden",
  ZAAK_AFHANDELEN: "msg.planitem.uitgevoerd.zaak-afhandelen",
  BRONDATUM_ZETTEN: "msg.zaak.brondatum.gezet",
};

@Injectable({
  providedIn: "root",
})
export class PlanItemsService {
  private readonly zacQueryClient = inject(ZacQueryClient);
  private readonly utilService = inject(UtilService);

  readHumanTaskPlanItem(planItemId: string) {
    return this.zacQueryClient.GET("/rest/planitems/humanTaskPlanItem/{id}", {
      path: { id: planItemId },
    });
  }

  listHumanTaskPlanItemsQuery(zaakUuid: string) {
    return this.zacQueryClient.GET(
      "/rest/planitems/zaak/{uuid}/humanTaskPlanItems",
      {
        path: { uuid: zaakUuid },
      },
    );
  }

  listUserEventListenerPlanItemsQuery(zaakUuid: string) {
    return this.zacQueryClient.GET(
      "/rest/planitems/zaak/{uuid}/userEventListenerPlanItems",
      {
        path: { uuid: zaakUuid },
      },
    );
  }

  doHumanTaskPlanItem() {
    return this.zacQueryClient.POST("/rest/planitems/doHumanTaskPlanItem");
  }

  doUserEventListenerPlanItem() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST("/rest/planitems/doUserEventListenerPlanItem"),
      {
        onSuccess: (_response, { actie }) =>
          this.utilService.openSnackbar(
            userEventListenerUitgevoerdMessages[actie],
          ),
      },
    );
  }
}
