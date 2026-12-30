/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent, { UserEvent } from "@testing-library/user-event";
import { of } from "rxjs";
import { fromPartial } from "src/test-helpers";
import { injectPendingTestMutation } from "../../../test-helpers";
import { dialogWrite } from "../../shared/dialog/dialog-write";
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

const setup = async () => {
  const dialogRefMock = { close: jest.fn(), disableClose: false };
  let pending!: ReturnType<typeof injectPendingTestMutation<Reden>>;

  const { fixture } = await render(ZaakAfbrekenDialogFormComponent, {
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

  return {
    user: userEvent.setup(),
    component: fixture.componentInstance,
    dialogRefMock,
    ...pending,
  };
};

const submitButton = () =>
  screen.getByRole("button", { name: "actie.zaak.afbreken" });

const redenSelect = () =>
  screen.getByRole("combobox", { name: /actie\.zaak\.afbreken\.reden/i });

const selectReden = async (user: UserEvent) => {
  await user.click(redenSelect());
  await user.click(screen.getByRole("option", { name: "Ingetrokken" }));
};

describe(ZaakAfbrekenDialogFormComponent.name, () => {
  it("renders a select for the reden", async () => {
    await setup();

    expect(redenSelect()).toBeInTheDocument();
  });

  it("disables submit until a reden is selected", async () => {
    const { user } = await setup();
    expect(submitButton()).toBeDisabled();

    await selectReden(user);

    expect(submitButton()).toBeEnabled();
  });

  it("runs the mutation with the selected reden and closes with true when it succeeds", async () => {
    const { user, dialogRefMock, mutationFn, finish } = await setup();

    await selectReden(user);
    await user.click(submitButton());
    await waitFor(() =>
      expect(mutationFn).toHaveBeenCalledWith(reden, expect.anything()),
    );
    finish();

    await waitFor(() => expect(dialogRefMock.close).toHaveBeenCalledWith(true));
  });

  it("cannot be closed while the mutation is pending", async () => {
    const { user, component, dialogRefMock } = await setup();

    await selectReden(user);
    await user.click(submitButton());

    await waitFor(() => expect(dialogRefMock.disableClose).toBe(true));
    component["close"]();
    expect(dialogRefMock.close).not.toHaveBeenCalled();
  });

  it("closes with false when the mutation fails", async () => {
    const { user, dialogRefMock, fail } = await setup();

    await selectReden(user);
    await user.click(submitButton());
    fail(new Error("x"));

    await waitFor(() =>
      expect(dialogRefMock.close).toHaveBeenCalledWith(false),
    );
  });

  it("close() dismisses the dialog with false", async () => {
    const { component, dialogRefMock } = await setup();
    component["close"]();
    expect(dialogRefMock.close).toHaveBeenCalledWith(false);
  });
});
