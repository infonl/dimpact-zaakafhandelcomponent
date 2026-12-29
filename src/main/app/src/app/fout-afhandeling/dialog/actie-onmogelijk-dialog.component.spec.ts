/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ActieOnmogelijkDialogComponent } from "./actie-onmogelijk-dialog.component";

async function setup() {
  const mockDialogRef: Pick<
    MatDialogRef<ActieOnmogelijkDialogComponent>,
    "close"
  > = { close: jest.fn() };

  await render(ActieOnmogelijkDialogComponent, {
    providers: [
      provideTranslateService(),
      { provide: MatDialogRef, useValue: mockDialogRef },
    ],
  });

  return { mockDialogRef, user: userEvent.setup() };
}

describe(ActieOnmogelijkDialogComponent.name, () => {
  it("renders the onmogelijk body text in the dialog content", async () => {
    await setup();

    expect(
      screen.getByText("dialoog.error.body.onmogelijk.opgeschort"),
    ).toBeInTheDocument();
  });

  it("toolbar close button calls dialogRef.close()", async () => {
    const { user, mockDialogRef } = await setup();

    await user.click(screen.getByText("close"));

    expect(mockDialogRef.close).toHaveBeenCalled();
  });

  it("actions close button calls dialogRef.close()", async () => {
    const { user, mockDialogRef } = await setup();

    const [, actionsClose] = screen.getAllByRole("button", {
      name: "actie.sluiten",
    });
    await user.click(actionsClose);

    expect(mockDialogRef.close).toHaveBeenCalled();
  });
});
