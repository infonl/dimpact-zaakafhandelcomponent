/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ActivatedRoute } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import { of } from "rxjs";
import {
  expectedSearchFor,
  fromPartial,
  searchThroughColumnFilter,
  WerklijstColumnFilter,
} from "src/test-helpers";
import { ColumnPickerValue } from "../../shared/dynamic-table/column-picker/column-picker-value";
import { ZoekenColumn } from "../../shared/dynamic-table/model/zoeken-column";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZakenMijnComponent } from "./zaken-mijn.component";

describe(ZakenMijnComponent.name, () => {
  async function renderZakenMijn() {
    const { fixture } = await render(ZakenMijnComponent, {
      providers: [
        provideTranslateService(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { data: { werklijst: "MIJN_ZAKEN" } },
            data: of({
              tabelGegevens: {
                aantalPerPagina: 10,
                pageSizeOptions: [10, 25, 50],
                werklijstRechten: fromPartial<
                  GeneratedType<"RestWerklijstRechten">
                >({}),
              },
            }),
          },
        },
      ],
    });
    return { component: fixture.componentInstance };
  }

  describe("the filters of the columns", () => {
    it.each(["zaak.identificatie", "omschrijving"])(
      "name the text filter of the column %s after that column, so that a screen reader user knows what it filters",
      async (column) => {
        await renderZakenMijn();

        expect(
          screen.getByRole("textbox", { name: column }),
        ).toBeInTheDocument();
      },
    );
  });

  describe("getWerklijst", () => {
    it("returns MIJN_ZAKEN", async () => {
      const { component } = await renderZakenMijn();

      expect(component.getWerklijst()).toBe("MIJN_ZAKEN");
    });
  });

  describe("defaultColumns", () => {
    it("includes ZAAK_DOT_IDENTIFICATIE as VISIBLE", async () => {
      const { component } = await renderZakenMijn();

      const columns = component.defaultColumns();
      expect(columns.get(ZoekenColumn.ZAAK_DOT_IDENTIFICATIE)).toBe(
        ColumnPickerValue.VISIBLE,
      );
    });

    it("includes URL as STICKY", async () => {
      const { component } = await renderZakenMijn();

      const columns = component.defaultColumns();
      expect(columns.get(ZoekenColumn.URL)).toBe(ColumnPickerValue.STICKY);
    });

    it("includes STATUS as VISIBLE", async () => {
      const { component } = await renderZakenMijn();

      const columns = component.defaultColumns();
      expect(columns.get(ZoekenColumn.STATUS)).toBe(ColumnPickerValue.VISIBLE);
    });

    it("includes INDICATIES as VISIBLE", async () => {
      const { component } = await renderZakenMijn();

      const columns = component.defaultColumns();
      expect(columns.get(ZoekenColumn.INDICATIES)).toBe(
        ColumnPickerValue.VISIBLE,
      );
    });

    it("includes DAGEN_TOT_STREEFDATUM as VISIBLE", async () => {
      const { component } = await renderZakenMijn();

      const columns = component.defaultColumns();
      expect(columns.get(ZoekenColumn.DAGEN_TOT_STREEFDATUM)).toBe(
        ColumnPickerValue.VISIBLE,
      );
    });
  });

  describe("isAfterDate", () => {
    it("returns true for a past date", async () => {
      const { component } = await renderZakenMijn();

      expect(component.isAfterDate("2020-01-01")).toBe(true);
    });

    it("returns false for a future date", async () => {
      const { component } = await renderZakenMijn();

      expect(component.isAfterDate("2099-01-01")).toBe(false);
    });
  });

  describe("resetColumns", () => {
    it("delegates to dataSource.resetColumns", async () => {
      const { component } = await renderZakenMijn();

      jest
        .spyOn(component.dataSource, "resetColumns")
        .mockReturnValue(undefined);
      component.resetColumns();
      expect(component.dataSource.resetColumns).toHaveBeenCalled();
    });
  });
});

describe(`${ZakenMijnComponent.name} column filters`, () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  it.each<WerklijstColumnFilter>([
    { column: "zaak.identificatie", kind: "tekst", veld: "ZAAK_IDENTIFICATIE" },
    { column: "status", kind: "facet", veld: "ZAAK_STATUS" },
    { column: "zaaktype", kind: "facet", veld: "ZAAKTYPE" },
    { column: "omschrijving", kind: "tekst", veld: "ZAAK_OMSCHRIJVING" },
    { column: "groep", kind: "facet", veld: "GROEP" },
    {
      column: "vertrouwelijkheidaanduiding",
      kind: "facet",
      veld: "ZAAK_VERTROUWELIJKHEIDAANDUIDING",
    },
    {
      column: "communicatiekanaal",
      kind: "facet",
      veld: "ZAAK_COMMUNICATIEKANAAL",
    },
    {
      column: "registratiedatum",
      kind: "datum",
      veld: "ZAAK_REGISTRATIEDATUM",
    },
    { column: "startdatum", kind: "datum", veld: "ZAAK_STARTDATUM" },
    { column: "einddatum", kind: "datum", veld: "ZAAK_EINDDATUM" },
    { column: "einddatum-gepland", kind: "datum", veld: "ZAAK_STREEFDATUM" },
    {
      column: "uiterlijke-einddatum-afdoening",
      kind: "datum",
      veld: "ZAAK_FATALE_DATUM",
    },
    { column: "toelichting", kind: "tekst", veld: "ZAAK_TOELICHTING" },
    { column: "indicaties", kind: "facet", veld: "ZAAK_INDICATIES" },
  ])("searches on what was put in the $column filter", async (filter) => {
    expect(
      await searchThroughColumnFilter(ZakenMijnComponent, filter),
    ).toMatchObject(expectedSearchFor(filter));
  });
});
