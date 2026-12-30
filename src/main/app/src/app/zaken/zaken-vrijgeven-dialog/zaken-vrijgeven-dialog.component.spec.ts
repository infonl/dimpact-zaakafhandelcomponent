/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZakenVrijgevenDialogComponent } from "./zaken-vrijgeven-dialog.component";

const makeZaakZoekObject = (
  fields: Partial<GeneratedType<"RestZaakZoekObject">> = {},
) =>
  fromPartial<GeneratedType<"RestZaakZoekObject">>({
    id: "uuid-1",
    identificatie: "ZAAK-001",
    behandelaarGebruikersnaam: "user1",
    ...fields,
  });

const renderDialog = async (zaken: GeneratedType<"RestZaakZoekObject">[]) => {
  const dialogRef = { close: jest.fn(), disableClose: false };
  await render(ZakenVrijgevenDialogComponent, {
    providers: [
      provideTranslateService(),
      {
        provide: MAT_DIALOG_DATA,
        useValue: { zaken, screenEventResourceId: "screen-event-1" },
      },
      { provide: MatDialogRef, useValue: dialogRef },
    ],
  });
  return { dialogRef, user: userEvent.setup() };
};

const closeButton = () =>
  within(screen.getByRole("heading")).getByRole("button");
const redenField = () => screen.getByRole("textbox", { name: /reden/i });
const vrijgevenButton = () =>
  screen.getByRole("button", { name: "actie.vrijgeven" });

const vrijgeven = async (user: ReturnType<typeof userEvent.setup>) => {
  await user.type(redenField(), "fakeReden");
  await user.click(vrijgevenButton());
  return waitFor(() =>
    TestBed.inject(HttpTestingController).expectOne(
      "/rest/zaken/lijst/vrijgeven",
    ),
  );
};

describe(ZakenVrijgevenDialogComponent.name, () => {
  it("shows singular title when one zaak is selected", async () => {
    await renderDialog([makeZaakZoekObject()]);

    expect(
      screen.getByRole("heading", { name: "title.zaak.vrijgeven" }),
    ).toBeInTheDocument();
  });

  it("shows plural title when multiple zaken are selected", async () => {
    await renderDialog([
      makeZaakZoekObject({ id: "a" }),
      makeZaakZoekObject({ id: "b" }),
    ]);

    expect(
      screen.getByRole("heading", { name: "title.zaken.vrijgeven" }),
    ).toBeInTheDocument();
  });

  it("renders the close button as a Material icon button", async () => {
    await renderDialog([makeZaakZoekObject()]);

    expect(closeButton()).toHaveTextContent("close");
    expect(closeButton()).toHaveClass("mat-mdc-icon-button");
  });

  it("closes dialog with false when the close button is clicked", async () => {
    const { dialogRef, user } = await renderDialog([makeZaakZoekObject()]);

    await user.click(closeButton());

    expect(dialogRef.close).toHaveBeenCalledWith(false);
  });

  it("disables the form when no zaken are provided", async () => {
    await renderDialog([]);

    expect(redenField()).toBeDisabled();
  });

  it("shows singular info message when one zaak is selected", async () => {
    await renderDialog([makeZaakZoekObject()]);

    expect(screen.getByText("msg.vrijgeven.zaak")).toBeInTheDocument();
  });

  it("shows plural info message when multiple zaken are selected", async () => {
    await renderDialog([
      makeZaakZoekObject({ id: "a" }),
      makeZaakZoekObject({ id: "b" }),
    ]);

    expect(screen.getByText("msg.vrijgeven.zaken")).toBeInTheDocument();
  });

  describe("with no zaken", () => {
    it("does not let the user submit", async () => {
      await renderDialog([]);

      expect(vrijgevenButton()).toBeDisabled();
    });
  });

  it("vrijgeven filters zaken without behandelaar", async () => {
    const { user } = await renderDialog([
      makeZaakZoekObject({ id: "a", behandelaarGebruikersnaam: "user1" }),
      makeZaakZoekObject({ id: "b", behandelaarGebruikersnaam: undefined }),
    ]);

    const { request } = await vrijgeven(user);

    expect(request.method).toBe("PUT");
    expect(request.body).toMatchObject({ uuids: ["a"], reden: "fakeReden" });
  });

  it("vrijgeven sends the screen event resource ID it receives", async () => {
    const { user } = await renderDialog([makeZaakZoekObject()]);

    const { request } = await vrijgeven(user);

    expect(request.body).toMatchObject({
      screenEventResourceId: "screen-event-1",
    });
  });
});
