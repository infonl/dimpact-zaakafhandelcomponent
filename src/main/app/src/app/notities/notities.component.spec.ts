/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  HttpTestingController,
  TestRequest,
} from "@angular/common/http/testing";
import { Provider } from "@angular/core";
import { ComponentFixtureAutoDetect, TestBed } from "@angular/core/testing";
import { MatDrawer } from "@angular/material/sidenav";
import { provideTranslateService } from "@ngx-translate/core";
import { QueryClient } from "@tanstack/angular-query-experimental";
import {
  render,
  RenderResult,
  screen,
  waitFor,
  within,
} from "@testing-library/angular";
import { userEvent } from "@testing-library/user-event";
import { sleep } from "../../../setupJest";
import { fromPartial } from "../../test-helpers";
import { GeneratedType } from "../shared/utils/generated-types";
import { NotitiesComponent } from "./notities.component";
import { NotitieService } from "./notities.service";

const loggedInUser = fromPartial<GeneratedType<"RestLoggedInUser">>({
  username: "currentUser",
  naam: "test",
});

const notitie = (fields: Partial<GeneratedType<"RestNote">> = {}) =>
  fromPartial<GeneratedType<"RestNote">>({
    id: 1,
    zaakUUID: "fakeZaakUuid",
    tekst: "fakeTekst1",
    isBewerkenToegestaan: true,
    ...fields,
  });

describe(NotitiesComponent.name, () => {
  let rerender: RenderResult<NotitiesComponent>["rerender"];
  let httpTestingController: HttpTestingController;
  let sideNav: MatDrawer;

  async function setup({
    notities = [],
    notitieRechten,
    providers = [],
  }: {
    notities?: GeneratedType<"RestNote">[];
    notitieRechten?: GeneratedType<"RestNotitieRechten">;
    providers?: Provider[];
  } = {}) {
    sideNav = fromPartial<MatDrawer>({ close: jest.fn() });

    ({ rerender } = await render(NotitiesComponent, {
      inputs: { sideNav, zaakUuid: "fakeZaakUuid", notitieRechten },
      providers: [provideTranslateService(), ...providers],
    }));

    httpTestingController = TestBed.inject(HttpTestingController);
    httpTestingController
      .expectOne("/rest/identity/loggedInUser")
      .flush(loggedInUser);
    await respondWithNotities(notities);
  }

  async function respondWithNotities(notities: GeneratedType<"RestNote">[]) {
    httpTestingController
      .expectOne("/rest/notities/zaken/fakeZaakUuid")
      .flush(notities);
    await sleep();
    const heading =
      notities.length > 0 ? `notities (${notities.length})` : "notities";
    expect(
      await screen.findByRole("heading", { level: 2, name: heading }),
    ).toBeVisible();
  }

  async function answerMutation(
    request: TestRequest,
    body: Parameters<TestRequest["flush"]>[0],
  ) {
    request.flush(body);
    await sleep();
  }

  describe("the heading", () => {
    it("shows the number of notities behind the label", async () => {
      await setup({
        notities: [notitie({ id: 1 }), notitie({ id: 2 })],
        notitieRechten: { canLezen: true, canWijzigen: false },
      });

      expect(
        screen.getByRole("heading", { level: 2, name: "notities (2)" }),
      ).toBeInTheDocument();
    });

    it("shows only the label for a zaak without notities", async () => {
      await setup({ notitieRechten: { canLezen: true, canWijzigen: false } });

      expect(
        screen.getByRole("heading", { level: 2, name: "notities" }),
      ).toBeInTheDocument();
    });
  });

  describe("closing the panel", () => {
    it("closes the side panel with the close button", async () => {
      await setup({ notitieRechten: { canLezen: true, canWijzigen: false } });

      const [closeButton] = screen.getAllByRole("button", {
        name: "actie.sluiten",
      });
      await userEvent.setup().click(closeButton);

      expect(sideNav.close).toHaveBeenCalledTimes(1);
    });

    it("closes the side panel with the button Sluiten at the bottom", async () => {
      await setup({ notitieRechten: { canLezen: true, canWijzigen: false } });

      const [, sluitenButton] = screen.getAllByRole("button", {
        name: "actie.sluiten",
      });
      await userEvent.setup().click(sluitenButton);

      expect(sideNav.close).toHaveBeenCalledTimes(1);
    });
  });

  describe("for a user who may change notities", () => {
    const notitieRechten = { canLezen: true, canWijzigen: true };

    it("shows the notities of the zaak", async () => {
      await setup({ notities: [notitie()], notitieRechten });

      expect(screen.getByText("fakeTekst1")).toBeInTheDocument();
    });

    it("shows the notities of the new zaak when the zaakUuid changes", async () => {
      await setup({ notitieRechten });

      await rerender({
        inputs: { zaakUuid: "fakeZaakUuid2" },
        partialUpdate: true,
      });
      const request = await waitFor(() =>
        httpTestingController.expectOne("/rest/notities/zaken/fakeZaakUuid2"),
      );
      request.flush([
        notitie({ zaakUUID: "fakeZaakUuid2", tekst: "fakeTekst2" }),
      ]);

      expect(await screen.findByText("fakeTekst2")).toBeInTheDocument();
    });

    it("shows the notities in the order they were added, the newest last, also when they were changed on the same day", async () => {
      await setup({
        notities: [
          notitie({
            id: 3,
            tekst: "fakeNieuwsteTekst",
            tijdstipLaatsteWijziging: "2026-01-01T00:00:00Z",
          }),
          notitie({
            id: 1,
            tekst: "fakeOudsteTekst",
            tijdstipLaatsteWijziging: "2026-03-01T00:00:00Z",
          }),
          notitie({
            id: 2,
            tekst: "fakeMiddelsteTekst",
            tijdstipLaatsteWijziging: "2026-01-01T00:00:00Z",
          }),
        ],
        notitieRechten,
      });

      expect(
        screen
          .getAllByText(/^fake.*Tekst/)
          .map((element) => element.textContent.trim()),
      ).toEqual(["fakeOudsteTekst", "fakeMiddelsteTekst", "fakeNieuwsteTekst"]);
    });

    it("offers to edit and to delete a notitie the user may edit", async () => {
      await setup({ notities: [notitie()], notitieRechten });

      expect(
        screen.getByRole("button", { name: "actie.bewerken" }),
      ).toBeInTheDocument();
      expect(
        screen.getByRole("button", { name: "actie.verwijderen" }),
      ).toBeInTheDocument();
    });

    it("offers neither edit nor delete for a notitie the user may not edit", async () => {
      await setup({
        notities: [notitie({ isBewerkenToegestaan: false })],
        notitieRechten,
      });

      expect(
        screen.queryByRole("button", { name: "actie.bewerken" }),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "actie.verwijderen" }),
      ).not.toBeInTheDocument();
    });

    describe("adding a notitie", () => {
      const originalScrollTo = Element.prototype.scrollTo;
      const originalScrollIntoView = Element.prototype.scrollIntoView;
      let scrollTo: jest.Mock;
      let scrollIntoView: jest.Mock;

      beforeEach(() => {
        scrollTo = jest.fn();
        scrollIntoView = jest.fn();
        Element.prototype.scrollTo = scrollTo;
        Element.prototype.scrollIntoView = scrollIntoView;
      });

      afterEach(() => {
        Element.prototype.scrollTo = originalScrollTo;
        Element.prototype.scrollIntoView = originalScrollIntoView;
        jest.restoreAllMocks();
      });

      async function typeNotitie(tekst: string) {
        const user = userEvent.setup();
        await user.type(
          screen.getByRole("textbox", { name: "Notitie" }),
          tekst,
        );
        return user;
      }

      async function addNotitie(tekst: string) {
        const user = await typeNotitie(tekst);
        await user.click(
          screen.getByRole("button", { name: "actie.toevoegen" }),
        );
        await sleep();
        return httpTestingController.expectOne("/rest/notities");
      }

      it("offers the button to add a notitie left of the button Annuleren", async () => {
        await setup({ notitieRechten });

        const toevoegenButton = screen.getByRole("button", {
          name: "actie.toevoegen",
        });
        const annulerenButton = screen.getByRole("button", {
          name: "actie.annuleren",
        });
        expect(
          toevoegenButton.compareDocumentPosition(annulerenButton) &
            Node.DOCUMENT_POSITION_FOLLOWING,
        ).toBeTruthy();
        expect(
          screen.getAllByRole("button", { name: "actie.sluiten" }),
        ).toHaveLength(1);
      });

      it("disables the button to add a notitie while the field is empty", async () => {
        await setup({ notitieRechten });

        expect(
          screen.getByRole("button", { name: "actie.toevoegen" }),
        ).toBeDisabled();
      });

      it("disables the button to add a notitie again when the text is cleared", async () => {
        await setup({ notitieRechten });
        const user = await typeNotitie("fakeTekst");

        await user.clear(screen.getByRole("textbox", { name: "Notitie" }));

        expect(
          screen.getByRole("button", { name: "actie.toevoegen" }),
        ).toBeDisabled();
      });

      it("limits the notitie to 1000 characters", async () => {
        await setup({ notitieRechten });

        expect(
          screen.getByRole("textbox", { name: "Notitie" }),
        ).toHaveAttribute("maxlength", "1000");
      });

      it("disables the button to add a notitie while the field holds only spaces", async () => {
        await setup({ notitieRechten });

        await typeNotitie("   ");

        expect(
          screen.getByRole("button", { name: "actie.toevoegen" }),
        ).toBeDisabled();
      });

      it("disables the button to add a notitie while the notitie is saved, so it is not added twice", async () => {
        await setup({ notitieRechten });

        await addNotitie("fakeNieuweTekst");

        await waitFor(() =>
          expect(
            screen.getByRole("button", { name: "actie.toevoegen" }),
          ).toBeDisabled(),
        );
      });

      it("closes the side panel with Annuleren without saving the text", async () => {
        await setup({ notitieRechten });
        const user = await typeNotitie("fakeNietOpgeslagen");

        await user.click(
          screen.getByRole("button", { name: "actie.annuleren" }),
        );

        expect(sideNav.close).toHaveBeenCalledTimes(1);
        httpTestingController.expectNone("/rest/notities");
      });

      it("adds the notitie to the zaak in the name of the current user, shows it at the bottom and empties the field", async () => {
        await setup({
          notities: [
            notitie({
              id: 1,
              tekst: "fakeBestaandeTekst",
              tijdstipLaatsteWijziging: "2026-01-01T10:00:00Z",
            }),
          ],
          notitieRechten,
        });

        const request = await addNotitie("fakeNieuweTekst");
        expect(request.request.method).toBe("POST");
        expect(request.request.body).toEqual({
          zaakUUID: "fakeZaakUuid",
          tekst: "fakeNieuweTekst",
          gebruikersnaamMedewerker: "currentUser",
        });
        await answerMutation(request, {
          ...(request.request.body as GeneratedType<"RestNote">),
          id: 2,
          tijdstipLaatsteWijziging: "2026-02-01T10:00:00Z",
        });

        expect(
          await screen.findByRole("heading", {
            level: 2,
            name: "notities (2)",
          }),
        ).toBeInTheDocument();
        expect(
          screen
            .getAllByText(/^fake.*Tekst$/)
            .map((element) => element.textContent.trim()),
        ).toEqual(["fakeBestaandeTekst", "fakeNieuweTekst"]);
        expect(screen.getByRole("textbox", { name: "Notitie" })).toHaveValue(
          "",
        );
      });

      it("scrolls only the notities to the bottom once the new notitie is shown, so it is in view while the heading and the field to add a notitie stay in place", async () => {
        const notitieHeight = 100;
        jest
          .spyOn(Element.prototype, "scrollHeight", "get")
          .mockImplementation(function (this: HTMLElement) {
            return (
              within(this).queryAllByText(/^fake.*Tekst$/).length *
              notitieHeight
            );
          });
        await setup({
          notities: [notitie({ id: 1, tekst: "fakeBestaandeTekst" })],
          notitieRechten,
          // afterRenderEffect only waits for the new notitie when Angular itself renders the component, as in the app
          providers: [{ provide: ComponentFixtureAutoDetect, useValue: true }],
        });

        const request = await addNotitie("fakeNieuweTekst");
        await answerMutation(request, {
          ...(request.request.body as GeneratedType<"RestNote">),
          id: 2,
        });

        const [scrolledElement] = scrollTo.mock.contexts as HTMLElement[];
        expect(scrollTo).toHaveBeenCalledTimes(1);
        expect(scrollTo).toHaveBeenCalledWith({
          top: 2 * notitieHeight,
          behavior: "smooth",
        });
        expect(scrolledElement).toContainElement(
          screen.getByText("fakeNieuweTekst"),
        );
        expect(scrolledElement).not.toContainElement(
          screen.getByRole("textbox", { name: "Notitie" }),
        );
        expect(scrolledElement).not.toContainElement(
          screen.getByRole("heading", { level: 2 }),
        );
        expect(scrollIntoView).not.toHaveBeenCalled();
      });

      it("does not scroll the notities again when the list reloads after adding a notitie", async () => {
        await setup({
          notities: [notitie({ id: 1, tekst: "fakeBestaandeTekst" })],
          notitieRechten,
        });
        const request = await addNotitie("fakeNieuweTekst");
        await answerMutation(request, {
          ...(request.request.body as GeneratedType<"RestNote">),
          id: 2,
        });
        await waitFor(() => expect(scrollTo).toHaveBeenCalledTimes(1));

        TestBed.inject(QueryClient).setQueryData(
          TestBed.inject(NotitieService).listNotities("fakeZaakUuid").queryKey,
          [
            notitie({ id: 1, tekst: "fakeBestaandeTekst" }),
            notitie({
              id: 2,
              tekst: "fakeNieuweTekst",
              tijdstipLaatsteWijziging: "2026-11-26T00:00:00Z",
              voornaamAchternaamMedewerker: "fakeMedewerker",
            }),
          ],
        );

        expect(await screen.findByText("fakeMedewerker")).toBeInTheDocument();
        expect(scrollTo).toHaveBeenCalledTimes(1);
      });
    });

    describe("editing a notitie", () => {
      async function startEditing() {
        const user = userEvent.setup();
        await setup({ notities: [notitie()], notitieRechten });
        await user.click(
          screen.getByRole("button", { name: "actie.bewerken" }),
        );
        return user;
      }

      async function editNotitie(tekst: string) {
        const user = await startEditing();
        const textbox = screen.getByRole("textbox", {
          name: "actie.notitie.wijzigen",
        });
        await user.clear(textbox);
        await user.type(textbox, tekst);
        const [opslaanButton] = screen.getAllByRole("button", {
          name: "actie.opslaan",
        });
        await user.click(opslaanButton);
        await sleep();
      }

      it("starts with the current text of the notitie and disables adding a notitie meanwhile", async () => {
        await startEditing();

        expect(
          screen.getByRole("textbox", { name: "actie.notitie.wijzigen" }),
        ).toHaveValue("fakeTekst1");
        expect(screen.getByRole("textbox", { name: "Notitie" })).toBeDisabled();
        expect(
          screen.getByRole("button", { name: "actie.toevoegen" }),
        ).toBeDisabled();
      });

      it("saves the new text in the name of the current user, shows it and offers adding a notitie again", async () => {
        await editNotitie("fakeGewijzigdeTekst");

        const request = httpTestingController.expectOne("/rest/notities");
        expect(request.request.method).toBe("PATCH");
        expect(request.request.body).toEqual({
          ...notitie(),
          tekst: "fakeGewijzigdeTekst",
          gebruikersnaamMedewerker: "currentUser",
        });
        await answerMutation(
          request,
          request.request.body as GeneratedType<"RestNote">,
        );

        expect(
          await screen.findByText("fakeGewijzigdeTekst"),
        ).toBeInTheDocument();
        expect(
          screen.queryByRole("textbox", { name: "actie.notitie.wijzigen" }),
        ).not.toBeInTheDocument();
        expect(screen.getByRole("textbox", { name: "Notitie" })).toBeEnabled();
      });

      it("disables saving an empty text", async () => {
        const user = await startEditing();

        await user.clear(
          screen.getByRole("textbox", { name: "actie.notitie.wijzigen" }),
        );

        const [opslaanButton] = screen.getAllByRole("button", {
          name: "actie.opslaan",
        });
        expect(opslaanButton).toBeDisabled();
      });

      it("keeps the old text, leaves edit mode and offers adding a notitie again on cancel", async () => {
        const user = await startEditing();
        await user.type(
          screen.getByRole("textbox", { name: "actie.notitie.wijzigen" }),
          "fakeNietOpgeslagen",
        );

        const [annulerenEditButton] = screen.getAllByRole("button", {
          name: "actie.annuleren",
        });
        await user.click(annulerenEditButton);

        expect(screen.getByText("fakeTekst1")).toBeInTheDocument();
        expect(
          screen.queryByRole("textbox", { name: "actie.notitie.wijzigen" }),
        ).not.toBeInTheDocument();
        expect(screen.getByRole("textbox", { name: "Notitie" })).toBeEnabled();
        httpTestingController.expectNone("/rest/notities");
      });
    });

    it("deletes the selected notitie, removes it from the list and lowers the count", async () => {
      await setup({
        notities: [
          notitie({ id: 1, tekst: "een", isBewerkenToegestaan: false }),
          notitie({ id: 2, tekst: "twee" }),
        ],
        notitieRechten,
      });

      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.verwijderen" }));
      await sleep();
      const request = httpTestingController.expectOne("/rest/notities/2");
      expect(request.request.method).toBe("DELETE");
      await answerMutation(request, null);

      expect(
        await screen.findByRole("heading", { level: 2, name: "notities (1)" }),
      ).toBeInTheDocument();
      expect(screen.getByText("een")).toBeInTheDocument();
      expect(screen.queryByText("twee")).not.toBeInTheDocument();
    });
  });

  describe("for a user who may only read notities", () => {
    const notitieRechten = { canLezen: true, canWijzigen: false };

    it("shows the notities and the button Sluiten, without offering to add, edit or delete one", async () => {
      await setup({ notities: [notitie()], notitieRechten });

      expect(screen.getByText("fakeTekst1")).toBeInTheDocument();
      expect(
        screen.getAllByRole("button", { name: "actie.sluiten" }),
      ).toHaveLength(2);
      expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "actie.toevoegen" }),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "actie.annuleren" }),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "actie.bewerken" }),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "actie.verwijderen" }),
      ).not.toBeInTheDocument();
    });

    it("offers to add a notitie once the user may change notities", async () => {
      await setup({ notities: [notitie()], notitieRechten });

      await rerender({
        inputs: {
          notitieRechten: {
            canLezen: true,
            canWijzigen: true,
          },
        },
        partialUpdate: true,
      });

      expect(
        screen.getByRole("textbox", { name: "Notitie" }),
      ).toBeInTheDocument();
    });
  });

  describe("without notitie rights", () => {
    it("does not offer to add a notitie", async () => {
      await setup();

      expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    });
  });
});
