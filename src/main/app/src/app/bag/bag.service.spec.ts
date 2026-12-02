/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { TranslateService } from "@ngx-translate/core";
import { sleep, testQueryClient } from "../../../setupJest";
import {
  fromPartial,
  injectTestMutation,
  runMutationOnSuccess,
} from "../../test-helpers";
import { UtilService } from "../core/service/util.service";
import { FoutAfhandelingService } from "../fout-afhandeling/fout-afhandeling.service";
import { GeneratedType } from "../shared/utils/generated-types";
import { BAGService } from "./bag.service";

describe(BAGService.name, () => {
  let service: BAGService;
  let httpTestingController: HttpTestingController;
  let utilService: UtilService;

  const flushDelete = async () => {
    await new Promise(requestAnimationFrame);
    httpTestingController.expectOne("/rest/bag").flush(null);
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        { provide: FoutAfhandelingService, useValue: {} },
        { provide: TranslateService, useValue: {} },
      ],
    });

    service = TestBed.inject(BAGService);
    httpTestingController = TestBed.inject(HttpTestingController);
    utilService = TestBed.inject(UtilService);
    jest.spyOn(utilService, "openSnackbar").mockImplementation();
  });

  describe("create", () => {
    const zaakobject = fromPartial<GeneratedType<"RestBagObject">>({
      omschrijving: "fakeOmschrijving",
    });

    it("posts the bag object to couple to the zaak", async () => {
      injectTestMutation(service.create()).mutate({
        zaakUuid: "fakeZaakUuid",
        zaakobject,
      });
      await sleep();

      const request = httpTestingController.expectOne("/rest/bag");
      expect(request.request.method).toBe("POST");
      expect(request.request.body).toEqual({
        zaakUuid: "fakeZaakUuid",
        zaakobject,
      });
      request.flush(null);
    });

    it("confirms the coupling", async () => {
      await runMutationOnSuccess(service.create(), {
        zaakUuid: "fakeZaakUuid",
        zaakobject,
      });

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.bag-object.gekoppeld",
      );
    });
  });

  describe("delete", () => {
    it("names the bag object it unlinked", async () => {
      await runMutationOnSuccess(
        service.delete(),
        fromPartial({
          bagObject: fromPartial<GeneratedType<"RestBagObject">>({
            omschrijving: "fakeOmschrijving",
          }),
        }),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.bag-object.ontkoppelen.uitgevoerd",
        { omschrijving: "fakeOmschrijving" },
      );
    });

    it("invalidates no historie when the request carries no zaak uuid, which the endpoint types allow", async () => {
      const historie = [
        "/rest/zaken/zaak/{uuid}/historie",
        { path: { uuid: "fakeZaakUuid" } },
      ];
      testQueryClient.setQueryData(historie, []);

      const deleted = injectTestMutation(service.delete()).mutateAsync({
        uuid: "fakeBagObjectGegevensUuid",
        redenWijzigen: "fakeReden",
      });
      await flushDelete();
      await deleted;

      expect(testQueryClient.getQueryState(historie)?.isInvalidated).toBe(
        false,
      );
    });
  });
});
