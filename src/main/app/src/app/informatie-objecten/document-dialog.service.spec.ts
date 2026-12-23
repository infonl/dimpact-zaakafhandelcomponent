/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { signal } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MatDialog } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { of } from "rxjs";
import { fromPartial } from "../../test-helpers";
import { ConfirmDialogComponent } from "../shared/confirm-dialog/confirm-dialog.component";
import { DialogWrite } from "../shared/dialog/dialog-write";
import { RedenDialogFormComponent } from "../shared/dialog/reden-dialog-form/reden-dialog-form.component";
import { required } from "../shared/utils/required";
import { DocumentDialogService } from "./document-dialog.service";

// A write is opaque to this service: it only hands it to the dialog.
const write = <TInput,>(): DialogWrite<TInput> =>
  fromPartial<DialogWrite<TInput>>({ isPending: signal(false) });

const setup = () => {
  const open = jest.fn().mockReturnValue({ afterClosed: () => of(true) });

  TestBed.configureTestingModule({
    providers: [
      provideTranslateService(),
      DocumentDialogService,
      { provide: MatDialog, useValue: { open } },
    ],
  });

  return { service: TestBed.inject(DocumentDialogService), open };
};

describe(DocumentDialogService.name, () => {
  it("ontkoppelDocument opens a multiline reden dialog with the given melding", () => {
    const { service, open } = setup();
    const ontkoppelWrite = write();

    service.openOntkoppelDocument("een melding", ontkoppelWrite);

    expect(open).toHaveBeenCalledWith(
      RedenDialogFormComponent,
      expect.anything(),
    );
    const data = required(open.mock.calls.at(-1), "dialog call")[1].data;
    expect(data.titleKey).toBe("actie.document.ontkoppelen");
    expect(data.multiline).toBe(true);
    expect(data.melding).toBe("een melding");
    expect(data.write).toBe(ontkoppelWrite);
  });

  describe("verwijderDocument", () => {
    it("opens a reden dialog when the document belongs to a zaak", () => {
      const { service, open } = setup();
      const deleteWrite = write();

      service.openVerwijderDocument({
        hasZaak: true,
        documentTitel: "doc.pdf",
        write: deleteWrite,
      });

      expect(open).toHaveBeenCalledWith(
        RedenDialogFormComponent,
        expect.anything(),
      );
      const data = required(open.mock.calls.at(-1), "dialog call")[1].data;
      expect(data.titleKey).toBe("actie.document.verwijderen");
      expect(data.maxlength).toBe(100);
      expect(data.write).toBe(deleteWrite);
    });

    it("opens a plain confirm dialog (no reden) that runs the delete on confirm when there is no zaak", () => {
      const { service, open } = setup();
      const deleteWrite = write();

      service.openVerwijderDocument({
        hasZaak: false,
        documentTitel: "doc.pdf",
        write: deleteWrite,
      });

      expect(open).toHaveBeenCalledWith(
        ConfirmDialogComponent,
        expect.anything(),
      );
      expect(
        required(open.mock.calls.at(-1), "dialog call")[1].data.write,
      ).toBe(deleteWrite);
    });
  });
});
