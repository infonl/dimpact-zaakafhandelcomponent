/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HarnessLoader } from "@angular/cdk/testing";
import { TestbedHarnessEnvironment } from "@angular/cdk/testing/testbed";
import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { MatDialogRef } from "@angular/material/dialog";
import { MatTableHarness } from "@angular/material/table/testing";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { screen } from "@testing-library/angular";
import { of } from "rxjs";
import { clearQueryClient, fromPartial } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { UtilService } from "../../core/service/util.service";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { KlantenService } from "../../klanten/klanten.service";
import { DialogWrite } from "../../shared/dialog/dialog-write";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakDialogService } from "../zaak-dialog.service";
import { ZakenService } from "../zaken.service";
import { ZaakBetrokkeneListComponent } from "./zaak-betrokkene-list.component";

const makeZaak = (
  fields: Partial<GeneratedType<"RestZaak">> = {},
): GeneratedType<"RestZaak"> =>
  fromPartial<GeneratedType<"RestZaak">>({
    uuid: "fake-zaak-uuid",
    zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
      uuid: "fake-zaaktype-uuid",
    }),
    rechten: fromPartial<GeneratedType<"RestZaakRechten">>({
      canVerwijderenBetrokkene: true,
    }),
    ...fields,
  });

const makeBetrokkene = (
  fields: Partial<GeneratedType<"RestZaakBetrokkene">> = {},
): GeneratedType<"RestZaakBetrokkene"> =>
  fromPartial<GeneratedType<"RestZaakBetrokkene">>({
    rolid: "fake-rol-id",
    roltype: "fakeRoltype",
    roltoelichting: "fakeRoltoelichting",
    type: "NATUURLIJK_PERSOON",
    identificatieType: "BSN",
    bsn: "123456789",
    ...fields,
  });

describe(ZaakBetrokkeneListComponent.name, () => {
  let fixture: ComponentFixture<ZaakBetrokkeneListComponent>;
  let component: ZaakBetrokkeneListComponent;
  let loader: HarnessLoader;
  let zakenService: ZakenService;
  let klantenService: KlantenService;
  let utilService: UtilService;
  let dialogRef: MatDialogRef<unknown>;
  let openOntkoppelBetrokkeneSpy: jest.Mock;

  const fakeZaak = makeZaak();

  afterEach(() => {
    clearQueryClient();
    jest.clearAllMocks();
  });

  beforeEach(async () => {
    dialogRef = fromPartial<MatDialogRef<unknown>>({
      afterClosed: jest.fn().mockReturnValue(of(undefined)),
    });
    openOntkoppelBetrokkeneSpy = jest.fn().mockReturnValue(dialogRef);

    await TestBed.configureTestingModule({
      imports: [ZaakBetrokkeneListComponent, NoopAnimationsModule],
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr(), withInterceptorsFromDi()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
        {
          provide: ZaakDialogService,
          useValue: { openOntkoppelBetrokkene: openOntkoppelBetrokkeneSpy },
        },
      ],
    }).compileComponents();

    zakenService = TestBed.inject(ZakenService);
    klantenService = TestBed.inject(KlantenService);
    utilService = TestBed.inject(UtilService);
    jest.spyOn(utilService, "openSnackbar").mockImplementation();

    testQueryClient.setQueryData(
      zakenService.listBetrokkenenVoorZaakQuery(fakeZaak.uuid).queryKey,
      [makeBetrokkene()],
    );

    fixture = TestBed.createComponent(ZaakBetrokkeneListComponent);
    fixture.componentRef.setInput("zaak", fakeZaak);
    fixture.detectChanges();
    component = fixture.componentInstance;
    loader = TestbedHarnessEnvironment.loader(fixture);
  });

  describe("table rendering", () => {
    it("renders the betrokkenen fetched for the zaak", async () => {
      const table = await loader.getHarness(MatTableHarness);
      const rows = await table.getRows();
      expect(rows.length).toBe(1);
    });

    it("renders the roltype of the fetched betrokkene", async () => {
      const table = await loader.getHarness(MatTableHarness);
      const rows = await table.getRows();
      const cellText = await rows[0].getCellTextByColumnName();
      expect(cellText.roltype).toBe("fakeRoltype");
    });
  });

  describe("gegevens ophalen button", () => {
    it("is enabled for a company betrokkene with a kvk nummer", () => {
      testQueryClient.setQueryData(
        zakenService.listBetrokkenenVoorZaakQuery(fakeZaak.uuid).queryKey,
        [
          makeBetrokkene({
            type: "NIET_NATUURLIJK_PERSOON",
            identificatieType: "VN",
            vestigingsnummer: "11112222",
            kvkNummer: "87654321",
          }),
        ],
      );
      fixture.detectChanges();

      expect(
        screen.getByRole("button", {
          name: "actie.betrokkene.gegevens.ophalen",
        }),
      ).toBeEnabled();
    });
  });

  describe("betrokkeneGegevensOphalen", () => {
    it("fetches and formats the naam and geboortedatum for a natuurlijk persoon", async () => {
      const betrokkene = makeBetrokkene({
        type: "NATUURLIJK_PERSOON",
        temporaryPersonId: "fake-temporary-person-id",
      });
      testQueryClient.setQueryData(
        klantenService.readPersoon(
          betrokkene.temporaryPersonId!,
          fakeZaak.zaaktype.uuid,
        ).queryKey,
        fromPartial<GeneratedType<"RestPersoon">>({
          naam: "fakeNaam",
          geboortedatum: "2000-01-01",
        }),
      );

      await component["betrokkeneGegevensOphalen"](betrokkene);

      expect(component["betrokkeneGegevens"]().get(betrokkene)).toContain(
        "fakeNaam",
      );
    });

    it("sets a placeholder for organisatorische eenheid and medewerker betrokkenen", async () => {
      const betrokkene = makeBetrokkene({ type: "MEDEWERKER" });

      await component["betrokkeneGegevensOphalen"](betrokkene);

      expect(component["betrokkeneGegevens"]().get(betrokkene)).toBe("-");
    });

    it("fetches the profiles of a vestiging and shows the name, type and bezoekadres", async () => {
      const translateService = TestBed.inject(TranslateService);
      translateService.setTranslation("nl", {
        hoofdvestiging: "Hoofdvestiging",
      });
      translateService.use("nl");
      const betrokkene = makeBetrokkene({
        type: "VESTIGING",
        identificatieType: "VN",
        vestigingsnummer: "fake-vestigingsnummer",
        kvkNummer: "fake-kvk-nummer",
      });
      testQueryClient.setQueryData(
        klantenService.readVestigingsprofiel("fake-vestigingsnummer").queryKey,
        fromPartial<GeneratedType<"RestBedrijfsprofiel">>({
          eersteHandelsnaam: "fakeHandelsnaam",
          type: "HOOFDVESTIGING",
          adressen: [
            fromPartial<GeneratedType<"RestBedrijfAdres">>({
              type: "correspondentieadres",
              volledigAdres: "Postbus 1, 1234AB fakePlaats",
            }),
            fromPartial<GeneratedType<"RestBedrijfAdres">>({
              type: "bezoekadres",
              volledigAdres: "fakeStraat 1, 1234AB fakePlaats",
            }),
          ],
        }),
      );

      await component["betrokkeneGegevensOphalen"](betrokkene);

      expect(component["betrokkeneGegevens"]().get(betrokkene)).toBe(
        "fakeHandelsnaam,\nHoofdvestiging,\nfakeStraat 1, 1234AB fakePlaats",
      );
    });

    it("fetches the profiles of a rechtspersoon and shows the name, type rechtspersoon and bezoekadres", async () => {
      const translateService = TestBed.inject(TranslateService);
      translateService.setTranslation("nl", {
        rechtspersoon: "Rechtspersoon",
      });
      translateService.use("nl");
      const betrokkene = makeBetrokkene({
        type: "NIET_NATUURLIJK_PERSOON",
        identificatieType: "RSIN",
        kvkNummer: "fake-kvk-nummer",
      });
      testQueryClient.setQueryData(
        klantenService.readBasisprofiel("fake-kvk-nummer").queryKey,
        fromPartial<GeneratedType<"RestBedrijfsprofiel">>({
          naam: "fakeNaam",
          adressen: [
            fromPartial<GeneratedType<"RestBedrijfAdres">>({
              type: "bezoekadres",
              volledigAdres: "fakeStraat 1, 1234AB fakePlaats",
            }),
          ],
        }),
      );

      await component["betrokkeneGegevensOphalen"](betrokkene);

      expect(component["betrokkeneGegevens"]().get(betrokkene)).toBe(
        "fakeNaam,\nRechtspersoon,\nfakeStraat 1, 1234AB fakePlaats",
      );
    });

    it("does not append an adres when the bedrijf has none", async () => {
      const betrokkene = makeBetrokkene({
        type: "NIET_NATUURLIJK_PERSOON",
        identificatieType: "VN",
        vestigingsnummer: "11112222",
        kvkNummer: "87654321",
      });
      testQueryClient.setQueryData(
        klantenService.readVestigingsprofiel("11112222").queryKey,
        fromPartial<GeneratedType<"RestBedrijfsprofiel">>({
          eersteHandelsnaam: "fakeBedrijfNaam",
          type: "HOOFDVESTIGING",
          adressen: null,
        }),
      );

      await component["betrokkeneGegevensOphalen"](betrokkene);

      expect(component["betrokkeneGegevens"]().get(betrokkene)).toBe(
        "fakeBedrijfNaam,\nhoofdvestiging",
      );
    });
  });

  describe("deleteBetrokkene", () => {
    function ontkoppelenWithReden(reden: string) {
      component["deleteBetrokkene"](makeBetrokkene({ rolid: "fake-rol-id" }));
      const write = openOntkoppelBetrokkeneSpy.mock.calls.at(
        -1,
      )![1] as DialogWrite<string>;
      return write.mutateAsync(reden);
    }

    it("ontkoppelt the betrokkene by its rol with the entered reden", async () => {
      void ontkoppelenWithReden("fake-reden");
      await new Promise(requestAnimationFrame);

      const request = TestBed.inject(HttpTestingController).expectOne(
        "/rest/zaken/betrokkene/fake-rol-id",
      );
      expect(request.request.method).toBe("DELETE");
      expect(request.request.body).toEqual({ reden: "fake-reden" });
      request.flush(fakeZaak);
    });

    it("confirms the ontkoppelen to the user once the server is done", async () => {
      const ontkoppeld = ontkoppelenWithReden("fake-reden");
      await new Promise(requestAnimationFrame);
      TestBed.inject(HttpTestingController)
        .expectOne("/rest/zaken/betrokkene/fake-rol-id")
        .flush(fakeZaak);
      await ontkoppeld;

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.betrokkene.ontkoppelen.uitgevoerd",
        expect.anything(),
      );
    });

    it("leaves the cached zaak to the mutation, which answers with it", () => {
      const cacheZaakSpy = jest.spyOn(zakenService, "cacheZaak");
      jest
        .spyOn(dialogRef, "afterClosed")
        .mockReturnValue(
          of(fromPartial<GeneratedType<"RestZaak">>({ uuid: fakeZaak.uuid })),
        );

      component["deleteBetrokkene"](makeBetrokkene());

      expect(cacheZaakSpy).not.toHaveBeenCalled();
    });

    it("does nothing when the dialog is cancelled", () => {
      jest.spyOn(dialogRef, "afterClosed").mockReturnValue(of(undefined));

      component["deleteBetrokkene"](makeBetrokkene());

      expect(utilService.openSnackbar).not.toHaveBeenCalled();
    });

    it("reports a failing ontkoppelen and keeps the dialog from confirming it", async () => {
      const foutAfhandelen = jest
        .spyOn(TestBed.inject(FoutAfhandelingService), "foutAfhandelen")
        .mockImplementation();

      const ontkoppelen = ontkoppelenWithReden("fake-reden");
      await new Promise(requestAnimationFrame);
      TestBed.inject(HttpTestingController)
        .expectOne("/rest/zaken/betrokkene/fake-rol-id")
        .flush(null, { status: 400, statusText: "Bad Request" });

      await expect(ontkoppelen).rejects.toBeDefined();
      expect(foutAfhandelen).toHaveBeenCalled();
    });
  });
});
