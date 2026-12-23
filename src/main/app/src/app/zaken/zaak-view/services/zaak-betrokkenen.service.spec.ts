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
import { MatDialogRef } from "@angular/material/dialog";
import { MatSidenav } from "@angular/material/sidenav";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { Subject } from "rxjs";
import { testQueryClient } from "../../../../../setupJest";
import { fromPartial } from "../../../../test-helpers";
import { UtilService } from "../../../core/service/util.service";
import { FoutAfhandelingService } from "../../../fout-afhandeling/fout-afhandeling.service";
import { KlantGegevens } from "../../../klanten/model/klanten/klant-gegevens";
import { RedenDialogFormComponent } from "../../../shared/dialog/reden-dialog-form/reden-dialog-form.component";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { required } from "../../../shared/utils/required";
import { ZaakDialogService } from "../../zaak-dialog.service";
import { ZakenService } from "../../zaken.service";
import { ZaakBetrokkenenService } from "./zaak-betrokkenen.service";
import { ZaakSideActionService } from "./zaak-side-action.service";

describe(ZaakBetrokkenenService.name, () => {
  let service: ZaakBetrokkenenService;
  let sideActions: ZaakSideActionService;
  let zakenService: ZakenService;
  let zaakDialogService: ZaakDialogService;
  let utilService: UtilService;
  let httpTestingController: HttpTestingController;
  let foutAfhandelen: jest.Mock;
  let invalidateSpy: jest.SpyInstance;
  let sidenav: { open: jest.Mock; close: jest.Mock };
  let closed: Subject<unknown>;

  const zaakMetInitiator = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "fakeZaakUuid",
    initiatorIdentificatie: fromPartial<
      GeneratedType<"BetrokkeneIdentificatie">
    >({ type: "BSN", bsn: "fakeBsn" }),
  });

  const zaakZonderInitiator = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "fakeZaakUuid",
    initiatorIdentificatie: undefined,
  });

  const initiator = fromPartial<GeneratedType<"RestPersoon">>({
    naam: "fakeInitiatorNaam",
    identificatieType: "BSN",
    bsn: "fakeInitiatorBsn",
    temporaryPersonId: "fakeTemporaryPersonId",
  });

  const gekoppeldeZaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "fakeZaakUuid",
    initiatorIdentificatie: fromPartial<
      GeneratedType<"BetrokkeneIdentificatie">
    >({
      type: "VN",
      kvkNummer: "fakeKvkNummer",
      vestigingsnummer: "fakeVestigingsnummer",
    }),
  });

  const dialogRefClosingWithReden = () =>
    fromPartial<MatDialogRef<RedenDialogFormComponent>>({
      afterClosed: () => closed.asObservable(),
    });

  const closedWith = (result: unknown) => {
    closed.next(result);
    closed.complete();
  };

  const createKlantGegevens = () => {
    const klantGegevens = new KlantGegevens(
      fromPartial<GeneratedType<"RestPersoon">>({
        naam: "fakeKlantNaam",
        identificatieType: "BSN",
        bsn: "fakeKlantBsn",
        temporaryPersonId: "fakeKlantTemporaryPersonId",
      }),
    );
    klantGegevens.betrokkeneRoltype = fromPartial<GeneratedType<"RestRoltype">>(
      { uuid: "fakeRoltypeUuid", naam: "fakeRoltypeNaam" },
    );
    klantGegevens.betrokkeneToelichting = "fakeToelichting";
    return klantGegevens;
  };

  /** The mutation runs as a promise, so the request is only in flight a tick later. */
  const pendingRequest = async (url: string) => {
    await new Promise(requestAnimationFrame);
    return httpTestingController.expectOne(url);
  };

  const settle = () => new Promise(requestAnimationFrame);

  beforeEach(() => {
    closed = new Subject<unknown>();
    foutAfhandelen = jest.fn();

    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
        { provide: FoutAfhandelingService, useValue: { foutAfhandelen } },
        ZaakSideActionService,
        ZaakBetrokkenenService,
      ],
    });

    service = TestBed.inject(ZaakBetrokkenenService);
    sideActions = TestBed.inject(ZaakSideActionService);
    zakenService = TestBed.inject(ZakenService);
    zaakDialogService = TestBed.inject(ZaakDialogService);
    utilService = TestBed.inject(UtilService);
    httpTestingController = TestBed.inject(HttpTestingController);

    sidenav = { open: jest.fn(), close: jest.fn() };
    sideActions.register(fromPartial<MatSidenav>(sidenav));

    jest.spyOn(utilService, "openSnackbar").mockImplementation();
    jest.spyOn(zakenService, "cacheZaak").mockImplementation();
    invalidateSpy = jest.spyOn(testQueryClient, "invalidateQueries");
  });

  describe("initiatorGeselecteerd", () => {
    it("closes the side action panel, because the choice has been made", () => {
      service.initiatorGeselecteerd(zaakZonderInitiator, initiator);

      expect(sidenav.close).toHaveBeenCalled();
    });

    it("couples the initiator straight away when the zaak has none yet", async () => {
      service.initiatorGeselecteerd(zaakZonderInitiator, initiator);

      const request = await pendingRequest("/rest/zaken/initiator");

      expect(request.request.method).toBe("PATCH");
      expect(request.request.body).toEqual(
        expect.objectContaining({
          zaakUUID: "fakeZaakUuid",
          betrokkeneIdentificatie: expect.objectContaining({
            type: "BSN",
            bsn: "fakeInitiatorBsn",
          }),
        }),
      );
    });

    it("reports the coupling when the zaak had no initiator", async () => {
      service.initiatorGeselecteerd(zaakZonderInitiator, initiator);
      (await pendingRequest("/rest/zaken/initiator")).flush(gekoppeldeZaak);
      await settle();

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.initiator.gekoppeld",
        { naam: "fakeKvkNummer - fakeVestigingsnummer" },
      );
    });

    it("caches the zaak once the server has accepted the coupling", async () => {
      service.initiatorGeselecteerd(zaakZonderInitiator, initiator);
      (await pendingRequest("/rest/zaken/initiator")).flush(gekoppeldeZaak);
      await settle();

      expect(zakenService.cacheZaak).toHaveBeenCalledWith(gekoppeldeZaak);
    });

    it("reports a failing coupling through the error handler, without announcing success", async () => {
      service.initiatorGeselecteerd(zaakZonderInitiator, initiator);
      (await pendingRequest("/rest/zaken/initiator")).flush(null, {
        status: 500,
        statusText: "Server Error",
      });
      await settle();

      expect(foutAfhandelen).toHaveBeenCalled();
      expect(utilService.openSnackbar).not.toHaveBeenCalled();
      expect(zakenService.cacheZaak).not.toHaveBeenCalled();
    });

    it("asks for a reason before replacing an initiator the zaak already has", async () => {
      const openWijzigInitiator = jest
        .spyOn(zaakDialogService, "openWijzigInitiator")
        .mockImplementation(dialogRefClosingWithReden);

      service.initiatorGeselecteerd(zaakMetInitiator, initiator);
      await settle();

      expect(openWijzigInitiator).toHaveBeenCalledWith(
        "fakeInitiatorNaam",
        expect.objectContaining({ mutateAsync: expect.any(Function) }),
      );
      httpTestingController.expectNone("/rest/zaken/initiator");
    });

    it("reports the change once the server has replaced the initiator", async () => {
      jest
        .spyOn(zaakDialogService, "openWijzigInitiator")
        .mockImplementation(dialogRefClosingWithReden);

      service.initiatorGeselecteerd(zaakMetInitiator, initiator);
      void required(
        jest.mocked(zaakDialogService.openWijzigInitiator).mock.calls.at(-1),
        "dialog call",
      )[1].mutateAsync("fakeReden");
      (await pendingRequest("/rest/zaken/initiator")).flush(gekoppeldeZaak);
      await settle();

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.initiator.gewijzigd",
        { naam: "fakeKvkNummer - fakeVestigingsnummer" },
      );
    });

    it("leaves the zaak alone when the reason dialog is cancelled", () => {
      jest
        .spyOn(zaakDialogService, "openWijzigInitiator")
        .mockImplementation(dialogRefClosingWithReden);

      service.initiatorGeselecteerd(zaakMetInitiator, initiator);
      closedWith(undefined);

      expect(zakenService.cacheZaak).not.toHaveBeenCalled();
      expect(utilService.openSnackbar).not.toHaveBeenCalled();
    });

    it("passes the reason the dialog collected on to the update", async () => {
      jest
        .spyOn(zaakDialogService, "openWijzigInitiator")
        .mockImplementation(dialogRefClosingWithReden);

      service.initiatorGeselecteerd(zaakMetInitiator, initiator);
      required(
        jest.mocked(zaakDialogService.openWijzigInitiator).mock.calls.at(-1),
        "dialog call",
      )[1]
        .mutateAsync("fakeReden")
        .catch(() => undefined);

      const request = await pendingRequest("/rest/zaken/initiator");

      expect(request.request.body).toEqual(
        expect.objectContaining({
          zaakUUID: "fakeZaakUuid",
          toelichting: "fakeReden",
        }),
      );
    });
  });

  describe("deleteInitiator", () => {
    beforeEach(() => {
      jest
        .spyOn(zaakDialogService, "openOntkoppelInitiator")
        .mockImplementation(dialogRefClosingWithReden);
    });

    it("forgets the active panel whether or not the ontkoppelen went through", () => {
      sideActions.activeAction.set("actie.initiator.koppelen");

      service.deleteInitiator(zaakMetInitiator);
      closedWith(undefined);

      expect(sideActions.activeAction()).toBeNull();
    });

    it("reports nothing when the reason dialog is cancelled", () => {
      service.deleteInitiator(zaakMetInitiator);
      closedWith(undefined);

      expect(utilService.openSnackbar).not.toHaveBeenCalled();
    });

    it("sends the reason the dialog collected to the initiator of the zaak", async () => {
      service.deleteInitiator(zaakMetInitiator);
      required(
        jest.mocked(zaakDialogService.openOntkoppelInitiator).mock.calls.at(-1),
        "dialog call",
      )[0]
        .mutateAsync("fakeReden")
        .catch(() => undefined);

      const request = await pendingRequest(
        "/rest/zaken/fakeZaakUuid/initiator",
      );

      expect(request.request.method).toBe("DELETE");
      expect(request.request.body).toEqual({ reden: "fakeReden" });
    });

    it("reports the ontkoppelen once the server has removed the initiator", async () => {
      service.deleteInitiator(zaakMetInitiator);
      void required(
        jest.mocked(zaakDialogService.openOntkoppelInitiator).mock.calls.at(-1),
        "dialog call",
      )[0].mutateAsync("fakeReden");
      (await pendingRequest("/rest/zaken/fakeZaakUuid/initiator")).flush(
        zaakZonderInitiator,
      );
      await settle();

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.initiator.ontkoppelen.uitgevoerd",
      );
    });
  });

  describe("betrokkeneGeselecteerd", () => {
    it("closes the side action panel and couples the betrokkene in the chosen roltype", async () => {
      service.betrokkeneGeselecteerd(zaakMetInitiator, createKlantGegevens());

      const request = await pendingRequest("/rest/zaken/betrokkene");

      expect(sidenav.close).toHaveBeenCalled();
      expect(request.request.method).toBe("POST");
      expect(request.request.body).toEqual(
        expect.objectContaining({
          zaakUUID: "fakeZaakUuid",
          roltypeUUID: "fakeRoltypeUuid",
          roltoelichting: "fakeToelichting",
          betrokkeneIdentificatie: expect.objectContaining({
            type: "BSN",
            bsn: "fakeKlantBsn",
          }),
        }),
      );
    });

    it("reports the roltype and refreshes the betrokkenen", async () => {
      service.betrokkeneGeselecteerd(zaakMetInitiator, createKlantGegevens());
      (await pendingRequest("/rest/zaken/betrokkene")).flush(zaakMetInitiator);
      await settle();

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.betrokkene.gekoppeld",
        { roltype: "fakeRoltypeNaam" },
      );
      expect(invalidateSpy).toHaveBeenCalledWith({
        queryKey:
          zakenService.listBetrokkenenVoorZaakQuery("fakeZaakUuid").queryKey,
      });
    });

    it("reports a failing coupling through the error handler, without announcing success", async () => {
      service.betrokkeneGeselecteerd(zaakMetInitiator, createKlantGegevens());
      (await pendingRequest("/rest/zaken/betrokkene")).flush(null, {
        status: 500,
        statusText: "Server Error",
      });
      await settle();

      expect(foutAfhandelen).toHaveBeenCalled();
      expect(utilService.openSnackbar).not.toHaveBeenCalled();
    });
  });
});
