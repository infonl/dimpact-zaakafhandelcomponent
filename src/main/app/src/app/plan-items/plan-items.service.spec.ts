/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { sleep } from "../../../setupJest";
import {
  fromPartial,
  injectTestMutation,
  runMutationOnSuccess,
} from "../../test-helpers";
import { UtilService } from "../core/service/util.service";
import { FoutAfhandelingService } from "../fout-afhandeling/fout-afhandeling.service";
import { PostBody } from "../shared/http/http-client";
import { PlanItemsService } from "./plan-items.service";

describe("PlanItemServiceService", () => {
  let service: PlanItemsService;
  let httpTestingController: HttpTestingController;
  let utilService: UtilService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        { provide: FoutAfhandelingService, useValue: {} },
      ],
    });

    service = TestBed.inject(PlanItemsService);
    httpTestingController = TestBed.inject(HttpTestingController);
    utilService = TestBed.inject(UtilService);
    jest.spyOn(utilService, "openSnackbar").mockImplementation(() => {});
  });

  it("should be created", () => {
    expect(service).toBeTruthy();
  });

  describe("doUserEventListenerPlanItem", () => {
    it("posts the user event listener plan item", async () => {
      const userEventListenerData = fromPartial<
        PostBody<"/rest/planitems/doUserEventListenerPlanItem">
      >({
        actie: "INTAKE_AFRONDEN",
        planItemInstanceId: "fakePlanItemId",
        zaakUuid: "fakeZaakUuid",
      });

      injectTestMutation(service.doUserEventListenerPlanItem()).mutate(
        userEventListenerData,
      );
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/planitems/doUserEventListenerPlanItem",
      );
      expect(request.request.method).toBe("POST");
      expect(request.request.body).toEqual(userEventListenerData);
      request.flush(null);
    });

    it.each([
      ["INTAKE_AFRONDEN", "msg.planitem.uitgevoerd.intake-afronden"],
      ["ZAAK_AFHANDELEN", "msg.planitem.uitgevoerd.zaak-afhandelen"],
      ["BRONDATUM_ZETTEN", "msg.zaak.brondatum.gezet"],
    ] as const)("confirms %s with %s", async (actie, message) => {
      await runMutationOnSuccess(
        service.doUserEventListenerPlanItem(),
        fromPartial({ actie }),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(message);
    });
  });
});
