/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { MatSidenav } from "@angular/material/sidenav";
import { provideRouter } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { ZaakZoekObjectComponent } from "./zaak-zoek-object.component";

const makeZaak = (fields: Partial<GeneratedType<"RestZaakZoekObject">> = {}) =>
  fromPartial<GeneratedType<"RestZaakZoekObject">>({
    type: "ZAAK",
    id: "fakeZaakUuid",
    identificatie: "fakeZaakIdentificatie",
    zaaktypeOmschrijving: "fakeZaaktypeOmschrijving",
    statustypeOmschrijving: "fakeStatustypeOmschrijving",
    groepNaam: "fakeGroepNaam",
    behandelaarNaam: "fakeBehandelaarNaam",
    resultaattypeOmschrijving: "fakeResultaattypeOmschrijving",
    startdatum: "2026-01-01",
    einddatumGepland: "2026-03-01",
    uiterlijkeEinddatumAfdoening: "2026-04-01",
    einddatum: "2026-02-15",
    omschrijving: "fakeOmschrijving",
    toelichting: "fakeToelichting",
    indicaties: [],
    ...fields,
  });

describe(ZaakZoekObjectComponent.name, () => {
  const renderZaak = async () => {
    const sideNav = fromPartial<MatSidenav>({ close: jest.fn() });
    const { container, rerender } = await render(ZaakZoekObjectComponent, {
      inputs: { zaak: makeZaak(), sideNav },
      providers: [
        provideTranslateService(),
        provideRouter([{ path: "**", children: [] }]),
      ],
    });
    return { container, rerender, sideNav };
  };

  it.each([
    ["zaaktype", "fakeZaaktypeOmschrijving"],
    ["status", "fakeStatustypeOmschrijving"],
    ["groep", "fakeGroepNaam"],
    ["behandelaar", "fakeBehandelaarNaam"],
    ["resultaat", "fakeResultaattypeOmschrijving"],
    ["startdatum", "01/01/2026"],
    ["einddatum-gepland", "03/01/2026"],
    ["uiterlijke-einddatum-afdoening", "04/01/2026"],
    ["einddatum", "02/15/2026"],
    ["omschrijving", "fakeOmschrijving"],
    ["toelichting", "fakeToelichting"],
  ])("shows the %s of the zaak under its label", async (label, value) => {
    const { container } = await renderZaak();

    expect(screen.getByText(label)).toBeVisible();
    expect(container).toHaveTextContent(`${label} ${value}`);
  });

  it("links to the zaak", async () => {
    await renderZaak();

    expect(
      screen.getByRole("link", { name: "fakeZaakIdentificatie" }),
    ).toHaveAttribute("href", "/zaken/fakeZaakIdentificatie");
  });

  it("closes the side nav when the link to the zaak is followed", async () => {
    const { sideNav } = await renderZaak();
    const user = userEvent.setup({ delay: null });

    await user.click(
      screen.getByRole("link", { name: "fakeZaakIdentificatie" }),
    );

    expect(sideNav.close).toHaveBeenCalledTimes(1);
  });

  it("shows the zaak that replaced the previous one", async () => {
    const { rerender } = await renderZaak();

    await rerender({
      inputs: {
        zaak: makeZaak({
          identificatie: "fakeZaakIdentificatie2",
          zaaktypeOmschrijving: "fakeZaaktypeOmschrijving2",
        }),
      },
      partialUpdate: true,
    });

    expect(screen.getByText("fakeZaaktypeOmschrijving2")).toBeVisible();
    expect(
      screen.queryByText("fakeZaaktypeOmschrijving"),
    ).not.toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: "fakeZaakIdentificatie2" }),
    ).toHaveAttribute("href", "/zaken/fakeZaakIdentificatie2");
  });
});
