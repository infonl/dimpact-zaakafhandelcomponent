/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { Component, inject } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { PageEvent } from "@angular/material/paginator";
import { ActivatedRoute } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render } from "@testing-library/angular";
import { of } from "rxjs";
import { fromPartial } from "src/test-helpers";
import { sleep } from "../../../../../setupJest";
import { GebruikersvoorkeurenService } from "../../../gebruikersvoorkeuren/gebruikersvoorkeuren.service";
import { GeneratedType } from "../../utils/generated-types";
import { TabelGegevens } from "../model/tabel-gegevens";
import { WerklijstComponent } from "./werklijst-component";

@Component({
  standalone: true,
  template: "",
})
class ConcreteWerklijstComponent extends WerklijstComponent {
  readonly gebruikersvoorkeurenService = inject(GebruikersvoorkeurenService);
  readonly route = inject(ActivatedRoute);
}

const mockTabelGegevens: TabelGegevens = {
  aantalPerPagina: 25,
  pageSizeOptions: [10, 25, 50],
  werklijstRechten: fromPartial<GeneratedType<"RestWerklijstRechten">>({
    canInbox: true,
    canZakenTaken: true,
  }),
};

describe(WerklijstComponent.name, () => {
  async function renderWerklijst() {
    const { fixture } = await render(ConcreteWerklijstComponent, {
      providers: [
        provideTranslateService(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { data: { werklijst: "MIJN_TAKEN" } },
            data: of({ tabelGegevens: mockTabelGegevens }),
          },
        },
      ],
    });
    return { component: fixture.componentInstance };
  }

  it("reads aantalPerPagina from route tabelGegevens on init", async () => {
    const { component } = await renderWerklijst();

    expect(component["aantalPerPagina"]()).toBe(25);
  });

  it("reads pageSizeOptions from route tabelGegevens on init", async () => {
    const { component } = await renderWerklijst();

    expect(component["pageSizeOptions"]()).toEqual([10, 25, 50]);
  });

  it("reads werklijstRechten from route tabelGegevens on init", async () => {
    const { component } = await renderWerklijst();

    expect(component["werklijstRechten"]()).toEqual(
      mockTabelGegevens.werklijstRechten,
    );
  });

  it("stores the new page size under the werklijst of the route, the one it read its page size for", async () => {
    const { component } = await renderWerklijst();
    const event: PageEvent = { pageIndex: 0, pageSize: 50, length: 100 };

    component["paginatorChanged"](event);
    await sleep();

    const request = TestBed.inject(HttpTestingController).expectOne(
      "/rest/gebruikersvoorkeuren/aantal-per-pagina/MIJN_TAKEN/50",
    );
    expect(request.request.method).toBe("PUT");
    expect(component["aantalPerPagina"]()).toBe(50);
  });

  it("does not store the page size when it is unchanged", async () => {
    const { component } = await renderWerklijst();
    const event: PageEvent = { pageIndex: 1, pageSize: 25, length: 100 };

    component["paginatorChanged"](event);
    await sleep();

    TestBed.inject(HttpTestingController).expectNone(() => true);
  });
});
