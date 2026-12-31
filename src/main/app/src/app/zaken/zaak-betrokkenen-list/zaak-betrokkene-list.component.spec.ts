/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { fromPartial, required } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { UtilService } from "../../core/service/util.service";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { KlantenService } from "../../klanten/klanten.service";
import { DialogWrite } from "../../shared/dialog/dialog-write";
import { GeneratedType } from "../../shared/utils/generated-types";
import { BetrokkeneIdentificatie } from "../model/betrokkeneIdentificatie";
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
  const user = userEvent.setup();
  const fakeZaak = makeZaak();

  async function renderBetrokkenen({
    betrokkene = makeBetrokkene(),
    persoon,
    bedrijf,
    dialogResult,
  }: {
    betrokkene?: GeneratedType<"RestZaakBetrokkene">;
    persoon?: Partial<GeneratedType<"RestPersoon">>;
    bedrijf?: Partial<GeneratedType<"RestBedrijf">>;
    dialogResult?: GeneratedType<"RestZaak">;
  } = {}) {
    const openOntkoppelBetrokkene = jest.fn().mockReturnValue(
      fromPartial<MatDialogRef<unknown>>({
        afterClosed: () => of(dialogResult),
      }),
    );

    await render(ZaakBetrokkeneListComponent, {
      inputs: { zaak: fakeZaak },
      providers: [
        provideTranslateService(),
        { provide: ZaakDialogService, useValue: { openOntkoppelBetrokkene } },
      ],
      configureTestBed: (testBed) => {
        const klantenService = testBed.inject(KlantenService);
        jest
          .spyOn(testBed.inject(UtilService), "openSnackbar")
          .mockImplementation();
        testQueryClient.setQueryData(
          testBed
            .inject(ZakenService)
            .listBetrokkenenVoorZaakQuery(fakeZaak.uuid).queryKey,
          [betrokkene],
        );
        if (persoon) {
          testQueryClient.setQueryData(
            klantenService.readPersoon(
              required(betrokkene.temporaryPersonId, "temporaryPersonId"),
              fakeZaak.zaaktype.uuid,
            ).queryKey,
            fromPartial<GeneratedType<"RestPersoon">>(persoon),
          );
        }
        if (bedrijf) {
          testQueryClient.setQueryData(
            klantenService.readBedrijf(new BetrokkeneIdentificatie(betrokkene))
              .queryKey,
            fromPartial<GeneratedType<"RestBedrijf">>(bedrijf),
          );
        }
      },
    });

    return { openOntkoppelBetrokkene };
  }

  const gegevensOphalenButton = () =>
    screen.getByRole("button", { name: "actie.betrokkene.gegevens.ophalen" });

  describe("table rendering", () => {
    it("renders the betrokkenen fetched for the zaak", async () => {
      await renderBetrokkenen();

      const [, ...betrokkeneRows] = screen.getAllByRole("row");
      expect(betrokkeneRows).toHaveLength(1);
      expect(betrokkeneRows[0]).toHaveTextContent("123456789");
    });

    it("renders the roltype of the fetched betrokkene", async () => {
      await renderBetrokkenen();

      expect(
        screen.getByRole("cell", { name: "fakeRoltype" }),
      ).toBeInTheDocument();
    });
  });

  describe("gegevens ophalen button", () => {
    it("is enabled for a company betrokkene with a kvk nummer", async () => {
      await renderBetrokkenen({
        betrokkene: makeBetrokkene({
          type: "NIET_NATUURLIJK_PERSOON",
          identificatieType: "VN",
          vestigingsnummer: "11112222",
          kvkNummer: "87654321",
        }),
      });

      expect(gegevensOphalenButton()).toBeEnabled();
    });
  });

  describe("betrokkeneGegevensOphalen", () => {
    it("fetches and formats the naam and geboortedatum for a natuurlijk persoon", async () => {
      await renderBetrokkenen({
        betrokkene: makeBetrokkene({
          type: "NATUURLIJK_PERSOON",
          temporaryPersonId: "fake-temporary-person-id",
        }),
        persoon: { naam: "fakeNaam", geboortedatum: "2000-01-01" },
      });

      await user.click(gegevensOphalenButton());

      expect(
        await screen.findByText("fakeNaam, 01/01/2000"),
      ).toBeInTheDocument();
    });

    it("sets a placeholder for organisatorische eenheid and medewerker betrokkenen", async () => {
      await renderBetrokkenen({
        betrokkene: makeBetrokkene({ type: "MEDEWERKER" }),
      });

      await user.click(gegevensOphalenButton());

      expect(await screen.findByText("-")).toBeInTheDocument();
    });

    it.each(["NIET_NATUURLIJK_PERSOON", "VESTIGING"] as const)(
      "fetches and formats the naam and adres for a %s",
      async (type) => {
        await renderBetrokkenen({
          betrokkene: makeBetrokkene({
            type,
            identificatieType: "VN",
            vestigingsnummer: "11112222",
            kvkNummer: "87654321",
          }),
          bedrijf: {
            naam: "fakeBedrijfNaam",
            adres: fromPartial<GeneratedType<"RestBedrijfAdres">>({
              volledigAdres: "fakeStraat 1, 1234AB fakePlaats",
            }),
          },
        });

        await user.click(gegevensOphalenButton());

        expect(
          await screen.findByText(
            "fakeBedrijfNaam, fakeStraat 1, 1234AB fakePlaats",
          ),
        ).toBeInTheDocument();
      },
    );

    it("does not append an adres when the bedrijf has none", async () => {
      await renderBetrokkenen({
        betrokkene: makeBetrokkene({
          type: "NIET_NATUURLIJK_PERSOON",
          identificatieType: "VN",
          vestigingsnummer: "11112222",
          kvkNummer: "87654321",
        }),
        bedrijf: { naam: "fakeBedrijfNaam", adres: null },
      });

      await user.click(gegevensOphalenButton());

      expect(await screen.findByText("fakeBedrijfNaam")).toBeInTheDocument();
    });
  });

  describe("deleteBetrokkene", () => {
    async function openOntkoppelen(dialogResult?: GeneratedType<"RestZaak">) {
      const { openOntkoppelBetrokkene } = await renderBetrokkenen({
        dialogResult,
      });
      await user.click(
        screen.getByRole("button", { name: "actie.betrokkene.ontkoppelen" }),
      );
      expect(openOntkoppelBetrokkene).toHaveBeenCalledTimes(1);
      const [, write] = required(
        openOntkoppelBetrokkene.mock.lastCall,
        "dialog call",
      ) as [betrokkene: unknown, write: DialogWrite<string>];
      return { write };
    }

    function ontkoppelRequest() {
      return waitFor(() =>
        TestBed.inject(HttpTestingController).expectOne(
          "/rest/zaken/betrokkene/fake-rol-id",
        ),
      );
    }

    it("ontkoppelt the betrokkene by its rol with the entered reden", async () => {
      const { write } = await openOntkoppelen();

      void write.mutateAsync("fake-reden");

      const { request } = await ontkoppelRequest();
      expect(request.method).toBe("DELETE");
      expect(request.body).toEqual({ reden: "fake-reden" });
    });

    it("confirms the ontkoppelen to the user once the server is done", async () => {
      const { write } = await openOntkoppelen();

      const ontkoppeld = write.mutateAsync("fake-reden");
      (await ontkoppelRequest()).flush(fakeZaak);
      await ontkoppeld;

      expect(TestBed.inject(UtilService).openSnackbar).toHaveBeenCalledWith(
        "msg.betrokkene.ontkoppelen.uitgevoerd",
        expect.anything(),
      );
    });

    it("leaves the cached zaak to the mutation, which answers with it", async () => {
      const cacheZaak = jest.spyOn(ZakenService.prototype, "cacheZaak");

      await openOntkoppelen(
        fromPartial<GeneratedType<"RestZaak">>({ uuid: fakeZaak.uuid }),
      );

      expect(cacheZaak).not.toHaveBeenCalled();
    });

    it("does nothing when the dialog is cancelled", async () => {
      await openOntkoppelen(undefined);

      expect(TestBed.inject(UtilService).openSnackbar).not.toHaveBeenCalled();
    });

    it("reports a failing ontkoppelen and keeps the dialog from confirming it", async () => {
      const { write } = await openOntkoppelen();
      const foutAfhandelen = jest
        .spyOn(TestBed.inject(FoutAfhandelingService), "foutAfhandelen")
        .mockImplementation();

      const ontkoppelen = write.mutateAsync("fake-reden");
      (await ontkoppelRequest()).flush(null, {
        status: 400,
        statusText: "Bad Request",
      });

      await expect(ontkoppelen).rejects.toBeDefined();
      expect(foutAfhandelen).toHaveBeenCalled();
    });
  });
});
