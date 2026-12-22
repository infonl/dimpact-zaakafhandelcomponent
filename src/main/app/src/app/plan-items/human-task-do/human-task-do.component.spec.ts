/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HarnessLoader } from "@angular/cdk/testing";
import { TestbedHarnessEnvironment } from "@angular/cdk/testing/testbed";
import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { AbstractControl, FormBuilder } from "@angular/forms";
import { MatFormFieldHarness } from "@angular/material/form-field/testing";
import { MatInputHarness } from "@angular/material/input/testing";
import { MatDrawer } from "@angular/material/sidenav";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { provideTanStackQuery } from "@tanstack/angular-query";
import { screen, waitFor, within } from "@testing-library/angular";
import { userEvent } from "@testing-library/user-event";
import { of } from "rxjs";
import { clearQueryClient, fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { toPickedDate } from "../../date-time";
import { TaakFormulierenService } from "../../formulieren/taken/taak-formulieren.service";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { InformatieObjectenService } from "../../informatie-objecten/informatie-objecten.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { HumanTaskDoComponent } from "./human-task-do.component";

describe("HumanTaskDoComponent", () => {
  let component: HumanTaskDoComponent;
  let fixture: ComponentFixture<typeof component>;
  let loader: HarnessLoader;

  let identityService: IdentityService;
  let taakFormulierenService: TaakFormulierenService;
  let foutAfhandelingService: FoutAfhandelingService;
  let httpTestingController: HttpTestingController;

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

  function seedUsersOfGroup(users: GeneratedType<"RestUser">[]) {
    testQueryClient.setQueryData(
      identityService.listUsersInGroup(group.id).queryKey,
      users,
    );
  }

  // `form` is built up dynamically, so its controls are not statically typed
  function getFormControl(key: string) {
    return component["form"].get(key) as AbstractControl<unknown> | null;
  }

  async function initialise() {
    fixture.detectChanges();
    await fixture.whenStable();
    await sleep();
    fixture.detectChanges();
  }

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [HumanTaskDoComponent, NoopAnimationsModule],
      providers: [
        provideTranslateService(),
        FormBuilder,
        TaakFormulierenService,
        InformatieObjectenService,
        IdentityService,
        provideHttpClient(withXhr(), withInterceptorsFromDi()),
        provideHttpClientTesting(),
        provideTanStackQuery(() => testQueryClient),
      ],
    }).compileComponents();

    taakFormulierenService = TestBed.inject(TaakFormulierenService);
    foutAfhandelingService = TestBed.inject(FoutAfhandelingService);
    httpTestingController = TestBed.inject(HttpTestingController);

    identityService = TestBed.inject(IdentityService);
    testQueryClient.setQueryData(
      identityService.listBehandelaarGroupsForZaaktype(
        "fakeZaaktypeOmschrijving",
      ).queryKey,
      [group],
    );

    fixture = TestBed.createComponent(HumanTaskDoComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput("zaak", zaak);
    fixture.componentRef.setInput("sideNav", sideNav);

    loader = TestbedHarnessEnvironment.loader(fixture);
  });

  describe("without a plan item", () => {
    it("should show a spinner and build no form", async () => {
      const getAngularRequestFormBuilderSpy = jest.spyOn(
        taakFormulierenService,
        "getAngularRequestFormBuilder",
      );

      await initialise();

      expect(screen.getByRole("progressbar")).toBeInTheDocument();
      expect(getAngularRequestFormBuilderSpy).not.toHaveBeenCalled();
    });
  });

  describe("the panel", () => {
    beforeEach(() => {
      jest
        .spyOn(taakFormulierenService, "getAngularRequestFormBuilder")
        .mockResolvedValue([]);
      const translateService = TestBed.inject(TranslateService);
      translateService.setTranslation("nl", {
        "title.taak.starten": "Taak {{ taak }} starten",
      });
      translateService.use("nl");
    });

    it("should show the name of the plan item in its title", async () => {
      fixture.componentRef.setInput(
        "planItem",
        fromPartial<GeneratedType<"RestPlanItem">>({
          type: "HUMAN_TASK",
          naam: "fakePlanItemNaam",
        }),
      );

      await initialise();

      expect(
        screen.getByRole("heading", { name: /Taak fakePlanItemNaam starten/ }),
      ).toBeInTheDocument();
    });

    it("should keep the form it built for a new plan item, and only show the new name in its title", async () => {
      fixture.componentRef.setInput(
        "planItem",
        fromPartial<GeneratedType<"RestPlanItem">>({
          type: "HUMAN_TASK",
          naam: "fakePlanItemNaam1",
        }),
      );
      await initialise();

      fixture.componentRef.setInput(
        "planItem",
        fromPartial<GeneratedType<"RestPlanItem">>({
          type: "HUMAN_TASK",
          naam: "fakePlanItemNaam2",
        }),
      );
      await initialise();

      expect(
        screen.getByRole("heading", { name: /Taak fakePlanItemNaam2 starten/ }),
      ).toBeInTheDocument();
      expect(
        taakFormulierenService.getAngularRequestFormBuilder,
      ).toHaveBeenCalledTimes(1);
    });

    it("should close the side nav when the user closes the panel", async () => {
      const user = userEvent.setup();
      fixture.componentRef.setInput("planItem", humanTaskPlanItem);
      await initialise();

      await user.click(within(screen.getByRole("heading")).getByRole("button"));

      expect(sideNav.close).toHaveBeenCalledTimes(1);
    });
  });

  describe("basic angular form", () => {
    beforeEach(() => {
      jest
        .spyOn(taakFormulierenService, "getAngularRequestFormBuilder")
        .mockResolvedValue([]);
      fixture.componentRef.setInput("planItem", humanTaskPlanItem);
    });

    it("should create the default form controls", async () => {
      await initialise();

      const fields = await loader.getAllHarnesses(MatFormFieldHarness);
      expect(fields).toHaveLength(2); // `Group` and `User` inputs
    });

    it("should build the form for the zaak and the plan item", async () => {
      await initialise();

      expect(
        taakFormulierenService.getAngularRequestFormBuilder,
      ).toHaveBeenCalledWith(zaak, humanTaskPlanItem);
    });

    it("shows the group and user fields once the behandelaar groups arrive after the form is shown", async () => {
      clearQueryClient();
      fixture.autoDetectChanges();
      await sleep();
      const groupsRequest = httpTestingController.expectOne(
        "/rest/identity/zaaktype/fakeZaaktypeOmschrijving/behandelaar-groups",
      );
      await sleep();
      expect(screen.queryAllByRole("combobox")).toHaveLength(0);

      groupsRequest.flush([group]);

      await waitFor(() =>
        expect(screen.queryAllByRole("combobox")).toHaveLength(2),
      );
    });

    it("should read the behandelaar groups of the zaaktype of the zaak", async () => {
      clearQueryClient();

      fixture.detectChanges();
      await sleep();

      httpTestingController
        .expectOne(
          "/rest/identity/zaaktype/fakeZaaktypeOmschrijving/behandelaar-groups",
        )
        .flush([group]);
      await initialise();
    });

    it("should pre-select the group and load users when planItem.groepId matches a group", async () => {
      fixture.componentRef.setInput(
        "planItem",
        fromPartial<GeneratedType<"RestPlanItem">>({
          type: "HUMAN_TASK",
          formulierDefinitie: "ADVIES",
          groepId: "1",
        }),
      );

      fixture.detectChanges();
      await sleep();
      fixture.detectChanges();

      httpTestingController
        .expectOne("/rest/identity/groups/1/users")
        .flush([]);
    });

    it("should prefill group control, populate user options, and enable user control when groepId matches", async () => {
      const mockUsers = [
        fromPartial<GeneratedType<"RestUser">>({
          username: "u1",
          naam: "User One",
        }),
        fromPartial<GeneratedType<"RestUser">>({
          username: "u2",
          naam: "User Two",
        }),
      ];
      seedUsersOfGroup(mockUsers);
      fixture.componentRef.setInput(
        "planItem",
        fromPartial<GeneratedType<"RestPlanItem">>({
          type: "HUMAN_TASK",
          formulierDefinitie: "ADVIES",
          groepId: "1",
        }),
      );

      await initialise();

      expect(component["form"].get("group")?.value).toEqual(
        fromPartial<GeneratedType<"RestGroup">>({ id: "1", naam: "groep1" }),
      );
      expect(component["form"].get("user")?.enabled).toBe(true);
      const userField = component["formFields"]().find(
        (f) => f.type === "auto-complete" && f.key === "user",
      ) as { options?: unknown[] } | undefined;
      expect(userField?.options).toEqual(mockUsers);
    });

    it("should not pre-select a group when planItem.groepId is not set", async () => {
      await initialise();

      expect(component["form"].get("group")?.value).toBeNull();
      httpTestingController.expectNone("/rest/identity/groups/1/users");
    });

    it("should enable the user control and load its options when a group is selected", async () => {
      const mockUsers = [
        fromPartial<GeneratedType<"RestUser">>({
          username: "u1",
          naam: "User One",
        }),
      ];
      seedUsersOfGroup(mockUsers);

      await initialise();

      getFormControl("group")?.setValue(group);
      fixture.detectChanges();
      await sleep();

      expect(component["form"].get("user")?.enabled).toBe(true);
      const userField = component["formFields"]().find(
        (formField) =>
          formField.type === "auto-complete" && formField.key === "user",
      ) as { options?: unknown[] } | undefined;
      expect(userField?.options).toEqual(mockUsers);
    });

    it("should load the users of a group that is picked after the user typed in the group field", async () => {
      await initialise();

      getFormControl("group")?.setValue("groe");
      fixture.detectChanges();
      httpTestingController.expectNone((request) =>
        request.url.endsWith("/users"),
      );

      getFormControl("group")?.setValue(group);
      fixture.detectChanges();
      await sleep();

      const users = [
        fromPartial<GeneratedType<"RestUser">>({
          username: "u1",
          naam: "User One",
        }),
      ];
      httpTestingController
        .expectOne("/rest/identity/groups/1/users")
        .flush(users);
      await sleep();
      fixture.detectChanges();
      await sleep();
      fixture.detectChanges();

      const userField = component["formFields"]().find(
        (formField) =>
          formField.type === "auto-complete" && formField.key === "user",
      ) as { options?: unknown[] } | undefined;
      expect(userField?.options).toEqual(users);
    });

    it("shows the users in the medewerker list that was opened before they arrived", async () => {
      const user = userEvent.setup();
      fixture.autoDetectChanges();
      await waitFor(() =>
        expect(screen.queryAllByRole("combobox")).toHaveLength(2),
      );
      const [groupField, userField] = screen.getAllByRole("combobox");
      await user.click(groupField);
      await user.click(await screen.findByRole("option", { name: "groep1" }));
      await waitFor(() => expect(userField).toBeEnabled());
      await user.click(userField);
      expect(screen.queryByRole("option", { name: "User One" })).toBeNull();

      httpTestingController.expectOne("/rest/identity/groups/1/users").flush([
        fromPartial<GeneratedType<"RestUser">>({
          username: "u1",
          naam: "User One",
        }),
      ]);

      expect(
        await screen.findByRole("option", { name: "User One" }),
      ).toBeInTheDocument();
    });

    it("should keep the picked user when the users of the group are read again", async () => {
      const users = [
        fromPartial<GeneratedType<"RestUser">>({
          username: "u1",
          naam: "User One",
        }),
      ];
      seedUsersOfGroup(users);
      await initialise();
      getFormControl("group")?.setValue(group);
      fixture.detectChanges();
      getFormControl("user")?.setValue(users[0]);

      testQueryClient.setQueryData(
        identityService.listUsersInGroup(group.id).queryKey,
        [
          ...users,
          fromPartial<GeneratedType<"RestUser">>({
            username: "u2",
            naam: "User Two",
          }),
        ],
      );
      fixture.detectChanges();
      await sleep();

      expect(getFormControl("user")?.value).toEqual(users[0]);
    });

    it("should reset and disable the user control when the group is cleared", async () => {
      seedUsersOfGroup([]);

      await initialise();

      getFormControl("group")?.setValue(
        fromPartial<GeneratedType<"RestGroup">>({ id: "1", naam: "groep1" }),
      );
      getFormControl("group")?.setValue(null);

      expect(component["form"].get("user")?.disabled).toBe(true);
      expect(component["form"].get("user")?.value).toBeNull();
    });
  });

  describe("angular form with fields", () => {
    beforeEach(() => {
      jest
        .spyOn(taakFormulierenService, "getAngularRequestFormBuilder")
        .mockResolvedValue([{ type: "input", key: "question" }]);
      fixture.componentRef.setInput("planItem", humanTaskPlanItem);
    });

    it("should create the form controls", async () => {
      await initialise();

      const input = await loader.getHarness(MatInputHarness);
      expect(input).not.toBeNull(); // `question` input
    });
  });

  describe("plan item that is not a human task", () => {
    it("should not build a form", async () => {
      const getAngularRequestFormBuilderSpy = jest.spyOn(
        taakFormulierenService,
        "getAngularRequestFormBuilder",
      );
      fixture.componentRef.setInput(
        "planItem",
        fromPartial<GeneratedType<"RestPlanItem">>({
          type: "PROCESS_TASK",
        }),
      );

      await initialise();

      expect(getAngularRequestFormBuilderSpy).not.toHaveBeenCalled();
      expect(component["formFields"]()).toHaveLength(0);
    });
  });

  describe("submitting a form with a fatale datum", () => {
    beforeEach(async () => {
      jest
        .spyOn(taakFormulierenService, "getAngularRequestFormBuilder")
        .mockResolvedValue([{ type: "date", key: "taakFataledatum" }]);
      seedUsersOfGroup([]);
      fixture.componentRef.setInput(
        "planItem",
        fromPartial<GeneratedType<"RestPlanItem">>({
          id: "test-plan-item-id",
          type: "HUMAN_TASK",
          formulierDefinitie: "AANVULLENDE_INFORMATIE",
        }),
      );

      await initialise();
      getFormControl("taakFataledatum")?.setValue(toPickedDate("2026-02-10"));
      getFormControl("group")?.setValue(group);
    });

    it("sends the fatale datum, also in the task data, as a date without a time", async () => {
      component["onFormSubmit"](component["form"]);
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/planitems/doHumanTaskPlanItem",
      );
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
    beforeEach(async () => {
      jest
        .spyOn(taakFormulierenService, "getAngularRequestFormBuilder")
        .mockResolvedValue([{ type: "input", key: "question" }]);
      jest
        .spyOn(foutAfhandelingService, "foutAfhandelen")
        .mockReturnValue(undefined as never);
      seedUsersOfGroup([]);
      fixture.componentRef.setInput(
        "planItem",
        fromPartial<GeneratedType<"RestPlanItem">>({
          id: "test-plan-item-id",
          type: "HUMAN_TASK",
          formulierDefinitie: "ADVIES",
        }),
      );

      await initialise();
      getFormControl("question")?.setValue("test answer");
      getFormControl("group")?.setValue(
        fromPartial<GeneratedType<"RestGroup">>({ id: "1", naam: "groep1" }),
      );
    });

    it("should send the filled in task fields to the backend", async () => {
      component["onFormSubmit"](component["form"]);
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/planitems/doHumanTaskPlanItem",
      );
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
      const doneSpy = jest.spyOn(component.done, "emit");

      component["onFormSubmit"](component["form"]);
      await sleep();

      httpTestingController
        .expectOne("/rest/planitems/doHumanTaskPlanItem")
        .flush({});
      await sleep();

      expect(doneSpy).toHaveBeenCalled();
    });

    it("should show an error message and not emit done when saving fails", async () => {
      const doneSpy = jest.spyOn(component.done, "emit");

      component["onFormSubmit"](component["form"]);
      await sleep();

      httpTestingController
        .expectOne("/rest/planitems/doHumanTaskPlanItem")
        .flush("something went wrong", {
          status: 500,
          statusText: "Internal Server Error",
        });
      await sleep();

      expect(foutAfhandelingService.foutAfhandelen).toHaveBeenCalled();
      expect(doneSpy).not.toHaveBeenCalled();
    });
  });

  describe("cancelling the form", () => {
    it("should not refetch the taken of the zaak", () => {
      const invalidateSpy = jest.spyOn(testQueryClient, "invalidateQueries");

      component["onFormCancel"]();

      expect(invalidateSpy).not.toHaveBeenCalled();
    });

    it("should emit done", () => {
      const doneSpy = jest.spyOn(component.done, "emit");

      component["onFormCancel"]();

      expect(doneSpy).toHaveBeenCalled();
    });
  });

  describe("form loading errors", () => {
    it("should open an error dialog when building the form fails", async () => {
      jest
        .spyOn(taakFormulierenService, "getAngularRequestFormBuilder")
        .mockRejectedValue(
          new Error("Onbekende formulierDefinitie for Angular form: FAKE"),
        );
      const openFoutDialogSpy = jest
        .spyOn(foutAfhandelingService, "openFoutDialog")
        .mockReturnValue(of(undefined) as never);
      fixture.componentRef.setInput("planItem", humanTaskPlanItem);

      await initialise();

      expect(openFoutDialogSpy).toHaveBeenCalledWith(
        "Onbekende formulierDefinitie for Angular form: FAKE",
      );
    });

    it("should leave reporting a failed read of the behandelaar groups to the query cache", async () => {
      jest
        .spyOn(taakFormulierenService, "getAngularRequestFormBuilder")
        .mockResolvedValue([]);
      const openFoutDialogSpy = jest
        .spyOn(foutAfhandelingService, "openFoutDialog")
        .mockReturnValue(of(undefined) as never);
      clearQueryClient();
      fixture.componentRef.setInput("planItem", humanTaskPlanItem);

      fixture.detectChanges();
      await sleep();
      httpTestingController
        .expectOne(
          "/rest/identity/zaaktype/fakeZaaktypeOmschrijving/behandelaar-groups",
        )
        .flush(null, { status: 403, statusText: "Forbidden" });
      await sleep();
      fixture.detectChanges();

      expect(openFoutDialogSpy).not.toHaveBeenCalled();
    });
  });
});
