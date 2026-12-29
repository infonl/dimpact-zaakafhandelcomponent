/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import { fromPartial } from "src/test-helpers";
import { ZoekenColumn } from "../../shared/dynamic-table/model/zoeken-column";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakZoekObjectDetailsComponent } from "./zaak-zoek-object-details.component";

describe(ZaakZoekObjectDetailsComponent.name, () => {
  async function renderDetails(
    zaak: Partial<GeneratedType<"RestZaakZoekObject">>,
    columns: ZoekenColumn[],
  ) {
    await render(ZaakZoekObjectDetailsComponent, {
      inputs: {
        zaak: fromPartial<GeneratedType<"RestZaakZoekObject">>(zaak),
        columns,
      },
      providers: [provideTranslateService()],
    });
  }

  it("shows the text value of each hidden column under its label", async () => {
    await renderDetails(
      {
        behandelaarNaam: "fakeBehandelaar",
        aantalOpenstaandeTaken: 3,
        resultaattypeOmschrijving: "fakeResultaat",
      },
      [
        ZoekenColumn.BEHANDELAAR,
        ZoekenColumn.OPENSTAANDE_TAKEN,
        ZoekenColumn.RESULTAAT,
      ],
    );

    expect(screen.getByText("behandelaar")).toBeVisible();
    expect(screen.getByText("fakeBehandelaar")).toBeVisible();
    expect(screen.getByText("3")).toBeVisible();
    expect(screen.getByText("fakeResultaat")).toBeVisible();
  });

  it("shows a dash for a hidden column without a value", async () => {
    await renderDetails({ toelichting: undefined }, [ZoekenColumn.TOELICHTING]);

    expect(screen.getByText("toelichting")).toBeVisible();
    expect(screen.getByText("-")).toBeVisible();
  });

  it("shows the label of a column it has no value for", async () => {
    await renderDetails({}, [ZoekenColumn.NAAM]);

    expect(screen.getByText("naam")).toBeVisible();
    expect(screen.getByText("-")).toBeVisible();
  });
});
