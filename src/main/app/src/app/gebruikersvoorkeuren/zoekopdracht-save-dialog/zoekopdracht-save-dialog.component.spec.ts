/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { provideZonelessChangeDetection } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "../../../test-helpers";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZoekopdrachtSaveDialogComponent } from "./zoekopdracht-save-dialog.component";

const makeZoekopdracht = (
  naam: string,
  overrides: Partial<GeneratedType<"RestZoekopdracht">> = {},
): GeneratedType<"RestZoekopdracht"> => ({
  naam,
  json: "{}",
  lijstID: "TAKEN_WERKVOORRAAD" as GeneratedType<"Werklijst">,
  ...overrides,
});

async function setup(zoekopdrachten: GeneratedType<"RestZoekopdracht">[] = []) {
  const dialogRef = fromPartial<MatDialogRef<ZoekopdrachtSaveDialogComponent>>({
    close: jest.fn(),
    disableClose: false,
  });

  await render(ZoekopdrachtSaveDialogComponent, {
    providers: [
      provideTranslateService(),
      provideZonelessChangeDetection(),
      {
        provide: MAT_DIALOG_DATA,
        useValue: {
          zoekopdrachten,
          lijstID: "TAKEN_WERKVOORRAAD" as GeneratedType<"Werklijst">,
          zoekopdracht: { filters: {} },
        },
      },
      { provide: MatDialogRef, useValue: dialogRef },
    ],
  });

  const user = userEvent.setup();
  const enterNaam = (naam: string) =>
    user.type(screen.getByRole("combobox", { name: "Naam" }), naam);

  return { dialogRef, user, enterNaam };
}

describe(ZoekopdrachtSaveDialogComponent.name, () => {
  const toevoegenButton = () =>
    screen.getByRole("button", { name: "actie.toevoegen" });
  const wijzigenButton = () =>
    screen.getByRole("button", { name: "actie.wijzigen" });

  function saveRequest() {
    return waitFor(() =>
      TestBed.inject(HttpTestingController).expectOne(
        "/rest/gebruikersvoorkeuren/zoekopdracht",
      ),
    );
  }

  describe("close()", () => {
    it("closes the dialog", async () => {
      const { dialogRef, user } = await setup();

      await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

      expect(dialogRef.close).toHaveBeenCalledWith();
    });
  });

  describe("submit button", () => {
    it("is disabled when form is empty", async () => {
      await setup();

      expect(toevoegenButton()).toBeDisabled();
    });

    it("shows the 'toevoegen' label when the name does not match an existing zoekopdracht", async () => {
      const { enterNaam } = await setup([
        makeZoekopdracht("bestaande zoekopdracht"),
      ]);

      await enterNaam("nieuwe naam");

      expect(toevoegenButton()).toBeEnabled();
    });

    it("shows the 'wijzigen' label when the name matches an existing zoekopdracht", async () => {
      const { enterNaam } = await setup([
        makeZoekopdracht("bestaande zoekopdracht"),
      ]);

      await enterNaam("bestaande zoekopdracht");

      expect(wijzigenButton()).toBeEnabled();
    });

    it("stays disabled after a successful save", async () => {
      const { dialogRef, user, enterNaam } = await setup();
      await enterNaam("nieuwe naam");
      expect(toevoegenButton()).toBeEnabled();

      await user.click(toevoegenButton());
      (await saveRequest()).flush({});

      await waitFor(() => expect(dialogRef.close).toHaveBeenCalled());
      await waitFor(() => expect(toevoegenButton()).toBeDisabled());
    });
  });

  describe("opslaan() — new zoekopdracht", () => {
    it("posts a new zoekopdracht and closes the dialog with true", async () => {
      const { dialogRef, user, enterNaam } = await setup();
      await enterNaam("nieuwe naam");

      await user.click(toevoegenButton());

      const testRequest = await saveRequest();
      expect(testRequest.request.method).toBe("POST");
      expect(testRequest.request.body).toEqual(
        expect.objectContaining({
          naam: "nieuwe naam",
          lijstID: "TAKEN_WERKVOORRAAD",
        }),
      );
      testRequest.flush({});

      await waitFor(() => expect(dialogRef.close).toHaveBeenCalledWith(true));
    });
  });

  describe("opslaan() — request error", () => {
    it("closes the dialog without a result when the request fails", async () => {
      const { dialogRef, user, enterNaam } = await setup();
      await enterNaam("nieuwe naam");

      await user.click(toevoegenButton());
      (await saveRequest()).flush(null, {
        status: 500,
        statusText: "Server Error",
      });

      await waitFor(() => expect(dialogRef.close).toHaveBeenCalledWith());
    });
  });

  describe("opslaan() — existing zoekopdracht", () => {
    it("posts the existing entry with updated json and closes the dialog with true", async () => {
      const { dialogRef, user, enterNaam } = await setup([
        makeZoekopdracht("bestaande zoekopdracht", { id: 42 }),
      ]);
      await enterNaam("bestaande zoekopdracht");

      await user.click(wijzigenButton());

      const testRequest = await saveRequest();
      expect(testRequest.request.method).toBe("POST");
      expect(testRequest.request.body).toEqual(
        expect.objectContaining({
          id: 42,
          naam: "bestaande zoekopdracht",
          lijstID: "TAKEN_WERKVOORRAAD",
          json: JSON.stringify({ filters: {} }),
        }),
      );
      testRequest.flush({});

      await waitFor(() => expect(dialogRef.close).toHaveBeenCalledWith(true));
    });
  });
});
