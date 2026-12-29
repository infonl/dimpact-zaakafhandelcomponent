/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import {
  NotificationDialogComponent,
  NotificationDialogData,
} from "./notification-dialog.component";

describe("NotificationDialogComponent", () => {
  const melding = "Test <b>melding</b>";

  async function renderDialog() {
    const dialogRef = { close: jest.fn() };
    await render(NotificationDialogComponent, {
      providers: [
        provideTranslateService(),
        { provide: MatDialogRef, useValue: dialogRef },
        {
          provide: MAT_DIALOG_DATA,
          useValue: new NotificationDialogData(melding),
        },
      ],
    });
    return { dialogRef };
  }

  it("displays the message as HTML", async () => {
    await renderDialog();

    expect(screen.getByRole("paragraph").innerHTML).toBe(melding);
  });

  it("closes the dialog with true when the user confirms", async () => {
    const { dialogRef } = await renderDialog();

    await userEvent
      .setup()
      .click(screen.getByRole("button", { name: "actie.ok" }));

    expect(dialogRef.close).toHaveBeenCalledWith(true);
  });
});
