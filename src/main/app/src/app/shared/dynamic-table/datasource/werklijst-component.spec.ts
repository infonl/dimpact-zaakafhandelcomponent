/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { Component, inject } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MatPaginatorModule } from "@angular/material/paginator";
import { ActivatedRoute } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { fromPartial } from "src/test-helpers";
import { sleep } from "../../../../../setupJest";
import { GebruikersvoorkeurenService } from "../../../gebruikersvoorkeuren/gebruikersvoorkeuren.service";
import { GeneratedType } from "../../utils/generated-types";
import { TabelGegevens } from "../model/tabel-gegevens";
import { WerklijstComponent } from "./werklijst-component";

@Component({
  imports: [MatPaginatorModule],
  standalone: true,
  template: `
    <mat-paginator
      [length]="100"
      [pageSize]="aantalPerPagina()"
      [pageSizeOptions]="pageSizeOptions()"
      (page)="paginatorChanged($event)"
    />
    @if (werklijstRechten()?.canInbox) {
      <p>fakeInbox</p>
    }
  `,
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
  const user = userEvent.setup();

  async function renderWerklijst() {
    await render(ConcreteWerklijstComponent, {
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
  }

  const pageSize = () => screen.getByRole("combobox");

  it("reads aantalPerPagina from route tabelGegevens on init", async () => {
    await renderWerklijst();

    await waitFor(() => expect(pageSize()).toHaveTextContent("25"));
  });

  it("reads pageSizeOptions from route tabelGegevens on init", async () => {
    await renderWerklijst();

    await user.click(pageSize());

    expect(
      screen
        .getAllByRole("option")
        .map(({ textContent }) => textContent.trim()),
    ).toEqual(["10", "25", "50"]);
  });

  it("reads werklijstRechten from route tabelGegevens on init", async () => {
    await renderWerklijst();

    expect(screen.getByText("fakeInbox")).toBeInTheDocument();
  });

  it("stores the new page size under the werklijst of the route, the one it read its page size for", async () => {
    await renderWerklijst();

    await user.click(pageSize());
    await user.click(screen.getByRole("option", { name: "50" }));
    await sleep();

    const request = TestBed.inject(HttpTestingController).expectOne(
      "/rest/gebruikersvoorkeuren/aantal-per-pagina/MIJN_TAKEN/50",
    );
    expect(request.request.method).toBe("PUT");
    await waitFor(() => expect(pageSize()).toHaveTextContent("50"));
  });

  it("does not store the page size when the user goes to another page", async () => {
    await renderWerklijst();

    await user.click(screen.getByRole("button", { name: "Next page" }));
    await sleep();

    TestBed.inject(HttpTestingController).expectNone(() => true);
  });
});
