/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { booleanAttribute, Component, input, output } from "@angular/core";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { testQueryClient } from "../../../../../setupJest";
import { PolicyService } from "../../../policy/policy.service";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { BedrijfZoekComponent } from "../bedrijven/bedrijf-zoek.component";
import { PersoonZoekComponent } from "../personen/persoon-zoek.component";
import { KlantZoekComponent } from "./klant-zoek.component";

const fakePersoon = fromPartial<GeneratedType<"RestPersoon">>({
  bsn: "111111110",
});
const fakeBedrijf = fromPartial<GeneratedType<"RestBedrijf">>({
  kvkNummer: "87654321",
});

@Component({
  selector: "zac-persoon-zoek",
  template: `<button
    [disabled]="!isSelectable()"
    (click)="persoon.emit(fakePersoon)"
  >
    fakePersoon
  </button>`,
})
class PersoonZoekStubComponent {
  readonly isSelectable = input(false, { transform: booleanAttribute });
  readonly persoon = output<GeneratedType<"RestPersoon">>();
  protected readonly fakePersoon = fakePersoon;
}

@Component({
  selector: "zac-bedrijf-zoek",
  template: `<button
    [disabled]="!isSelectable()"
    (click)="bedrijf.emit(fakeBedrijf)"
  >
    fakeBedrijf
  </button>`,
})
class BedrijfZoekStubComponent {
  readonly isSelectable = input(false, { transform: booleanAttribute });
  readonly bedrijf = output<GeneratedType<"RestBedrijf">>();
  protected readonly fakeBedrijf = fakeBedrijf;
}

describe(KlantZoekComponent.name, () => {
  const user = userEvent.setup();

  async function renderKlantZoek({ canZoeken = true } = {}) {
    const onKlant = jest.fn();
    await render(KlantZoekComponent, {
      on: { klant: onKlant },
      providers: [provideTranslateService()],
      importOverrides: [
        { replace: PersoonZoekComponent, with: PersoonZoekStubComponent },
        { replace: BedrijfZoekComponent, with: BedrijfZoekStubComponent },
      ],
      configureTestBed: (testBed) =>
        testQueryClient.setQueryData(
          testBed.inject(PolicyService).readBrpRechten().queryKey,
          fromPartial<GeneratedType<"RestBrpRechten">>({ canZoeken }),
        ),
    });
    return { onKlant };
  }

  const persoonTab = () =>
    screen.getByRole("tab", { name: "actie.zoeken.persoon" });
  const bedrijfTab = () =>
    screen.getByRole("tab", { name: "actie.zoeken.bedrijf" });

  it("should render a tab group with two tabs when brpZoeken is true", async () => {
    await renderKlantZoek();

    expect(screen.getAllByRole("tab")).toHaveLength(2);
  });

  it("should display the persoon tab as the first tab", async () => {
    await renderKlantZoek();

    expect(screen.getAllByRole("tab")[0]).toBe(persoonTab());
  });

  it("should display the bedrijf tab as the second tab", async () => {
    await renderKlantZoek();

    expect(screen.getAllByRole("tab")[1]).toBe(bedrijfTab());
  });

  it("should select the persoon tab by default", async () => {
    await renderKlantZoek();

    expect(persoonTab()).toHaveAttribute("aria-selected", "true");
  });

  describe("a klant selected in one of the searches", () => {
    it("should forward persoon event from zac-persoon-zoek child to @Output klant", async () => {
      const { onKlant } = await renderKlantZoek();

      await user.click(
        await screen.findByRole("button", { name: "fakePersoon" }),
      );

      expect(onKlant).toHaveBeenCalledTimes(1);
      expect(onKlant).toHaveBeenCalledWith(fakePersoon);
    });

    it("should forward bedrijf event from zac-bedrijf-zoek child to @Output klant after switching tabs", async () => {
      const { onKlant } = await renderKlantZoek();

      await user.click(bedrijfTab());
      await user.click(
        await screen.findByRole("button", { name: "fakeBedrijf" }),
      );

      expect(onKlant).toHaveBeenCalledTimes(1);
      expect(onKlant).toHaveBeenCalledWith(fakeBedrijf);
    });
  });

  describe("selecting a klant", () => {
    it("makes the persoon search selectable", async () => {
      await renderKlantZoek();

      expect(
        await screen.findByRole("button", { name: "fakePersoon" }),
      ).toBeEnabled();
    });

    it("makes the bedrijf search selectable", async () => {
      await renderKlantZoek();

      await user.click(bedrijfTab());

      expect(
        await screen.findByRole("button", { name: "fakeBedrijf" }),
      ).toBeEnabled();
    });
  });

  describe("brpZoeken recht", () => {
    describe("when brpZoeken is true", () => {
      it("should show the persoon tab", async () => {
        await renderKlantZoek({ canZoeken: true });

        expect(persoonTab()).toBeInTheDocument();
      });
    });

    describe("when brpZoeken is false", () => {
      it("should hide the persoon tab", async () => {
        await renderKlantZoek({ canZoeken: false });

        expect(screen.getAllByRole("tab")).toEqual([bedrijfTab()]);
      });

      it("should show the bedrijf tab as the only tab", async () => {
        await renderKlantZoek({ canZoeken: false });

        expect(screen.getAllByRole("tab")).toHaveLength(1);
        expect(bedrijfTab()).toHaveAttribute("aria-selected", "true");
      });
    });
  });
});
