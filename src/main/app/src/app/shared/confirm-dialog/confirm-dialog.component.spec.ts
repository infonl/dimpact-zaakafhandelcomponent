/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ComponentFixture, TestBed } from "@angular/core/testing";
import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { provideTranslateService } from "@ngx-translate/core";
import { screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { injectPendingTestMutation } from "../../../test-helpers";
import { dialogWrite } from "../dialog/dialog-write";
import {
  ConfirmDialogComponent,
  ConfirmDialogData,
} from "./confirm-dialog.component";

function setup(data: ConfirmDialogData | (() => ConfirmDialogData)) {
  const mockDialogRef: Pick<
    MatDialogRef<ConfirmDialogComponent>,
    "close" | "disableClose"
  > = { close: jest.fn(), disableClose: false };

  TestBed.configureTestingModule({
    imports: [ConfirmDialogComponent, NoopAnimationsModule],
    providers: [
      provideTranslateService(),
      { provide: MatDialogRef, useValue: mockDialogRef },
      {
        provide: MAT_DIALOG_DATA,
        useFactory: () => (typeof data === "function" ? data() : data),
      },
    ],
  });

  const fixture = TestBed.createComponent(ConfirmDialogComponent);
  fixture.detectChanges();
  return { fixture, mockDialogRef };
}

describe(ConfirmDialogComponent.name, () => {
  describe("message and uitleg", () => {
    it("renders the message key as HTML in the content area", () => {
      setup(new ConfirmDialogData("my.message.key"));
      expect(screen.getByText("my.message.key")).toBeInTheDocument();
    });

    it("shows uitleg when provided", () => {
      setup(
        new ConfirmDialogData(
          "msg.key",
          undefined,
          "Some <strong>extra</strong> explanation",
        ),
      );
      expect(screen.getByRole("strong")).toHaveTextContent("extra");
      expect(screen.getByText(/explanation/)).toHaveTextContent(
        "Some extra explanation",
      );
    });

    it("hides uitleg when not provided", () => {
      setup(new ConfirmDialogData("msg.key"));
      expect(screen.getByRole("paragraph")).toHaveTextContent("msg.key");
    });
  });

  describe("title, icon and button labels", () => {
    it("shows the default title and ja/nee buttons without options", () => {
      setup(new ConfirmDialogData("msg.key"));

      expect(screen.getByRole("heading")).toHaveTextContent("actie.bevestig");
      expect(screen.getByRole("button", { name: "actie.ja" })).toBeVisible();
      expect(screen.getByRole("button", { name: "actie.nee" })).toBeVisible();
    });

    it("shows the given title, icon and button labels", () => {
      setup(
        new ConfirmDialogData("msg.key", undefined, undefined, {
          titel: { key: "my.title.key" },
          icon: "delete",
          bevestigLabel: "actie.verwijderen",
          annuleerLabel: "actie.annuleren",
        }),
      );

      const heading = screen.getByRole("heading");
      expect(heading).toHaveTextContent("my.title.key");
      expect(heading).toHaveTextContent("delete");
      expect(
        screen.getByRole("button", { name: "actie.verwijderen" }),
      ).toBeVisible();
      expect(
        screen.getByRole("button", { name: "actie.annuleren" }),
      ).toBeVisible();
    });
  });

  describe("without a write", () => {
    let mockDialogRef: Pick<
      MatDialogRef<ConfirmDialogComponent>,
      "close" | "disableClose"
    >;

    beforeEach(() => {
      ({ mockDialogRef } = setup(new ConfirmDialogData("msg.key")));
    });

    it("X button closes the dialog with false", async () => {
      const user = userEvent.setup();
      await user.click(within(screen.getByRole("heading")).getByRole("button"));
      expect(mockDialogRef.close).toHaveBeenCalledWith(false);
    });

    it("cancel button closes the dialog with false", async () => {
      const user = userEvent.setup();
      await user.click(screen.getByRole("button", { name: "actie.nee" }));
      expect(mockDialogRef.close).toHaveBeenCalledWith(false);
    });

    it("confirm button closes the dialog with true", async () => {
      const user = userEvent.setup();
      await user.click(screen.getByRole("button", { name: "actie.ja" }));
      expect(mockDialogRef.close).toHaveBeenCalledWith(true);
    });
  });

  describe("with a write to run on confirm", () => {
    let fixture: ComponentFixture<ConfirmDialogComponent>;
    let mockDialogRef: Pick<
      MatDialogRef<ConfirmDialogComponent>,
      "close" | "disableClose"
    >;
    let finishWrite: () => void;
    let failWrite: (error: Error) => void;

    beforeEach(() => {
      ({ fixture, mockDialogRef } = setup(() => {
        const pending = injectPendingTestMutation();
        finishWrite = pending.finish;
        failWrite = pending.fail;
        return new ConfirmDialogData(
          "msg.key",
          dialogWrite(pending.mutation, () => undefined),
        );
      }));
    });

    const clickConfirm = async () => {
      const user = userEvent.setup();
      await user.click(screen.getByRole("button", { name: "actie.ja" }));
    };

    it("disables dialog close and shows spinner while the write is pending", async () => {
      await clickConfirm();
      await waitFor(() => {
        fixture.detectChanges();
        expect(mockDialogRef.disableClose).toBe(true);
      });
      fixture.detectChanges();

      expect(mockDialogRef.disableClose).toBe(true);
      expect(
        within(screen.getByRole("button", { name: /actie\.ja/ })).getByRole(
          "progressbar",
          // the spinner sits inside an aria-hidden mat-icon
          { hidden: true },
        ),
      ).toBeInTheDocument();
    });

    it("closes with true when the write succeeds", async () => {
      await clickConfirm();
      finishWrite();
      await waitFor(() =>
        expect(mockDialogRef.close).toHaveBeenCalledWith(true),
      );
    });

    it("closes with false when the write fails", async () => {
      await clickConfirm();
      failWrite(new Error("fail"));
      await waitFor(() =>
        expect(mockDialogRef.close).toHaveBeenCalledWith(false),
      );
    });

    it("disables confirm and cancel buttons while loading", async () => {
      await clickConfirm();
      await waitFor(() => {
        fixture.detectChanges();
        expect(mockDialogRef.disableClose).toBe(true);
      });
      fixture.detectChanges();

      expect(screen.getByRole("button", { name: /actie\.ja/ })).toBeDisabled();
      expect(screen.getByRole("button", { name: "actie.nee" })).toBeDisabled();
    });
  });
});
