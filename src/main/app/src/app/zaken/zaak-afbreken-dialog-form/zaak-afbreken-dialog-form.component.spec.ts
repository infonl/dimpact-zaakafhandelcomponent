/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ComponentFixture, TestBed } from "@angular/core/testing";
import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { By } from "@angular/platform-browser";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { provideTranslateService } from "@ngx-translate/core";
import { screen, waitFor } from "@testing-library/angular";
import { of } from "rxjs";
import { fromPartial } from "src/test-helpers";
import { injectPendingTestMutation } from "../../../test-helpers";
import { dialogWrite } from "../../shared/dialog/dialog-write";
import { ZacSelect } from "../../shared/form/select/select";
import { GeneratedType } from "../../shared/utils/generated-types";
import {
  ZaakAfbrekenDialogData,
  ZaakAfbrekenDialogFormComponent,
} from "./zaak-afbreken-dialog-form.component";

const reden = fromPartial<GeneratedType<"RestZaakbeeindigReden">>({
  id: "42",
  naam: "Ingetrokken",
});

type Reden = GeneratedType<"RestZaakbeeindigReden">;

const setup = () => {
  const dialogRefMock = { close: jest.fn(), disableClose: false };
  let pending!: ReturnType<typeof injectPendingTestMutation<Reden>>;

  TestBed.configureTestingModule({
    imports: [ZaakAfbrekenDialogFormComponent, NoopAnimationsModule],
    providers: [
      provideTranslateService(),
      {
        provide: MAT_DIALOG_DATA,
        useFactory: (): ZaakAfbrekenDialogData => {
          pending = injectPendingTestMutation<Reden>();
          return {
            options: of([reden]),
            write: dialogWrite(pending.mutation, (selected: Reden) => selected),
          };
        },
      },
      { provide: MatDialogRef, useValue: dialogRefMock },
    ],
  });

  const fixture: ComponentFixture<ZaakAfbrekenDialogFormComponent> =
    TestBed.createComponent(ZaakAfbrekenDialogFormComponent);
  fixture.detectChanges();

  return {
    fixture,
    component: fixture.componentInstance,
    dialogRefMock,
    ...pending,
  };
};

const submitButton = () =>
  screen.getByRole("button", { name: "actie.zaak.afbreken" });

describe(ZaakAfbrekenDialogFormComponent.name, () => {
  it("renders a select for the reden", () => {
    const { fixture } = setup();
    expect(fixture.debugElement.query(By.directive(ZacSelect))).toBeTruthy();
  });

  it("disables submit until a reden is selected", () => {
    const { fixture, component } = setup();
    expect(submitButton()).toBeDisabled();

    component["form"].controls.reden.setValue(reden);
    component["form"].controls.reden.markAsDirty();
    fixture.detectChanges();

    expect(submitButton()).not.toBeDisabled();
  });

  it("runs the mutation with the selected reden and closes with true when it succeeds", async () => {
    const { component, dialogRefMock, mutationFn, finish } = setup();

    component["form"].controls.reden.setValue(reden);
    component["form"].controls.reden.markAsDirty();
    component["submit"]();
    await waitFor(() =>
      expect(mutationFn).toHaveBeenCalledWith(reden, expect.anything()),
    );
    finish();

    await waitFor(() => expect(dialogRefMock.close).toHaveBeenCalledWith(true));
  });

  it("cannot be closed while the mutation is pending", async () => {
    const { fixture, component, dialogRefMock } = setup();

    component["form"].controls.reden.setValue(reden);
    component["form"].controls.reden.markAsDirty();
    component["submit"]();

    await waitFor(() => {
      fixture.detectChanges();
      expect(dialogRefMock.disableClose).toBe(true);
    });
    component["close"]();
    expect(dialogRefMock.close).not.toHaveBeenCalled();
  });

  it("closes with false when the mutation fails", async () => {
    const { component, dialogRefMock, fail } = setup();

    component["form"].controls.reden.setValue(reden);
    component["form"].controls.reden.markAsDirty();
    component["submit"]();
    fail(new Error("x"));

    await waitFor(() =>
      expect(dialogRefMock.close).toHaveBeenCalledWith(false),
    );
  });

  it("close() dismisses the dialog with false", () => {
    const { component, dialogRefMock } = setup();
    component["close"]();
    expect(dialogRefMock.close).toHaveBeenCalledWith(false);
  });
});
