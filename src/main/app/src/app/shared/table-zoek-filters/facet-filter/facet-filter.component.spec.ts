/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent, { UserEvent } from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../utils/generated-types";
import { FacetFilterComponent } from "./facet-filter.component";

type FilterParameters = GeneratedType<"FilterParameters">;
type FilterResultaat = GeneratedType<"FilterResultaat">;

type FacetFilterInputs = {
  label: string;
  filter?: FilterParameters;
  opties?: FilterResultaat[];
};

const makeFilterParameters = (values: string[]) =>
  fromPartial<FilterParameters>({ values, inverse: false });

const makeOpties = (...namen: string[]) =>
  namen.map((naam) => fromPartial<FilterResultaat>({ naam, aantal: 1 }));

describe(FacetFilterComponent.name, () => {
  const setup = async (inputs: FacetFilterInputs) => {
    const changed = jest.fn<void, [FilterParameters]>();
    const { rerender } = await render(FacetFilterComponent, {
      inputs,
      on: { changed },
      providers: [provideTranslateService()],
    });
    const bind = (changes: Partial<FacetFilterInputs>) =>
      rerender({ inputs: changes, on: { changed }, partialUpdate: true });
    return { bind, changed, user: userEvent.setup({ delay: null }) };
  };

  const select = () => screen.getByRole("combobox");

  const optionNames = async (user: UserEvent) => {
    await user.click(select());
    return screen
      .getAllByRole("option")
      .map((option) => option.textContent.trim());
  };

  describe("the select", () => {
    it("is named after the translated label, so that a screen reader user knows what it filters", async () => {
      await setup({ label: "archiefNominatie" });

      expect(
        screen.getByRole("combobox", { name: "archief-nominatie" }),
      ).toBeInTheDocument();
    });

    it("gets the id <label>_filter", async () => {
      await setup({ label: "behandelaar" });

      expect(select()).toHaveAttribute("id", "behandelaar_filter");
    });

    it("shows the 'alle' placeholder when no filter is bound", async () => {
      await setup({ label: "status", opties: makeOpties("open") });

      expect(select()).toHaveTextContent("filter.alle");
    });
  });

  describe("the options", () => {
    it("lists 'alle' first, followed by the opties sorted by naam", async () => {
      const { user } = await setup({
        label: "status",
        opties: makeOpties("zebra", "appel", "midden"),
      });

      expect(await optionNames(user)).toEqual([
        "filter.alle",
        "appel",
        "midden",
        "zebra",
      ]);
    });

    it("lists only 'alle' when no opties are bound", async () => {
      const { user } = await setup({ label: "status" });

      expect(await optionNames(user)).toEqual(["filter.alle"]);
    });

    it("lists only 'alle' when the parent binds undefined opties", async () => {
      const { user } = await setup({ label: "status", opties: undefined });

      expect(await optionNames(user)).toEqual(["filter.alle"]);
    });

    it("shows the 'geen' translation of the label for the -NULL- optie", async () => {
      const { user } = await setup({
        label: "status",
        opties: makeOpties("-NULL-"),
      });

      expect(await optionNames(user)).toEqual(["filter.alle", "status.geen"]);
    });

    it.each([
      ["indicaties", "indicatie.verlengd"],
      ["vertrouwelijkheidaanduiding", "vertrouwelijkheidaanduiding.verlengd"],
      ["archiefNominatie", "archief-nominatie.verlengd"],
    ])(
      "translates the optie naam with the facet prefix for label %s",
      async (label, translationKey) => {
        const { user } = await setup({ label, opties: makeOpties("VERLENGD") });

        expect(await optionNames(user)).toEqual([
          "filter.alle",
          translationKey,
        ]);
      },
    );

    it("shows the new opties when the parent binds a different list", async () => {
      const { bind, user } = await setup({
        label: "status",
        opties: makeOpties("oud"),
      });
      await bind({ opties: makeOpties("nieuw", "anders") });

      expect(await optionNames(user)).toEqual([
        "filter.alle",
        "anders",
        "nieuw",
      ]);
    });
  });

  describe("the selected optie", () => {
    it("is the first value of the bound filter", async () => {
      await setup({
        label: "status",
        filter: makeFilterParameters(["open", "gesloten"]),
        opties: makeOpties("gesloten", "open"),
      });

      await waitFor(() => expect(select()).toHaveTextContent("open"));
    });

    it("follows a different filter bound by the parent", async () => {
      const { bind } = await setup({
        label: "status",
        filter: makeFilterParameters(["oud"]),
        opties: makeOpties("oud", "nieuw"),
      });
      await bind({ filter: makeFilterParameters(["nieuw"]) });

      await waitFor(() => expect(select()).toHaveTextContent("nieuw"));
    });

    it("is cleared when the parent binds a filter without values", async () => {
      const { bind } = await setup({
        label: "status",
        filter: makeFilterParameters(["open"]),
        opties: makeOpties("open"),
      });
      await waitFor(() => expect(select()).toHaveTextContent("open"));

      await bind({ filter: makeFilterParameters([]) });

      await waitFor(() => expect(select()).toHaveTextContent("filter.alle"));
    });

    it("keeps the chosen optie when the parent binds different opties", async () => {
      const { bind, user } = await setup({
        label: "status",
        filter: makeFilterParameters(["open"]),
        opties: makeOpties("open", "gesloten"),
      });
      await user.click(select());
      await user.click(screen.getByRole("option", { name: "gesloten" }));
      await bind({ opties: makeOpties("open", "gesloten", "verlopen") });

      expect(select()).toHaveTextContent("gesloten");
    });
  });

  describe("choosing an optie", () => {
    it("emits a filter with the chosen naam as its only value", async () => {
      const { changed, user } = await setup({
        label: "status",
        opties: makeOpties("open", "gesloten"),
      });

      await user.click(select());
      await user.click(screen.getByRole("option", { name: "gesloten" }));

      expect(changed).toHaveBeenCalledTimes(1);
      expect(changed).toHaveBeenCalledWith({
        values: ["gesloten"],
        inverse: false,
      });
    });

    it("emits a filter without values when 'alle' is chosen", async () => {
      const { changed, user } = await setup({
        label: "status",
        filter: makeFilterParameters(["open"]),
        opties: makeOpties("open"),
      });

      await user.click(select());
      await user.click(screen.getByRole("option", { name: "filter.alle" }));

      expect(changed).toHaveBeenCalledTimes(1);
      expect(changed).toHaveBeenCalledWith({ values: [], inverse: false });
    });

    it("does not emit when the parent binds a different filter", async () => {
      const { bind, changed } = await setup({
        label: "status",
        filter: makeFilterParameters(["oud"]),
        opties: makeOpties("oud", "nieuw"),
      });
      await bind({ filter: makeFilterParameters(["nieuw"]) });

      await waitFor(() => expect(select()).toHaveTextContent("nieuw"));
      expect(changed).not.toHaveBeenCalled();
    });
  });
});
