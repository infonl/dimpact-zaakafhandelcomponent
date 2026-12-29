/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { ZaakDetailsGerelateerdeZakenTabComponent } from "./zaak-details-gerelateerde-zaken-tab.component";

describe(ZaakDetailsGerelateerdeZakenTabComponent.name, () => {
  const gerelateerdeZaak = (
    overrides: Partial<GeneratedType<"RestGerelateerdeZaak">> = {},
  ) =>
    fromPartial<GeneratedType<"RestGerelateerdeZaak">>({
      identificatie: "ZAAK-2026-0002",
      zaaktypeOmschrijving: "fakeZaaktypeOmschrijving",
      statustypeOmschrijving: "fakeStatustypeOmschrijving",
      startdatum: "2026-01-15",
      relatieType: "VERVOLG",
      omschrijving: "fakeZaakOmschrijving",
      rechten: fromPartial<GeneratedType<"RestGerelateerdeZaak">["rechten"]>({
        canLezen: true,
      }),
      ...overrides,
    });

  const renderZaken = async (
    gerelateerdeZaken: GeneratedType<"RestGerelateerdeZaak">[],
  ) => {
    const zaakOntkoppelen = jest.fn();
    await render(ZaakDetailsGerelateerdeZakenTabComponent, {
      inputs: { gerelateerdeZaken },
      on: { zaakOntkoppelen },
      providers: [provideTranslateService()],
    });
    return { zaakOntkoppelen };
  };

  it("renders a row per gerelateerde zaak", async () => {
    await renderZaken([
      gerelateerdeZaak(),
      gerelateerdeZaak({ identificatie: "ZAAK-2026-0003" }),
    ]);

    expect(screen.getByText("ZAAK-2026-0002")).toBeInTheDocument();
    expect(screen.getByText("ZAAK-2026-0003")).toBeInTheDocument();
  });

  it("shows a column header per field of a gerelateerde zaak", async () => {
    await renderZaken([gerelateerdeZaak()]);

    const headers = screen
      .getAllByRole("columnheader")
      .map((header) => header.textContent.trim());

    expect(headers).toEqual([
      "gerelateerde.zaak.identificatie",
      "gerelateerde.zaak.zaaktype-omschrijving",
      "gerelateerde.zaak.omschrijving",
      "gerelateerde.zaak.statustype-omschrijving",
      "gerelateerde.zaak.startdatum",
      "gerelateerde.zaak.relatie-type",
      "",
    ]);
  });

  it("shows every field of a gerelateerde zaak in its column", async () => {
    await renderZaken([gerelateerdeZaak()]);

    const [, dataRow] = screen.getAllByRole("row");
    const cells = within(dataRow)
      .getAllByRole("cell")
      .map((cell) => cell.textContent.trim());

    expect(cells.slice(0, -1)).toEqual([
      "ZAAK-2026-0002",
      "fakeZaaktypeOmschrijving",
      "fakeZaakOmschrijving",
      "fakeStatustypeOmschrijving",
      "01/15/2026",
      "VERVOLG",
    ]);
  });

  it("links to a gerelateerde zaak the user may read", async () => {
    await renderZaken([gerelateerdeZaak()]);

    expect(
      screen.getByRole("link", { name: "actie.zaak.bekijken" }),
    ).toHaveAttribute("href", "/zaken/ZAAK-2026-0002");
  });

  it("hides the link to a gerelateerde zaak the user may not read", async () => {
    await renderZaken([
      gerelateerdeZaak({
        rechten: fromPartial<GeneratedType<"RestGerelateerdeZaak">["rechten"]>({
          canLezen: false,
        }),
      }),
    ]);

    expect(
      screen.queryByRole("link", { name: "actie.zaak.bekijken" }),
    ).toBeNull();
  });

  it("emits zaakOntkoppelen for a zaak that may be ontkoppeld", async () => {
    const ontkoppelbareZaak = gerelateerdeZaak({ canOntkoppelen: true });
    const { zaakOntkoppelen } = await renderZaken([ontkoppelbareZaak]);

    await userEvent
      .setup()
      .click(screen.getByRole("button", { name: "actie.zaak.ontkoppelen" }));

    expect(zaakOntkoppelen).toHaveBeenCalledWith(ontkoppelbareZaak);
  });

  it("offers no ontkoppelen button for a zaak that may not be ontkoppeld", async () => {
    await renderZaken([gerelateerdeZaak({ canOntkoppelen: false })]);

    expect(
      screen.queryByRole("button", { name: "actie.zaak.ontkoppelen" }),
    ).toBeNull();
  });
});
