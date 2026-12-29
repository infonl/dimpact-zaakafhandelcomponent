/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { inject } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { QueryClient } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor } from "@testing-library/angular";
import { testQueryClient } from "../../../setupJest";
import { ReferentieTabelService } from "../admin/referentie-tabel.service";
import { QUERY_CLIENT } from "../shared/http/query-client";
import { FoutAfhandelingComponent } from "./fout-afhandeling.component";
import { FoutAfhandelingService } from "./fout-afhandeling.service";

const SERVER_ERROR_TEXTS_URL = "/rest/referentietabellen/server-error-text";

describe(FoutAfhandelingComponent.name, () => {
  const setup = (
    foutmelding: string,
    bericht: string,
    serverErrorTexts: string[],
  ) =>
    render(FoutAfhandelingComponent, {
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        const foutAfhandelingService = testBed.inject(FoutAfhandelingService);
        foutAfhandelingService.foutmelding = foutmelding;
        foutAfhandelingService.bericht = bericht;
        testQueryClient.setQueryData(
          testBed.inject(ReferentieTabelService).listServerErrorTexts()
            .queryKey,
          serverErrorTexts,
        );
      },
    });

  it("displays foutmelding in heading when set", async () => {
    await setup("Er is een fout opgetreden", "", []);

    expect(
      screen.getByRole("heading", { name: "Er is een fout opgetreden" }),
    ).toBeInTheDocument();
  });

  it("falls back to default translation key in heading when foutmelding is empty", async () => {
    await setup("", "", []);

    expect(
      screen.getByRole("heading", { name: "error-card.title.default" }),
    ).toBeInTheDocument();
  });

  it("shows bericht when bericht is non-empty", async () => {
    await setup("", "Neem contact op met de beheerder", []);

    expect(
      screen.getByText("Neem contact op met de beheerder"),
    ).toBeInTheDocument();
  });

  it("shows no paragraphs when there is neither bericht nor server error texts", async () => {
    await setup("Fout", "", []);

    expect(screen.queryAllByRole("paragraph")).toHaveLength(0);
  });

  it("shows the server error texts", async () => {
    await setup("", "", ["Server onbeschikbaar", "Probeer het later"]);

    expect(screen.getByText("Server onbeschikbaar")).toBeInTheDocument();
    expect(screen.getByText("Probeer het later")).toBeInTheDocument();
  });

  it("neither retries nor opens an error dialog when the server error texts fail to load", async () => {
    await render(FoutAfhandelingComponent, {
      providers: [
        provideTranslateService(),
        { provide: QueryClient, useFactory: () => inject(QUERY_CLIENT) },
      ],
    });
    const foutAfhandelen = jest.spyOn(
      TestBed.inject(FoutAfhandelingService),
      "foutAfhandelen",
    );
    const httpTestingController = TestBed.inject(HttpTestingController);

    const request = await waitFor(() =>
      httpTestingController.expectOne(SERVER_ERROR_TEXTS_URL),
    );
    request.flush(null, { status: 500, statusText: "Internal Server Error" });

    await waitFor(() =>
      expect(
        TestBed.inject(QUERY_CLIENT).getQueryState([SERVER_ERROR_TEXTS_URL]),
      ).toMatchObject({ status: "error", fetchStatus: "idle" }),
    );
    httpTestingController.expectNone(SERVER_ERROR_TEXTS_URL);
    expect(foutAfhandelen).not.toHaveBeenCalled();
  });
});
