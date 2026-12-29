/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { Provider } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { provideTanStackQuery } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor } from "@testing-library/angular";
import { sleep } from "../../../../setupJest";
import { QUERY_CLIENT } from "../../shared/http/query-client";
import { FoutAfhandelingService } from "../fout-afhandeling.service";
import { FoutDetailedDialogComponent } from "./fout-detailed-dialog.component";

const SERVER_ERROR_TEXTS_URL = "/rest/referentietabellen/server-error-text";

async function setup(
  showServerErrorTexts: boolean,
  providers: Provider[] = [],
  waarschuwing?: string,
  titel?: string,
) {
  await render(FoutDetailedDialogComponent, {
    providers: [
      provideTranslateService(),
      { provide: MatDialogRef, useValue: { close: jest.fn() } },
      {
        provide: MAT_DIALOG_DATA,
        useValue: {
          error: "Er is een fout opgetreden",
          details: "",
          showServerErrorTexts,
          waarschuwing,
          titel,
        },
      },
      ...providers,
    ],
  });

  return { httpTestingController: TestBed.inject(HttpTestingController) };
}

describe(FoutDetailedDialogComponent.name, () => {
  it("shows the waarschuwing it is given above the error", async () => {
    await setup(false, [], "fakeWaarschuwing");

    expect(screen.getByText("fakeWaarschuwing")).toBeInTheDocument();
    expect(screen.getByText("warning")).toBeInTheDocument();
  });

  it("shows the general title when it is given no title of its own", async () => {
    await setup(false);

    expect(
      screen.getByText("dialoog.error.titel.algemeen"),
    ).toBeInTheDocument();
  });

  it("shows the title it is given instead of the general one", async () => {
    await setup(false, [], "fakeWaarschuwing", "fakeTitel");

    expect(screen.getByText("fakeTitel")).toBeInTheDocument();
    expect(
      screen.queryByText("dialoog.error.titel.algemeen"),
    ).not.toBeInTheDocument();
  });

  it("does not load the server error texts when it does not show them", async () => {
    const { httpTestingController } = await setup(false);
    await sleep();

    httpTestingController.expectNone(SERVER_ERROR_TEXTS_URL);
  });

  it("loads and shows the server error texts when it shows them", async () => {
    const { httpTestingController } = await setup(true);

    const request = await waitFor(() =>
      httpTestingController.expectOne(SERVER_ERROR_TEXTS_URL),
    );
    request.flush(["Neem contact op met de beheerder"]);

    expect(
      await screen.findByText("Neem contact op met de beheerder"),
    ).toBeInTheDocument();
  });

  it("neither retries nor opens another error dialog when the server error texts fail to load", async () => {
    const { httpTestingController } = await setup(true, [
      provideTanStackQuery(QUERY_CLIENT),
    ]);
    const foutAfhandelen = jest.spyOn(
      TestBed.inject(FoutAfhandelingService),
      "foutAfhandelen",
    );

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
