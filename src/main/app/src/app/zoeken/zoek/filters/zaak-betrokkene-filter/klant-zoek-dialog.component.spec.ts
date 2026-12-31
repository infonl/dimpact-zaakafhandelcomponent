/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import { fromPartial } from "src/test-helpers";
import { KlantZoekComponent } from "../../../../klanten/zoek/klanten/klant-zoek.component";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { KlantZoekDialog } from "./klant-zoek-dialog.component";

describe(KlantZoekDialog.name, () => {
  const renderDialog = async () => {
    const closeDialog = jest.fn();
    const { fixture } = await render(KlantZoekDialog, {
      providers: [
        provideTranslateService(),
        { provide: MatDialogRef, useValue: { close: closeDialog } },
      ],
    });
    return { closeDialog, fixture };
  };

  it("renders the klant-zoek component", async () => {
    await renderDialog();

    expect(
      screen.getByRole("tab", { name: /actie\.zoeken\.bedrijf/ }),
    ).toBeInTheDocument();
  });

  it("closes the dialog with the klant when klant event is emitted", async () => {
    const { closeDialog, fixture } = await renderDialog();
    const klantZoekDebugElement = fixture.debugElement.query(
      (debugElement) => debugElement.name === "zac-klant-zoek",
    );
    const fakeKlant = fromPartial<GeneratedType<"RestPersoon">>({
      bsn: "123456789",
    });
    (klantZoekDebugElement.componentInstance as KlantZoekComponent).klant.emit(
      fakeKlant,
    );
    expect(closeDialog).toHaveBeenCalledWith(fakeKlant);
  });
});
