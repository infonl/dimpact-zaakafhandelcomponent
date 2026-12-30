/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { ZaakDetailsBagObjectenTabComponent } from "./zaak-details-bag-objecten-tab.component";

describe(ZaakDetailsBagObjectenTabComponent.name, () => {
  const user = userEvent.setup();

  const bagObjectGegevens = (
    overrides: Partial<GeneratedType<"RestBagObject">> = {},
  ) =>
    fromPartial<GeneratedType<"RestBagObjectGegevens">>({
      bagObject: fromPartial<GeneratedType<"RestBagObject">>({
        identificatie: "fakeBagIdentificatie",
        bagObjectType: "ADRES",
        omschrijving: "fakeBagOmschrijving",
        ...overrides,
      }),
    });

  const renderBagObjecten = async (
    bagObjecten: GeneratedType<"RestBagObjectGegevens">[],
    isOntkoppelenToegestaan = true,
  ) => {
    const onBagObjectVerwijderen = jest.fn();
    await render(ZaakDetailsBagObjectenTabComponent, {
      inputs: { bagObjecten, isOntkoppelenToegestaan },
      on: { bagObjectVerwijderen: onBagObjectVerwijderen },
      providers: [provideTranslateService()],
    });
    return { onBagObjectVerwijderen };
  };

  const omschrijvingHeader = () =>
    screen.getByRole("button", { name: "omschrijving" });

  it("sorts the rows by omschrijving when the user clicks that column header", async () => {
    await renderBagObjecten([
      bagObjectGegevens({ omschrijving: "zeeweg" }),
      bagObjectGegevens({ omschrijving: "akkerlaan" }),
      bagObjectGegevens({ omschrijving: "molenpad" }),
    ]);

    await user.click(omschrijvingHeader());

    const [, ...dataRows] = screen.getAllByRole("row");
    expect(within(dataRows[0]).getByText("akkerlaan")).toBeInTheDocument();
    expect(within(dataRows[1]).getByText("molenpad")).toBeInTheDocument();
    expect(within(dataRows[2]).getByText("zeeweg")).toBeInTheDocument();
  });

  it("reverses the omschrijving order when the user clicks that column header twice", async () => {
    await renderBagObjecten([
      bagObjectGegevens({ omschrijving: "akkerlaan" }),
      bagObjectGegevens({ omschrijving: "zeeweg" }),
    ]);

    await user.click(omschrijvingHeader());
    await user.click(omschrijvingHeader());

    const [, ...dataRows] = screen.getAllByRole("row");
    expect(within(dataRows[0]).getByText("zeeweg")).toBeInTheDocument();
    expect(within(dataRows[1]).getByText("akkerlaan")).toBeInTheDocument();
  });

  it("renders a row per gekoppeld bag object", async () => {
    await renderBagObjecten([bagObjectGegevens()]);

    expect(screen.getByText("fakeBagOmschrijving")).toBeInTheDocument();
    expect(screen.getByText("objecttype.adres")).toBeInTheDocument();
  });

  it("links to the bag object by its lowercased type and identificatie", async () => {
    await renderBagObjecten([bagObjectGegevens()]);

    expect(
      screen.getByRole("link", { name: "actie.bag-object.bekijken" }),
    ).toHaveAttribute("href", "/bag-objecten/adres/fakeBagIdentificatie");
  });

  it("emits bagObjectVerwijderen when the user ontkoppelt a bag object", async () => {
    const gekoppeldBagObject = bagObjectGegevens();
    const { onBagObjectVerwijderen } = await renderBagObjecten([
      gekoppeldBagObject,
    ]);

    await user.click(
      screen.getByRole("button", { name: "actie.bag-object.ontkoppelen" }),
    );

    expect(onBagObjectVerwijderen).toHaveBeenCalledWith(gekoppeldBagObject);
  });

  it("offers no ontkoppelen button when the user may not behandelen", async () => {
    await renderBagObjecten([bagObjectGegevens()], false);

    expect(
      screen.queryByRole("button", { name: "actie.bag-object.ontkoppelen" }),
    ).not.toBeInTheDocument();
  });
});
