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
import { TaakZoekObjectComponent } from "./taak-zoek-object.component";

const makeTaak = (fields: Partial<GeneratedType<"RestTaakZoekObject">> = {}) =>
  fromPartial<GeneratedType<"RestTaakZoekObject">>({
    type: "TAAK",
    id: "fakeTaakId",
    naam: "fakeTaakNaam",
    zaaktypeOmschrijving: "fakeZaaktypeOmschrijving",
    status: "AFGEROND",
    zaakIdentificatie: "fakeZaakIdentificatie",
    behandelaarNaam: "fakeBehandelaarNaam",
    groepNaam: "fakeGroepNaam",
    creatiedatum: "2026-01-10",
    fataledatum: "2026-04-10",
    toekenningsdatum: "2026-01-12",
    toelichting: "fakeToelichting",
    ...fields,
  });

describe(TaakZoekObjectComponent.name, () => {
  async function renderTaak() {
    const sideNav = fromPartial<MatSidenav>({ close: jest.fn() });
    const { fixture, rerender } = await render(TaakZoekObjectComponent, {
      inputs: { taak: makeTaak(), sideNav },
      providers: [
        provideTranslateService(),
        provideRouter([{ path: "**", children: [] }]),
      ],
    });
    return { fixture, rerender, sideNav };
  }

  it.each([
    ["zaaktype", "fakeZaaktypeOmschrijving"],
    ["status", "taak.status.afgerond"],
    ["zaak-identificatie", "fakeZaakIdentificatie"],
    ["behandelaar", "fakeBehandelaarNaam"],
    ["groep", "fakeGroepNaam"],
    ["creatiedatum", "01/10/2026"],
    ["fataledatum", "04/10/2026"],
    ["toekenningsdatum", "01/12/2026"],
    ["toelichting", "fakeToelichting"],
  ])("shows the %s of the taak under its label", async (label, value) => {
    const { fixture } = await renderTaak();

    expect(screen.getByText(label)).toBeVisible();
    expect(fixture.nativeElement).toHaveTextContent(`${label} ${value}`);
  });

  it("links to the taak", async () => {
    await renderTaak();

    expect(screen.getByRole("link", { name: "fakeTaakNaam" })).toHaveAttribute(
      "href",
      "/taken/fakeTaakId",
    );
  });

  it("closes the side nav when the link to the taak is followed", async () => {
    const { sideNav } = await renderTaak();
    const user = userEvent.setup({ delay: null });

    await user.click(screen.getByRole("link", { name: "fakeTaakNaam" }));

    expect(sideNav.close).toHaveBeenCalledTimes(1);
  });

  it("shows the taak that replaced the previous one", async () => {
    const { rerender } = await renderTaak();

    await rerender({
      inputs: {
        taak: makeTaak({
          id: "fakeTaakId2",
          naam: "fakeTaakNaam2",
          zaaktypeOmschrijving: "fakeZaaktypeOmschrijving2",
        }),
      },
      partialUpdate: true,
    });

    expect(screen.getByText("fakeZaaktypeOmschrijving2")).toBeVisible();
    expect(
      screen.queryByText("fakeZaaktypeOmschrijving"),
    ).not.toBeInTheDocument();
    expect(screen.getByRole("link", { name: "fakeTaakNaam2" })).toHaveAttribute(
      "href",
      "/taken/fakeTaakId2",
    );
  });
});
