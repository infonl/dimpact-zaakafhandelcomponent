/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { ActivatedRoute } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import { of } from "rxjs";
import { KlantContactmomentenTabelComponent } from "../../contactmomenten/klant-contactmomenten-tabel/klant-contactmomenten-tabel.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { KlantZakenTabelComponent } from "../klant-zaken-tabel/klant-zaken-tabel.component";
import { PersoonViewComponent } from "./persoon-view.component";

@Component({
  selector: "zac-klant-zaken-tabel",
  standalone: true,
  template: "<p>zaken of klant {{ klant().naam }} ({{ klant().bsn }})</p>",
})
class KlantZakenTabelStubComponent {
  readonly klant = input.required<GeneratedType<"RestPersoon">>();
}

@Component({
  selector: "zac-klant-contactmomenten-tabel",
  standalone: true,
  template: "<p>contactmomenten of bsn {{ bsn() }}</p>",
})
class KlantContactmomentenTabelStubComponent {
  readonly bsn = input.required<GeneratedType<"RestPersoon">["bsn"]>();
}

const makePersoon = (
  overrides: Partial<GeneratedType<"RestPersoon">> = {},
): GeneratedType<"RestPersoon"> => ({
  naam: "Jan de Vries",
  bsn: "123456789",
  geboortedatum: "1990-01-15",
  verblijfplaats: "Amsterdam",
  telefoonnummer: "0612345678",
  emailadres: "jan.devries@example.com",
  indicaties: [],
  ...overrides,
});

const renderPersoon = (
  persoon: GeneratedType<"RestPersoon"> | null = makePersoon(),
) =>
  render(PersoonViewComponent, {
    importOverrides: [
      { replace: KlantZakenTabelComponent, with: KlantZakenTabelStubComponent },
      {
        replace: KlantContactmomentenTabelComponent,
        with: KlantContactmomentenTabelStubComponent,
      },
    ],
    providers: [
      provideTranslateService(),
      { provide: ActivatedRoute, useValue: { data: of({ persoon }) } },
    ],
  });

describe(PersoonViewComponent.name, () => {
  describe("with a full persoon", () => {
    describe("persoonsgegevens card", () => {
      it("renders all required persoon fields", async () => {
        await renderPersoon();

        const labels = [
          "naam",
          "burgerservicenummer",
          "geboortedatum",
          "verblijfplaats",
          "telefoonnummer",
          "emailadres",
        ];
        for (const label of labels) {
          expect(screen.getByText(label)).toBeInTheDocument();
        }
      });

      it("passes naam value to static-text", async () => {
        await renderPersoon();

        expect(screen.getByText("naam")).toBeInTheDocument();
        expect(screen.getByText("Jan de Vries")).toBeInTheDocument();
      });

      it("passes bsn value to burgerservicenummer static-text", async () => {
        await renderPersoon();

        expect(screen.getByText("burgerservicenummer")).toBeInTheDocument();
        expect(screen.getByText("123456789")).toBeInTheDocument();
      });

      it("shows the other values of the persoon", async () => {
        await renderPersoon();

        for (const value of [
          "01/15/1990",
          "Amsterdam",
          "0612345678",
          "jan.devries@example.com",
        ]) {
          expect(screen.getByText(value)).toBeInTheDocument();
        }
      });
    });

    describe("zaken tabel", () => {
      it("renders zac-klant-zaken-tabel", async () => {
        await renderPersoon();

        expect(screen.getByText(/^zaken of klant/)).toBeInTheDocument();
      });

      it("passes persoon as klant input to zaken tabel", async () => {
        await renderPersoon();

        expect(
          screen.getByText("zaken of klant Jan de Vries (123456789)"),
        ).toBeInTheDocument();
      });
    });

    describe("contactmomenten tabel", () => {
      it("renders zac-klant-contactmomenten-tabel when persoon has bsn", async () => {
        await renderPersoon();

        expect(screen.getByText(/^contactmomenten of bsn/)).toBeInTheDocument();
      });

      it("passes bsn to contactmomenten tabel", async () => {
        await renderPersoon();

        expect(
          screen.getByText("contactmomenten of bsn 123456789"),
        ).toBeInTheDocument();
      });
    });
  });

  describe("when persoon is null", () => {
    it("does not render zac-klant-zaken-tabel", async () => {
      await renderPersoon(null);

      expect(screen.queryByText(/^zaken of klant/)).not.toBeInTheDocument();
    });

    it("does not render zac-klant-contactmomenten-tabel", async () => {
      await renderPersoon(null);

      expect(
        screen.queryByText(/^contactmomenten of bsn/),
      ).not.toBeInTheDocument();
    });
  });

  describe("when persoon has no bsn", () => {
    it("does not render zac-klant-contactmomenten-tabel", async () => {
      await renderPersoon(makePersoon({ bsn: undefined }));

      expect(
        screen.queryByText(/^contactmomenten of bsn/),
      ).not.toBeInTheDocument();
    });

    it("still renders zac-klant-zaken-tabel", async () => {
      await renderPersoon(makePersoon({ bsn: undefined }));

      expect(screen.getByText(/^zaken of klant/)).toBeInTheDocument();
    });
  });
});
