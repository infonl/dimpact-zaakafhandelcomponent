/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { booleanAttribute, Component, input, output } from "@angular/core";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { KlantGegevens } from "../../../model/klanten/klant-gegevens";
import { BedrijfZoekComponent } from "../../../zoek/bedrijven/bedrijf-zoek.component";
import { PersoonZoekComponent } from "../../../zoek/personen/persoon-zoek.component";
import { KlantKoppelInitiator } from "./klant-koppel-initiator.component";

const fakePersoon = fromPartial<GeneratedType<"RestPersoon">>({
  bsn: "999990408",
});

const fakeBedrijf = fromPartial<GeneratedType<"RestBedrijf">>({
  kvkNummer: "12345678",
});

@Component({
  selector: "zac-persoon-zoek",
  standalone: true,
  template: `
    <p>persoon-zoek zaaktypeUUID: {{ zaaktypeUUID() }}</p>
    <p>persoon-zoek syncEnabled: {{ syncEnabled() }}</p>
    <p>persoon-zoek isSelectable: {{ isSelectable() }}</p>
    <button type="button" (click)="persoon.emit(fakePersoon)">
      select fake persoon
    </button>
  `,
})
class PersoonZoekStubComponent {
  readonly syncEnabled = input<boolean>();
  readonly isSelectable = input(false, { transform: booleanAttribute });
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
    <button type="button" (click)="bedrijf.emit(fakeBedrijf)">
      select fake bedrijf
    </button>
  `,
})
class BedrijfZoekStubComponent {
  readonly syncEnabled = input<boolean>();
  readonly isSelectable = input(false, { transform: booleanAttribute });
  readonly bedrijf = output<GeneratedType<"RestBedrijf">>();
  protected readonly fakeBedrijf = fakeBedrijf;
}

describe(KlantKoppelInitiator.name, () => {
  const user = userEvent.setup();

  const renderInitiator = async (
    inputs: {
      type?: "persoon" | "bedrijf";
      zaaktypeUUID?: string | null;
    } = {},
  ) => {
    const klantGegevens = jest.fn<void, [KlantGegevens]>();
    const { rerender } = await render(KlantKoppelInitiator, {
      inputs,
      on: { klantGegevens },
      importOverrides: [
        { replace: PersoonZoekComponent, with: PersoonZoekStubComponent },
        { replace: BedrijfZoekComponent, with: BedrijfZoekStubComponent },
      ],
      providers: [provideTranslateService()],
    });
    return { klantGegevens, rerender };
  };

  function queryPersoonZoek() {
    return screen.queryByText(/^persoon-zoek syncEnabled/);
  }

  function queryBedrijfZoek() {
    return screen.queryByText(/^bedrijf-zoek syncEnabled/);
  }

  it("shows the persoon search when no type is given", async () => {
    await renderInitiator();

    expect(queryPersoonZoek()).toBeInTheDocument();
    expect(queryBedrijfZoek()).not.toBeInTheDocument();
  });

  describe('when type is "persoon"', () => {
    it("shows only the persoon search", async () => {
      await renderInitiator({ type: "persoon" });

      expect(queryPersoonZoek()).toBeInTheDocument();
      expect(queryBedrijfZoek()).not.toBeInTheDocument();
    });

    it("enables the synchronisation of the persoon search", async () => {
      await renderInitiator({ type: "persoon" });

      expect(
        screen.getByText("persoon-zoek syncEnabled: true"),
      ).toBeInTheDocument();
    });

    it("makes the persoon search selectable", async () => {
      await renderInitiator({ type: "persoon" });

      expect(
        screen.getByText("persoon-zoek isSelectable: true"),
      ).toBeInTheDocument();
    });

    it("passes the zaaktypeUUID to the persoon search", async () => {
      await renderInitiator({
        type: "persoon",
        zaaktypeUUID: "fakeZaaktypeUuid",
      });

      expect(
        screen.getByText("persoon-zoek zaaktypeUUID: fakeZaaktypeUuid"),
      ).toBeInTheDocument();
    });

    it("passes no zaaktypeUUID to the persoon search when none is given", async () => {
      await renderInitiator({ type: "persoon" });

      expect(
        screen.getByText("persoon-zoek zaaktypeUUID:"),
      ).toBeInTheDocument();
    });

    it("passes the new zaaktypeUUID to the persoon search when the zaaktypeUUID changes", async () => {
      const { rerender } = await renderInitiator({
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

    it("emits klantGegevens wrapping the persoon when a persoon is selected", async () => {
      const { klantGegevens } = await renderInitiator({ type: "persoon" });

      await user.click(
        screen.getByRole("button", { name: "select fake persoon" }),
      );

      expect(klantGegevens).toHaveBeenCalledTimes(1);
      expect(klantGegevens).toHaveBeenCalledWith(
        new KlantGegevens(fakePersoon),
      );
    });
  });

  describe('when type is "bedrijf"', () => {
    it("shows only the bedrijf search", async () => {
      await renderInitiator({ type: "bedrijf" });

      expect(queryBedrijfZoek()).toBeInTheDocument();
      expect(queryPersoonZoek()).not.toBeInTheDocument();
    });

    it("enables the synchronisation of the bedrijf search", async () => {
      await renderInitiator({ type: "bedrijf" });

      expect(
        screen.getByText("bedrijf-zoek syncEnabled: true"),
      ).toBeInTheDocument();
    });

    it("makes the bedrijf search selectable", async () => {
      await renderInitiator({ type: "bedrijf" });

      expect(
        screen.getByText("bedrijf-zoek isSelectable: true"),
      ).toBeInTheDocument();
    });

    it("emits klantGegevens wrapping the bedrijf when a bedrijf is selected", async () => {
      const { klantGegevens } = await renderInitiator({ type: "bedrijf" });

      await user.click(
        screen.getByRole("button", { name: "select fake bedrijf" }),
      );

      expect(klantGegevens).toHaveBeenCalledTimes(1);
      expect(klantGegevens).toHaveBeenCalledWith(
        new KlantGegevens(fakeBedrijf),
      );
    });
  });

  it("switches from the persoon search to the bedrijf search when the type changes", async () => {
    const { rerender } = await renderInitiator({ type: "persoon" });

    await rerender({ inputs: { type: "bedrijf" }, partialUpdate: true });

    expect(queryBedrijfZoek()).toBeInTheDocument();
    expect(queryPersoonZoek()).not.toBeInTheDocument();
  });
});
