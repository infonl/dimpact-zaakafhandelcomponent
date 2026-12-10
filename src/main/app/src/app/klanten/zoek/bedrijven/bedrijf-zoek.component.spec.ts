/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ComponentFixture, TestBed } from "@angular/core/testing";
import { MatSidenav } from "@angular/material/sidenav";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { provideRouter, Router } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { render, screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { Subject } from "rxjs";
import { createQueryOptions, fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../../setupJest";
import { UtilService } from "src/app/core/service/util.service";
import { GeneratedType } from "src/app/shared/utils/generated-types";
import { KlantenService } from "../../klanten.service";
import { FormCommunicatieService } from "../form-communicatie-service";
import { BedrijfZoekComponent } from "./bedrijf-zoek.component";

const fakeBedrijf = fromPartial<GeneratedType<"RestBedrijf">>({
  naam: "fakeBedrijfsnaam",
  kvkNummer: "12345678",
  vestigingsnummer: "000012345678",
  identificatieType: "VN",
});

describe(BedrijfZoekComponent.name, () => {
  const user = userEvent.setup();

  let fixture: ComponentFixture<BedrijfZoekComponent>;
  let listBedrijven: jest.Mock;
  let itemSelected: Subject<{ selected: boolean; uuid: string | null }>;
  let notifyItemSelected: jest.Mock;
  let navigate: jest.SpyInstance;

  async function setup({
    syncEnabled,
    sideNav,
    onBedrijf,
    result = { resultaten: [fakeBedrijf] },
  }: {
    syncEnabled?: boolean;
    sideNav?: MatSidenav;
    onBedrijf?: (bedrijf: GeneratedType<"RestBedrijf">) => void;
    result?: Partial<GeneratedType<"RestResultaatRestBedrijf">>;
  } = {}) {
    listBedrijven = jest
      .fn()
      .mockReturnValue(
        createQueryOptions(
          fromPartial<GeneratedType<"RestResultaatRestBedrijf">>(result),
        ),
      );
    itemSelected = new Subject();
    notifyItemSelected = jest.fn();

    const rendered = await render(BedrijfZoekComponent, {
      inputs: {
        ...(syncEnabled !== undefined && { syncEnabled }),
        ...(sideNav && { sideNav }),
        isSelectable: !!onBedrijf,
      },
      on: { ...(onBedrijf && { bedrijf: onBedrijf }) },
      imports: [NoopAnimationsModule],
      providers: [
        provideTranslateService(),
        provideQueryClient(testQueryClient),
        provideRouter([]),
        {
          provide: KlantenService,
          useValue: fromPartial<KlantenService>({ listBedrijven }),
        },
        {
          provide: UtilService,
          useValue: fromPartial<UtilService>({}),
        },
        {
          provide: FormCommunicatieService,
          useValue: fromPartial<FormCommunicatieService>({
            itemSelected$: itemSelected.asObservable(),
            notifyItemSelected,
          }),
        },
      ],
    });

    fixture = rendered.fixture;
    navigate = jest
      .spyOn(TestBed.inject(Router), "navigate")
      .mockResolvedValue(true);
  }

  function kvkNummerField() {
    return screen.getByRole("spinbutton", { name: "Kvknummer" });
  }

  function searchButton() {
    return screen.getByRole("button", { name: "actie.zoeken" });
  }

  async function searchByKvkNummer(kvkNummer = "12345678") {
    await user.type(kvkNummerField(), kvkNummer);
    fixture.detectChanges();
    await user.click(searchButton());
    await sleep();
    fixture.detectChanges();
    fixture.detectChanges();
  }

  function resultRow() {
    return screen.getByRole("row", { name: /fakeBedrijfsnaam/ });
  }

  function queryResultRow() {
    return screen.queryByRole("row", { name: /fakeBedrijfsnaam/ });
  }

  describe("searching for a bedrijf", () => {
    it("searches for bedrijven with the entered kvk-nummer and lists them", async () => {
      await setup();

      await searchByKvkNummer();

      expect(listBedrijven).toHaveBeenCalledWith(
        expect.objectContaining({ kvkNummer: "12345678" }),
      );
      expect(resultRow()).toBeInTheDocument();
    });

    it("disables the search button while blockSearch is set, even when the form is valid", async () => {
      await setup();
      fixture.componentRef.setInput("blockSearch", true);
      fixture.detectChanges();

      await user.type(kvkNummerField(), "12345678");
      fixture.detectChanges();

      expect(searchButton()).toBeDisabled();
    });
  });

  describe("the number fields", () => {
    it.each(["Kvknummer", "Vestigingsnummer", "Rsin"])(
      "does not accept letters in the %s field",
      async (name) => {
        await setup();
        const field = screen.getByRole("spinbutton", { name });

        await user.type(field, "abc");

        expect(field).toHaveValue(null);
      },
    );

    it("searches with the vestigingsnummer including its leading zeros", async () => {
      await setup();

      await user.type(
        screen.getByRole("spinbutton", { name: "Vestigingsnummer" }),
        "000012345678",
      );
      fixture.detectChanges();
      await user.click(searchButton());
      await sleep();

      expect(listBedrijven).toHaveBeenCalledWith(
        expect.objectContaining({ vestigingsnummer: "000012345678" }),
      );
    });
  });

  describe("the search button", () => {
    it("is disabled while the form is empty", async () => {
      await setup();

      expect(searchButton()).toBeDisabled();
    });

    it("is disabled for a kvk-nummer that is too short", async () => {
      await setup();

      await user.type(kvkNummerField(), "1234567");
      fixture.detectChanges();

      expect(searchButton()).toBeDisabled();
    });
  });

  describe("a search without a bedrijf to show", () => {
    it("shows the error message of the search", async () => {
      await setup({
        result: { resultaten: [], foutmelding: "fakeFoutmelding" },
      });

      await searchByKvkNummer();

      expect(screen.getByText("fakeFoutmelding")).toBeInTheDocument();
      expect(
        screen.queryByText("msg.geen.gegevens.gevonden"),
      ).not.toBeInTheDocument();
    });

    it("says that nothing was found", async () => {
      await setup({ result: { resultaten: [] } });

      await searchByKvkNummer();

      expect(
        screen.getByText("msg.geen.gegevens.gevonden"),
      ).toBeInTheDocument();
    });
  });

  describe("when the bedrijf can be selected", () => {
    const onBedrijf = jest.fn();

    it("emits the bedrijf and clears the results when the user selects a bedrijf", async () => {
      await setup({ onBedrijf });
      await searchByKvkNummer();

      await user.click(
        within(resultRow()).getByRole("button", { name: "actie.selecteren" }),
      );
      fixture.detectChanges();

      expect(onBedrijf).toHaveBeenCalledWith(fakeBedrijf);
      expect(queryResultRow()).not.toBeInTheDocument();
      expect(kvkNummerField()).toHaveValue(null);
    });

    describe("without syncEnabled", () => {
      it("does not notify the other search forms when the user selects a bedrijf", async () => {
        await setup({ onBedrijf });
        await searchByKvkNummer();

        await user.click(
          within(resultRow()).getByRole("button", {
            name: "actie.selecteren",
          }),
        );

        expect(notifyItemSelected).not.toHaveBeenCalled();
      });

      it("keeps its results when another search form selects an item", async () => {
        await setup({ onBedrijf });
        await searchByKvkNummer();

        itemSelected.next({ selected: true, uuid: "fakeOtherFormUuid" });
        fixture.detectChanges();

        expect(resultRow()).toBeInTheDocument();
      });
    });

    describe("with syncEnabled", () => {
      it("notifies the other search forms when the user selects a bedrijf", async () => {
        await setup({ syncEnabled: true, onBedrijf });
        await searchByKvkNummer();

        await user.click(
          within(resultRow()).getByRole("button", {
            name: "actie.selecteren",
          }),
        );

        expect(notifyItemSelected).toHaveBeenCalledWith(expect.any(String));
      });

      it("clears its results and form when another search form selects an item", async () => {
        await setup({ syncEnabled: true, onBedrijf });
        await searchByKvkNummer();

        itemSelected.next({ selected: true, uuid: "fakeOtherFormUuid" });
        fixture.detectChanges();

        expect(queryResultRow()).not.toBeInTheDocument();
        expect(kvkNummerField()).toHaveValue(null);
      });

      it("keeps its results when it was itself the search form that selected an item", async () => {
        await setup({ syncEnabled: true, onBedrijf });
        await searchByKvkNummer();

        await user.click(
          within(resultRow()).getByRole("button", {
            name: "actie.selecteren",
          }),
        );
        const [ownUuid] = notifyItemSelected.mock.lastCall!;
        await searchByKvkNummer();

        itemSelected.next({ selected: true, uuid: ownUuid });
        fixture.detectChanges();

        expect(resultRow()).toBeInTheDocument();
      });

      it("keeps its results when another search form clears its selection", async () => {
        await setup({ syncEnabled: true, onBedrijf });
        await searchByKvkNummer();

        itemSelected.next({ selected: false, uuid: "fakeOtherFormUuid" });
        fixture.detectChanges();

        expect(resultRow()).toBeInTheDocument();
      });
    });
  });

  describe("when the bedrijf cannot be selected", () => {
    it("offers to view the bedrijf instead of selecting it", async () => {
      await setup();
      await searchByKvkNummer();

      expect(
        within(resultRow()).getByRole("button", {
          name: "actie.bedrijf.bekijken",
        }),
      ).toBeInTheDocument();
      expect(
        within(resultRow()).queryByRole("button", {
          name: "actie.selecteren",
        }),
      ).not.toBeInTheDocument();
    });

    it("closes the side navigation and opens the vestiging page when the user views a bedrijf", async () => {
      const sideNav = fromPartial<MatSidenav>({ close: jest.fn() });
      await setup({ sideNav });
      await searchByKvkNummer();

      await user.click(
        within(resultRow()).getByRole("button", {
          name: "actie.bedrijf.bekijken",
        }),
      );

      expect(sideNav.close).toHaveBeenCalled();
      expect(navigate).toHaveBeenCalledWith([
        "/bedrijf",
        "12345678",
        "vestiging",
        "000012345678",
      ]);
    });

    it("opens the vestiging page when the user views a bedrijf without a side navigation", async () => {
      await setup();
      await searchByKvkNummer();

      await user.click(
        within(resultRow()).getByRole("button", {
          name: "actie.bedrijf.bekijken",
        }),
      );

      expect(navigate).toHaveBeenCalledWith([
        "/bedrijf",
        "12345678",
        "vestiging",
        "000012345678",
      ]);
    });
  });
});
