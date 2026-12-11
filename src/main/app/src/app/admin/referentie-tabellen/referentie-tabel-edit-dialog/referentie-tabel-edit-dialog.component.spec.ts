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
import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { provideTranslateService } from "@ngx-translate/core";
import { provideTanStackQuery } from "@tanstack/angular-query-experimental";
import { render, screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../../setupJest";
import { UtilService } from "../../../core/service/util.service";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { ReferentieTabelEditDialogComponent } from "./referentie-tabel-edit-dialog.component";

const tabel = fromPartial<GeneratedType<"RestReferenceTable">>({
  id: 1,
  code: "TABEL_A",
  name: "Tabel A",
  values: [{ id: 10, name: "Waarde A1" }],
});

async function setup() {
  const user = userEvent.setup();
  const dialogRef = fromPartial<
    MatDialogRef<ReferentieTabelEditDialogComponent, boolean>
  >({ close: jest.fn(), disableClose: false });

  const { fixture } = await render(ReferentieTabelEditDialogComponent, {
    imports: [NoopAnimationsModule],
    providers: [
      provideTranslateService(),
      provideZonelessChangeDetection(),
      provideHttpClient(withXhr(), withInterceptorsFromDi()),
      provideHttpClientTesting(),
      provideTanStackQuery(testQueryClient),
      { provide: MAT_DIALOG_DATA, useValue: tabel },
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
const saveButton = () => screen.getByRole("button", { name: "actie.opslaan" });

describe(ReferentieTabelEditDialogComponent.name, () => {
  it("shows the code and name of the table, with a code that cannot be edited", async () => {
    await setup();

    expect(codeField()).toHaveValue("TABEL_A");
    expect(codeField()).toBeDisabled();
    expect(nameField()).toHaveValue("Tabel A");
    expect(nameField()).toBeEnabled();
  });

  it("closes with false on cancel", async () => {
    const { user, dialogRef } = await setup();

    await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

    expect(dialogRef.close).toHaveBeenCalledWith(false);
  });

  it("closes with false from the close button in the title bar", async () => {
    const { user, dialogRef } = await setup();

    await user.click(within(screen.getByRole("heading")).getByRole("button"));

    expect(dialogRef.close).toHaveBeenCalledWith(false);
  });

  it("does not offer to save an unchanged name", async () => {
    await setup();

    expect(saveButton()).toBeDisabled();
  });

  it("does not offer to save when the name is cleared", async () => {
    const { user } = await setup();

    await user.clear(nameField());

    expect(saveButton()).toBeDisabled();
  });

  it("accepts no more than 256 characters for the name", async () => {
    const { user } = await setup();

    await user.clear(nameField());
    await user.paste("a".repeat(257));

    expect(nameField()).toHaveValue("a".repeat(256));
    expect(saveButton()).toBeEnabled();
  });

  it("updates the name (keeping code and values), closes with true and shows a snackbar", async () => {
    const { user, httpTestingController, dialogRef, openSnackbar } =
      await setup();
    await user.type(nameField(), " gewijzigd");

    await user.click(saveButton());
    await new Promise(requestAnimationFrame);

    const request = httpTestingController.expectOne(
      "/rest/referentietabellen/1",
    );
    expect(request.request.method).toBe("PUT");
    expect(request.request.body).toEqual({
      code: "TABEL_A",
      name: "Tabel A gewijzigd",
      values: [{ id: 10, name: "Waarde A1" }],
    });
    request.flush({});
    await sleep();

    expect(openSnackbar).toHaveBeenCalledWith("msg.referentietabel.gewijzigd", {
      tabel: "TABEL_A",
    });
    expect(dialogRef.close).toHaveBeenCalledWith(true);
  });

  it("cannot be closed from outside while the name is being saved", async () => {
    const { user, fixture, httpTestingController, dialogRef } = await setup();
    await user.type(nameField(), " gewijzigd");

    await user.click(saveButton());
    await sleep();
    fixture.detectChanges();

    expect(dialogRef.disableClose).toBe(true);

    httpTestingController.expectOne("/rest/referentietabellen/1").flush({});
    await sleep();
    await sleep();
    fixture.detectChanges();

    expect(dialogRef.disableClose).toBe(false);
  });
});
