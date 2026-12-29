/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TestBed } from "@angular/core/testing";
import { MatSidenav } from "@angular/material/sidenav";
import { Router } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import {
  ComponentInput,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { Subject } from "rxjs";
import { ConfiguratieService } from "src/app/configuratie/configuratie.service";
import { UtilService } from "src/app/core/service/util.service";
import { toPickedDate } from "src/app/date-time";
import { GeneratedType } from "src/app/shared/utils/generated-types";
import { createQueryOptions, fromPartial, required } from "src/test-helpers";
import { testQueryClient } from "../../../../../setupJest";
import { KlantenService } from "../../klanten.service";
import { FormCommunicatieService } from "../form-communicatie-service";
import { PersoonZoekComponent } from "./persoon-zoek.component";

const fakePersoon = fromPartial<GeneratedType<"RestPersoon">>({
  bsn: "999990408",
  naam: "fakeNaam",
  temporaryPersonId: "fakeTemporaryPersonId",
});

describe(PersoonZoekComponent.name, () => {
  const user = userEvent.setup();

  async function renderPersoonZoek(
    inputs: ComponentInput<PersoonZoekComponent> = {},
    searchResult: Partial<GeneratedType<"RestResultaatRestPersoon">> = {},
  ) {
    const itemSelected = new Subject<{
      selected: boolean;
      uuid: string | null;
    }>();
    const notifyItemSelected = jest.fn();
    const onPersoon = jest.fn();
    const listPersonen = jest
      .fn()
      .mockReturnValue(
        createQueryOptions(
          fromPartial<GeneratedType<"RestResultaatRestPersoon">>(searchResult),
        ),
      );

    const { fixture, rerender } = await render(PersoonZoekComponent, {
      inputs,
      on: { persoon: onPersoon },
      providers: [
        provideTranslateService(),
        { provide: UtilService, useValue: {} },
        {
          provide: FormCommunicatieService,
          useValue: {
            itemSelected$: itemSelected.asObservable(),
            notifyItemSelected,
          },
        },
      ],
      configureTestBed: (testBed) => {
        const klantenService = testBed.inject(KlantenService);
        testQueryClient.setQueryData(
          klantenService.getPersonenParameters().queryKey,
          [
            {
              bsn: "REQ",
              geboortedatum: "OPT",
              gemeenteVanInschrijving: "NON",
              geslachtsnaam: "NON",
              huisnummer: "NON",
              postcode: "NON",
              straat: "NON",
              voornamen: "NON",
              voorvoegsel: "NON",
            },
          ],
        );
        jest
          .spyOn(klantenService, "listPersonen")
          .mockImplementation(listPersonen);
        jest
          .spyOn(testBed.inject(ConfiguratieService), "readGemeenteCode")
          .mockReturnValue({
            ...createQueryOptions("1234"),
            queryKey: ["/rest/configuratie/gemeente/code"],
          } as never);
      },
    });

    return {
      component: fixture.componentInstance,
      rerender,
      itemSelected,
      notifyItemSelected,
      onPersoon,
      listPersonen,
    };
  }

  const bsnField = () => screen.getByRole("spinbutton", { name: "Bsn" });
  const zoekenButton = () =>
    screen.getByRole("button", { name: "actie.zoeken" });

  async function searchByBsn(bsn = "999990408") {
    await user.type(bsnField(), bsn);
    await user.click(zoekenButton());
  }

  const findResultRow = () => screen.findByRole("row", { name: /999990408/ });
  const queryResultRow = () => screen.queryByRole("row", { name: /999990408/ });

  async function clickInResultRow(name: string) {
    await user.click(
      within(await findResultRow()).getByRole("button", { name }),
    );
  }

  describe(PersoonZoekComponent.prototype.zoekPersonen.name, () => {
    const inputs = { zaaktypeUUID: "test-zaaktype-uuid" };

    it(`should call the ${KlantenService.prototype.listPersonen.name}`, async () => {
      const { component, listPersonen } = await renderPersoonZoek(inputs);

      component.zoekPersonen();

      await waitFor(() =>
        expect(listPersonen).toHaveBeenCalledWith(
          expect.any(Object),
          "test-zaaktype-uuid",
        ),
      );
    });

    it("should pass the fields in the request when the form is valid", async () => {
      const { listPersonen } = await renderPersoonZoek(inputs);

      await searchByBsn();

      expect(listPersonen).toHaveBeenCalledWith(
        expect.objectContaining({ bsn: "999990408" }),
        "test-zaaktype-uuid",
      );
    });

    it("should disabled all 'NON' fields when a 'REQ' field is filled", async () => {
      await renderPersoonZoek(inputs);
      const fields = [
        "Voornamen",
        "Voorvoegsel",
        "Geslachtsnaam",
        "Postcode",
        "Huisnummer",
        "Straat",
        "Gemeente-van-inschrijving",
      ].map((label) => screen.getByLabelText(label));
      fields.forEach((field) => expect(field).toBeEnabled());

      await user.type(bsnField(), "999990408");

      fields.forEach((field) => expect(field).toBeDisabled());
    });

    it("should not disable all 'OPT' fields when a 'REQ' field is filled", async () => {
      await renderPersoonZoek(inputs);

      await user.type(bsnField(), "999990408");

      expect(screen.getByLabelText("Geboortedatum")).toBeEnabled();
    });

    it("should extract gemeenteVanInschrijving code when it is an object", async () => {
      const { component, listPersonen } = await renderPersoonZoek(inputs);
      component.formGroup.controls.gemeenteVanInschrijving.setValue({
        code: "0344",
      });

      component.zoekPersonen();

      await waitFor(() =>
        expect(listPersonen).toHaveBeenCalledWith(
          expect.objectContaining({ gemeenteVanInschrijving: "0344" }),
          "test-zaaktype-uuid",
        ),
      );
    });

    it("searches with the geboortedatum as a date without a time", async () => {
      const { component, listPersonen } = await renderPersoonZoek(inputs);
      component.formGroup.controls.geboortedatum.setValue(
        toPickedDate("1990-05-17"),
      );

      component.zoekPersonen();

      await waitFor(() =>
        expect(listPersonen).toHaveBeenCalledWith(
          expect.objectContaining({ geboortedatum: "1990-05-17" }),
          "test-zaaktype-uuid",
        ),
      );
    });

    it("should pass gemeenteVanInschrijving as string when it is a string", async () => {
      const { component, listPersonen } = await renderPersoonZoek(inputs);
      component.formGroup.controls.gemeenteVanInschrijving.setValue("1234");

      component.zoekPersonen();

      await waitFor(() =>
        expect(listPersonen).toHaveBeenCalledWith(
          expect.objectContaining({ gemeenteVanInschrijving: "1234" }),
          "test-zaaktype-uuid",
        ),
      );
    });
  });

  describe("the zaaktype of the search", () => {
    it("searches with the given zaaktypeUUID when the user searches", async () => {
      const { listPersonen } = await renderPersoonZoek({
        zaaktypeUUID: "fakeZaaktypeUuid",
      });

      await searchByBsn();

      expect(listPersonen).toHaveBeenCalledWith(
        expect.objectContaining({ bsn: "999990408" }),
        "fakeZaaktypeUuid",
      );
    });

    it("searches with an empty zaaktype UUID when no zaaktypeUUID is given", async () => {
      const { listPersonen } = await renderPersoonZoek();

      await searchByBsn();

      expect(listPersonen).toHaveBeenCalledWith(
        expect.objectContaining({ bsn: "999990408" }),
        "",
      );
    });

    it("searches with the new zaaktypeUUID after the zaaktypeUUID changes", async () => {
      const { rerender, listPersonen } = await renderPersoonZoek({
        zaaktypeUUID: "fakeZaaktypeUuid",
      });
      await rerender({
        inputs: { zaaktypeUUID: "fakeOtherZaaktypeUuid" },
        partialUpdate: true,
      });

      await searchByBsn();

      expect(listPersonen).toHaveBeenCalledWith(
        expect.objectContaining({ bsn: "999990408" }),
        "fakeOtherZaaktypeUuid",
      );
    });
  });

  describe("the bsn field", () => {
    it("does not accept letters", async () => {
      await renderPersoonZoek();

      await user.type(bsnField(), "abc");

      expect(bsnField()).toHaveValue(null);
    });

    it("searches with the bsn including its leading zero", async () => {
      const { listPersonen } = await renderPersoonZoek();

      await searchByBsn("012345672");

      expect(listPersonen).toHaveBeenCalledWith(
        expect.objectContaining({ bsn: "012345672" }),
        "",
      );
    });
  });

  describe("the search button", () => {
    it("is disabled while the form is empty", async () => {
      await renderPersoonZoek();

      expect(zoekenButton()).toBeDisabled();
    });

    it("is disabled for a BSN that fails the elfproef", async () => {
      await renderPersoonZoek();

      await user.type(bsnField(), "999990409");

      expect(zoekenButton()).toBeDisabled();
    });

    it("is disabled while blockSearch is set, even when the form is valid", async () => {
      const { rerender } = await renderPersoonZoek();
      await user.type(bsnField(), "999990408");
      expect(zoekenButton()).toBeEnabled();

      await rerender({ inputs: { blockSearch: true }, partialUpdate: true });

      expect(zoekenButton()).toBeDisabled();
    });
  });

  describe("a search without a persoon to show", () => {
    it("shows the error message of the search", async () => {
      await renderPersoonZoek(
        {},
        { resultaten: [], foutmelding: "fakeFoutmelding" },
      );

      await searchByBsn();

      expect(await screen.findByText("fakeFoutmelding")).toBeInTheDocument();
      expect(
        screen.queryByText("msg.geen.gegevens.gevonden"),
      ).not.toBeInTheDocument();
    });

    it("says that nothing was found", async () => {
      const { listPersonen } = await renderPersoonZoek({}, { resultaten: [] });

      await searchByBsn();

      expect(listPersonen).toHaveBeenCalledWith(
        expect.objectContaining({ bsn: "999990408" }),
        "",
      );
      expect(
        await screen.findByText("msg.geen.gegevens.gevonden"),
      ).toBeInTheDocument();
    });
  });

  describe("when the persoon can be selected", () => {
    async function renderSelectable(
      inputs: ComponentInput<PersoonZoekComponent> = {},
    ) {
      const { itemSelected, notifyItemSelected, onPersoon } =
        await renderPersoonZoek(
          { isSelectable: true, ...inputs },
          { resultaten: [fakePersoon] },
        );
      await searchByBsn();
      expect(await findResultRow()).toBeInTheDocument();
      return { itemSelected, notifyItemSelected, onPersoon };
    }

    it("emits the persoon and clears the results when the user selects a persoon", async () => {
      const { onPersoon } = await renderSelectable();

      await clickInResultRow("actie.selecteren");

      expect(onPersoon).toHaveBeenCalledWith(fakePersoon);
      expect(queryResultRow()).not.toBeInTheDocument();
      expect(bsnField()).toHaveValue(null);
    });

    describe("without syncEnabled", () => {
      it("does not notify the other search forms when the user selects a persoon", async () => {
        const { onPersoon, notifyItemSelected } = await renderSelectable();

        await clickInResultRow("actie.selecteren");

        expect(onPersoon).toHaveBeenCalled();
        expect(notifyItemSelected).not.toHaveBeenCalled();
      });

      it("keeps its results when another search form selects an item", async () => {
        const { itemSelected } = await renderSelectable();

        itemSelected.next({ selected: true, uuid: "fakeOtherFormUuid" });

        expect(await findResultRow()).toBeInTheDocument();
      });
    });

    describe("with syncEnabled", () => {
      it("notifies the other search forms when the user selects a persoon", async () => {
        const { notifyItemSelected } = await renderSelectable({
          syncEnabled: true,
        });

        await clickInResultRow("actie.selecteren");

        expect(notifyItemSelected).toHaveBeenCalledWith(expect.any(String));
      });

      it("clears its results and form when another search form selects an item", async () => {
        const { itemSelected } = await renderSelectable({ syncEnabled: true });

        itemSelected.next({ selected: true, uuid: "fakeOtherFormUuid" });

        await waitFor(() => expect(queryResultRow()).not.toBeInTheDocument());
        expect(bsnField()).toHaveValue(null);
      });

      it("keeps its results when it was itself the search form that selected an item", async () => {
        const { itemSelected, notifyItemSelected } = await renderSelectable({
          syncEnabled: true,
        });
        await clickInResultRow("actie.selecteren");
        const [ownUuid] = required(
          notifyItemSelected.mock.lastCall,
          "last call",
        );
        await searchByBsn();
        expect(await findResultRow()).toBeInTheDocument();

        itemSelected.next({ selected: true, uuid: ownUuid });

        expect(await findResultRow()).toBeInTheDocument();
      });

      it("keeps its results when another search form clears its selection", async () => {
        const { itemSelected } = await renderSelectable({ syncEnabled: true });

        itemSelected.next({ selected: false, uuid: "fakeOtherFormUuid" });

        expect(await findResultRow()).toBeInTheDocument();
      });
    });
  });

  describe("when the persoon cannot be selected", () => {
    async function searchPersoon(
      inputs: ComponentInput<PersoonZoekComponent> = {},
    ) {
      await renderPersoonZoek(inputs, { resultaten: [fakePersoon] });
      const navigate = jest
        .spyOn(TestBed.inject(Router), "navigate")
        .mockResolvedValue(true);
      await searchByBsn();
      return { navigate };
    }

    it("offers to view the persoon instead of selecting it", async () => {
      await searchPersoon();

      const resultRow = await findResultRow();
      expect(
        within(resultRow).getByRole("button", {
          name: "actie.persoon.bekijken",
        }),
      ).toBeInTheDocument();
      expect(
        within(resultRow).queryByRole("button", { name: "actie.selecteren" }),
      ).not.toBeInTheDocument();
    });

    it("closes the side navigation and opens the persoon page when the user views a persoon", async () => {
      const sideNav = fromPartial<MatSidenav>({ close: jest.fn() });
      const { navigate } = await searchPersoon({ sideNav });

      await clickInResultRow("actie.persoon.bekijken");

      expect(sideNav.close).toHaveBeenCalled();
      expect(navigate).toHaveBeenCalledWith([
        "/persoon/",
        "fakeTemporaryPersonId",
      ]);
    });

    it("opens the persoon page when the user views a persoon without a side navigation", async () => {
      const { navigate } = await searchPersoon();

      await clickInResultRow("actie.persoon.bekijken");

      expect(navigate).toHaveBeenCalledWith([
        "/persoon/",
        "fakeTemporaryPersonId",
      ]);
    });
  });

  describe("brpGemeenten effect", () => {
    it("should auto-set gemeenteVanInschrijving when exactly one gemeente is returned", async () => {
      const { component } = await renderPersoonZoek({
        zaaktypeUUID: "test-zaaktype-uuid",
      });

      testQueryClient.setQueryData(
        TestBed.inject(KlantenService).listAuthorisedBrpGemeenten().queryKey,
        [{ code: "0344", naam: "Utrecht" }],
      );

      await waitFor(() =>
        expect(
          component.formGroup.controls.gemeenteVanInschrijving.value,
        ).toEqual({ code: "0344", naam: "Utrecht" }),
      );
    });
  });
});
