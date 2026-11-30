/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { of } from "rxjs";
import { sleep, testQueryClient } from "../../../setupJest";
import { FoutAfhandelingService } from "../fout-afhandeling/fout-afhandeling.service";
import { applyRule } from "../shared/http/invalidation";
import { runMutation } from "../shared/http/run-mutation";
import { SCREEN_EVENT_MAP } from "../shared/http/screen-event-map";
import { InformatieObjectenService } from "./informatie-objecten.service";

describe(InformatieObjectenService.name, () => {
  const documentUuid = "document-uuid-1";
  const zaakUuid = "zaak-uuid-1";

  let service: InformatieObjectenService;
  let httpTestingController: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService()],
    });

    service = TestBed.inject(InformatieObjectenService);
    httpTestingController = TestBed.inject(HttpTestingController);
  });

  describe.each([
    {
      action: "lockInformatieObject",
      endpoint: "lock",
      mutation: () => service.lockInformatieObject(documentUuid, zaakUuid),
    },
    {
      action: "unlockInformatieObject",
      endpoint: "unlock",
      mutation: () => service.unlockInformatieObject(documentUuid, zaakUuid),
    },
    {
      action: "ondertekenInformatieObject",
      endpoint: "onderteken",
      mutation: () =>
        service.ondertekenInformatieObject(documentUuid, zaakUuid),
    },
    {
      action: "convertInformatieObjectToPDF",
      endpoint: "convert",
      mutation: () =>
        service.convertInformatieObjectToPDF(documentUuid, zaakUuid),
    },
  ])("$action", ({ endpoint, mutation }) => {
    it("posts without a body to the document, scoped to its zaak", async () => {
      runMutation(testQueryClient, mutation(), undefined as never).subscribe();
      await sleep();

      const request = httpTestingController.expectOne(
        `/rest/informatieobjecten/informatieobject/${documentUuid}/${endpoint}?zaak=${zaakUuid}`,
      );
      expect(request.request.method).toBe("POST");
      expect(request.request.body).toBeNull();
      request.flush(null);
    });

    it("reports a failure through the error handler", async () => {
      const foutAfhandelen = jest
        .spyOn(TestBed.inject(FoutAfhandelingService), "foutAfhandelen")
        .mockReturnValue(of());

      runMutation(testQueryClient, mutation(), undefined as never).subscribe({
        error: () => undefined,
      });
      await sleep();

      httpTestingController
        .expectOne(
          `/rest/informatieobjecten/informatieobject/${documentUuid}/${endpoint}?zaak=${zaakUuid}`,
        )
        .flush(null, { status: 500, statusText: "Server Error" });
      await sleep();

      expect(foutAfhandelen).toHaveBeenCalled();
    });
  });

  describe("unlockInformatieObject", () => {
    it("leaves the zaak out of the query for a document without a zaak", async () => {
      runMutation(
        testQueryClient,
        service.unlockInformatieObject(documentUuid),
        undefined as never,
      ).subscribe();
      await sleep();

      const request = httpTestingController.expectOne(({ url }) =>
        url.startsWith(
          `/rest/informatieobjecten/informatieobject/${documentUuid}/unlock`,
        ),
      );
      expect(request.request.method).toBe("POST");
      expect(request.request.url).not.toContain("zaak=");
      request.flush(null);
    });
  });

  describe("getZIPDownload", () => {
    it("posts the document uuids and resolves with the zip as a blob", async () => {
      const zip = new Blob(["zip"], { type: "application/zip" });
      const onDownloaded = jest.fn();

      runMutation(testQueryClient, service.getZIPDownload(), [
        documentUuid,
      ]).subscribe(onDownloaded);
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/informatieobjecten/download/zip",
      );
      expect(request.request.method).toBe("POST");
      expect(request.request.body).toEqual([documentUuid]);
      expect(request.request.responseType).toBe("blob");
      request.flush(zip);
      await sleep();

      expect(onDownloaded).toHaveBeenCalledWith(zip);
    });
  });

  describe("the reads that a click or an event needs", () => {
    const answers = [
      {
        read: "the zaken of a document",
        options: () =>
          service.listZaakIdentificatiesForInformatieobject(documentUuid),
        url: `/rest/informatieobjecten/informatieobject/${documentUuid}/zaakidentificaties`,
        answer: ["fakeZaakIdentificatie"],
      },
      {
        read: "the document of a zaakinformatieobject",
        options: () =>
          service.readEnkelvoudigInformatieobjectByZaakInformatieobjectUUID(
            "fakeZaakInformatieobjectUuid",
          ),
        url: "/rest/informatieobjecten/zaakinformatieobject/fakeZaakInformatieobjectUuid/informatieobject",
        answer: { titel: "fakeTitel" },
      },
    ];

    it.each(answers)(
      "answers $read from the cache the second time, because the maps keep it current",
      async ({ options, url, answer }) => {
        const firstRead = testQueryClient.query(options() as never);
        await sleep();
        httpTestingController.expectOne(url).flush(answer as never);
        await firstRead;

        await testQueryClient.query(options() as never);

        httpTestingController.expectNone(url);
      },
    );
  });

  describe("the edit link of a document", () => {
    const editUrl = `/rest/informatieobjecten/informatieobject/${documentUuid}/edit?zaak=${zaakUuid}`;

    it("asks the server for a new edit link on every click, with a POST, because each link carries a new WebDAV token", async () => {
      for (const link of [
        "https://example.com/edit-1",
        "https://example.com/edit-2",
      ]) {
        const opened = jest.fn();
        runMutation(
          testQueryClient,
          service.editEnkelvoudigInformatieObjectInhoud(documentUuid, zaakUuid),
          undefined as never,
        ).subscribe(opened);
        await sleep();
        const request = httpTestingController.expectOne(editUrl);
        expect(request.request.method).toBe("POST");
        request.flush(link);
        await sleep();

        expect(opened).toHaveBeenCalledWith(link);
      }
    });

    it("does not retry the edit link, as a browser only allows window.open shortly after the click", async () => {
      const failed = jest.fn();
      runMutation(
        testQueryClient,
        service.editEnkelvoudigInformatieObjectInhoud(documentUuid, zaakUuid),
        undefined as never,
      ).subscribe({ error: failed });
      await sleep();

      httpTestingController
        .expectOne(editUrl)
        .flush(null, { status: 500, statusText: "Internal Server Error" });
      await sleep();

      expect(failed).toHaveBeenCalled();
      httpTestingController.expectNone(editUrl);
    });
  });

  describe("a change of the document elsewhere", () => {
    const otherDocumentUuid = "document-uuid-2";

    function seed(queryKey: readonly unknown[]) {
      testQueryClient.setQueryData(queryKey, {});
    }

    function isInvalidated(queryKey: readonly unknown[]) {
      return testQueryClient.getQueryState(queryKey)?.isInvalidated;
    }

    const receiveChangeOf = (uuid: string) =>
      applyRule(
        testQueryClient,
        SCREEN_EVENT_MAP.ENKELVOUDIG_INFORMATIEOBJECT,
        { id: uuid, detail: null },
      );

    it("marks every read of the document as stale, also when no screen shows it, so that the next read goes to the server", async () => {
      const reads = [
        service.readEnkelvoudigInformatieobject(documentUuid).queryKey,
        service.readEnkelvoudigInformatieobjectVersie(documentUuid, 1).queryKey,
        service.readHuidigeVersieEnkelvoudigInformatieObject(documentUuid)
          .queryKey,
        service.listZaakInformatieobjecten(documentUuid).queryKey,
        service.listHistorie(documentUuid).queryKey,
      ];
      reads.forEach(seed);

      await receiveChangeOf(documentUuid);

      expect(reads.map(isInvalidated)).toEqual(reads.map(() => true));
    });

    it("leaves the reads of another document alone", async () => {
      const otherRead =
        service.readEnkelvoudigInformatieobject(otherDocumentUuid).queryKey;
      seed(otherRead);

      await receiveChangeOf(documentUuid);

      expect(isInvalidated(otherRead)).toBe(false);
    });
  });
});
