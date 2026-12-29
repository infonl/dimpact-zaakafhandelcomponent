/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MatDrawer } from "@angular/material/sidenav";
import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor, within } from "@testing-library/angular";
import { userEvent } from "@testing-library/user-event";
import { of } from "rxjs";
import { fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { TaakFormulierenService } from "../../formulieren/taken/taak-formulieren.service";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { FormField } from "../../shared/form/composed-form/form-field.types";
import { GeneratedType } from "../../shared/utils/generated-types";
import { HumanTaskDoComponent } from "./human-task-do.component";

describe("HumanTaskDoComponent", () => {
  const zaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "fakeZaakUuid",
    zaaktype: {
      uuid: "fakeZaaktypeUuid",
      omschrijving: "fakeZaaktypeOmschrijving",
    },
  });
  const sideNav = fromPartial<MatDrawer>({ close: jest.fn() });
  const humanTaskPlanItem = fromPartial<GeneratedType<"RestPlanItem">>({
    type: "HUMAN_TASK",
    formulierDefinitie: "ADVIES",
  });
  const group = fromPartial<GeneratedType<"RestGroup">>({
    id: "1",
    naam: "groep1",
  });

  const userOne = fromPartial<GeneratedType<"RestUser">>({
    username: "u1",
    naam: "User One",
  });
  const userTwo = fromPartial<GeneratedType<"RestUser">>({
    username: "u2",
    naam: "User Two",
  });
  const groupsUrl =
    "/rest/identity/zaaktype/fakeZaaktypeOmschrijving/behandelaar-groups";
  const usersUrl = "/rest/identity/groups/1/users";
  const submitUrl = "/rest/planitems/doHumanTaskPlanItem";

  const groupField = () =>
    screen.getByRole("combobox", { name: /Actie.taak.toekennen.groep/ });
  const userField = () =>
    screen.getByRole("combobox", { name: /Actie.taak.toekennen.medewerker/ });

  const expectRequest = (url: string) =>
    waitFor(() => TestBed.inject(HttpTestingController).expectOne(url));

  function usersInGroupQueryKey(identityService: IdentityService) {
    return identityService.listUsersInGroup(group.id).queryKey;
  }

  async function renderPanel({
    planItem,
    buildFormFields = () => Promise.resolve([]),
    users,
    cachedGroups = [group],
  }: {
    planItem?: GeneratedType<"RestPlanItem">;
    buildFormFields?: () => Promise<FormField[]>;
    users?: GeneratedType<"RestUser">[];
    cachedGroups?: GeneratedType<"RestGroup">[] | null;
  } = {}) {
    const done = jest.fn();
    const { rerender } = await render(HumanTaskDoComponent, {
      inputs: { zaak, sideNav, planItem },
      on: { done },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        jest
          .spyOn(
            testBed.inject(TaakFormulierenService),
            "getAngularRequestFormBuilder",
          )
          .mockImplementation(buildFormFields);
        const foutAfhandelingService = testBed.inject(FoutAfhandelingService);
        jest
          .spyOn(foutAfhandelingService, "foutAfhandelen")
          .mockReturnValue(undefined as never);
        jest
          .spyOn(foutAfhandelingService, "openFoutDialog")
          .mockReturnValue(of(undefined) as never);
        const identityService = testBed.inject(IdentityService);
        if (cachedGroups) {
          testQueryClient.setQueryData(
            identityService.listBehandelaarGroupsForZaaktype(
              "fakeZaaktypeOmschrijving",
            ).queryKey,
            cachedGroups,
          );
        }
        if (users) {
          testQueryClient.setQueryData(
            usersInGroupQueryKey(identityService),
            users,
          );
        }
      },
    });
    return { done, rerender, user: userEvent.setup() };
  }

  async function renderForm(options: Parameters<typeof renderPanel>[0] = {}) {
    const view = await renderPanel({ planItem: humanTaskPlanItem, ...options });
    await waitFor(() => expect(groupField()).toBeInTheDocument());
    return view;
  }

  async function pickOption(
    user: ReturnType<typeof userEvent.setup>,
    field: HTMLElement,
    name: string,
  ) {
    await user.click(field);
    await user.click(await screen.findByRole("option", { name }));
  }

  describe("without a plan item", () => {
    it("should show a spinner and build no form", async () => {
      await renderPanel();

      expect(screen.getByRole("progressbar")).toBeInTheDocument();
      expect(
        TestBed.inject(TaakFormulierenService).getAngularRequestFormBuilder,
      ).not.toHaveBeenCalled();
    });
  });

  describe("the panel", () => {
    function translateTitle() {
      const translateService = TestBed.inject(TranslateService);
      translateService.setTranslation("nl", {
        "title.taak.starten": "Taak {{ taak }} starten",
      });
      translateService.use("nl");
    }

    const namedPlanItem = (naam: string) =>
      fromPartial<GeneratedType<"RestPlanItem">>({ type: "HUMAN_TASK", naam });

    it("should show the name of the plan item in its title", async () => {
      await renderPanel({ planItem: namedPlanItem("fakePlanItemNaam") });
      translateTitle();

      expect(
        await screen.findByRole("heading", {
          name: /Taak fakePlanItemNaam starten/,
        }),
      ).toBeInTheDocument();
    });

    it("should keep the form it built for a new plan item, and only show the new name in its title", async () => {
      const { rerender } = await renderPanel({
        planItem: namedPlanItem("fakePlanItemNaam1"),
      });
      translateTitle();

      await rerender({
        inputs: { planItem: namedPlanItem("fakePlanItemNaam2") },
        partialUpdate: true,
      });

      expect(
        await screen.findByRole("heading", {
          name: /Taak fakePlanItemNaam2 starten/,
        }),
      ).toBeInTheDocument();
      expect(
        TestBed.inject(TaakFormulierenService).getAngularRequestFormBuilder,
      ).toHaveBeenCalledTimes(1);
    });

    it("should close the side nav when the user closes the panel", async () => {
      const { user } = await renderPanel({ planItem: humanTaskPlanItem });

      await user.click(within(screen.getByRole("heading")).getByRole("button"));

      expect(sideNav.close).toHaveBeenCalledTimes(1);
    });
  });

  describe("basic angular form", () => {
    it("should create the default form controls", async () => {
      await renderForm();

      expect(screen.getAllByRole("combobox")).toHaveLength(2);
      expect(groupField()).toBeInTheDocument();
      expect(userField()).toBeInTheDocument();
      expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    });

    it("should build the form for the zaak and the plan item", async () => {
      await renderPanel({ planItem: humanTaskPlanItem });

      expect(
        TestBed.inject(TaakFormulierenService).getAngularRequestFormBuilder,
      ).toHaveBeenCalledWith(zaak, humanTaskPlanItem);
    });

    it("shows the group and user fields once the behandelaar groups arrive after the form is shown", async () => {
      await renderPanel({ planItem: humanTaskPlanItem, cachedGroups: null });
      const groupsRequest = await expectRequest(groupsUrl);
      expect(
        await screen.findByRole("button", { name: "actie.starten" }),
      ).toBeInTheDocument();
      expect(screen.queryAllByRole("combobox")).toHaveLength(0);

      groupsRequest.flush([group]);

      await waitFor(() =>
        expect(screen.queryAllByRole("combobox")).toHaveLength(2),
      );
    });

    it("should read the behandelaar groups of the zaaktype of the zaak", async () => {
      const { user } = await renderPanel({
        planItem: humanTaskPlanItem,
        cachedGroups: null,
      });

      (await expectRequest(groupsUrl)).flush([group]);

      await waitFor(() => expect(groupField()).toBeInTheDocument());
      await user.click(groupField());
      expect(
        await screen.findByRole("option", { name: "groep1" }),
      ).toBeInTheDocument();
    });

    it("should pre-select the group and load users when planItem.groepId matches a group", async () => {
      await renderForm({ planItem: { ...humanTaskPlanItem, groepId: "1" } });

      expect(groupField()).toHaveValue("groep1");
      (await expectRequest(usersUrl)).flush([]);
    });

    it("should prefill group control, populate user options, and enable user control when groepId matches", async () => {
      const { user } = await renderForm({
        planItem: { ...humanTaskPlanItem, groepId: "1" },
        users: [userOne, userTwo],
      });

      expect(groupField()).toHaveValue("groep1");
      await waitFor(() => expect(userField()).toBeEnabled());
      await user.click(userField());
      expect(
        (await screen.findAllByRole("option")).map(({ textContent }) =>
          textContent.trim(),
        ),
      ).toEqual(["User One", "User Two"]);
    });

    it("should not pre-select a group when planItem.groepId is not set", async () => {
      await renderForm();

      expect(groupField()).toHaveValue("");
      expect(userField()).toBeDisabled();
      TestBed.inject(HttpTestingController).expectNone(usersUrl);
    });

    it("should enable the user control and load its options when a group is selected", async () => {
      const { user } = await renderForm({ users: [userOne] });
      expect(userField()).toBeDisabled();

      await pickOption(user, groupField(), "groep1");

      expect(userField()).toBeEnabled();
      await user.click(userField());
      expect(
        await screen.findByRole("option", { name: "User One" }),
      ).toBeInTheDocument();
    });

    it("should load the users of a group that is picked after the user typed in the group field", async () => {
      const { user } = await renderForm();

      await user.type(groupField(), "groe");
      TestBed.inject(HttpTestingController).expectNone((request) =>
        request.url.endsWith("/users"),
      );

      await user.click(await screen.findByRole("option", { name: "groep1" }));
      (await expectRequest(usersUrl)).flush([userOne]);

      await user.click(userField());
      expect(
        await screen.findByRole("option", { name: "User One" }),
      ).toBeInTheDocument();
    });

    it("shows the users in the medewerker list that was opened before they arrived", async () => {
      const { user } = await renderForm();
      await pickOption(user, groupField(), "groep1");
      await waitFor(() => expect(userField()).toBeEnabled());
      await user.click(userField());
      expect(
        screen.queryByRole("option", { name: "User One" }),
      ).not.toBeInTheDocument();

      (await expectRequest(usersUrl)).flush([userOne]);

      expect(
        await screen.findByRole("option", { name: "User One" }),
      ).toBeInTheDocument();
    });

    it("should keep the picked user when the users of the group are read again", async () => {
      const { user } = await renderForm({ users: [userOne] });
      await pickOption(user, groupField(), "groep1");
      await pickOption(user, userField(), "User One");

      testQueryClient.setQueryData(
        usersInGroupQueryKey(TestBed.inject(IdentityService)),
        [userOne, userTwo],
      );

      await user.click(userField());
      expect(
        await screen.findByRole("option", { name: "User Two" }),
      ).toBeInTheDocument();
      expect(userField()).toHaveValue("User One");
    });

    it("should reset and disable the user control when the group is cleared", async () => {
      const { user } = await renderForm({ users: [userOne] });
      await pickOption(user, groupField(), "groep1");
      await pickOption(user, userField(), "User One");
      expect(userField()).toHaveValue("User One");

      const [clearGroup] = screen.getAllByText("clear");
      await user.click(clearGroup);

      expect(userField()).toBeDisabled();
      expect(userField()).toHaveValue("");
    });
  });

  describe("angular form with fields", () => {
    it("should create the form controls", async () => {
      await renderForm({
        buildFormFields: () =>
          Promise.resolve([{ type: "input", key: "question" }]),
      });

      expect(
        screen.getByRole("textbox", { name: "Question" }),
      ).toBeInTheDocument();
    });
  });

  describe("plan item that is not a human task", () => {
    it("should not build a form", async () => {
      await renderPanel({
        planItem: fromPartial<GeneratedType<"RestPlanItem">>({
          type: "PROCESS_TASK",
        }),
      });

      expect(
        TestBed.inject(TaakFormulierenService).getAngularRequestFormBuilder,
      ).not.toHaveBeenCalled();
      expect(screen.getByRole("progressbar")).toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "actie.starten" }),
      ).not.toBeInTheDocument();
    });
  });

  describe("submitting a form with a fatale datum", () => {
    it("sends the fatale datum, also in the task data, as a date without a time", async () => {
      const { user } = await renderForm({
        planItem: fromPartial<GeneratedType<"RestPlanItem">>({
          id: "test-plan-item-id",
          type: "HUMAN_TASK",
          formulierDefinitie: "AANVULLENDE_INFORMATIE",
        }),
        buildFormFields: () =>
          Promise.resolve([{ type: "date", key: "taakFataledatum" }]),
        users: [],
      });
      await user.type(screen.getByLabelText("Taak-fataledatum"), "2026-02-10");
      await pickOption(user, groupField(), "groep1");
      await user.click(screen.getByRole("button", { name: "actie.starten" }));

      const request = await expectRequest(submitUrl);
      expect(request.request.body).toEqual(
        expect.objectContaining({
          fataledatum: "2026-02-10",
          taakdata: expect.objectContaining({ taakFataledatum: "2026-02-10" }),
        }),
      );
      request.flush({});
    });
  });

  describe("submitting the form", () => {
    async function submitForm() {
      const { done, user } = await renderForm({
        planItem: fromPartial<GeneratedType<"RestPlanItem">>({
          id: "test-plan-item-id",
          type: "HUMAN_TASK",
          formulierDefinitie: "ADVIES",
        }),
        buildFormFields: () =>
          Promise.resolve([{ type: "input", key: "question" }]),
        users: [],
      });
      await user.type(
        screen.getByRole("textbox", { name: "Question" }),
        "test answer",
      );
      await pickOption(user, groupField(), "groep1");
      await user.click(screen.getByRole("button", { name: "actie.starten" }));
      return { done, request: await expectRequest(submitUrl) };
    }

    it("should send the filled in task fields to the backend", async () => {
      const { request } = await submitForm();

      expect(request.request.method).toBe("POST");
      expect(request.request.body).toEqual(
        expect.objectContaining({
          planItemInstanceId: "test-plan-item-id",
          groep: expect.objectContaining({ id: "1", naam: "groep1" }),
          taakdata: expect.objectContaining({ question: "test answer" }),
        }),
      );
      request.flush({});
    });

    it("should emit done when saving succeeds", async () => {
      const { done, request } = await submitForm();
      expect(done).not.toHaveBeenCalled();

      request.flush({});

      await waitFor(() => expect(done).toHaveBeenCalled());
    });

    it("should show an error message and not emit done when saving fails", async () => {
      const { done, request } = await submitForm();

      request.flush("something went wrong", {
        status: 500,
        statusText: "Internal Server Error",
      });

      await waitFor(() =>
        expect(
          TestBed.inject(FoutAfhandelingService).foutAfhandelen,
        ).toHaveBeenCalled(),
      );
      expect(done).not.toHaveBeenCalled();
    });
  });

  describe("cancelling the form", () => {
    it("should not refetch the taken of the zaak", async () => {
      const { done, user } = await renderForm();
      const invalidateSpy = jest.spyOn(testQueryClient, "invalidateQueries");

      await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

      expect(done).toHaveBeenCalled();
      expect(invalidateSpy).not.toHaveBeenCalled();
    });

    it("should emit done", async () => {
      const { done, user } = await renderForm();

      await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

      expect(done).toHaveBeenCalled();
    });
  });

  describe("form loading errors", () => {
    it("should open an error dialog when building the form fails", async () => {
      await renderPanel({
        planItem: humanTaskPlanItem,
        buildFormFields: () =>
          Promise.reject(
            new Error("Onbekende formulierDefinitie for Angular form: FAKE"),
          ),
      });

      await waitFor(() =>
        expect(
          TestBed.inject(FoutAfhandelingService).openFoutDialog,
        ).toHaveBeenCalledWith(
          "Onbekende formulierDefinitie for Angular form: FAKE",
        ),
      );
    });

    it("should leave reporting a failed read of the behandelaar groups to the query cache", async () => {
      await renderPanel({ planItem: humanTaskPlanItem, cachedGroups: null });

      (await expectRequest(groupsUrl)).flush(null, {
        status: 403,
        statusText: "Forbidden",
      });

      const foutAfhandelingService = TestBed.inject(FoutAfhandelingService);
      await waitFor(() =>
        expect(foutAfhandelingService.foutAfhandelen).toHaveBeenCalled(),
      );
      await sleep();
      expect(foutAfhandelingService.openFoutDialog).not.toHaveBeenCalled();
    });
  });
});
