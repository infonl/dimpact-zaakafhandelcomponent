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
import { ZakenAfgehandeldComponent } from "./zaken-afgehandeld.component";

describe(ZakenAfgehandeldComponent.name, () => {
  async function renderZakenAfgehandeld() {
    const { fixture } = await render(ZakenAfgehandeldComponent, {
      providers: [
        provideTranslateService(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { data: { werklijst: "AFGEHANDELDE_ZAKEN" } },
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
        await renderZakenAfgehandeld();

        expect(
          screen.getByRole("textbox", { name: column }),
        ).toBeInTheDocument();
      },
    );
  });

  describe("getWerklijst", () => {
    it("returns AFGEHANDELDE_ZAKEN", async () => {
      const { component } = await renderZakenAfgehandeld();
      expect(component.getWerklijst()).toBe("AFGEHANDELDE_ZAKEN");
    });
  });

  describe("defaultColumns", () => {
    it("includes ZAAK_DOT_IDENTIFICATIE as VISIBLE", async () => {
      const { component } = await renderZakenAfgehandeld();
      const columns = component["defaultColumns"]();
      expect(columns.get(ZoekenColumn.ZAAK_DOT_IDENTIFICATIE)).toBe(
        ColumnPickerValue.VISIBLE,
      );
    });

    it("includes URL as STICKY", async () => {
      const { component } = await renderZakenAfgehandeld();
      const columns = component["defaultColumns"]();
      expect(columns.get(ZoekenColumn.URL)).toBe(ColumnPickerValue.STICKY);
    });

    it("includes EINDDATUM as VISIBLE", async () => {
      const { component } = await renderZakenAfgehandeld();
      const columns = component["defaultColumns"]();
      expect(columns.get(ZoekenColumn.EINDDATUM)).toBe(
        ColumnPickerValue.VISIBLE,
      );
    });

    it("includes BEHANDELAAR as VISIBLE", async () => {
      const { component } = await renderZakenAfgehandeld();
      const columns = component["defaultColumns"]();
      expect(columns.get(ZoekenColumn.BEHANDELAAR)).toBe(
        ColumnPickerValue.VISIBLE,
      );
    });

    it("includes RESULTAAT as VISIBLE", async () => {
      const { component } = await renderZakenAfgehandeld();
      const columns = component["defaultColumns"]();
      expect(columns.get(ZoekenColumn.RESULTAAT)).toBe(
        ColumnPickerValue.VISIBLE,
      );
    });

    it("includes STATUS as HIDDEN", async () => {
      const { component } = await renderZakenAfgehandeld();
      const columns = component["defaultColumns"]();
      expect(columns.get(ZoekenColumn.STATUS)).toBe(ColumnPickerValue.HIDDEN);
    });

    it("includes INDICATIES as HIDDEN", async () => {
      const { component } = await renderZakenAfgehandeld();
      const columns = component["defaultColumns"]();
      expect(columns.get(ZoekenColumn.INDICATIES)).toBe(
        ColumnPickerValue.HIDDEN,
      );
    });
  });

  describe("isAfterDateLimit", () => {
    it("returns true when date exceeds the limit", async () => {
      const { component } = await renderZakenAfgehandeld();
      const exceededDate = "2020-01-01";
      const limitDate = "2021-01-01";
      expect(component["isAfterDateLimit"](exceededDate, limitDate)).toBe(true);
    });

    it("returns false when date does not exceed the limit", async () => {
      const { component } = await renderZakenAfgehandeld();
      const futureDate = "2030-01-01";
      const limitDate = "2020-01-01";
      expect(component["isAfterDateLimit"](futureDate, limitDate)).toBe(false);
    });
  });

  describe("resetColumns", () => {
    it("delegates to dataSource.resetColumns", async () => {
      const { component } = await renderZakenAfgehandeld();
      jest
        .spyOn(component["dataSource"], "resetColumns")
        .mockReturnValue(undefined);
      component["resetColumns"]();
      expect(component["dataSource"].resetColumns).toHaveBeenCalled();
    });
  });
});

describe(`${ZakenAfgehandeldComponent.name} column filters`, () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  it.each<WerklijstColumnFilter>([
    { column: "zaak.identificatie", kind: "tekst", veld: "ZAAK_IDENTIFICATIE" },
    { column: "status", kind: "facet", veld: "ZAAK_STATUS" },
    { column: "zaaktype", kind: "facet", veld: "ZAAKTYPE" },
    { column: "behandelaar", kind: "facet", veld: "BEHANDELAAR" },
    { column: "resultaat", kind: "facet", veld: "ZAAK_RESULTAAT" },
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
    {
      column: "archief-actiedatum",
      kind: "datum",
      veld: "ZAAK_ARCHIEF_ACTIEDATUM",
    },
    {
      column: "archief-nominatie",
      kind: "facet",
      veld: "ZAAK_ARCHIEF_NOMINATIE",
    },
    { column: "toelichting", kind: "tekst", veld: "ZAAK_TOELICHTING" },
    { column: "indicaties", kind: "facet", veld: "ZAAK_INDICATIES" },
  ])("searches on what was put in the $column filter", async (filter) => {
    expect(
      await searchThroughColumnFilter(ZakenAfgehandeldComponent, filter),
    ).toMatchObject(expectedSearchFor(filter));
  });
});
