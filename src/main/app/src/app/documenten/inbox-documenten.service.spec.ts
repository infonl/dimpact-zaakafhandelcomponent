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
import { provideTranslateService } from "@ngx-translate/core";
import {
  type MutationFunctionContext,
  provideQueryClient,
} from "@tanstack/angular-query-experimental";
import { testQueryClient } from "../../../setupJest";
import { fromPartial, runMutationOnSuccess } from "../../test-helpers";
import { UtilService } from "../core/service/util.service";
import { PutBody } from "../shared/http/http-client";
import { GeneratedType } from "../shared/utils/generated-types";
import { InboxDocumentenService } from "./inbox-documenten.service";

describe(InboxDocumentenService.name, () => {
  let service: InboxDocumentenService;
  let utilService: UtilService;
  let httpTestingController: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
      ],
    });

    service = TestBed.inject(InboxDocumentenService);
    utilService = TestBed.inject(UtilService);
    httpTestingController = TestBed.inject(HttpTestingController);
    jest.spyOn(utilService, "openSnackbar").mockImplementation(() => {});
  });

  describe("delete", () => {
    it("addresses the document by its id", async () => {
      const inboxDocument = fromPartial<GeneratedType<"RestInboxDocument">>({
        id: 42,
      });

      const request = service.delete().mutationFn!(
        inboxDocument,
        fromPartial<MutationFunctionContext>({}),
      );
      httpTestingController.expectOne("/rest/inboxdocumenten/42").flush(null);

      await request;
    });

    it("names the deleted document in the confirmation when the informatieobject was deleted", async () => {
      const inboxDocument = fromPartial<GeneratedType<"RestInboxDocument">>({
        id: 42,
        titel: "fakeDocumentTitel",
      });

      await runMutationOnSuccess(
        service.delete(),
        inboxDocument,
        fromPartial<GeneratedType<"RestInboxDocumentDeleteResult">>({
          isInformatieobjectDeleted: true,
        }),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.document.verwijderen.uitgevoerd",
        { document: "fakeDocumentTitel" },
      );
    });

    it("warns that the document itself was not deleted when the informatieobject was not deleted", async () => {
      const inboxDocument = fromPartial<GeneratedType<"RestInboxDocument">>({
        id: 42,
        titel: "fakeDocumentTitel",
      });

      await runMutationOnSuccess(
        service.delete(),
        inboxDocument,
        fromPartial<GeneratedType<"RestInboxDocumentDeleteResult">>({
          isInformatieobjectDeleted: false,
        }),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.document.verwijderen.inbox.niet-verwijderd",
        { document: "fakeDocumentTitel" },
      );
    });

    it("marks every cached read of the inbox documents stale, so that the werklijst re-reads instead of showing the deleted row", async () => {
      const listQueryKey = service.list(
        fromPartial<PutBody<"/rest/inboxdocumenten">>({ page: 0 }),
      ).queryKey;
      testQueryClient.setQueryData(listQueryKey, {});

      await runMutationOnSuccess(
        service.delete(),
        fromPartial<GeneratedType<"RestInboxDocument">>({ id: 42 }),
        { isInformatieobjectDeleted: true },
      );

      expect(testQueryClient.getQueryState(listQueryKey)?.isInvalidated).toBe(
        true,
      );
    });
  });
});
