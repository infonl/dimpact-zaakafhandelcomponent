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
import { DocumentZoekObjectComponent } from "./document-zoek-object.component";

const makeDocument = (
  fields: Partial<GeneratedType<"RestDocumentZoekObject">> = {},
) =>
  fromPartial<GeneratedType<"RestDocumentZoekObject">>({
    type: "DOCUMENT",
    id: "fakeDocumentUuid",
    titel: "fakeDocumentTitel",
    zaaktypeOmschrijving: "fakeZaaktypeOmschrijving",
    status: "DEFINITIEF",
    zaakIdentificatie: "fakeZaakIdentificatie",
    documentType: "fakeDocumentType",
    auteur: "fakeAuteur",
    creatiedatum: "2026-02-01",
    verzenddatum: "2026-02-10",
    ontvangstdatum: "2026-02-05",
    beschrijving: "fakeBeschrijving",
    indicaties: [],
    ...fields,
  });

describe(DocumentZoekObjectComponent.name, () => {
  async function renderDocument() {
    const sideNav = fromPartial<MatSidenav>({ close: jest.fn() });
    const { container, rerender } = await render(DocumentZoekObjectComponent, {
      inputs: { document: makeDocument(), sideNav },
      providers: [
        provideTranslateService(),
        provideRouter([{ path: "**", children: [] }]),
      ],
    });
    return { container, rerender, sideNav };
  }

  it.each([
    ["zaaktype", "fakeZaaktypeOmschrijving"],
    ["status", "informatieobject.status.definitief"],
    ["zaak-identificatie", "fakeZaakIdentificatie"],
    ["document-type", "fakeDocumentType"],
    ["auteur", "fakeAuteur"],
    ["creatiedatum", "02/01/2026"],
    ["verzenddatum", "02/10/2026"],
    ["ontvangstdatum", "02/05/2026"],
    ["beschrijving", "fakeBeschrijving"],
  ])("shows the %s of the document under its label", async (label, value) => {
    const { container } = await renderDocument();

    expect(screen.getByText(label)).toBeVisible();
    expect(container).toHaveTextContent(`${label} ${value}`);
  });

  it("links to the document", async () => {
    await renderDocument();

    expect(
      screen.getByRole("link", { name: "fakeDocumentTitel" }),
    ).toHaveAttribute("href", "/informatie-objecten/fakeDocumentUuid");
  });

  it("closes the side nav when the link to the document is followed", async () => {
    const user = userEvent.setup({ delay: null });
    const { sideNav } = await renderDocument();

    await user.click(screen.getByRole("link", { name: "fakeDocumentTitel" }));

    expect(sideNav.close).toHaveBeenCalledTimes(1);
  });

  it("shows the document that replaced the previous one", async () => {
    const { rerender } = await renderDocument();

    await rerender({
      inputs: {
        document: makeDocument({
          id: "fakeDocumentUuid2",
          titel: "fakeDocumentTitel2",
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
      screen.getByRole("link", { name: "fakeDocumentTitel2" }),
    ).toHaveAttribute("href", "/informatie-objecten/fakeDocumentUuid2");
  });
});
