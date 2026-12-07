/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { provideZonelessChangeDetection } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MatDialogRef } from "@angular/material/dialog";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { provideTranslateService } from "@ngx-translate/core";
import { provideTanStackQuery } from "@tanstack/angular-query-experimental";
import { render, screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../../setupJest";
import { UtilService } from "../../../core/service/util.service";
import { ReferentieTabelCreateDialogComponent } from "./referentie-tabel-create-dialog.component";

async function setup() {
  const user = userEvent.setup();
  const dialogRef = fromPartial<
    MatDialogRef<ReferentieTabelCreateDialogComponent, number>
  >({ close: jest.fn(), disableClose: false });

  const { fixture } = await render(ReferentieTabelCreateDialogComponent, {
    imports: [NoopAnimationsModule],
    providers: [
      provideTranslateService(),
      provideZonelessChangeDetection(),
      provideHttpClient(withXhr(), withInterceptorsFromDi()),
      provideHttpClientTesting(),
      provideTanStackQuery(testQueryClient),
      { provide: MatDialogRef, useValue: dialogRef },
    ],
  });

  const httpTestingController = TestBed.inject(HttpTestingController);
  const openSnackbar = jest
    .spyOn(TestBed.inject(UtilService), "openSnackbar")
    .mockImplementation(() => undefined);

  return { user, fixture, httpTestingController, dialogRef, openSnackbar };
}

const codeField = () => screen.getByRole("textbox", { name: "Tabel" });
const nameField = () => screen.getByRole("textbox", { name: "Name" });
const addButton = () => screen.getByRole("button", { name: "actie.toevoegen" });

describe(ReferentieTabelCreateDialogComponent.name, () => {
  it("shows the add title", async () => {
    await setup();

    expect(
      screen.getByRole("heading", { name: "referentietabel.toevoegen.titel" }),
    ).toBeVisible();
  });

  it("closes without a result on cancel", async () => {
    const { user, dialogRef } = await setup();

    await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

    expect(dialogRef.close).toHaveBeenCalledWith();
  });

  it("closes without a result from the close button in the title bar", async () => {
    const { user, dialogRef } = await setup();

    await user.click(within(screen.getByRole("heading")).getByRole("button"));

    expect(dialogRef.close).toHaveBeenCalledWith();
  });

  it("only offers to add once both the code and the name are filled in", async () => {
    const { user } = await setup();
    expect(addButton()).toBeDisabled();

    await user.type(codeField(), "NEW_CODE");
    expect(addButton()).toBeDisabled();

    await user.type(nameField(), "New name");
    expect(addButton()).toBeEnabled();

    await user.clear(codeField());
    expect(addButton()).toBeDisabled();
  });

  it("accepts no more than 256 characters for the code and the name", async () => {
    const { user } = await setup();

    await user.click(codeField());
    await user.paste("a".repeat(257));
    await user.click(nameField());
    await user.paste("b".repeat(257));

    expect(codeField()).toHaveValue("a".repeat(256));
    expect(nameField()).toHaveValue("b".repeat(256));
    expect(addButton()).toBeEnabled();
  });

  it("creates the table, closes with its id and shows a snackbar", async () => {
    const { user, httpTestingController, dialogRef, openSnackbar } =
      await setup();
    await user.type(codeField(), "NEW_CODE");
    await user.type(nameField(), "New name");

    await user.click(addButton());
    await new Promise(requestAnimationFrame);

    const request = httpTestingController.expectOne("/rest/referentietabellen");
    expect(request.request.method).toBe("POST");
    expect(request.request.body).toEqual({
      code: "NEW_CODE",
      name: "New name",
      systemTable: false,
      values: [],
    });
    request.flush({ id: 7, code: "NEW_CODE", name: "New name" });
    await sleep();

    expect(openSnackbar).toHaveBeenCalledWith(
      "msg.referentietabel.toegevoegd",
      {
        tabel: "NEW_CODE",
      },
    );
    expect(dialogRef.close).toHaveBeenCalledWith(7);
  });

  it("cannot be closed from outside while the table is being created", async () => {
    const { user, fixture, httpTestingController, dialogRef } = await setup();
    await user.type(codeField(), "NEW_CODE");
    await user.type(nameField(), "New name");

    await user.click(addButton());
    await sleep();
    fixture.detectChanges();

    expect(dialogRef.disableClose).toBe(true);

    httpTestingController
      .expectOne("/rest/referentietabellen")
      .flush({ id: 7, code: "NEW_CODE", name: "New name" });
    await sleep();
    await sleep();
    fixture.detectChanges();

    expect(dialogRef.disableClose).toBe(false);
  });
});
