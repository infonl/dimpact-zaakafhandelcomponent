/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZakenService } from "../zaken.service";
import { ZaakVerlengenDialogComponent } from "./zaak-verlengen-dialog.component";

describe(ZaakVerlengenDialogComponent.name, () => {
  const mockZaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "b7e8f9a2-4c3d-11ee-bb2f-0242ac130003",
    zaaktype: { verlengingstermijn: 10 },
    einddatumGepland: null,
    uiterlijkeEinddatumAfdoening: "2026-01-30",
  });

  const renderDialog = async (zaak = mockZaak) => {
    const dialogRef = { close: jest.fn(), disableClose: false };
    await render(ZaakVerlengenDialogComponent, {
      providers: [
        provideTranslateService(),
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: { zaak: { ...zaak } } },
      ],
    });
    return { dialogRef, user: userEvent.setup() };
  };

  type User = ReturnType<typeof userEvent.setup>;

  const submitButton = () =>
    screen.getByRole("button", { name: /actie.zaak.verlengen/ });

  const fillInForm = async (user: User, verlengduur: string) => {
    await user.type(
      screen.getByRole("spinbutton", { name: /verlengduur/i }),
      verlengduur,
    );
    await user.type(
      screen.getByRole("textbox", { name: /reden/i }),
      "Reden verlenging",
    );
  };

  const verlengen = async (user: User) => {
    await fillInForm(user, "5");
    await user.click(submitButton());
    return waitFor(() =>
      TestBed.inject(HttpTestingController).expectOne(
        `/rest/zaken/zaak/${mockZaak.uuid}/verlenging`,
      ),
    );
  };

  describe("Buttons and form submission", () => {
    it("sends only the verlengduur, so the backend moves the dates of the zaak", async () => {
      const { user } = await renderDialog(
        fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          einddatumGepland: "2026-01-20",
        }),
      );

      const { request } = await verlengen(user);

      expect(request.body).toEqual({
        duurDagen: 5,
        redenVerlenging: "Reden verlenging",
        shouldTakenVerlengen: false,
      });
    });

    it("makes HTTP PATCH request with form payload when verlengen is called", async () => {
      const { user } = await renderDialog();

      const { request } = await verlengen(user);

      expect(request.method).toEqual("PATCH");
      expect(request.body).toEqual(
        expect.objectContaining({
          duurDagen: 5,
          redenVerlenging: "Reden verlenging",
        }),
      );
    });

    it("should call close() when annuleren button is clicked", async () => {
      const { dialogRef, user } = await renderDialog();

      await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

      expect(dialogRef.close).toHaveBeenCalled();
    });

    it("keeps the submit button disabled after a successful verlenging", async () => {
      const { dialogRef, user } = await renderDialog();

      (await verlengen(user)).flush({});
      await waitFor(() => expect(dialogRef.close).toHaveBeenCalled());
      await waitFor(() =>
        expect(
          screen.getByRole("button", { name: "actie.annuleren" }),
        ).toBeEnabled(),
      );

      expect(submitButton()).toBeDisabled();
    });

    it("caches the zaak returned by verlenging and closes the dialog", async () => {
      const { dialogRef, user } = await renderDialog();
      const cacheZaakSpy = jest.spyOn(
        TestBed.inject(ZakenService),
        "cacheZaak",
      );
      const updatedZaak = fromPartial<GeneratedType<"RestZaak">>({
        uuid: mockZaak.uuid,
        uiterlijkeEinddatumAfdoening: "2026-02-04",
      });

      (await verlengen(user)).flush(updatedZaak);

      await waitFor(() =>
        expect(dialogRef.close).toHaveBeenCalledWith(updatedZaak),
      );
      expect(cacheZaakSpy).toHaveBeenCalledWith(updatedZaak);
    });
  });

  describe("Check errors", () => {
    it("should show an error when verlengingsDuur exceeds the zaaktype limit", async () => {
      const { user } = await renderDialog();

      await fillInForm(user, "30");

      expect(await screen.findByText(/validators\.max/)).toBeInTheDocument();
      expect(submitButton()).toBeDisabled();
    });
  });
});
