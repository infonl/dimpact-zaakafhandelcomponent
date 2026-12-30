/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial, reconnectWebsocket } from "src/test-helpers";
import { GeneratedType } from "../../shared/utils/generated-types";
import { TakenVerdelenDialogComponent } from "./taken-verdelen-dialog.component";

const mockGroup: GeneratedType<"RestGroup"> = {
  id: "group-1",
  naam: "Test Group",
};

const mockUser: GeneratedType<"RestUser"> = {
  username: "user-1",
  naam: "Test User",
};

const makeTaak = (id: string): GeneratedType<"RestTaakZoekObject"> =>
  fromPartial<GeneratedType<"RestTaakZoekObject">>({
    id,
    zaakUuid: `zaak-${id}`,
    zaaktypeOmschrijving: "fakeZaaktypeOmschrijving",
  });

const expectRequest = (url: string) =>
  waitFor(() => TestBed.inject(HttpTestingController).expectOne(url));

const renderDialog = async (
  taken: GeneratedType<"RestTaakZoekObject">[],
  groups: GeneratedType<"RestGroup">[] = [mockGroup],
) => {
  const dialogRef = { close: jest.fn(), disableClose: false };
  const { fixture } = await render(TakenVerdelenDialogComponent, {
    providers: [
      provideTranslateService(),
      {
        provide: MAT_DIALOG_DATA,
        useValue: { taken, screenEventResourceId: "screen-event-1" },
      },
      { provide: MatDialogRef, useValue: dialogRef },
    ],
  });
  if (taken.length > 0) {
    (await expectRequest("/rest/identity/behandelaar-groups")).flush(groups);
  }
  return { fixture, dialogRef, user: userEvent.setup() };
};

const groepField = () => screen.getByRole("combobox", { name: /groep/i });
const medewerkerField = () =>
  screen.getByRole("combobox", { name: /medewerker/i });
const redenField = () => screen.getByRole("textbox", { name: /reden/i });
const verdelenButton = () =>
  screen.getByRole("button", { name: /actie.verdelen/ });

const respondWithUsers = async (users: GeneratedType<"RestUser">[]) =>
  (await expectRequest(`/rest/identity/groups/${mockGroup.id}/users`)).flush(
    users,
  );

type User = ReturnType<typeof userEvent.setup>;

const chooseOption = async (
  user: User,
  field: HTMLElement,
  optionName: string,
) => {
  await user.click(field);
  await user.click(await screen.findByRole("option", { name: optionName }));
};

const chooseGroep = async (user: User) => {
  await chooseOption(user, groepField(), "Test Group");
  await respondWithUsers([mockUser]);
  await waitFor(() => expect(medewerkerField()).toBeEnabled());
};

const fillInForm = async (user: User) => {
  await chooseGroep(user);
  await chooseOption(user, medewerkerField(), "Test User");
  await user.type(redenField(), "test-reden");
};

describe(TakenVerdelenDialogComponent.name, () => {
  describe("with multiple taken", () => {
    const taken = [makeTaak("1"), makeTaak("2")];

    it("should not let the user pick a medewerker before a groep is picked", async () => {
      await renderDialog(taken);

      expect(medewerkerField()).toBeDisabled();
    });

    it("should offer the users of the picked groep as medewerker", async () => {
      const { user } = await renderDialog(taken);

      await chooseGroep(user);
      await user.click(medewerkerField());

      expect(
        await screen.findByRole("option", { name: "Test User" }),
      ).toBeInTheDocument();
      expect(screen.getAllByRole("option")).toHaveLength(1);
    });

    it("should not read users while the user types in the groep field", async () => {
      const { user } = await renderDialog(taken);

      await user.type(groepField(), "Test");
      expect(
        await screen.findByRole("option", { name: "Test Group" }),
      ).toBeInTheDocument();

      TestBed.inject(HttpTestingController).expectNone((request) =>
        request.url.endsWith("/users"),
      );
      expect(medewerkerField()).toBeDisabled();
    });

    it("should keep the picked medewerker when the users of the groep are read again", async () => {
      const { fixture, user } = await renderDialog(taken);
      await fillInForm(user);
      const usersAfterReconnect = [
        mockUser,
        { username: "user-2", naam: "Other User" },
      ];

      reconnectWebsocket();
      await respondWithUsers(usersAfterReconnect);
      await waitFor(() =>
        expect(fixture.componentInstance["users"]()).toEqual(
          usersAfterReconnect,
        ),
      );

      expect(medewerkerField()).toHaveValue("Test User");
      expect(
        fixture.componentInstance["form"].controls.medewerker.value,
      ).toEqual(mockUser);
    });

    it("should show plural title with task count", async () => {
      await renderDialog(taken);

      expect(
        screen.getByRole("heading", { name: "msg.verdelen.taken" }),
      ).toBeInTheDocument();
    });

    it("should close dialog with false when close button is clicked", async () => {
      const { dialogRef, user } = await renderDialog(taken);

      await user.click(within(screen.getByRole("heading")).getByRole("button"));

      expect(dialogRef.close).toHaveBeenCalledWith(false);
    });

    it("should send the form data on request", async () => {
      const { user } = await renderDialog(taken);
      await fillInForm(user);

      await user.click(verdelenButton());

      const testRequest = await expectRequest("/rest/taken/lijst/verdelen");
      expect(testRequest.request.method).toBe("PUT");
      expect(testRequest.request.body).toEqual({
        taken: [
          { zaakUuid: "zaak-1", taakId: "1" },
          { zaakUuid: "zaak-2", taakId: "2" },
        ],
        groepId: mockGroup.id,
        behandelaarGebruikersnaam: mockUser.username,
        reden: "test-reden",
        screenEventResourceId: "screen-event-1",
      });
      testRequest.flush({});
    });

    it("should close the dialog with form data after successful mutation", async () => {
      const { dialogRef, user } = await renderDialog(taken);
      await fillInForm(user);

      await user.click(verdelenButton());
      (await expectRequest("/rest/taken/lijst/verdelen")).flush({});

      await waitFor(() =>
        expect(dialogRef.close).toHaveBeenCalledWith({
          groep: mockGroup,
          medewerker: mockUser,
          reden: "test-reden",
        }),
      );
    });
  });

  describe("with single taak", () => {
    it("should show singular title", async () => {
      await renderDialog([makeTaak("1")]);

      expect(
        screen.getByRole("heading", { name: "msg.verdelen.taak" }),
      ).toBeInTheDocument();
    });
  });

  describe("with no taken", () => {
    it("should disable form when taken list is empty", async () => {
      await renderDialog([]);

      expect(groepField()).toBeDisabled();
      expect(medewerkerField()).toBeDisabled();
      expect(redenField()).toBeDisabled();
    });
  });

  describe("when no authorised groups are found", () => {
    it("noAuthorisedGroups signal is true", async () => {
      const { fixture } = await renderDialog([makeTaak("1")], []);

      await waitFor(() =>
        expect(fixture.componentInstance["noAuthorisedGroups"]()).toBe(true),
      );
    });

    it("shows no authorised groups message", async () => {
      await renderDialog([makeTaak("1")], []);

      expect(
        await screen.findByText(
          "msg.error.dialog.taken-verdelen.no-authorised-groups",
        ),
      ).toBeInTheDocument();
    });

    it("sets the groep autocomplete to readonly", async () => {
      await renderDialog([makeTaak("1")], []);

      await waitFor(() => expect(groepField()).toBeDisabled());
    });
  });
});
