/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  HttpErrorResponse,
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { Router } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import {
  type MutationFunctionContext,
  provideQueryClient,
} from "@tanstack/angular-query-experimental";
import { EMPTY } from "rxjs";
import { fromPartial, runMutationOnSuccess } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../setupJest";
import { UtilService } from "../core/service/util.service";
import { FoutAfhandelingService } from "../fout-afhandeling/fout-afhandeling.service";
import { QUERY_CLIENT } from "../shared/http/query-client";
import { GeneratedType } from "../shared/utils/generated-types";
import { required } from "../shared/utils/required";
import { ZakenService } from "./zaken.service";

describe(ZakenService.name, () => {
  let service: ZakenService;
  let utilService: UtilService;
  let router: Router;
  let httpTestingController: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr(), withInterceptorsFromDi()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
      ],
    });

    service = TestBed.inject(ZakenService);
    utilService = TestBed.inject(UtilService);
    router = TestBed.inject(Router);
    jest.spyOn(router, "navigate").mockResolvedValue(true);
    jest.spyOn(router, "navigateByUrl").mockResolvedValue(true);
    httpTestingController = TestBed.inject(HttpTestingController);
    jest.spyOn(utilService, "openSnackbar").mockImplementation(() => {});
  });

  describe("toekennenAanIngelogdeMedewerkerVanuitLijst", () => {
    it("names the behandelaar the zaak was assigned to", async () => {
      await runMutationOnSuccess(
        service.toekennenAanIngelogdeMedewerkerVanuitLijst(),
        fromPartial({ zaakUUID: "fakeZaakUuid" }),
        fromPartial<GeneratedType<"RestZaakOverzicht">>({
          behandelaar: { naam: "fakeBehandelaarNaam" },
        }),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.zaak.toegekend",
        { behandelaar: "fakeBehandelaarNaam" },
      );
    });

    it("still confirms the assignment when the response names no behandelaar", async () => {
      await runMutationOnSuccess(
        service.toekennenAanIngelogdeMedewerkerVanuitLijst(),
        fromPartial({ zaakUUID: "fakeZaakUuid" }),
        fromPartial<GeneratedType<"RestZaakOverzicht">>({}),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.zaak.toegekend",
        { behandelaar: undefined },
      );
    });
  });

  describe("ontkoppelInformatieObject", () => {
    it("names the document it unlinked", async () => {
      await runMutationOnSuccess(
        service.ontkoppelInformatieObject(),
        fromPartial({ documentTitel: "fakeDocumentTitel" }),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.document.ontkoppelen.uitgevoerd",
        { document: "fakeDocumentTitel" },
      );
    });
  });

  describe("createZaak", () => {
    const zaak = fromPartial<GeneratedType<"RestZaak">>({
      identificatie: "ZAAK-001",
    });

    it("opens the new zaak", async () => {
      await runMutationOnSuccess(
        service.createZaak(),
        fromPartial({ koppeling: null }),
        zaak,
      );

      expect(router.navigate).toHaveBeenCalledWith(["/zaken/", "ZAAK-001"]);
      expect(utilService.openSnackbar).not.toHaveBeenCalled();
    });

    it("stays on the zaak it links the new zaak to, and names the new zaak", async () => {
      await runMutationOnSuccess(
        service.createZaak(),
        fromPartial({ koppeling: { zaakUuid: "fakeZaakUuid" } }),
        zaak,
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.zaak.aangemaakt-en-gekoppeld",
        { case: "ZAAK-001" },
      );
      expect(router.navigate).not.toHaveBeenCalled();
    });
  });

  describe("koppelZaakMutation", () => {
    it("names the zaak it linked", async () => {
      await runMutationOnSuccess(
        service.koppelZaakMutation(),
        fromPartial({ teKoppelenZaakIdentificatie: "ZAAK-002" }),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.zaak.gekoppeld",
        { case: "ZAAK-002" },
      );
    });

    it("leaves the identificatie out of the body", async () => {
      const request = service.koppelZaakMutation().mutationFn(
        {
          zaakUuid: "fakeZaakUuid",
          teKoppelenZaakUuid: "fakeTeKoppelenZaakUuid",
          teKoppelenZaakIdentificatie: "ZAAK-002",
          relatieType: "GERELATEERD",
        },
        fromPartial<MutationFunctionContext>({ client: testQueryClient }),
      );
      const httpRequest = httpTestingController.expectOne(
        "/rest/zaken/zaak/koppel",
      );
      httpRequest.flush(null);

      expect(httpRequest.request.body).toEqual({
        zaakUuid: "fakeZaakUuid",
        teKoppelenZaakUuid: "fakeTeKoppelenZaakUuid",
        relatieType: "GERELATEERD",
      });
      await request;
    });
  });

  describe("zetBrondatum", () => {
    it("confirms the brondatum", async () => {
      await runMutationOnSuccess(
        service.zetBrondatum("fakeZaakUuid"),
        fromPartial({ brondatum: "2026-01-01" }),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.zaak.brondatum.gezet",
      );
    });
  });

  describe("updateInitiator", () => {
    const zaak = fromPartial<GeneratedType<"RestZaak">>({
      uuid: "fakeZaakUuid",
      initiatorIdentificatie: {
        kvkNummer: "12345678",
        vestigingsnummer: "000012345678",
      },
    });

    it("confirms a new initiator", async () => {
      await runMutationOnSuccess(
        service.updateInitiator(),
        fromPartial({ zaakUUID: "fakeZaakUuid" }),
        zaak,
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.initiator.gekoppeld",
        { naam: "12345678 - 000012345678" },
      );
    });

    it("confirms a changed initiator when the user gave a reden", async () => {
      await runMutationOnSuccess(
        service.updateInitiator(),
        fromPartial({ zaakUUID: "fakeZaakUuid", toelichting: "fakeReden" }),
        zaak,
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.initiator.gewijzigd",
        { naam: "12345678 - 000012345678" },
      );
    });
  });

  describe("createBetrokkene", () => {
    it("names the roltype of the new betrokkene", async () => {
      await runMutationOnSuccess(
        service.createBetrokkene(),
        fromPartial({ roltypeNaam: "fakeRoltype" }),
        fromPartial<GeneratedType<"RestZaak">>({ uuid: "fakeZaakUuid" }),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.betrokkene.gekoppeld",
        { roltype: "fakeRoltype" },
      );
    });
  });

  describe("readZaakQuery", () => {
    it("keys on the uuid endpoint so every caller shares one cache entry", () => {
      expect(service.readZaakQuery("fakeZaakUuid1").queryKey).toEqual([
        "/rest/zaken/zaak/{uuid}",
        { path: { uuid: "fakeZaakUuid1" } },
      ]);
    });
  });

  describe("readZaak", () => {
    const cachedZaak = fromPartial<GeneratedType<"RestZaak">>({
      uuid: "fakeZaakUuid1",
      omschrijving: "fakeCachedOmschrijving",
    });
    const serverZaak = fromPartial<GeneratedType<"RestZaak">>({
      uuid: "fakeZaakUuid1",
      omschrijving: "fakeServerOmschrijving",
    });

    it("answers from the cache when the zaak is cached, because the maps keep it current", async () => {
      service.cacheZaak(cachedZaak);

      await expect(
        testQueryClient.query(service.readZaak("fakeZaakUuid1")),
      ).resolves.toEqual(cachedZaak);
      httpTestingController.expectNone("/rest/zaken/zaak/fakeZaakUuid1");
    });

    it("writes the answer into the cache entry that the zaak view reads", async () => {
      const read = testQueryClient.query(service.readZaak("fakeZaakUuid1"));
      await sleep();
      httpTestingController
        .expectOne("/rest/zaken/zaak/fakeZaakUuid1")
        .flush(serverZaak);
      await read;

      expect(
        testQueryClient.getQueryData(
          service.readZaakQuery("fakeZaakUuid1").queryKey,
        ),
      ).toEqual(serverZaak);
    });

    it("opens the error dialog when the read fails over a cached zaak, because the user waits on it", () => {
      expect(service.readZaak("fakeZaakUuid1").meta).toEqual({
        reportFailedRefetch: true,
      });
    });
  });

  describe("readZaakByID", () => {
    const zaak = fromPartial<GeneratedType<"RestZaak">>({
      uuid: "fakeZaakUuid1",
      identificatie: "ZAAK-2026-0000000001",
    });

    async function readOnce() {
      const read = testQueryClient.query(
        service.readZaakByID("ZAAK-2026-0000000001"),
      );
      await sleep();
      httpTestingController
        .expectOne("/rest/zaken/zaak/id/ZAAK-2026-0000000001")
        .flush(zaak);
      return read;
    }

    it("keeps the zaak it read, as the changes to the zaak mark it stale", async () => {
      await readOnce();
      await sleep();

      await expect(
        testQueryClient.query(service.readZaakByID("ZAAK-2026-0000000001")),
      ).resolves.toEqual(zaak);
      httpTestingController.expectNone(
        "/rest/zaken/zaak/id/ZAAK-2026-0000000001",
      );
    });
  });

  describe("readOpschortingZaak", () => {
    it("opens the error dialog when a refetch fails, because the zaak view shows the opschorting of an opgeschorte zaak", () => {
      expect(service.readOpschortingZaak("fakeZaakUuid1").meta).toEqual({
        reportFailedRefetch: true,
      });
    });
  });

  describe("listZaaktypesForCreationQuery", () => {
    it("lists only the zaaktypen that the user can start", async () => {
      const zaaktypen = [
        fromPartial<GeneratedType<"RestZaaktypeKeuze">>({
          uuid: "fakeZaaktypeUuid",
          omschrijving: "fakeOmschrijving",
        }),
      ];
      const query = testQueryClient.query(
        service.listZaaktypesForCreationQuery(),
      );

      await Promise.resolve();
      httpTestingController.expectOne("/rest/zaaktypen").flush(zaaktypen);

      await expect(query).resolves.toEqual(zaaktypen);
    });
  });

  describe("readZaaktypeForCreationQuery", () => {
    it("keys on the uuid of the zaaktype, so choosing the same zaaktype again reads its settings from the cache", () => {
      expect(
        service.readZaaktypeForCreationQuery("fakeZaaktypeUuid").queryKey,
      ).toEqual([
        "/rest/zaaktypen/{zaaktypeUuid}",
        { path: { zaaktypeUuid: "fakeZaaktypeUuid" } },
      ]);
    });

    it("reads the settings of the zaaktype from its own endpoint", async () => {
      const settings = fromPartial<
        GeneratedType<"RestZaaktypeAanmaakInstellingen">
      >({ uuid: "fakeZaaktypeUuid", omschrijving: "fakeOmschrijving" });
      const query = testQueryClient.query(
        service.readZaaktypeForCreationQuery("fakeZaaktypeUuid"),
      );

      await Promise.resolve();
      httpTestingController
        .expectOne("/rest/zaaktypen/fakeZaaktypeUuid")
        .flush(settings);

      await expect(query).resolves.toEqual(settings);
    });
  });

  describe("cacheZaak", () => {
    it("writes the zaak into the cache entry for its own uuid", () => {
      const zaak = fromPartial<GeneratedType<"RestZaak">>({
        uuid: "fakeZaakUuid1",
        omschrijving: "fakeOmschrijving1",
      });

      service.cacheZaak(zaak);

      expect(
        testQueryClient.getQueryData(
          service.readZaakQuery("fakeZaakUuid1").queryKey,
        ),
      ).toBe(zaak);
    });
  });

  describe("listBesluitHistorie", () => {
    it("opens the error dialog when a refetch fails, because the user waits on it after changing the besluit", () => {
      expect(service.listBesluitHistorie("fakeBesluitUuid").meta).toEqual({
        reportFailedRefetch: true,
      });
    });
  });

  describe("deleteInitiator", () => {
    it("addresses the zaak by its uuid and sends the reden as the body", async () => {
      const request = required(
        service.deleteInitiator().mutationFn,
        "mutationFn",
      )(
        { zaakUuid: "fakeZaakUuid", reden: "fakeReden" },
        fromPartial<MutationFunctionContext>({ client: testQueryClient }),
      );
      const httpRequest = httpTestingController.expectOne(
        "/rest/zaken/fakeZaakUuid/initiator",
      );
      httpRequest.flush(null);

      expect(httpRequest.request.body).toEqual({ reden: "fakeReden" });
      await request;
    });
  });

  describe("updateZaak", () => {
    it("addresses the zaak by its uuid and sends only the changed zaakgegevens with the reden", async () => {
      const request = required(
        service.updateZaak("fakeZaakUuid").mutationFn,
        "mutationFn",
      )(
        { zaak: { omschrijving: "fakeOmschrijving" }, reden: "fakeReden" },
        fromPartial<MutationFunctionContext>({ client: testQueryClient }),
      );
      const httpRequest = httpTestingController.expectOne(
        "/rest/zaken/zaak/fakeZaakUuid",
      );
      httpRequest.flush({});

      expect(httpRequest.request.method).toBe("PATCH");
      expect(httpRequest.request.body).toEqual({
        zaak: { omschrijving: "fakeOmschrijving" },
        reden: "fakeReden",
      });
      await request;
    });

    it("sends the release of the behandelaar along with the zaakgegevens", async () => {
      const request = required(
        service.updateZaak("fakeZaakUuid").mutationFn,
        "mutationFn",
      )(
        { zaak: {}, reden: "fakeReden", isBehandelaarVrijgegeven: true },
        fromPartial<MutationFunctionContext>({ client: testQueryClient }),
      );
      const httpRequest = httpTestingController.expectOne(
        "/rest/zaken/zaak/fakeZaakUuid",
      );
      httpRequest.flush({});

      expect(httpRequest.request.body).toEqual({
        zaak: {},
        reden: "fakeReden",
        isBehandelaarVrijgegeven: true,
      });
      await request;
    });
  });

  describe.each([
    [
      "suspendZaak",
      () => service.suspendZaak("fakeZaakUuid"),
      "msg.zaak.opgeschort",
    ],
    ["resumeZaak", () => service.resumeZaak(), "msg.zaak.hervat"],
    ["afbreken", () => service.afbreken(), "msg.zaak.afgebroken"],
    ["heropenen", () => service.heropenen(), "msg.zaak.heropend"],
    [
      "verlengenZaak",
      () => service.verlengenZaak("fakeZaakUuid"),
      "msg.zaak.verlengd",
    ],
    [
      "afsluitenMutation",
      () => service.afsluitenMutation("fakeZaakUuid"),
      "msg.zaak.afgesloten",
    ],
    [
      "deleteInitiator",
      () => service.deleteInitiator(),
      "msg.initiator.ontkoppelen.uitgevoerd",
    ],
  ])("%s", (_name, createMutation, message) => {
    it(`confirms the change with ${message}`, async () => {
      await runMutationOnSuccess(
        // the table mixes mutations whose variables differ
        createMutation() as never,
        {} as never,
        fromPartial<GeneratedType<"RestZaak">>({ uuid: "fakeZaakUuid" }),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(message);
    });
  });

  describe("ontkoppelZaak", () => {
    const unlinkData: GeneratedType<"RestZaakUnlinkData"> = {
      zaakUuid: "fakeZaakUuid",
      gekoppeldeZaakIdentificatie: "ZAAK-002",
      relatieType: "GERELATEERD",
      reden: "fakeReden",
    };

    it("confirms the unlinking", async () => {
      await runMutationOnSuccess(service.ontkoppelZaak(), unlinkData);

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.zaak.ontkoppelen.uitgevoerd",
      );
    });
  });

  describe("deleteBetrokkene", () => {
    it("addresses the rol by its uuid and sends the reden as the body", async () => {
      const request = required(
        service.deleteBetrokkene().mutationFn,
        "mutationFn",
      )(
        {
          rolUuid: "fakeRolUuid",
          reden: "fakeReden",
          betrokkeneOmschrijving: "fakeBetrokkene",
        },
        fromPartial<MutationFunctionContext>({ client: testQueryClient }),
      );
      const httpRequest = httpTestingController.expectOne(
        "/rest/zaken/betrokkene/fakeRolUuid",
      );
      httpRequest.flush(null);

      expect(httpRequest.request.body).toEqual({ reden: "fakeReden" });
      await request;
    });

    it("names the betrokkene it unlinked", async () => {
      await runMutationOnSuccess(
        service.deleteBetrokkene(),
        fromPartial({ betrokkeneOmschrijving: "fakeBetrokkene" }),
        fromPartial<GeneratedType<"RestZaak">>({ uuid: "fakeZaakUuid" }),
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.betrokkene.ontkoppelen.uitgevoerd",
        { betrokkene: "fakeBetrokkene" },
      );
    });
  });

  describe("deleteZaakspecifiekGeautoriseerdeMedewerker", () => {
    const variables = {
      medewerkerId: "fakeMedewerkerId",
      medewerkerNaam: "fakeMedewerkerNaam",
      reden: "fakeReden",
    };

    it("names the medewerker it detached and stays on the zaak", async () => {
      await runMutationOnSuccess(
        service.deleteZaakspecifiekGeautoriseerdeMedewerker("fakeZaakUuid"),
        variables,
      );

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.zaakspecifiek-geautoriseerde-medewerker.ontkoppeld",
        { medewerker: "fakeMedewerkerNaam" },
      );
      expect(router.navigateByUrl).not.toHaveBeenCalled();
    });

    it("leaves the zaak after the logged-in user detaches themselves", async () => {
      await runMutationOnSuccess(
        service.deleteZaakspecifiekGeautoriseerdeMedewerker("fakeZaakUuid"),
        { ...variables, isLoggedInUser: true },
      );

      expect(router.navigateByUrl).toHaveBeenCalledWith("/");
    });

    it("addresses the medewerker of the zaak and sends the reden as the body", async () => {
      const request = required(
        service.deleteZaakspecifiekGeautoriseerdeMedewerker("fakeZaakUuid")
          .mutationFn,
        "mutationFn",
      )(
        variables,
        fromPartial<MutationFunctionContext>({ client: testQueryClient }),
      );
      const httpRequest = httpTestingController.expectOne(
        "/rest/zaken/zaak/fakeZaakUuid/zaakspecifiek-geautoriseerde-medewerkers/fakeMedewerkerId",
      );
      httpRequest.flush(null);

      expect(httpRequest.request.method).toBe("DELETE");
      expect(httpRequest.request.body).toEqual({ reden: "fakeReden" });
      await request;
    });

    it("refreshes nothing after the logged-in user detaches themselves, because they may no longer read the zaak", async () => {
      const invalidateQueries = jest.spyOn(
        testQueryClient,
        "invalidateQueries",
      );

      await runMutationOnSuccess(
        service.deleteZaakspecifiekGeautoriseerdeMedewerker("fakeZaakUuid"),
        { ...variables, isLoggedInUser: true },
      );

      expect(invalidateQueries).not.toHaveBeenCalled();
    });
  });

  describe.each([
    ["updateZaak", () => service.updateZaak("fakeZaakUuid1")],
    ["suspendZaak", () => service.suspendZaak("fakeZaakUuid1")],
    ["resumeZaak", () => service.resumeZaak()],
    ["afbreken", () => service.afbreken()],
    ["heropenen", () => service.heropenen()],
    ["verlengenZaak", () => service.verlengenZaak("fakeZaakUuid1")],
    ["updateZaakLocatie", () => service.updateZaakLocatie("fakeZaakUuid1")],
    ["afsluitenMutation", () => service.afsluitenMutation("fakeZaakUuid1")],
    ["updateInitiator", () => service.updateInitiator()],
    ["createBetrokkene", () => service.createBetrokkene()],
    ["deleteInitiator", () => service.deleteInitiator()],
    ["deleteBetrokkene", () => service.deleteBetrokkene()],
  ])("%s", (_name, createMutation) => {
    const zaak = fromPartial<GeneratedType<"RestZaak">>({
      uuid: "fakeZaakUuid1",
    });

    it("caches the zaak the server answers with", async () => {
      const cacheZaak = jest.spyOn(service, "cacheZaak");

      await runMutationOnSuccess(createMutation() as never, {} as never, zaak);

      expect(cacheZaak).toHaveBeenCalledWith(zaak);
    });

    it("keeps the zaak the server answers with when a refetch that started before the save resolves after it", async () => {
      const queryKey = service.readZaakQuery("fakeZaakUuid1").queryKey;
      let resolveRefetch!: (zaak: GeneratedType<"RestZaak">) => void;
      const refetch = testQueryClient
        .query({
          queryKey,
          queryFn: () =>
            new Promise<GeneratedType<"RestZaak">>((resolve) => {
              resolveRefetch = resolve;
            }),
        })
        .catch(() => undefined);

      await runMutationOnSuccess(createMutation() as never, {} as never, zaak);
      resolveRefetch(
        fromPartial<GeneratedType<"RestZaak">>({
          uuid: "fakeZaakUuid1",
          omschrijving: "fakeZaakBeforeTheSave",
        }),
      );
      await refetch;

      expect(testQueryClient.getQueryData(queryKey)).toBe(zaak);
    });
  });

  describe("the afzenders of a zaak", () => {
    const afzendersUrl = "/rest/zaken/zaak/fakeZaakUuid/afzender";
    const afzender = fromPartial<GeneratedType<"RestZaakAfzender">>({
      mail: "fakeAfzender@example.com",
      suffix: "gegevens.mail.afzender.MEDEWERKER",
    });

    async function flushAfterRequest(url: string, body: unknown) {
      await Promise.resolve();
      httpTestingController.expectOne(url).flush(body as never);
    }

    it("gives the suffix as a translation key to a one-shot read as well, so that a task form shows the same label as a component", async () => {
      const read = testQueryClient.query(
        service.listAfzendersVoorZaak("fakeZaakUuid"),
      );
      await flushAfterRequest(afzendersUrl, [afzender]);

      expect((await read)[0].suffix).toBe("gegevens.mail.afzender.medewerker");
    });

    it("does not change a cached afzender in place, so that the suffix conversion cannot corrupt the cache", async () => {
      const options = service.listAfzendersVoorZaak("fakeZaakUuid");
      const cached = Object.freeze([Object.freeze({ ...afzender })]);
      testQueryClient.setQueryData(options.queryKey, cached as never);

      await expect(testQueryClient.query(options)).resolves.toEqual([
        { ...afzender, suffix: "gegevens.mail.afzender.medewerker" },
      ]);
    });

    it("reads from the cache the second time, without a request", async () => {
      const options = service.listAfzendersVoorZaak("fakeZaakUuid");
      const first = testQueryClient.query(options);
      await flushAfterRequest(afzendersUrl, [afzender]);
      await first;

      await testQueryClient.query(options);

      httpTestingController.expectNone(afzendersUrl);
    });

    it("opens the error dialog on a failed re-read, as opening a form is an action the user waits on", async () => {
      const foutAfhandelen = jest
        .spyOn(TestBed.inject(FoutAfhandelingService), "foutAfhandelen")
        .mockReturnValue(EMPTY);
      const queryClient = TestBed.inject(QUERY_CLIENT);
      const options = service.listAfzendersVoorZaak("fakeZaakUuid");
      queryClient.setQueryData(options.queryKey, [afzender], { updatedAt: 0 });

      const reRead = queryClient.query({ ...options, retry: false });
      await Promise.resolve();
      httpTestingController
        .expectOne(afzendersUrl)
        .flush(null, { status: 500, statusText: "Internal Server Error" });
      await expect(reRead).rejects.toBeInstanceOf(HttpErrorResponse);

      expect(foutAfhandelen).toHaveBeenCalledWith(
        expect.objectContaining({ status: 500 }),
      );
    });
  });
});
