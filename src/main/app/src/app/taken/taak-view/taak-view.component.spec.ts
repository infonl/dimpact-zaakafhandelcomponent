/*
 * SPDX-FileCopyrightText: 2024, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { Component, input, output } from "@angular/core";
import { DeferBlockBehavior, TestBed } from "@angular/core/testing";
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
import {
  FormioCustomEvent,
  FormioSubmitEvent,
  FormioWrapperComponent,
} from "../../formulieren/formio-wrapper/formio-wrapper.component";
import { TaakFormulierenService } from "../../formulieren/taken/taak-formulieren.service";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { InformatieObjectAddComponent } from "../../informatie-objecten/informatie-object-add/informatie-object-add.component";
import { FormField } from "../../shared/form/composed-form/form-field.types";
import { StaleTimes } from "../../shared/http/zac-query-client";
import { GeneratedType } from "../../shared/utils/generated-types";
import { TaakViewComponent } from "./taak-view.component";

@Component({
  selector: "zac-formio-wrapper",
  standalone: true,
  template: `
    <p>submit failed: {{ submitFailed() }}</p>
    <button type="button" (click)="submit('draft')">fakeOpslaan</button>
    <button type="button" (click)="submit('submitted')">fakeIndienen</button>
    <button type="button" (click)="create(chosenTemplate)">
      fakeDocumentMaken
    </button>
    <button type="button" (click)="create({})">
      fakeDocumentMakenZonderSjabloon
    </button>
  `,
})
class FormioWrapperStubComponent {
  readonly form = input<unknown>();
  readonly zaak = input<unknown>();
  readonly taak = input<unknown>();
  readonly readOnly = input<boolean>();
  readonly submitPending = input<boolean>();
  readonly submitFailed = input<boolean>();
  readonly formSubmit = output<FormioSubmitEvent>();
  readonly createDocument = output<FormioCustomEvent>();

  protected readonly chosenTemplate = {
    AM_SmartDocuments_Group: "fakeGroupId",
    AM_SmartDocuments_Template: "fakeTemplateId",
  };

  protected submit(state: string) {
    this.formSubmit.emit({
      data: { vraag: "antwoord", submit: "true", save: "true" },
      state,
    });
  }

  protected create(data: Record<string, string>) {
    this.createDocument.emit({
      type: "createDocument",
      component: { key: "AM_SmartDocuments_Create" },
      data,
    });
  }
}

const addedDocument = fromPartial<
  GeneratedType<"RestEnkelvoudigInformatieobject">
>({ uuid: "fakeDocumentUuid", titel: "fakeDocument" });

@Component({
  selector: "zac-informatie-object-add",
  standalone: true,
  template: `
    <button type="button" (click)="document.emit(addedDocument)">
      fakeDocumentToevoegen
    </button>
  `,
})
class InformatieObjectAddStubComponent {
  readonly sideNav = input<unknown>();
  readonly zaakUuid = input<string>();
  readonly taakId = input<string | null>();
  readonly document =
    output<GeneratedType<"RestEnkelvoudigInformatieobject">>();
  protected readonly addedDocument = addedDocument;
}

describe(TaakViewComponent.name, () => {
  const user = userEvent.setup();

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

  const formioTaak: GeneratedType<"RestTask"> = {
    ...taak,
    formulierDefinitieId: undefined,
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
      deferBlockBehavior: DeferBlockBehavior.Playthrough,
      providers: [
        provideTranslateService(),
        { provide: ActivatedRoute, useValue: { data: routeData } },
      ],
      importOverrides: [
        { replace: FormioWrapperComponent, with: FormioWrapperStubComponent },
        {
          replace: InformatieObjectAddComponent,
          with: InformatieObjectAddStubComponent,
        },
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
  async function answerReads(
    answer: GeneratedType<"RestZaak"> = zaak,
    attachments: GeneratedType<"RestEnkelvoudigInformatieobject">[] = [],
  ) {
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
      .forEach((request) =>
        request.flush(
          (
            request.request
              .body as GeneratedType<"RestInformatieobjectZoekParameters">
          ).informatieobjectUUIDs
            ? attachments
            : [],
        ),
      );
    await sleep();
  }

  const clickButton = async (name: string | RegExp) =>
    user.click(await screen.findByRole("button", { name }));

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

  describe("creating a document from a Form.io form", () => {
    async function openFormioTaak() {
      const { component } = await renderTaakView({ routedTaak: formioTaak });
      await answerReads();
      return { openSpy: jest.spyOn(component.actionsSidenav(), "open") };
    }

    it("opens the panel with the template group and the template that the user chose in the form", async () => {
      const { openSpy } = await openFormioTaak();

      await clickButton("fakeDocumentMaken");
      (
        await requestTo(
          "/rest/zaakafhandelparameters/test-zaaktype-uuid/smartdocuments-templates-mapping",
        )
      ).flush([
        fromPartial<GeneratedType<"RestMappedSmartDocumentsTemplateGroup">>({
          id: "fakeGroupId",
          name: "fakeGroup",
          templates: [
            { id: "fakeOtherTemplateId", name: "fakeOtherTemplate" },
            { id: "fakeTemplateId", name: "fakeTemplate" },
          ],
        }),
      ]);

      expect(openSpy).toHaveBeenCalled();
      expect(
        await screen.findByRole("heading", { name: "actie.document.maken" }),
      ).toBeInTheDocument();
      await waitFor(() =>
        expect(
          screen.getByRole("combobox", { name: "sjabloon-groep" }),
        ).toHaveValue("fakeGroup"),
      );
      expect(screen.getByRole("combobox", { name: "sjabloon" })).toHaveValue(
        "fakeTemplate",
      );
    });

    it("does not open the panel when the user chose no template", async () => {
      const { openSpy } = await openFormioTaak();

      await clickButton("fakeDocumentMakenZonderSjabloon");

      expect(openSpy).not.toHaveBeenCalled();
      expect(
        screen.queryByRole("heading", { name: "actie.document.maken" }),
      ).not.toBeInTheDocument();
    });
  });

  describe("editing the taak", () => {
    it("opens the panel to change the taak when the user clicks the edit button", async () => {
      const { component } = await renderTaakView();
      const openSpy = jest.spyOn(component.actionsSidenav(), "open");

      await clickButton("actie.bewerken");

      expect(
        await screen.findByRole("heading", { name: "actie.taak.wijzigen" }),
      ).toBeInTheDocument();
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

  describe("submitting a Form.io form", () => {
    async function openFormioTaak() {
      await renderTaakView({ routedTaak: { ...formioTaak, taakdata: {} } });
      await answerReads();
      expect(await screen.findByText("submit failed: false")).toBeVisible();
    }

    async function failToSave() {
      jest
        .spyOn(TestBed.inject(FoutAfhandelingService), "foutAfhandelen")
        .mockReturnValue(EMPTY);
      await clickButton("fakeOpslaan");
      (await requestTo("/rest/taken/taakdata")).flush("fakeServerError", {
        status: 500,
        statusText: "Internal Server Error",
      });
      expect(await screen.findByText("submit failed: true")).toBeVisible();
    }

    it("tells the form that saving failed", async () => {
      await openFormioTaak();

      await failToSave();

      expect(screen.getByText("submit failed: true")).toBeVisible();
    });

    it("no longer tells the form about the failed save when completing the taak succeeds after it", async () => {
      await openFormioTaak();
      await failToSave();

      await clickButton("fakeIndienen");
      (await requestTo("/rest/taken/complete")).flush({
        ...formioTaak,
        status: "AFGEROND",
      });

      expect(await screen.findByText("taak.status.afgerond")).toBeVisible();
      expect(screen.getByText("submit failed: false")).toBeVisible();
    });

    it("saves the Form.io values as taakdata, without the submit and save buttons", async () => {
      await openFormioTaak();

      await clickButton("fakeOpslaan");

      const { request } = await requestTo("/rest/taken/taakdata");
      expect((request.body as GeneratedType<"RestTask">).taakdata).toEqual({
        vraag: "antwoord",
      });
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
      expect(
        (request.request.body as GeneratedType<"RestTask">).taakdata,
      ).toEqual(expect.objectContaining({ vraag: "antwoord" }));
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
      await renderTaakView({
        formFields: [],
        onTaskCompleted: jest
          .fn()
          .mockResolvedValue([
            { type: "textarea", key: "toelichting", label: "fakeAfgerond" },
          ] satisfies FormField[]),
      });
      await answerReads();

      await clickButton("actie.opslaan.afronden");
      (await requestTo("/rest/taken/complete")).flush({
        ...taak,
        status: "AFGEROND",
      });

      expect(
        await screen.findByRole("textbox", { name: "FakeAfgerond" }),
      ).toBeInTheDocument();
      expect(screen.getAllByRole("textbox")).toHaveLength(1);
    });
  });

  describe("adding a document to the taak", () => {
    const addDocument = async () => {
      await clickButton(/actie\.document\.toevoegen/);
      await clickButton("fakeDocumentToevoegen");
    };

    it("links a new document to the taak and checks it as an attachment", async () => {
      await renderTaakView({
        routedTaak: { ...taak, taakdocumenten: ["fakeExistingUuid"] },
        formFields: [],
      });
      await answerReads(zaak, [
        fromPartial<GeneratedType<"RestEnkelvoudigInformatieobject">>({
          uuid: "fakeExistingUuid",
          titel: "fakeExistingDocument",
        }),
      ]);
      expect(
        await screen.findByRole("row", { name: /fakeExistingDocument/ }),
      ).toBeInTheDocument();

      await addDocument();

      expect(
        await screen.findByRole("row", { name: /fakeDocument/ }),
      ).toBeInTheDocument();
      expect(
        screen.getByRole("row", { name: /fakeExistingDocument/ }),
      ).toBeInTheDocument();

      await clickButton("actie.opslaan");

      const { request } = await requestTo("/rest/taken/taakdata");
      expect(
        (request.body as GeneratedType<"RestTask">).taakdocumenten,
      ).toEqual(["fakeExistingUuid", "fakeDocumentUuid"]);
      expect(
        (request.body as GeneratedType<"RestTask">).taakinformatie?.bijlagen,
      ).toBe("fakeExistingDocument;fakeDocument");
    });

    it("only links the document to the taak when its form has no attachments", async () => {
      await renderTaakView({
        routedTaak: { ...formioTaak, taakdata: {}, taakdocumenten: [] },
      });
      await answerReads();

      await addDocument();
      await clickButton("fakeOpslaan");

      const { request } = await requestTo("/rest/taken/taakdata");
      expect(
        (request.body as GeneratedType<"RestTask">).taakdocumenten,
      ).toEqual(["fakeDocumentUuid"]);
      expect(
        screen.queryByRole("row", { name: /fakeDocument/ }),
      ).not.toBeInTheDocument();
    });
  });
});
