/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideHttpClient, withXhr } from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { Component, inject } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { PageEvent } from "@angular/material/paginator";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { ActivatedRoute, provideRouter } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { of } from "rxjs";
import { fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../../setupJest";
import { GebruikersvoorkeurenService } from "../../../gebruikersvoorkeuren/gebruikersvoorkeuren.service";
import { GeneratedType } from "../../utils/generated-types";
import { TabelGegevens } from "../model/tabel-gegevens";
import { WerklijstComponent } from "./werklijst-component";

@Component({
  template: "",
  standalone: true,
})
class ConcreteWerklijstComponent extends WerklijstComponent {
  readonly gebruikersvoorkeurenService = inject(GebruikersvoorkeurenService);
  readonly route = inject(ActivatedRoute);

  constructor() {
    super();
  }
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
  let component: ConcreteWerklijstComponent;
  let fixture: ComponentFixture<ConcreteWerklijstComponent>;
  let httpTestingController: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ConcreteWerklijstComponent, NoopAnimationsModule],
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { data: { werklijst: "MIJN_TAKEN" } },
            data: of({ tabelGegevens: mockTabelGegevens }),
          },
        },
      ],
    }).compileComponents();

    httpTestingController = TestBed.inject(HttpTestingController);

    fixture = TestBed.createComponent(ConcreteWerklijstComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it("reads aantalPerPagina from route tabelGegevens on init", () => {
    expect(component["aantalPerPagina"]()).toBe(25);
  });

  it("reads pageSizeOptions from route tabelGegevens on init", () => {
    expect(component["pageSizeOptions"]()).toEqual([10, 25, 50]);
  });

  it("reads werklijstRechten from route tabelGegevens on init", () => {
    expect(component["werklijstRechten"]()).toEqual(
      mockTabelGegevens.werklijstRechten,
    );
  });

  it("stores the new page size under the werklijst of the route, the one it read its page size for", async () => {
    const event: PageEvent = { pageIndex: 0, pageSize: 50, length: 100 };

    component["paginatorChanged"](event);
    await sleep();

    const request = httpTestingController.expectOne(
      "/rest/gebruikersvoorkeuren/aantal-per-pagina/MIJN_TAKEN/50",
    );
    expect(request.request.method).toBe("PUT");
    expect(component["aantalPerPagina"]()).toBe(50);
  });

  it("does not store the page size when it is unchanged", async () => {
    const event: PageEvent = { pageIndex: 1, pageSize: 25, length: 100 };

    component["paginatorChanged"](event);
    await sleep();

    httpTestingController.expectNone(() => true);
  });
});
