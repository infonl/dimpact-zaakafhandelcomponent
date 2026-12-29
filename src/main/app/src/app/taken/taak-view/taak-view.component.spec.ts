/*
 * SPDX-FileCopyrightText: 2024, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { FormControl, FormGroup } from "@angular/forms";
import { ActivatedRoute } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { randomUUID } from "crypto";
import { BehaviorSubject, EMPTY } from "rxjs";
import { fromPartial, receiveScreenEvent, required } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { now, toApiDateTime } from "../../date-time";
import { FormioCustomEvent } from "../../formulieren/formio-wrapper/formio-wrapper.component";
import { TaakFormulierenService } from "../../formulieren/taken/taak-formulieren.service";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { FormField } from "../../shared/form/composed-form/form-field.types";
import { StaleTimes } from "../../shared/http/zac-query-client";
import { GeneratedType } from "../../shared/utils/generated-types";
import { FormioSetupService } from "./formio/formio-setup-service";
import { TaakViewComponent } from "./taak-view.component";

describe(TaakViewComponent.name, () => {
  const taak: GeneratedType<"RestTask"> = {
    id: "test-id",
    zaakUuid: "test-zaakUuid",
    zaaktypeUUID: "test-zaaktypeUuid",
    behandelaar: undefined,
    groep: undefined,
    naam: "test-taak",
    fataledatum: toApiDateTime(now()),
    creatiedatumTijd: toApiDateTime(now()),
    formioFormulier: {},
    rechten: {
      canLezen: true,
      canToekennen: true,
      canWijzigen: true,
      canToevoegenDocument: true,
    },
    status: "TOEGEKEND",
    taakdata: {},
    formulierDefinitieId: "DEFAULT_TAAKFORMULIER",
    tabellen: {},
    taakdocumenten: [],
    taakinformatie: {},
    toelichting: undefined,
    toekenningsdatumTijd: toApiDateTime(now()),
    zaaktypeOmschrijving: "test-zaaktypeOmschrijving",
    zaakIdentificatie: "test-zaakIdentificatie",
  };

  const zaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "test-zaak-uuid",
    zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
      uuid: "test-zaaktype-uuid",
      omschrijving: "Test Zaaktype",
      zaakafhandelparameters: {
        afrondenMail: "BESCHIKBAAR_AAN",
        smartDocuments: {},
      },
    }),
    initiatorIdentificatie: fromPartial<
      GeneratedType<"BetrokkeneIdentificatie">
    >({
      type: "BSN",
      temporaryPersonId: randomUUID(),
    }),
    resultaat: null,
    besluiten: [],
  });

  const zaakWithSmartDocuments = (
    smartDocuments: GeneratedType<"RestZaaktypeConfiguration">["smartDocuments"] = {},
  ) =>
    fromPartial<GeneratedType<"RestZaak">>({
      ...zaak,
      zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
        ...zaak.zaaktype,
        zaakafhandelparameters: fromPartial<
          GeneratedType<"RestZaaktypeConfiguration">
        >({ afrondenMail: "BESCHIKBAAR_AAN", smartDocuments }),
      }),
    });

  async function renderTaakView({
    routedTaak = taak,
    formFields,
    onTaskCompleted = jest.fn().mockReturnValue([]),
  }: {
    routedTaak?: GeneratedType<"RestTask">;
    formFields?: FormField[];
    onTaskCompleted?: jest.Mock;
  } = {}) {
    const routeData = new BehaviorSubject({ taak: routedTaak });
    const { fixture } = await render(TaakViewComponent, {
      providers: [
        provideTranslateService(),
        { provide: ActivatedRoute, useValue: { data: routeData } },
      ],
      configureTestBed: (testBed) => {
        const taakFormulierenService = testBed.inject(TaakFormulierenService);
        jest
          .spyOn(taakFormulierenService, "getAngularTaskForm")
          .mockReturnValue(fromPartial({ onTaskCompleted }));
        if (formFields) {
          jest
            .spyOn(taakFormulierenService, "getAngularHandleFormBuilder")
            .mockResolvedValue(formFields);
        }
      },
    });
    return { component: fixture.componentInstance, routeData };
  }

  function requestTo(url: string) {
    return waitFor(() => TestBed.inject(HttpTestingController).expectOne(url));
  }

  /** The view reads the zaak of the taak first, and only then the reads that depend on it. */
  async function answerReads(answer: GeneratedType<"RestZaak"> = zaak) {
    const httpTestingController = TestBed.inject(HttpTestingController);
    await sleep();
    httpTestingController
      .match(`/rest/zaken/zaak/${taak.zaakUuid}`)
      .forEach((request) => request.flush(answer));
    await sleep();
    httpTestingController
      .match("/rest/taken/test-id/historie")
      .forEach((request) => request.flush([]));
    httpTestingController
      .match("/rest/identity/loggedInUser")
      .forEach((request) =>
        request.flush(
          fromPartial<GeneratedType<"RestUser">>({ username: "user" }),
        ),
      );
    httpTestingController
      .match("/rest/informatieobjecten/informatieobjectenList")
      .forEach((request) => request.flush([]));
    await sleep();
  }

  describe(TaakViewComponent.prototype.documentCreated.name, () => {
    it("reloads the historie when a document is added to the zaak, also when SmartDocuments adds it later", async () => {
      const { component } = await renderTaakView();
      (await requestTo("/rest/taken/test-id/historie")).flush([]);
      await sleep();

      component.documentCreated();
      const followed = receiveScreenEvent(
        "ZAAK_INFORMATIEOBJECTEN",
        taak.zaakUuid,
      );

      (await requestTo("/rest/taken/test-id/historie")).flush([]);
      await followed;
    });

    it("reads the taak again when it changes elsewhere", async () => {
      await renderTaakView();

      const followed = receiveScreenEvent("TAAK", required(taak.id, "id"));

      (await requestTo("/rest/taken/test-id")).flush(taak);
      await answerReads();
      await followed;
    });

    it("reads the historie of the taak again once when the taak changes elsewhere", async () => {
      await renderTaakView();
      await answerReads();

      const followed = receiveScreenEvent("TAAK", required(taak.id, "id"));
      (await requestTo("/rest/taken/test-id")).flush({
        ...taak,
        toelichting: "fakeGewijzigdeToelichting",
      });

      (await requestTo("/rest/taken/test-id/historie")).flush([]);
      await followed;

      TestBed.inject(HttpTestingController).expectNone(
        "/rest/taken/test-id/historie",
      );
    });

    it("does not read the taak again when it opens, as it starts from the routed taak", async () => {
      await renderTaakView();
      await answerReads();

      TestBed.inject(HttpTestingController).expectNone("/rest/taken/test-id");
    });
  });

  describe("opening a taak whose zaak is cached", () => {
    it("shows the cached zaak without reading it again, because the maps keep it current", async () => {
      const { routeData } = await renderTaakView();
      await answerReads();
      expect(await screen.findByText("Test Zaaktype")).toBeInTheDocument();

      routeData.next({ taak });
      await sleep();

      expect(await screen.findByText("Test Zaaktype")).toBeInTheDocument();
      TestBed.inject(HttpTestingController).expectNone(
        `/rest/zaken/zaak/${taak.zaakUuid}`,
      );
    });
  });

  describe("angular basic task form", () => {
    it("shows only the explanation field once the zaak of the taak is read", async () => {
      await renderTaakView({ formFields: [] });
      await answerReads();

      expect(await screen.findAllByRole("textbox")).toHaveLength(1);
    });
  });

  describe("angular task form with fields", () => {
    it("shows the field of the form next to the explanation once the zaak of the taak is read", async () => {
      await renderTaakView({
        formFields: [{ type: "input", key: "question" }],
      });
      await answerReads();

      expect(await screen.findAllByRole("textbox")).toHaveLength(2);
    });
  });

  describe("a taak that changes elsewhere while its form is open", () => {
    const user = userEvent.setup();
    const answerAttachmentReadsOfRebuiltForm = answerReads;
    const changeElsewhere = async (changed: GeneratedType<"RestTask">) => {
      void receiveScreenEvent("TAAK", required(taak.id, "id"));
      (await requestTo("/rest/taken/test-id")).flush(changed);
      await answerReads();
      await answerAttachmentReadsOfRebuiltForm();
    };

    const toelichting = () =>
      required(screen.getAllByRole("textbox").at(-1), "toelichting");
    const typeToelichting = async (text: string) =>
      user.type(await waitFor(toelichting), text);
    const expectToelichting = (text: string) =>
      waitFor(() => expect(toelichting()).toHaveValue(text));
    let laterNow: jest.SpyInstance | undefined;

    afterEach(() => laterNow?.mockRestore());

    const openForm = async () => {
      await renderTaakView({ formFields: [] });
      await answerReads();
    };

    it("shows the new data in a form the user did not change", async () => {
      await openForm();
      await changeElsewhere({ ...taak, toelichting: "fakeToelichtingElders" });

      await expectToelichting("fakeToelichtingElders");
      expect(screen.queryByRole("status")).not.toBeInTheDocument();
    });

    it("keeps the user's input and says that saving overwrites the change elsewhere", async () => {
      await openForm();
      await typeToelichting("fakeEigenToelichting");

      await changeElsewhere({ ...taak, toelichting: "fakeToelichtingElders" });

      expect(await screen.findByRole("status")).toHaveTextContent(
        "msg.taak.gewijzigd.elders",
      );
      await expectToelichting("fakeEigenToelichting");
    });

    it("shows the change elsewhere instead of the user's input when the user loads it", async () => {
      await openForm();
      await typeToelichting("fakeEigenToelichting");
      await changeElsewhere({ ...taak, toelichting: "fakeToelichtingElders" });

      await user.click(
        await screen.findByRole("button", {
          name: "actie.taak.wijzigingen.laden",
        }),
      );
      await answerReads();

      await expectToelichting("fakeToelichtingElders");
      expect(screen.queryByRole("status")).not.toBeInTheDocument();
    });

    it("shows only the form of the newest change when an earlier build of the form finishes after it", async () => {
      await openForm();
      let finishEarlierBuild!: (formFields: FormField[]) => void;
      jest
        .spyOn(
          TestBed.inject(TaakFormulierenService),
          "getAngularHandleFormBuilder",
        )
        .mockReturnValueOnce(
          new Promise((resolve) => (finishEarlierBuild = resolve)),
        )
        .mockResolvedValue([]);
      await changeElsewhere({ ...taak, toelichting: "fakeEersteToelichting" });

      await changeElsewhere({
        ...taak,
        status: "AFGEROND",
        toelichting: "fakeTweedeToelichting",
      });
      finishEarlierBuild([{ type: "input", key: "question" }]);
      await answerReads();

      expect(await screen.findAllByRole("textbox")).toHaveLength(1);
      await expectToelichting("fakeTweedeToelichting");
    });

    it("reports a failed read of the attachments when the user loads the change elsewhere", async () => {
      await openForm();
      const foutAfhandelen = jest
        .spyOn(TestBed.inject(FoutAfhandelingService), "foutAfhandelen")
        .mockReturnValue(EMPTY);
      await typeToelichting("fakeEigenToelichting");
      await changeElsewhere({ ...taak, toelichting: "fakeToelichtingElders" });
      const later = Date.now() + StaleTimes.Short + 1;
      laterNow = jest.spyOn(Date, "now").mockReturnValue(later);

      await user.click(
        await screen.findByRole("button", {
          name: "actie.taak.wijzigingen.laden",
        }),
      );
      const request = await requestTo(
        "/rest/informatieobjecten/informatieobjectenList",
      );
      request.flush(null, { status: 400, statusText: "Bad Request" });

      await waitFor(() => expect(foutAfhandelen).toHaveBeenCalledTimes(1));
    });

    it("shows what was saved and who completed the taak when someone else completes it", async () => {
      await openForm();
      await typeToelichting("fakeEigenToelichting");

      await changeElsewhere({
        ...taak,
        status: "AFGEROND",
        toelichting: "fakeToelichtingVanCoordinator",
        behandelaar: fromPartial<GeneratedType<"RestUser">>({
          naam: "fakeCoordinator",
        }),
      });

      expect(await screen.findByRole("status")).toHaveTextContent(
        "msg.taak.afgerond.door",
      );
      await expectToelichting("fakeToelichtingVanCoordinator");
    });
  });

  describe("document action buttons visibility for smartDocuments settings", () => {
    const smartDocumentVariants = [
      { enabledGlobally: true, enabledForZaaktype: true, canMaken: true },
      { enabledGlobally: true, enabledForZaaktype: false, canMaken: false },
      { enabledGlobally: true, enabledForZaaktype: null, canMaken: false },
      { enabledGlobally: true, canMaken: false },
      { enabledGlobally: false, enabledForZaaktype: true, canMaken: false },
      { enabledGlobally: false, enabledForZaaktype: false, canMaken: false },
      { enabledGlobally: false, enabledForZaaktype: null, canMaken: false },
      { enabledGlobally: false, canMaken: false },
      { enabledGlobally: null, enabledForZaaktype: true, canMaken: false },
      { enabledGlobally: null, enabledForZaaktype: false, canMaken: false },
      { enabledGlobally: null, enabledForZaaktype: null, canMaken: false },
      { enabledGlobally: null, canMaken: false },
      { enabledForZaaktype: true, canMaken: false },
      { enabledForZaaktype: false, canMaken: false },
      { enabledForZaaktype: null, canMaken: false },
      { canMaken: false },
    ];

    test.each(smartDocumentVariants)(
      "smartDocuments = %o",
      async ({ enabledGlobally, enabledForZaaktype, canMaken }) => {
        await renderTaakView();
        await answerReads(
          zaakWithSmartDocuments({
            isEnabledGlobally: enabledGlobally as boolean,
            isEnabledForZaaktype: enabledForZaaktype as boolean,
          }),
        );

        expect(await screen.findByText("Test Zaaktype")).toBeInTheDocument();
        expect(
          screen.getByRole("button", {
            name: /actie\.document\.toevoegen/,
          }),
        ).toBeInTheDocument();
        expect(
          screen.queryByRole("button", { name: /actie\.document\.maken/ }) !==
            null,
        ).toBe(canMaken);
      },
    );
  });

  describe(TaakViewComponent.prototype.onDocumentCreate.name, () => {
    const event: FormioCustomEvent = {
      type: "click",
      component: { key: "AM_SmartDocuments_Create" },
      data: {
        AM_SmartDocuments_Group: "group-id",
        AM_SmartDocuments_Template: "template-id",
      },
    };

    async function renderWithTemplate({
      groupId,
      templateId,
    }: { groupId?: string; templateId?: string } = {}) {
      const { component } = await renderTaakView();
      const formioSetupService = TestBed.inject(FormioSetupService);
      jest
        .spyOn(formioSetupService, "extractSmartDocumentsGroupId")
        .mockReturnValue(groupId);
      jest
        .spyOn(formioSetupService, "extractSmartDocumentsTemplateId")
        .mockReturnValue(templateId);
      const openSpy = jest.spyOn(component.actionsSidenav(), "open");
      return { component, openSpy };
    }

    it("should set smartDocumentsGroupId from extractSmartDocumentsGroupId", async () => {
      const { component } = await renderWithTemplate({
        groupId: "group-id",
        templateId: "template-id",
      });

      component.onDocumentCreate(event);

      expect(component["smartDocumentsGroupId"]()).toBe("group-id");
    });

    it("should set smartDocumentsTemplateId from extractSmartDocumentsTemplateId", async () => {
      const { component } = await renderWithTemplate({
        groupId: "group-id",
        templateId: "template-id",
      });

      component.onDocumentCreate(event);

      expect(component["smartDocumentsTemplateId"]()).toBe("template-id");
    });

    it("should not open the sidenav when no template is selected", async () => {
      const { component, openSpy } = await renderWithTemplate();

      component.onDocumentCreate(event);

      expect(openSpy).not.toHaveBeenCalled();
    });

    it("should open the sidenav with 'actie.document.maken' when a template is selected", async () => {
      const { component, openSpy } = await renderWithTemplate({
        groupId: "group-id",
        templateId: "template-id",
      });

      component.onDocumentCreate(event);

      expect(component["activeSideAction"]()).toBe("actie.document.maken");
      expect(openSpy).toHaveBeenCalled();
    });
  });

  describe(TaakViewComponent.prototype.editTaak.name, () => {
    it("should open the actions sidenav with 'actie.taak.wijzigen'", async () => {
      const { component } = await renderTaakView();
      const openSpy = jest.spyOn(component.actionsSidenav(), "open");

      component.editTaak();

      expect(component["activeSideAction"]()).toBe("actie.taak.wijzigen");
      expect(openSpy).toHaveBeenCalled();
    });
  });

  describe("inactive group indicator", () => {
    const renderWithGroep = (groep: GeneratedType<"RestTask">["groep"]) =>
      renderTaakView({ routedTaak: { ...taak, groep } });

    it("should show '(inactief)' label when groep is inactive", async () => {
      await renderWithGroep({
        id: "fakeGroupId",
        naam: "fakeGroupNaam",
        isActive: false,
      });

      expect(screen.getByText("(inactief)")).toBeInTheDocument();
    });

    it("should not show '(inactief)' label when groep is active", async () => {
      await renderWithGroep({
        id: "fakeGroupId",
        naam: "fakeGroupNaam",
        isActive: true,
      });

      expect(screen.getByText("fakeGroupNaam")).toBeInTheDocument();
      expect(screen.queryByText("(inactief)")).not.toBeInTheDocument();
    });

    it("should not crash when groep is undefined", async () => {
      await renderWithGroep(undefined);

      expect(screen.getByText("test-taak")).toBeInTheDocument();
      expect(screen.queryByText("(inactief)")).not.toBeInTheDocument();
    });
  });

  describe(TaakViewComponent.prototype.onFormioFormSubmit.name, () => {
    it("should report a failure when saving fails", async () => {
      const { component } = await renderTaakView();

      component.onFormioFormSubmit({ data: {}, state: "draft" });
      (await requestTo("/rest/taken/taakdata")).flush("fakeServerError", {
        status: 500,
        statusText: "Internal Server Error",
      });

      await waitFor(() => expect(component["hasFailed"]()).toBe(true));
    });

    it("should not report a failure when a successful complete follows a failed save", async () => {
      const onTaskCompleted = jest.fn().mockReturnValue([]);
      const { component } = await renderTaakView({ onTaskCompleted });
      component.onFormioFormSubmit({ data: {}, state: "draft" });
      (await requestTo("/rest/taken/taakdata")).flush("fakeServerError", {
        status: 500,
        statusText: "Internal Server Error",
      });
      await waitFor(() => expect(component["hasFailed"]()).toBe(true));

      component.onFormioFormSubmit({ data: {}, state: "submitted" });
      (await requestTo("/rest/taken/complete")).flush(taak);
      await waitFor(() => expect(onTaskCompleted).toHaveBeenCalled());

      expect(component["hasFailed"]()).toBe(false);
    });

    it("saves the Form.io values as taakdata, without the submit and save buttons", async () => {
      const { component } = await renderTaakView({
        routedTaak: { ...taak, taakdata: {} },
      });

      component.onFormioFormSubmit({
        data: { vraag: "antwoord", submit: "true", save: "true" },
        state: "draft",
      });

      const { request } = await requestTo("/rest/taken/taakdata");
      expect(request.body.taakdata).toEqual({ vraag: "antwoord" });
    });
  });

  describe(TaakViewComponent.prototype.onHardCodedFormSubmit.name, () => {
    const formGroup = () =>
      new FormGroup({
        vraag: new FormControl("antwoord"),
        toelichting: new FormControl("uitleg"),
      });

    it("saves the form values without completing the taak when the form is saved part-way", async () => {
      const onTaskCompleted = jest.fn().mockReturnValue([]);
      const { component } = await renderTaakView({ onTaskCompleted });

      component.onHardCodedFormSubmit(formGroup(), true);

      const request = await requestTo("/rest/taken/taakdata");
      expect(request.request.method).toBe("PUT");
      expect(request.request.body).toEqual(
        expect.objectContaining({
          taakdata: expect.objectContaining({ vraag: "antwoord" }),
          toelichting: "uitleg",
        }),
      );
      request.flush(taak);
      await waitFor(() => expect(testQueryClient.isMutating()).toBe(0));
      await sleep();

      TestBed.inject(HttpTestingController).expectNone("/rest/taken/complete");
      expect(onTaskCompleted).not.toHaveBeenCalled();
    });

    it("completes the taak with the form values and hands the completed taak to its form", async () => {
      const onTaskCompleted = jest.fn().mockReturnValue([]);
      const { component } = await renderTaakView({ onTaskCompleted });

      component.onHardCodedFormSubmit(formGroup());

      const request = await requestTo("/rest/taken/complete");
      expect(request.request.method).toBe("PATCH");
      expect(request.request.body.taakdata).toEqual(
        expect.objectContaining({ vraag: "antwoord" }),
      );
      request.flush({ ...taak, status: "AFGEROND" });

      await waitFor(() =>
        expect(onTaskCompleted).toHaveBeenCalledWith(
          expect.objectContaining({ status: "AFGEROND" }),
          expect.anything(),
          expect.anything(),
        ),
      );
    });

    it("shows the form fields that the form of the completed taak returns", async () => {
      const completedFields: FormField[] = [
        { type: "documents", key: "ondertekenen", options: [] },
      ];
      const { component } = await renderTaakView({
        onTaskCompleted: jest.fn().mockResolvedValue(completedFields),
      });

      component.onHardCodedFormSubmit(formGroup());
      (await requestTo("/rest/taken/complete")).flush({
        ...taak,
        status: "AFGEROND",
      });

      await waitFor(() =>
        expect(component["formFields"]()).toEqual(completedFields),
      );
    });
  });

  describe(TaakViewComponent.prototype.updateTaakdocumenten.name, () => {
    const document = fromPartial<
      GeneratedType<"RestEnkelvoudigInformatieobject">
    >({ uuid: "fakeDocumentUuid", titel: "fakeDocument" });

    it("links a new document to the taak and checks it as an attachment", async () => {
      const { component } = await renderTaakView({
        routedTaak: { ...taak, taakdocumenten: [] },
      });
      const existingAttachment = fromPartial<
        GeneratedType<"RestEnkelvoudigInformatieobject">
      >({ uuid: "fakeExistingUuid" });
      component["form"].addControl(
        "bijlagen",
        new FormControl([existingAttachment]),
      );
      component["formFields"].set([
        fromPartial({ type: "documents", key: "bijlagen", options: [] }),
      ]);

      component.updateTaakdocumenten(document);

      expect(component["taak"]()?.taakdocumenten).toContain("fakeDocumentUuid");
      expect(component["form"].get("bijlagen")?.value).toEqual([
        existingAttachment,
        document,
      ]);
      expect(component["formFields"]()[0]).toEqual(
        expect.objectContaining({ options: [existingAttachment, document] }),
      );
    });

    it("only links the document to the taak when its form has no attachments", async () => {
      const { component } = await renderTaakView({
        routedTaak: { ...taak, taakdocumenten: [] },
      });
      component.updateTaakdocumenten(document);

      expect(component["taak"]()?.taakdocumenten).toContain("fakeDocumentUuid");
      expect(component["form"].get("bijlagen")).toBeNull();
    });
  });
});
