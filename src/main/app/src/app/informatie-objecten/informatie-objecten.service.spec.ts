/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Location } from "@angular/common";
import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { Router } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { of } from "rxjs";
import { sleep, testQueryClient } from "../../../setupJest";
import { injectTestMutation, runMutationOnSuccess } from "../../test-helpers";
import { Breadcrumb } from "../core/breadcrumbs/route-title";
import { UtilService } from "../core/service/util.service";
import { FoutAfhandelingService } from "../fout-afhandeling/fout-afhandeling.service";
import { applyRule } from "../shared/http/invalidation";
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
      injectTestMutation(mutation()).mutate(undefined as never);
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

      injectTestMutation(mutation()).mutate(undefined as never, {
        onError: () => undefined,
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
      injectTestMutation(service.unlockInformatieObject(documentUuid)).mutate(
        undefined as never,
      );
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
    it("posts the document uuids and downloads the zip as a blob under the given name", async () => {
      const zip = new Blob(["zip"], { type: "application/zip" });
      const downloadBlobResponse = jest
        .spyOn(TestBed.inject(UtilService), "downloadBlobResponse")
        .mockImplementation(() => undefined);

      injectTestMutation(service.getZIPDownload()).mutate({
        uuids: [documentUuid],
        bestandsnaam: "ZAAK-001",
      });
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/informatieobjecten/download/zip",
      );
      expect(request.request.method).toBe("POST");
      expect(request.request.body).toEqual([documentUuid]);
      expect(request.request.responseType).toBe("blob");
      request.flush(zip);
      await sleep();

      expect(downloadBlobResponse).toHaveBeenCalledWith(zip, "ZAAK-001");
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
        injectTestMutation(
          service.editEnkelvoudigInformatieObjectInhoud(),
        ).mutate(
          { uuid: documentUuid, zaakUuid },
          { onSuccess: (link) => opened(link) },
        );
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
      injectTestMutation(
        service.editEnkelvoudigInformatieObjectInhoud(),
      ).mutate({ uuid: documentUuid, zaakUuid }, { onError: failed });
      await sleep();

      httpTestingController
        .expectOne(editUrl)
        .flush(null, { status: 500, statusText: "Internal Server Error" });
      await sleep();

      expect(failed).toHaveBeenCalled();
      httpTestingController.expectNone(editUrl);
    });
  });

  describe("linkDocumentToCaseMutation", () => {
    beforeEach(() => {
      jest
        .spyOn(TestBed.inject(UtilService), "openSnackbar")
        .mockImplementation(() => {});
    });

    it("sends only the document, its source and the new zaak", async () => {
      injectTestMutation(service.linkDocumentToCaseMutation()).mutate({
        documentUUID: documentUuid,
        bron: "fakeBron",
        nieuweZaakID: "ZAAK-001",
        actie: "koppelen",
        documentTitel: "fakeDocument",
      });
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/informatieobjecten/informatieobject/verplaats",
      );
      expect(request.request.body).toEqual({
        documentUUID: documentUuid,
        bron: "fakeBron",
        nieuweZaakID: "ZAAK-001",
      });
      request.flush(null);
    });

    it.each(["koppelen", "verplaatsen"] as const)(
      "tells the user that the document is %s to the zaak",
      async (actie) => {
        await runMutationOnSuccess(service.linkDocumentToCaseMutation(), {
          documentUUID: documentUuid,
          bron: "fakeBron",
          nieuweZaakID: "ZAAK-001",
          actie,
          documentTitel: "fakeDocument",
        });

        expect(TestBed.inject(UtilService).openSnackbar).toHaveBeenCalledWith(
          `msg.document.${actie}.uitgevoerd`,
          { document: "fakeDocument", case: "ZAAK-001" },
        );
      },
    );
  });

  describe("deleteEnkelvoudigInformatieObject", () => {
    let router: Router;
    let utilService: UtilService;

    beforeEach(() => {
      router = TestBed.inject(Router);
      jest.spyOn(router, "navigateByUrl").mockResolvedValue(true);
      utilService = TestBed.inject(UtilService);
      jest.spyOn(utilService, "openSnackbar").mockImplementation(() => {});
    });

    function givenNavigationTrail(navigationTrail: Breadcrumb[]) {
      TestBed.inject(Location).replaceState(
        `/informatie-objecten/${documentUuid}`,
        "",
        { navigationTrail },
      );
    }

    const deleteDocument = (zaakIdentificatie?: string) =>
      runMutationOnSuccess(service.deleteEnkelvoudigInformatieObject(), {
        uuid: documentUuid,
        documentTitel: "fakeDocument",
        zaakIdentificatie,
      });

    it("deletes the document with the reden in the body", async () => {
      injectTestMutation(service.deleteEnkelvoudigInformatieObject()).mutate({
        uuid: documentUuid,
        zaakUuid,
        reden: "fakeReden",
        documentTitel: "fakeDocument",
        zaakIdentificatie: "fakeZaak",
      });
      await sleep();

      const request = httpTestingController.expectOne(
        `/rest/informatieobjecten/informatieobject/${documentUuid}`,
      );
      expect(request.request.method).toBe("DELETE");
      expect(request.request.body).toEqual({ zaakUuid, reden: "fakeReden" });
      request.flush(null);
    });

    it("tells the user which document is deleted", async () => {
      givenNavigationTrail([]);

      await deleteDocument();

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.document.verwijderen.uitgevoerd",
        { document: "fakeDocument" },
      );
    });

    it("returns to the page the document was opened from", async () => {
      givenNavigationTrail([
        { title: "fakeZaak", url: "/zaken/fakeZaak", key: "fakeKey" },
        { title: "fakeDocument", url: `/informatie-objecten/${documentUuid}` },
      ]);

      await deleteDocument("otherZaak");

      expect(router.navigateByUrl).toHaveBeenCalledWith("/zaken/fakeZaak");
    });

    it("goes to the zaak of the document when it was not opened from another page, so that a new tab does not land on a page the user may not see", async () => {
      givenNavigationTrail([
        { title: "fakeDocumenten", url: "/informatie-objecten" },
        { title: "fakeDocument", url: `/informatie-objecten/${documentUuid}` },
      ]);

      await deleteDocument("fakeZaak");

      expect(router.navigateByUrl).toHaveBeenCalledWith("/zaken/fakeZaak");
    });

    it("goes to the ontkoppelde documenten when it was not opened from another page and has no zaak", async () => {
      givenNavigationTrail([]);

      await deleteDocument();

      expect(router.navigateByUrl).toHaveBeenCalledWith(
        "/documenten/ontkoppelde",
      );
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
