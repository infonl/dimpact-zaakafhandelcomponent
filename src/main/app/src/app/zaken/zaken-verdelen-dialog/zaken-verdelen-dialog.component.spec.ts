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
import { ZakenVerdelenDialogComponent } from "./zaken-verdelen-dialog.component";

const makeZaakZoekObject = (
  fields: Partial<GeneratedType<"RestZaakZoekObject">> = {},
) =>
  fromPartial<GeneratedType<"RestZaakZoekObject">>({
    id: "uuid-1",
    identificatie: "ZAAK-001",
    zaaktypeOmschrijving: "fakeZaaktypeOmschrijving",
    ...fields,
  });

const group: GeneratedType<"RestGroup"> = { id: "groep-1", naam: "Groep Een" };
const medewerker: GeneratedType<"RestUser"> = {
  username: "user-1",
  naam: "Gebruiker Een",
};

const expectRequest = (url: string) =>
  waitFor(() => TestBed.inject(HttpTestingController).expectOne(url));

const renderDialog = async (zaken: GeneratedType<"RestZaakZoekObject">[]) => {
  const dialogRef = { close: jest.fn(), disableClose: false };
  await render(ZakenVerdelenDialogComponent, {
    providers: [
      provideTranslateService(),
      {
        provide: MAT_DIALOG_DATA,
        useValue: { zaken, screenEventResourceId: "screen-event-1" },
      },
      { provide: MatDialogRef, useValue: dialogRef },
    ],
  });
  (await expectRequest("/rest/identity/behandelaar-groups")).flush([group]);
  return { dialogRef, user: userEvent.setup() };
};

const groepField = () => screen.getByRole("combobox", { name: /groep/i });
const medewerkerField = () =>
  screen.getByRole("combobox", { name: /medewerker/i });
const verdelenButton = () =>
  screen.getByRole("button", { name: /actie.verdelen/ });

const chooseGroep = async (user: ReturnType<typeof userEvent.setup>) => {
  await user.click(groepField());
  await user.click(await screen.findByRole("option", { name: "Groep Een" }));
  (await expectRequest("/rest/identity/groups/groep-1/users")).flush([
    medewerker,
  ]);
  await waitFor(() => expect(medewerkerField()).toBeEnabled());
};

describe(ZakenVerdelenDialogComponent.name, () => {
  it("shows singular title when one zaak is selected", async () => {
    await renderDialog([makeZaakZoekObject()]);

    expect(
      screen.getByRole("heading", { name: "title.zaak.verdelen" }),
    ).toBeInTheDocument();
  });

  it("shows plural title when multiple zaken are selected", async () => {
    await renderDialog([
      makeZaakZoekObject({ id: "a" }),
      makeZaakZoekObject({ id: "b" }),
    ]);

    expect(
      screen.getByRole("heading", { name: "title.zaken.verdelen" }),
    ).toBeInTheDocument();
  });

  it("disables verdelen button when form is invalid (no groep selected)", async () => {
    await renderDialog([makeZaakZoekObject()]);

    expect(verdelenButton()).toBeDisabled();
  });

  it("disables verdelen button when data is empty", async () => {
    const { user } = await renderDialog([]);

    await chooseGroep(user);

    expect(verdelenButton()).toBeDisabled();
  });

  it("disables verdelen button when loading", async () => {
    const { user } = await renderDialog([makeZaakZoekObject()]);
    await chooseGroep(user);
    expect(verdelenButton()).toBeEnabled();

    await user.click(verdelenButton());

    const request = await expectRequest("/rest/zaken/lijst/verdelen");
    await waitFor(() => expect(verdelenButton()).toBeDisabled());
    request.flush({});
  });

  it("shows spinner when loading", async () => {
    const { user } = await renderDialog([makeZaakZoekObject()]);
    await chooseGroep(user);

    await user.click(verdelenButton());

    expect(
      await screen.findByRole("progressbar", { hidden: true }),
    ).toBeInTheDocument();
    (await expectRequest("/rest/zaken/lijst/verdelen")).flush({});
  });

  it("closes dialog with false when cancel is clicked", async () => {
    const { dialogRef, user } = await renderDialog([makeZaakZoekObject()]);

    await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

    expect(dialogRef.close).toHaveBeenCalledWith(false);
  });

  it("sends PUT request with correct args and closes dialog on success", async () => {
    const { dialogRef, user } = await renderDialog([
      makeZaakZoekObject({ id: "uuid-1" }),
    ]);
    await chooseGroep(user);

    await user.click(verdelenButton());

    const testRequest = await expectRequest("/rest/zaken/lijst/verdelen");
    expect(testRequest.request.method).toBe("PUT");
    expect(testRequest.request.body).toEqual(
      expect.objectContaining({
        uuids: ["uuid-1"],
        groepId: "groep-1",
        screenEventResourceId: "screen-event-1",
      }),
    );
    expect(dialogRef.close).not.toHaveBeenCalled();
    testRequest.flush({});
    await waitFor(() =>
      expect(dialogRef.close).toHaveBeenCalledWith({
        groep: group,
        medewerker: null,
        reden: null,
      }),
    );
  });

  describe("with a zaakspecifiek geautoriseerde zaak in the selection", () => {
    const gewoneZaak = makeZaakZoekObject({
      id: "uuid-1",
      identificatie: "ZAAK-001",
    });
    const geautoriseerdeZaak = makeZaakZoekObject({
      id: "uuid-2",
      identificatie: "ZAAK-002",
      isZaakspecifiekGeautoriseerd: true,
    });

    it("keeps verdelen disabled when only a groep is chosen, so that the zaak is never distributed without a behandelaar", async () => {
      const { user } = await renderDialog([gewoneZaak, geautoriseerdeZaak]);

      await chooseGroep(user);

      expect(verdelenButton()).toBeDisabled();
    });

    it("enables verdelen once a behandelaar is chosen", async () => {
      const { user } = await renderDialog([gewoneZaak, geautoriseerdeZaak]);
      await chooseGroep(user);

      await user.click(medewerkerField());
      await user.click(
        await screen.findByRole("option", { name: "Gebruiker Een" }),
      );

      expect(verdelenButton()).toBeEnabled();
    });

    it("keeps verdelen disabled when a medewerker name is typed but not chosen from the list", async () => {
      const { user } = await renderDialog([geautoriseerdeZaak]);
      await chooseGroep(user);

      await user.type(medewerkerField(), "Gebruiker");

      expect(medewerkerField()).toHaveValue("Gebruiker");
      expect(verdelenButton()).toBeDisabled();
    });

    it("marks the behandelaar as required and says why", async () => {
      const { user } = await renderDialog([geautoriseerdeZaak]);

      await chooseGroep(user);

      expect(medewerkerField()).toBeRequired();
      expect(
        screen.getByText("msg.zaken-verdelen.behandelaar-verplicht"),
      ).toBeInTheDocument();
    });

    it("lists only the zaakspecifiek geautoriseerde zaken", async () => {
      await renderDialog([gewoneZaak, geautoriseerdeZaak]);

      const list = screen.getByRole("list", {
        name: "zaken.zaakspecifiek-geautoriseerd",
      });
      expect(within(list).getByText("ZAAK-002")).toBeInTheDocument();
      expect(within(list).queryByText("ZAAK-001")).not.toBeInTheDocument();
    });
  });

  describe("without a zaakspecifiek geautoriseerde zaak in the selection", () => {
    it("enables verdelen with only a groep chosen", async () => {
      const { user } = await renderDialog([makeZaakZoekObject()]);

      await chooseGroep(user);

      expect(verdelenButton()).toBeEnabled();
    });

    it("shows neither the behandelaar notice nor a list of zaken", async () => {
      await renderDialog([makeZaakZoekObject()]);

      expect(
        screen.queryByText("msg.zaken-verdelen.behandelaar-verplicht"),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole("list", {
          name: "zaken.zaakspecifiek-geautoriseerd",
        }),
      ).not.toBeInTheDocument();
    });
  });

  describe("picking a groep", () => {
    it("offers the users of the picked groep as medewerker", async () => {
      const { user } = await renderDialog([makeZaakZoekObject()]);
      expect(medewerkerField()).toBeDisabled();

      await chooseGroep(user);
      await user.click(medewerkerField());

      expect(
        await screen.findByRole("option", { name: "Gebruiker Een" }),
      ).toBeInTheDocument();
      expect(screen.getAllByRole("option")).toHaveLength(1);
    });

    it("does not read users while the user types in the groep field", async () => {
      const { user } = await renderDialog([makeZaakZoekObject()]);

      await user.type(groepField(), "Groep");
      expect(
        await screen.findByRole("option", { name: "Groep Een" }),
      ).toBeInTheDocument();

      TestBed.inject(HttpTestingController).expectNone((request) =>
        request.url.endsWith("/users"),
      );
      expect(medewerkerField()).toBeDisabled();
    });
  });
});
