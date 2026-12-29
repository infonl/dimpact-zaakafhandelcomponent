/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { booleanAttribute, Component, input, output } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../../../setupJest";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { KlantGegevens } from "../../../model/klanten/klant-gegevens";
import { BedrijfZoekComponent } from "../../../zoek/bedrijven/bedrijf-zoek.component";
import { PersoonZoekComponent } from "../../../zoek/personen/persoon-zoek.component";
import { KlantKoppelBetrokkeneComponent } from "./klant-koppel-betrokkene.component";

const fakePersoon = fromPartial<GeneratedType<"RestPersoon">>({
  bsn: "999990408",
});

const fakeBedrijf = fromPartial<GeneratedType<"RestBedrijf">>({
  kvkNummer: "12345678",
});

const fakeRoltype = fromPartial<GeneratedType<"RestRoltype">>({
  uuid: "fakeRoltypeUuid",
  naam: "fakeRoltype",
});

@Component({
  selector: "zac-persoon-zoek",
  standalone: true,
  template: `
    <p>persoon-zoek zaaktypeUUID: {{ zaaktypeUUID() }}</p>
    <p>persoon-zoek syncEnabled: {{ syncEnabled() }}</p>
    <p>persoon-zoek isSelectable: {{ isSelectable() }}</p>
    <p>persoon-zoek blockSearch: {{ blockSearch() }}</p>
    <button type="button" (click)="persoon.emit(fakePersoon)">
      select fake persoon
    </button>
  `,
})
class PersoonZoekStubComponent {
  readonly syncEnabled = input<boolean>();
  readonly isSelectable = input(false, { transform: booleanAttribute });
  readonly blockSearch = input<boolean>();
  readonly zaaktypeUUID = input<string | null>();
  readonly persoon = output<GeneratedType<"RestPersoon">>();
  protected readonly fakePersoon = fakePersoon;
}

@Component({
  selector: "zac-bedrijf-zoek",
  standalone: true,
  template: `
    <p>bedrijf-zoek syncEnabled: {{ syncEnabled() }}</p>
    <p>bedrijf-zoek isSelectable: {{ isSelectable() }}</p>
    <p>bedrijf-zoek blockSearch: {{ blockSearch() }}</p>
    <button type="button" (click)="bedrijf.emit(fakeBedrijf)">
      select fake bedrijf
    </button>
  `,
})
class BedrijfZoekStubComponent {
  readonly syncEnabled = input<boolean>();
  readonly isSelectable = input(false, { transform: booleanAttribute });
  readonly blockSearch = input<boolean>();
  readonly bedrijf = output<GeneratedType<"RestBedrijf">>();
  protected readonly fakeBedrijf = fakeBedrijf;
}

describe(KlantKoppelBetrokkeneComponent.name, () => {
  const user = userEvent.setup();

  async function initialiseWith(inputs: {
    type: "persoon" | "bedrijf";
    zaaktypeUUID?: string | null;
  }) {
    const onKlantGegevens = jest.fn<void, [KlantGegevens]>();
    const { rerender } = await render(KlantKoppelBetrokkeneComponent, {
      inputs,
      on: { klantGegevens: onKlantGegevens },
      providers: [provideTranslateService()],
      importOverrides: [
        { replace: PersoonZoekComponent, with: PersoonZoekStubComponent },
        { replace: BedrijfZoekComponent, with: BedrijfZoekStubComponent },
      ],
    });
    if (inputs.zaaktypeUUID) {
      (await roltypenRequest(inputs.zaaktypeUUID)).flush([fakeRoltype]);
      await waitFor(() => expect(testQueryClient.isFetching()).toBe(0));
      await sleep();
    }
    return { rerender, onKlantGegevens };
  }

  function roltypenRequest(zaaktypeUUID: string) {
    return waitFor(() =>
      TestBed.inject(HttpTestingController).expectOne(
        `/rest/klanten/roltype/${zaaktypeUUID}/betrokkene`,
      ),
    );
  }

  function roltypeField() {
    return screen.getByRole("combobox", { name: "Betrokkene-roltype" });
  }

  async function chooseRoltype() {
    await user.click(roltypeField());
    await user.click(screen.getByRole("option", { name: "fakeRoltype" }));
  }

  function queryPersoonZoek() {
    return screen.queryByText(/^persoon-zoek syncEnabled/);
  }

  function queryBedrijfZoek() {
    return screen.queryByText(/^bedrijf-zoek syncEnabled/);
  }

  describe("the search for the klant", () => {
    it('shows only the persoon search when type is "persoon"', async () => {
      await initialiseWith({ type: "persoon" });

      expect(queryPersoonZoek()).toBeInTheDocument();
      expect(queryBedrijfZoek()).not.toBeInTheDocument();
    });

    it('shows only the bedrijf search when type is "bedrijf"', async () => {
      await initialiseWith({ type: "bedrijf" });

      expect(queryBedrijfZoek()).toBeInTheDocument();
      expect(queryPersoonZoek()).not.toBeInTheDocument();
    });

    it("switches from the persoon search to the bedrijf search when the type changes", async () => {
      const { rerender } = await initialiseWith({ type: "persoon" });

      await rerender({ inputs: { type: "bedrijf" }, partialUpdate: true });

      expect(queryBedrijfZoek()).toBeInTheDocument();
      expect(queryPersoonZoek()).not.toBeInTheDocument();
    });

    it("enables the synchronisation of the persoon search", async () => {
      await initialiseWith({ type: "persoon" });

      expect(
        screen.getByText("persoon-zoek syncEnabled: true"),
      ).toBeInTheDocument();
    });

    it("makes the persoon search selectable", async () => {
      await initialiseWith({ type: "persoon" });

      expect(
        screen.getByText("persoon-zoek isSelectable: true"),
      ).toBeInTheDocument();
    });

    it("enables the synchronisation of the bedrijf search", async () => {
      await initialiseWith({ type: "bedrijf" });

      expect(
        screen.getByText("bedrijf-zoek syncEnabled: true"),
      ).toBeInTheDocument();
    });

    it("makes the bedrijf search selectable", async () => {
      await initialiseWith({ type: "bedrijf" });

      expect(
        screen.getByText("bedrijf-zoek isSelectable: true"),
      ).toBeInTheDocument();
    });

    it("passes the zaaktypeUUID to the persoon search", async () => {
      await initialiseWith({
        type: "persoon",
        zaaktypeUUID: "fakeZaaktypeUuid",
      });

      expect(
        screen.getByText("persoon-zoek zaaktypeUUID: fakeZaaktypeUuid"),
      ).toBeInTheDocument();
    });

    it("passes the new zaaktypeUUID to the persoon search when the zaaktypeUUID changes", async () => {
      const { rerender } = await initialiseWith({
        type: "persoon",
        zaaktypeUUID: "fakeZaaktypeUuid",
      });

      await rerender({
        inputs: { zaaktypeUUID: "fakeOtherZaaktypeUuid" },
        partialUpdate: true,
      });

      expect(
        screen.getByText("persoon-zoek zaaktypeUUID: fakeOtherZaaktypeUuid"),
      ).toBeInTheDocument();
    });
  });

  describe("the betrokkene roltypen", () => {
    it("offers the betrokkene roltypen of the zaaktype", async () => {
      await initialiseWith({
        type: "persoon",
        zaaktypeUUID: "fakeZaaktypeUuid",
      });

      await user.click(roltypeField());

      expect(
        screen.getByRole("option", { name: "fakeRoltype" }),
      ).toBeInTheDocument();
    });

    it("does not load any roltypen when no zaaktypeUUID is given", async () => {
      await initialiseWith({ type: "persoon" });

      await sleep();

      TestBed.inject(HttpTestingController).expectNone((request) =>
        request.url.startsWith("/rest/klanten/roltype/"),
      );
    });

    it("loads the betrokkene roltypen of the new zaaktype when the zaaktypeUUID changes", async () => {
      const { rerender } = await initialiseWith({
        type: "persoon",
        zaaktypeUUID: "fakeZaaktypeUuid",
      });

      await rerender({
        inputs: { zaaktypeUUID: "fakeOtherZaaktypeUuid" },
        partialUpdate: true,
      });

      expect(await roltypenRequest("fakeOtherZaaktypeUuid")).toBeDefined();
    });
  });

  describe("blocking the search", () => {
    it("blocks the persoon search until a roltype is chosen", async () => {
      await initialiseWith({
        type: "persoon",
        zaaktypeUUID: "fakeZaaktypeUuid",
      });

      expect(
        screen.getByText("persoon-zoek blockSearch: true"),
      ).toBeInTheDocument();

      await chooseRoltype();

      expect(
        screen.getByText("persoon-zoek blockSearch: false"),
      ).toBeInTheDocument();
    });

    it("blocks the bedrijf search until a roltype is chosen", async () => {
      await initialiseWith({
        type: "bedrijf",
        zaaktypeUUID: "fakeZaaktypeUuid",
      });

      expect(
        screen.getByText("bedrijf-zoek blockSearch: true"),
      ).toBeInTheDocument();

      await chooseRoltype();

      expect(
        screen.getByText("bedrijf-zoek blockSearch: false"),
      ).toBeInTheDocument();
    });
  });

  describe("selecting a klant", () => {
    it("emits the persoon with the chosen roltype and the toelichting", async () => {
      const { onKlantGegevens } = await initialiseWith({
        type: "persoon",
        zaaktypeUUID: "fakeZaaktypeUuid",
      });
      await chooseRoltype();
      await user.type(
        screen.getByRole("textbox", { name: "Toelichting" }),
        "fakeToelichting",
      );

      await user.click(
        screen.getByRole("button", { name: "select fake persoon" }),
      );

      expect(onKlantGegevens).toHaveBeenCalledTimes(1);
      expect(onKlantGegevens).toHaveBeenCalledWith({
        klant: fakePersoon,
        betrokkeneRoltype: fakeRoltype,
        betrokkeneToelichting: "fakeToelichting",
      });
    });

    it("emits an empty toelichting when none is filled in", async () => {
      const { onKlantGegevens } = await initialiseWith({
        type: "persoon",
        zaaktypeUUID: "fakeZaaktypeUuid",
      });
      await chooseRoltype();

      await user.click(
        screen.getByRole("button", { name: "select fake persoon" }),
      );

      expect(onKlantGegevens).toHaveBeenCalledWith(
        expect.objectContaining({ betrokkeneToelichting: "" }),
      );
    });

    it("emits the bedrijf with the chosen roltype", async () => {
      const { onKlantGegevens } = await initialiseWith({
        type: "bedrijf",
        zaaktypeUUID: "fakeZaaktypeUuid",
      });
      await chooseRoltype();

      await user.click(
        screen.getByRole("button", { name: "select fake bedrijf" }),
      );

      expect(onKlantGegevens).toHaveBeenCalledWith({
        klant: fakeBedrijf,
        betrokkeneRoltype: fakeRoltype,
        betrokkeneToelichting: "",
      });
    });
  });
});
