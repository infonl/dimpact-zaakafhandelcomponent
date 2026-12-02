/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideHttpClient, withXhr } from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { provideRouter, Router } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import {
  type MutationFunctionContext,
  provideQueryClient,
} from "@tanstack/angular-query-experimental";
import { sleep, testQueryClient } from "../../../setupJest";
import {
  fromPartial,
  injectTestMutation,
  runMutationOnSuccess,
} from "../../test-helpers";
import { UtilService } from "../core/service/util.service";
import { MailtemplateBeheerService } from "./mailtemplate-beheer.service";

describe(MailtemplateBeheerService.name, () => {
  let service: MailtemplateBeheerService;
  let utilService: UtilService;
  let router: Router;
  let httpTestingController: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
        provideRouter([]),
      ],
    });

    service = TestBed.inject(MailtemplateBeheerService);
    utilService = TestBed.inject(UtilService);
    httpTestingController = TestBed.inject(HttpTestingController);
    jest.spyOn(utilService, "openSnackbar").mockImplementation(() => {});
    router = TestBed.inject(Router);
    jest.spyOn(router, "navigate").mockResolvedValue(true);
  });

  describe("saveMailtemplate", () => {
    it("posts a template that has no id yet", async () => {
      injectTestMutation(service.saveMailtemplate(null)).mutate(
        fromPartial({}),
      );
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/beheer/mailtemplates",
      );
      expect(request.request.method).toBe("POST");
      request.flush(null);
    });

    it("puts a template that already has an id", async () => {
      injectTestMutation(service.saveMailtemplate(1)).mutate(fromPartial({}));
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/beheer/mailtemplates/1",
      );
      expect(request.request.method).toBe("PUT");
      request.flush(null);
    });

    it("confirms the save to the user", async () => {
      await runMutationOnSuccess(service.saveMailtemplate(1));

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.mailtemplate.opgeslagen",
      );
    });

    it("returns to the overview once the template is saved", async () => {
      await runMutationOnSuccess(service.saveMailtemplate(1));

      expect(router.navigate).toHaveBeenCalledWith(["/admin/mailtemplates"]);
    });

    it("invalidates the template it updated", async () => {
      const invalidateQueries = jest
        .spyOn(testQueryClient, "invalidateQueries")
        .mockResolvedValue(undefined);

      await runMutationOnSuccess(service.saveMailtemplate(1));

      expect(invalidateQueries).toHaveBeenCalledWith({
        queryKey: service.readMailtemplateQuery(1).queryKey,
      });
    });

    it.each([
      ["created", null],
      ["updated", 1],
    ])(
      "invalidates the mailtemplate lists after a template is %s",
      async (_, id) => {
        const invalidateQueries = jest
          .spyOn(testQueryClient, "invalidateQueries")
          .mockResolvedValue(undefined);

        await runMutationOnSuccess(service.saveMailtemplate(id));

        expect(invalidateQueries).toHaveBeenCalledWith({
          queryKey: service.listMailtemplates().queryKey,
        });
        expect(invalidateQueries).toHaveBeenCalledWith({
          queryKey: service.listKoppelbareMailtemplates().queryKey,
        });
      },
    );

    it("does not invalidate a single template for a template it created", async () => {
      const invalidateQueries = jest
        .spyOn(testQueryClient, "invalidateQueries")
        .mockResolvedValue(undefined);

      await runMutationOnSuccess(service.saveMailtemplate(null));

      expect(invalidateQueries).not.toHaveBeenCalledWith({
        queryKey: expect.arrayContaining(["/rest/beheer/mailtemplates/{id}"]),
      });
    });
  });

  describe("deleteMailtemplate", () => {
    it("addresses the mailtemplate by its id", async () => {
      const request = service.deleteMailtemplate().mutationFn!(
        1,
        fromPartial<MutationFunctionContext>({}),
      );
      httpTestingController
        .expectOne("/rest/beheer/mailtemplates/1")
        .flush(null);

      await request;
    });

    it("confirms the deletion to the user", async () => {
      await runMutationOnSuccess(service.deleteMailtemplate(), 1);

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.mailtemplate.verwijderen.uitgevoerd",
      );
    });

    it("invalidates the mailtemplate lists", async () => {
      const invalidateQueries = jest
        .spyOn(testQueryClient, "invalidateQueries")
        .mockResolvedValue(undefined);

      await runMutationOnSuccess(service.deleteMailtemplate(), 1);

      expect(invalidateQueries).toHaveBeenCalledWith({
        queryKey: service.listMailtemplates().queryKey,
      });
      expect(invalidateQueries).toHaveBeenCalledWith({
        queryKey: service.listKoppelbareMailtemplates().queryKey,
      });
    });
  });
});
