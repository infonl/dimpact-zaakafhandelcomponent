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
import { provideTranslateService } from "@ngx-translate/core";
import { provideTanStackQuery } from "@tanstack/angular-query-experimental";
import { render, screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../../../setupJest";
import { UtilService } from "../../../../core/service/util.service";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { required } from "../../../../shared/utils/required";
import {
  ReferentieTabelValueDialogComponent,
  ReferentieTabelValueDialogData,
} from "./referentie-tabel-value-dialog.component";

const tabel = fromPartial<GeneratedType<"RestReferenceTable">>({
  id: 1,
  code: "TABEL_A",
  name: "Tabel A",
  values: [
    { id: 10, name: "Waarde A1" },
    { id: 11, name: "Waarde A2" },
  ],
});

async function setup(data: ReferentieTabelValueDialogData) {
  const user = userEvent.setup();
  const dialogRef = fromPartial<
    MatDialogRef<ReferentieTabelValueDialogComponent, boolean>
  >({ close: jest.fn(), disableClose: false });

  const { fixture } = await render(ReferentieTabelValueDialogComponent, {
    providers: [
      provideTranslateService(),
      provideZonelessChangeDetection(),
      provideHttpClient(withXhr(), withInterceptorsFromDi()),
      provideHttpClientTesting(),
      provideTanStackQuery(testQueryClient),
      { provide: MAT_DIALOG_DATA, useValue: data },
      { provide: MatDialogRef, useValue: dialogRef },
    ],
  });

  const httpTestingController = TestBed.inject(HttpTestingController);
  const openSnackbar = jest
    .spyOn(TestBed.inject(UtilService), "openSnackbar")
    .mockImplementation(() => undefined);

  return { user, fixture, httpTestingController, dialogRef, openSnackbar };
}

const valueField = () => screen.getByRole("textbox", { name: "Value" });
const saveButton = () => screen.getByRole("button", { name: "actie.opslaan" });

describe(ReferentieTabelValueDialogComponent.name, () => {
  it("shows the add title and icon and an empty value when no value is passed", async () => {
    await setup({ tabel });

    const heading = screen.getByRole("heading", {
      name: "referentietabel.waarde-toevoegen",
    });
    expect(heading).toHaveTextContent("add_circle");
    expect(valueField()).toHaveValue("");
  });

  it("shows the edit title and pre-fills the name when a value is passed", async () => {
    await setup({ tabel, value: required(tabel.values, "values")[0] });

    expect(
      screen.getByRole("heading", {
        name: "referentietabel.waarde-titel-wijzigen",
      }),
    ).toBeVisible();
    expect(valueField()).toHaveValue("Waarde A1");
  });

  it("closes with false on cancel", async () => {
    const { user, dialogRef } = await setup({ tabel });

    await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

    expect(dialogRef.close).toHaveBeenCalledWith(false);
  });

  it("closes with false from the close button in the title bar", async () => {
    const { user, dialogRef } = await setup({ tabel });

    await user.click(within(screen.getByRole("heading")).getByRole("button"));

    expect(dialogRef.close).toHaveBeenCalledWith(false);
  });

  it("does not offer to save an empty value", async () => {
    const { user } = await setup({ tabel });
    expect(saveButton()).toBeDisabled();

    await user.type(valueField(), "a");
    await user.clear(valueField());

    expect(saveButton()).toBeDisabled();
  });

  it("does not offer to save an unchanged value", async () => {
    await setup({ tabel, value: required(tabel.values, "values")[0] });

    expect(saveButton()).toBeDisabled();
  });

  it("accepts no more than 1000 characters for the value", async () => {
    const { user } = await setup({ tabel });

    await user.click(valueField());
    await user.paste("a".repeat(1001));

    expect(valueField()).toHaveValue("a".repeat(1000));
    expect(saveButton()).toBeEnabled();
  });

  it("appends the new value, closes with true and shows a snackbar when adding", async () => {
    const { user, httpTestingController, dialogRef, openSnackbar } =
      await setup({ tabel });
    await user.type(valueField(), "Waarde A3");

    await user.click(saveButton());
    await new Promise(requestAnimationFrame);

    const request = httpTestingController.expectOne(
      "/rest/referentietabellen/1",
    );
    expect(request.request.method).toBe("PUT");
    expect(request.request.body).toEqual({
      code: "TABEL_A",
      name: "Tabel A",
      values: [
        { id: 10, name: "Waarde A1" },
        { id: 11, name: "Waarde A2" },
        { name: "Waarde A3" },
      ],
    });
    request.flush({});
    await sleep();

    expect(openSnackbar).toHaveBeenCalledWith(
      "msg.referentietabel.waarde-toegevoegd",
      { value: "Waarde A3" },
    );
    expect(dialogRef.close).toHaveBeenCalledWith(true);
  });

  it("renames the selected value when editing", async () => {
    const { user, httpTestingController, dialogRef, openSnackbar } =
      await setup({ tabel, value: required(tabel.values, "values")[0] });
    await user.type(valueField(), " gewijzigd");

    await user.click(saveButton());
    await new Promise(requestAnimationFrame);

    const request = httpTestingController.expectOne(
      "/rest/referentietabellen/1",
    );
    expect(request.request.method).toBe("PUT");
    expect(request.request.body).toEqual({
      code: "TABEL_A",
      name: "Tabel A",
      values: [
        { id: 10, name: "Waarde A1 gewijzigd" },
        { id: 11, name: "Waarde A2" },
      ],
    });
    request.flush({});
    await sleep();

    expect(openSnackbar).toHaveBeenCalledWith(
      "msg.referentietabel.waarde-gewijzigd",
      { value: "Waarde A1 gewijzigd" },
    );
    expect(dialogRef.close).toHaveBeenCalledWith(true);
  });

  it("cannot be closed from outside while the value is being saved", async () => {
    const { user, fixture, httpTestingController, dialogRef } = await setup({
      tabel,
    });
    await user.type(valueField(), "Waarde A3");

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
