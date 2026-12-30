/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { sleep } from "../../../../../setupJest";
import { injectPendingTestMutation } from "../../../../test-helpers";
import { dialogWrite } from "../dialog-write";
import {
  RedenDialogData,
  RedenDialogFormComponent,
} from "./reden-dialog-form.component";

const setup = async (
  data: Partial<RedenDialogData> | (() => Partial<RedenDialogData>) = {},
) => {
  const dialogRefMock = { close: jest.fn(), disableClose: false };

  const { fixture } = await render(RedenDialogFormComponent, {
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

  return { component: fixture.componentInstance, dialogRefMock };
};

const setupWithPendingWrite = async () => {
  let pending!: ReturnType<typeof injectPendingTestMutation<string>>;
  const { component, dialogRefMock } = await setup(() => {
    pending = injectPendingTestMutation<string>();
    return { write: dialogWrite(pending.mutation, (reden: string) => reden) };
  });
  return { component, dialogRefMock, ...pending };
};

describe(RedenDialogFormComponent.name, () => {
  const user = userEvent.setup();

  const redenField = () => screen.getByRole("textbox", { name: "Reden" });
  const submitButton = () => screen.getByRole("button", { name: "actie.ja" });
  const cancelButton = () =>
    screen.getByRole("button", { name: "actie.annuleren" });

  async function submitReden(reden = "een geldige reden") {
    await user.type(redenField(), reden);
    await user.click(submitButton());
  }

  it("renders a single-line input by default", async () => {
    await setup({ multiline: false });

    expect(redenField()).toBeInstanceOf(HTMLInputElement);
  });

  it("renders a textarea when multiline is true", async () => {
    await setup({ multiline: true });

    expect(redenField()).toBeInstanceOf(HTMLTextAreaElement);
  });

  it("disables submit until a valid, dirty reden is entered", async () => {
    await setup();
    expect(submitButton()).toBeDisabled();

    await user.type(redenField(), "een geldige reden");

    expect(submitButton()).toBeEnabled();
  });

  it("does not run the write when submitted while pristine", async () => {
    const { component, mutationFn } = await setupWithPendingWrite();

    component["form"].controls.reden.setValue("reden");
    component["submit"]();
    await sleep();

    expect(component["form"].valid).toBe(true);
    expect(component["loading"]()).toBe(false);
    expect(mutationFn).not.toHaveBeenCalled();
  });

  it("runs the mutation with the entered reden and closes with true when it succeeds", async () => {
    const { dialogRefMock, mutationFn, finish } = await setupWithPendingWrite();

    await submitReden("mijn reden");
    await waitFor(() =>
      expect(mutationFn).toHaveBeenCalledWith("mijn reden", expect.anything()),
    );
    finish();

    await waitFor(() => expect(dialogRefMock.close).toHaveBeenCalledWith(true));
  });

  it("closes with false when the mutation fails", async () => {
    const { dialogRefMock, fail } = await setupWithPendingWrite();

    await submitReden();
    fail(new Error("x"));

    await waitFor(() =>
      expect(dialogRefMock.close).toHaveBeenCalledWith(false),
    );
  });

  it("cannot be closed while the mutation is pending", async () => {
    const { dialogRefMock } = await setupWithPendingWrite();

    await submitReden();

    await waitFor(() => expect(dialogRefMock.disableClose).toBe(true));
  });

  it("closes with true when confirming without a write", async () => {
    const { dialogRefMock } = await setup();

    await submitReden();

    expect(dialogRefMock.close).toHaveBeenCalledWith(true);
  });

  it("close() dismisses the dialog with false", async () => {
    const { dialogRefMock } = await setup();

    await user.click(cancelButton());

    expect(dialogRefMock.close).toHaveBeenCalledWith(false);
  });

  it("close() does nothing while the mutation is pending", async () => {
    const { component, dialogRefMock } = await setupWithPendingWrite();
    await submitReden();
    await waitFor(() => expect(cancelButton()).toBeDisabled());

    component["close"]();

    expect(dialogRefMock.close).not.toHaveBeenCalled();
  });

  it("applies the provided label, button labels and maxlength", async () => {
    const { component } = await setup({
      label: "actie.zaak.heropenen.reden",
      confirmButtonActionKey: "actie.zaak.heropenen",
      cancelButtonActionKey: "actie.annuleren.anders",
      maxlength: 100,
    });

    expect(
      screen.getByRole("textbox", { name: "Actie.zaak.heropenen.reden" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "actie.zaak.heropenen" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "actie.annuleren.anders" }),
    ).toBeInTheDocument();

    component["form"].controls.reden.setValue("x".repeat(101));
    expect(component["form"].controls.reden.hasError("maxlength")).toBe(true);
  });
});
