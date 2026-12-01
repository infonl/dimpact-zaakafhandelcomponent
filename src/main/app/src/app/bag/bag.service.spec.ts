/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { TranslateService } from "@ngx-translate/core";
import { sleep, testQueryClient } from "../../../setupJest";
import { fromPartial, injectTestMutation } from "../../test-helpers";
import { FoutAfhandelingService } from "../fout-afhandeling/fout-afhandeling.service";
import { GeneratedType } from "../shared/utils/generated-types";
import { BAGService } from "./bag.service";

describe(BAGService.name, () => {
  let service: BAGService;
  let httpTestingController: HttpTestingController;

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
  });

  describe("delete", () => {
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
