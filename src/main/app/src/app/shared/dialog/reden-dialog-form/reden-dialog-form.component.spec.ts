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
import { injectPendingTestMutation } from "../../../../test-helpers";
import { ZacInput } from "../../form/input/input";
import { ZacTextarea } from "../../form/textarea/textarea";
import { dialogWrite } from "../dialog-write";
import {
  RedenDialogData,
  RedenDialogFormComponent,
} from "./reden-dialog-form.component";

const setup = (
  data: Partial<RedenDialogData> | (() => Partial<RedenDialogData>) = {},
) => {
  const dialogRefMock = { close: jest.fn(), disableClose: false };

  TestBed.configureTestingModule({
    imports: [RedenDialogFormComponent, NoopAnimationsModule],
    providers: [
      provideTranslateService(),
      {
        provide: MAT_DIALOG_DATA,
        useFactory: (): RedenDialogData => ({
          titleKey: "actie.zaak.heropenen.reden",
          ...(typeof data === "function" ? data() : data),
        }),
      },
      { provide: MatDialogRef, useValue: dialogRefMock },
    ],
  });

  const fixture: ComponentFixture<RedenDialogFormComponent> =
    TestBed.createComponent(RedenDialogFormComponent);
  fixture.detectChanges();

  return { fixture, component: fixture.componentInstance, dialogRefMock };
};

const submitButton = () => screen.getByRole("button", { name: "actie.ja" });

// Enters a valid, dirty reden so the submit guard lets the write run.
const enterReden = (
  component: RedenDialogFormComponent,
  reden = "een geldige reden",
) => {
  const control = component["form"].controls.reden;
  control.setValue(reden);
  control.markAsDirty();
};

describe(RedenDialogFormComponent.name, () => {
  it("renders a single-line input by default", () => {
    const { fixture } = setup({ multiline: false });
    expect(fixture.debugElement.query(By.directive(ZacInput))).toBeTruthy();
    expect(fixture.debugElement.query(By.directive(ZacTextarea))).toBeNull();
  });

  it("renders a textarea when multiline is true", () => {
    const { fixture } = setup({ multiline: true });
    expect(fixture.debugElement.query(By.directive(ZacTextarea))).toBeTruthy();
    expect(fixture.debugElement.query(By.directive(ZacInput))).toBeNull();
  });

  it("disables submit until a valid, dirty reden is entered", () => {
    const { fixture, component } = setup();
    expect(submitButton()).toBeDisabled();

    enterReden(component);
    fixture.detectChanges();

    expect(submitButton()).not.toBeDisabled();
  });

  const setupWithPendingWrite = () => {
    let pending!: ReturnType<typeof injectPendingTestMutation<string>>;
    const result = setup(() => {
      pending = injectPendingTestMutation<string>();
      return {
        write: dialogWrite(pending.mutation, (reden: string) => reden),
      };
    });
    return { ...result, ...pending };
  };

  it("does not run the write when submitted while pristine", () => {
    const { component, mutationFn } = setupWithPendingWrite();

    component["form"].controls.reden.setValue("reden"); // valid but not dirty
    component["submit"]();

    expect(mutationFn).not.toHaveBeenCalled();
  });

  it("runs the mutation with the entered reden and closes with true when it succeeds", async () => {
    const { component, dialogRefMock, mutationFn, finish } =
      setupWithPendingWrite();

    enterReden(component, "mijn reden");
    component["submit"]();
    await waitFor(() =>
      expect(mutationFn).toHaveBeenCalledWith("mijn reden", expect.anything()),
    );
    finish();

    await waitFor(() => expect(dialogRefMock.close).toHaveBeenCalledWith(true));
  });

  it("closes with false when the mutation fails", async () => {
    const { component, dialogRefMock, fail } = setupWithPendingWrite();

    enterReden(component);
    component["submit"]();
    fail(new Error("x"));

    await waitFor(() =>
      expect(dialogRefMock.close).toHaveBeenCalledWith(false),
    );
  });

  it("cannot be closed while the mutation is pending", async () => {
    const { fixture, component, dialogRefMock } = setupWithPendingWrite();

    enterReden(component);
    component["submit"]();

    await waitFor(() => {
      fixture.detectChanges();
      expect(dialogRefMock.disableClose).toBe(true);
    });
  });

  it("closes with true when confirming without a write", () => {
    const { component, dialogRefMock } = setup();

    enterReden(component);
    component["submit"]();

    expect(dialogRefMock.close).toHaveBeenCalledWith(true);
  });

  it("close() dismisses the dialog with false", () => {
    const { component, dialogRefMock } = setup();
    component["close"]();
    expect(dialogRefMock.close).toHaveBeenCalledWith(false);
  });

  it("close() does nothing while the mutation is pending", async () => {
    const { component, dialogRefMock } = setupWithPendingWrite();
    enterReden(component);
    component["submit"]();
    await waitFor(() => expect(component["loading"]()).toBe(true));

    component["close"]();

    expect(dialogRefMock.close).not.toHaveBeenCalled();
  });

  it("applies the provided label, button labels and maxlength", () => {
    const { component } = setup({
      label: "actie.zaak.heropenen.reden",
      confirmButtonActionKey: "actie.zaak.heropenen",
      cancelButtonActionKey: "actie.annuleren.anders",
      maxlength: 100,
    });

    expect(component["label"]).toBe("actie.zaak.heropenen.reden");
    expect(component["submitLabel"]).toBe("actie.zaak.heropenen");
    expect(component["cancelLabel"]).toBe("actie.annuleren.anders");

    component["form"].controls.reden.setValue("x".repeat(101));
    expect(component["form"].controls.reden.hasError("maxlength")).toBe(true);
  });
});
