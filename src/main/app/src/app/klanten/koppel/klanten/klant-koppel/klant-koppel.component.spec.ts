/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input, output } from "@angular/core";
import { MatDrawer } from "@angular/material/sidenav";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { KlantGegevens } from "../../../model/klanten/klant-gegevens";
import { KlantKoppelBetrokkeneComponent } from "../klant-koppel-betrokkene/klant-koppel-betrokkene.component";
import { KlantKoppelInitiator } from "../klant-koppel-initiator/klant-koppel-initiator.component";
import { KlantKoppelComponent } from "./klant-koppel.component";

const fakeKlantGegevens = new KlantGegevens(
  fromPartial<GeneratedType<"RestPersoon">>({ bsn: "999990408" }),
);

@Component({
  selector: "zac-klant-koppel-initiator-persoon",
  standalone: true,
  template: `
    <p>initiator type: {{ type() }}, zaaktypeUUID: {{ zaaktypeUUID() }}</p>
    <button type="button" (click)="klantGegevens.emit(fakeKlantGegevens)">
      select fake initiator
    </button>
  `,
})
class KlantKoppelInitiatorStubComponent {
  readonly type = input<string>();
  readonly zaaktypeUUID = input<string | null>();
  readonly klantGegevens = output<KlantGegevens>();
  protected readonly fakeKlantGegevens = fakeKlantGegevens;
}

@Component({
  selector: "zac-klant-koppel-betrokkene-persoon",
  standalone: true,
  template: `
    <p>betrokkene type: {{ type() }}, zaaktypeUUID: {{ zaaktypeUUID() }}</p>
    <button type="button" (click)="klantGegevens.emit(fakeKlantGegevens)">
      select fake betrokkene
    </button>
  `,
})
class KlantKoppelBetrokkeneStubComponent {
  readonly type = input<string>();
  readonly zaaktypeUUID = input<string | null>();
  readonly klantGegevens = output<KlantGegevens>();
  protected readonly fakeKlantGegevens = fakeKlantGegevens;
}

describe(KlantKoppelComponent.name, () => {
  type KlantKoppelInputs = {
    initiator?: boolean;
    zaaktypeUUID?: string | null;
    allowPersoon?: boolean;
    allowBedrijf?: boolean;
  };

  async function renderKlantKoppel(inputs: KlantKoppelInputs) {
    const sideNav = fromPartial<MatDrawer>({ close: jest.fn() });
    const klantGegevens = jest.fn<void, [KlantGegevens]>();
    const { rerender } = await render(KlantKoppelComponent, {
      inputs: { sideNav, ...inputs },
      on: { klantGegevens },
      providers: [provideTranslateService()],
      importOverrides: [
        {
          replace: KlantKoppelInitiator,
          with: KlantKoppelInitiatorStubComponent,
        },
        {
          replace: KlantKoppelBetrokkeneComponent,
          with: KlantKoppelBetrokkeneStubComponent,
        },
      ],
    });
    const change = (changes: KlantKoppelInputs) =>
      rerender({ inputs: changes, partialUpdate: true });
    return { change, klantGegevens, sideNav, user: userEvent.setup() };
  }

  function heading() {
    return screen.getByRole("heading");
  }

  function expectTabs(...names: string[]) {
    const tabs = screen.queryAllByRole("tab");
    expect(tabs).toHaveLength(names.length);
    names.forEach((name, index) =>
      expect(tabs[index]).toHaveAccessibleName(name),
    );
  }

  function tab(name: RegExp) {
    return screen.getByRole("tab", { name });
  }

  describe("the heading", () => {
    it("asks to link a betrokkene when no initiator input is given", async () => {
      await renderKlantKoppel({ allowPersoon: true, allowBedrijf: true });

      expect(heading()).toHaveTextContent("actie.betrokkene.koppelen");
    });

    it("asks to link the initiator when initiator is set", async () => {
      await renderKlantKoppel({ initiator: true, allowPersoon: true });

      expect(heading()).toHaveTextContent("actie.initiator.koppelen");
    });

    it("switches to linking the initiator when initiator changes to true", async () => {
      const { change } = await renderKlantKoppel({
        initiator: false,
        allowPersoon: true,
      });

      await change({ initiator: true });

      expect(heading()).toHaveTextContent("actie.initiator.koppelen");
    });
  });

  describe("closing", () => {
    it("closes the side navigation with the close button in the heading", async () => {
      const { sideNav, user } = await renderKlantKoppel({ allowPersoon: true });

      await user.click(screen.getByRole("button", { name: "actie.sluiten" }));

      expect(sideNav.close).toHaveBeenCalled();
    });

    it("closes the side navigation with the cancel button", async () => {
      const { sideNav, user } = await renderKlantKoppel({ allowPersoon: true });

      await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

      expect(sideNav.close).toHaveBeenCalled();
    });
  });

  describe.each([
    { initiator: false, description: "a betrokkene" },
    { initiator: true, description: "an initiator" },
  ])("the tabs to link $description", ({ initiator }) => {
    it("shows a persoon and a bedrijf tab when both are allowed, with the persoon tab selected", async () => {
      await renderKlantKoppel({
        initiator,
        allowPersoon: true,
        allowBedrijf: true,
      });

      expectTabs("betrokkene.persoon", "betrokkene.bedrijf");
      expect(tab(/betrokkene.persoon/)).toHaveAttribute(
        "aria-selected",
        "true",
      );
    });

    it("shows only the bedrijf tab, selected, when only a bedrijf is allowed", async () => {
      await renderKlantKoppel({
        initiator,
        allowPersoon: false,
        allowBedrijf: true,
      });

      expectTabs("betrokkene.bedrijf");
      expect(tab(/betrokkene.bedrijf/)).toHaveAttribute(
        "aria-selected",
        "true",
      );
    });

    it("shows only the persoon tab when only a persoon is allowed", async () => {
      await renderKlantKoppel({
        initiator,
        allowPersoon: true,
        allowBedrijf: false,
      });

      expectTabs("betrokkene.persoon");
    });

    it("shows no tabs when allowPersoon and allowBedrijf are not given", async () => {
      await renderKlantKoppel({ initiator });

      expectTabs();
    });

    it("adds the bedrijf tab when allowBedrijf changes to true", async () => {
      const { change } = await renderKlantKoppel({
        initiator,
        allowPersoon: true,
        allowBedrijf: false,
      });

      await change({ allowBedrijf: true });

      expectTabs("betrokkene.persoon", "betrokkene.bedrijf");
    });
  });

  describe("linking an initiator", () => {
    const allTabs = {
      initiator: true,
      zaaktypeUUID: "fakeZaaktypeUuid",
      allowPersoon: true,
      allowBedrijf: true,
    };

    it("searches for a persoon initiator of the zaaktype in the persoon tab", async () => {
      await renderKlantKoppel(allTabs);

      expect(
        screen.getByText(
          "initiator type: persoon, zaaktypeUUID: fakeZaaktypeUuid",
        ),
      ).toBeInTheDocument();
      expect(screen.queryByText(/^betrokkene type/)).not.toBeInTheDocument();
    });

    it("searches for a bedrijf initiator without a zaaktype in the bedrijf tab", async () => {
      const { user } = await renderKlantKoppel(allTabs);

      await user.click(tab(/betrokkene.bedrijf/));

      expect(
        await screen.findByText("initiator type: bedrijf, zaaktypeUUID:"),
      ).toBeInTheDocument();
    });

    it("passes the new zaaktypeUUID to the persoon initiator search when the zaaktypeUUID changes", async () => {
      const { change } = await renderKlantKoppel(allTabs);

      await change({ zaaktypeUUID: "fakeOtherZaaktypeUuid" });

      expect(
        screen.getByText(
          "initiator type: persoon, zaaktypeUUID: fakeOtherZaaktypeUuid",
        ),
      ).toBeInTheDocument();
    });

    it("emits the klantGegevens of the selected initiator", async () => {
      const { klantGegevens, user } = await renderKlantKoppel(allTabs);

      await user.click(
        screen.getByRole("button", { name: "select fake initiator" }),
      );

      expect(klantGegevens).toHaveBeenCalledWith(fakeKlantGegevens);
    });
  });

  describe("linking a betrokkene", () => {
    const allTabs = {
      initiator: false,
      zaaktypeUUID: "fakeZaaktypeUuid",
      allowPersoon: true,
      allowBedrijf: true,
    };

    it("searches for a persoon betrokkene of the zaaktype in the persoon tab", async () => {
      await renderKlantKoppel(allTabs);

      expect(
        screen.getByText(
          "betrokkene type: persoon, zaaktypeUUID: fakeZaaktypeUuid",
        ),
      ).toBeInTheDocument();
      expect(screen.queryByText(/^initiator type/)).not.toBeInTheDocument();
    });

    it("searches for a bedrijf betrokkene of the zaaktype in the bedrijf tab", async () => {
      const { user } = await renderKlantKoppel(allTabs);

      await user.click(tab(/betrokkene.bedrijf/));

      expect(
        await screen.findByText(
          "betrokkene type: bedrijf, zaaktypeUUID: fakeZaaktypeUuid",
        ),
      ).toBeInTheDocument();
    });

    it("passes the new zaaktypeUUID to the persoon betrokkene search when the zaaktypeUUID changes", async () => {
      const { change } = await renderKlantKoppel(allTabs);

      await change({ zaaktypeUUID: "fakeOtherZaaktypeUuid" });

      expect(
        screen.getByText(
          "betrokkene type: persoon, zaaktypeUUID: fakeOtherZaaktypeUuid",
        ),
      ).toBeInTheDocument();
    });

    it("emits the klantGegevens of the selected betrokkene", async () => {
      const { klantGegevens, user } = await renderKlantKoppel(allTabs);

      await user.click(
        screen.getByRole("button", { name: "select fake betrokkene" }),
      );

      expect(klantGegevens).toHaveBeenCalledWith(fakeKlantGegevens);
    });
  });
});
