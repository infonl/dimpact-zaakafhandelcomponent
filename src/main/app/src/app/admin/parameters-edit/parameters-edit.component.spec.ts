/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { TestBed } from "@angular/core/testing";
import { MatDialog } from "@angular/material/dialog";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { ActivatedRoute, provideRouter } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import {
  createMutationOptions,
  createQueryOptions,
  fromPartial,
} from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { ConfiguratieService } from "../../configuratie/configuratie.service";
import { IdentityService } from "../../identity/identity.service";
import { InformatieObjectenService } from "../../informatie-objecten/informatie-objecten.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { MailtemplateBeheerService } from "../mailtemplate-beheer.service";
import { ReferentieTabelService } from "../referentie-tabel.service";
import { SmartDocumentsService } from "../smart-documents.service";
import { ZaakafhandelParametersService } from "../zaakafhandel-parameters.service";
import { ParametersEditComponent } from "./parameters-edit.component";

type ZaaktypeConfiguration = GeneratedType<"RestZaaktypeConfiguration">;

const caseDefinition = fromPartial<GeneratedType<"RestProcessDefinition">>({
  processEngine: "CMMN",
  key: "fakeCaseDefinitionKey",
  naam: "Generiek zaakafhandelmodel",
  humanTaskDefinitions: [{ id: "fakeTaskId", naam: "Taak" }],
  userEventListenerDefinitions: [
    { id: "INTAKE_AFRONDEN", naam: "Intake afronden" },
  ],
});

const bpmnProcessDefinition = fromPartial<
  GeneratedType<"RestProcessDefinition">
>({
  processEngine: "BPMN",
  key: "fakeProcessDefinitionKey",
  naam: "Vergunningsproces",
});

const sharedSettings = {
  zaaktype: fromPartial<GeneratedType<"RestZaaktypeOverzicht">>({
    uuid: "fakeZaaktypeUuid",
    omschrijving: "fakeZaaktypeOmschrijving",
  }),
  defaultGroepId: "test-group-id",
  zaakNietOntvankelijkResultaattype: { id: "resultaat-1", naam: "Afgehandeld" },
  zaakbeeindigParameters: [],
  zaakAfzenders: [{ mail: "GEMEENTE", isSpeciaal: true, isDefaultMail: true }],
  mailtemplateKoppelingen: [],
  betrokkeneKoppelingen: {
    isBrpKoppelenEnabled: false,
    isKvkKoppelenEnabled: false,
  },
  brpDoelbindingen: {},
  smartDocuments: { isEnabledGlobally: true, isEnabledForZaaktype: true },
};

const formulierDefinities = [
  fromPartial<GeneratedType<"RestTaakFormulierDefinitie">>({
    id: "ADVIES",
    veldDefinities: [{ naam: "ADVIES" }],
  }),
];

const adviesReferentieTabel = fromPartial<GeneratedType<"RestReferenceTable">>({
  id: 1,
  code: "ADVIES",
  name: "Advies",
});

const anderReferentieTabel = fromPartial<GeneratedType<"RestReferenceTable">>({
  id: 2,
  code: "ANDERS",
  name: "Anders",
});

const otherCaseDefinition = fromPartial<GeneratedType<"RestProcessDefinition">>(
  {
    processEngine: "CMMN",
    key: "fakeOtherCaseDefinitionKey",
    naam: "Ander zaakafhandelmodel",
    humanTaskDefinitions: [
      {
        id: "fakeOtherTaskId",
        naam: "Andere taak",
        defaultFormulierDefinitie: "ADVIES",
      },
    ],
    userEventListenerDefinitions: [],
  },
);

const cmmnConfiguration = fromPartial<ZaaktypeConfiguration>({
  ...sharedSettings,
  processDefinition: caseDefinition,
  humanTaskParameters: [],
  userEventListenerParameters: [],
  isProcessDefinitionChangeable: false,
});

const bpmnConfiguration = fromPartial<ZaaktypeConfiguration>({
  ...sharedSettings,
  processDefinition: bpmnProcessDefinition,
  isProcessDefinitionChangeable: false,
});

const unsavedConfiguration = fromPartial<ZaaktypeConfiguration>({
  ...sharedSettings,
  isProcessDefinitionChangeable: true,
  defaultGroepId: null,
  smartDocuments: { isEnabledGlobally: false, isEnabledForZaaktype: false },
});

const caseDefinitionSteps = [
  "gegevens.procesmodel",
  "gegevens.algemeen",
  "gegevens.humantasks",
  "gegevens.acties",
  "gegevens.mail",
  "gegevens.beeindiging",
  "gegevens.koppelingen",
];

const otherCaseDefinitionSteps = [
  "gegevens.procesmodel",
  "gegevens.algemeen",
  "gegevens.humantasks",
  "gegevens.mail",
  "gegevens.beeindiging",
  "gegevens.koppelingen",
];

const bpmnProcessDefinitionSteps = [
  "gegevens.procesmodel",
  "gegevens.algemeen",
  "gegevens.mail",
  "gegevens.beeindiging",
  "gegevens.koppelingen",
];

const otherBpmnProcessDefinition = fromPartial<
  GeneratedType<"RestProcessDefinition">
>({
  processEngine: "BPMN",
  key: "fakeOtherProcessDefinitionKey",
  naam: "Nieuw vergunningsproces",
});

const failingTaskLookups = [
  ["formulier definitions", "formulierDefinitiesResponse"],
  ["reference tables", "referentieTabellenResponse"],
] as const;

const rejectedWith = (errorCode: string) =>
  new HttpErrorResponse({ status: 400, error: { message: errorCode } });

const PROCESS_DEFINITION_CANNOT_CHANGE =
  "msg.error.process.definition.cannot.change";

/** Lets pending requests and their effects settle before asserting that nothing changed. */
const settle = () => new Promise((resolve) => setTimeout(resolve));

const closeTheErrorDialog = async () => {
  expect(
    await screen.findByRole("dialog", { name: "dialoog.error.titel.algemeen" }),
  ).toBeInTheDocument();
  TestBed.inject(MatDialog).closeAll();
};

describe(ParametersEditComponent.name, () => {
  const user = userEvent.setup();

  async function setup(
    configuration: ZaaktypeConfiguration,
    {
      savedConfiguration = configuration,
      storedConfiguration = configuration,
      formulierDefinitiesResponse = Promise.resolve(formulierDefinities),
      referentieTabellenResponse = Promise.resolve([adviesReferentieTabel]),
    }: {
      savedConfiguration?: ZaaktypeConfiguration;
      storedConfiguration?: ZaaktypeConfiguration;
      formulierDefinitiesResponse?: Promise<typeof formulierDefinities>;
      referentieTabellenResponse?: Promise<(typeof adviesReferentieTabel)[]>;
    } = {},
  ) {
    const updateZaakafhandelparameters =
      createMutationOptions(savedConfiguration);
    const readZaakafhandelparameters = {
      ...createQueryOptions(storedConfiguration),
      queryKey: ["zaakafhandelparameters"],
    };

    await render(ParametersEditComponent, {
      imports: [NoopAnimationsModule],
      providers: [
        provideTranslateService(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: fromPartial<ActivatedRoute>({
            snapshot: { data: { parameters: configuration } },
          }),
        },
        {
          provide: ConfiguratieService,
          useValue: fromPartial<ConfiguratieService>({
            readBrpDoelbindingSetupEnabled: () => ({
              ...createQueryOptions(false),
              queryKey: ["brpDoelbindingSetupEnabled"],
            }),
          }),
        },
        {
          provide: ZaakafhandelParametersService,
          useValue: fromPartial<ZaakafhandelParametersService>({
            listProcessDefinitions: () => ({
              ...createQueryOptions([
                caseDefinition,
                otherCaseDefinition,
                bpmnProcessDefinition,
                otherBpmnProcessDefinition,
              ]),
              queryKey: ["processDefinitions"],
            }),
            updateZaakafhandelparameters: () => updateZaakafhandelparameters,
            readZaakafhandelparameters: () => readZaakafhandelparameters,
            listReplyTos: () => ({
              ...createQueryOptions([]),
              queryKey: ["replyTos"],
            }),
            listFormulierDefinities: () => ({
              queryKey: ["formulierDefinities"],
              queryFn: () => formulierDefinitiesResponse,
            }),
          }),
        },
        {
          provide: IdentityService,
          useValue: fromPartial<IdentityService>({
            listBehandelaarGroupsForZaaktype: () => ({
              ...createQueryOptions([
                { id: "test-group-id", naam: "test-group" },
              ]),
              queryKey: ["behandelaarGroups"],
            }),
            listUsersInGroup: () => ({
              ...createQueryOptions([]),
              queryKey: ["usersInGroup"],
            }),
          }),
        },
        {
          provide: ReferentieTabelService,
          useValue: fromPartial<ReferentieTabelService>({
            listBrpSearchValues: () => createQueryOptions([]),
            listBrpViewValues: () => createQueryOptions([]),
            listBrpProcessingValues: () => createQueryOptions([]),
            listReferentieTabellen: () => ({
              queryKey: ["referentieTabellen"],
              queryFn: () => referentieTabellenResponse,
            }),
            listAfzenders: () => ({
              ...createQueryOptions([]),
              queryKey: ["afzenders"],
            }),
          }),
        },
        {
          provide: MailtemplateBeheerService,
          useValue: fromPartial<MailtemplateBeheerService>({
            listKoppelbareMailtemplates: () =>
              ({
                ...createQueryOptions([]),
                queryKey: ["koppelbareMailtemplates"],
              }) as never,
          }),
        },
        {
          provide: SmartDocumentsService,
          useValue: fromPartial<SmartDocumentsService>({
            getAllSmartDocumentsTemplateGroups: () =>
              createQueryOptions([]) as never,
            getTemplatesMappingQuery: () => createQueryOptions([]) as never,
            addParentIdsToTemplates: () => [],
            addTemplateMappings: () => [],
            flattenGroups: () => [],
            getTemplateMappings: () => [],
            storeTemplatesMapping: () => createMutationOptions(null) as never,
          }),
        },
        {
          provide: InformatieObjectenService,
          useValue: fromPartial<InformatieObjectenService>({
            listInformatieobjecttypes: () => createQueryOptions([]) as never,
          }),
        },
      ],
    });

    expect(await screen.findAllByRole("tab")).not.toHaveLength(0);

    return { updateZaakafhandelparameters, readZaakafhandelparameters };
  }

  function expectSteps(labels: string[]) {
    const steps = screen.getAllByRole("tab");
    expect(steps).toHaveLength(labels.length);
    labels.forEach((label, index) =>
      expect(steps[index]).toHaveAccessibleName(new RegExp(`${label}$`)),
    );
  }

  const opslaan = () =>
    within(screen.getByRole("tabpanel")).getByRole("button", {
      name: "actie.opslaan",
    });

  async function goToStep(label: string) {
    await user.click(screen.getByRole("tab", { name: new RegExp(label) }));
    return screen.getByRole("tabpanel", { name: new RegExp(label) });
  }

  async function chooseProcessDefinition(naam: string) {
    await user.click(screen.getByRole("combobox", { name: /procesmodel/i }));
    await user.click(await screen.findByRole("option", { name: naam }));
  }

  describe.each([
    ["CMMN case definition", cmmnConfiguration, caseDefinitionSteps],
    ["BPMN process definition", bpmnConfiguration, bpmnProcessDefinitionSteps],
  ])(
    "for a configuration that is bound to a %s",
    (_definition, configuration, steps) => {
      it("shows the steps that its process definition has use for", async () => {
        await setup(configuration);

        expectSteps(steps);
      });

      it("starts at the algemeen step", async () => {
        await setup(configuration);

        expect(screen.getByRole("tab", { selected: true })).toHaveTextContent(
          "gegevens.algemeen",
        );
      });

      it("does not let the beheerder choose another process definition when the backend does not allow it", async () => {
        await setup(configuration);

        const procesModel = await goToStep("gegevens.procesmodel");

        expect(
          within(procesModel).getByRole("combobox", { name: /procesmodel/i }),
        ).toHaveAttribute("aria-disabled", "true");
        expect(
          within(procesModel).getByText("zaps.step.procesmodel.locked"),
        ).toBeInTheDocument();
      });

      it("stores its process definition and keeps SmartDocuments switched on without opening the koppelingen step", async () => {
        const { updateZaakafhandelparameters } = await setup(configuration);

        await waitFor(() => expect(opslaan()).toBeEnabled());
        await user.click(opslaan());

        await waitFor(() =>
          expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalledWith(
            expect.objectContaining({
              processDefinition: configuration.processDefinition,
              smartDocuments: {
                isEnabledGlobally: true,
                isEnabledForZaaktype: true,
              },
            }),
            expect.anything(),
          ),
        );
      });
    },
  );

  describe.each([
    [
      "CMMN",
      cmmnConfiguration,
      caseDefinitionSteps,
      "Nieuw vergunningsproces",
      bpmnProcessDefinitionSteps,
    ],
    [
      "BPMN",
      bpmnConfiguration,
      bpmnProcessDefinitionSteps,
      "Ander zaakafhandelmodel",
      otherCaseDefinitionSteps,
    ],
  ])(
    "for a %s zaaktype version without zaken",
    (_engine, configuration, steps, otherEngineNaam, otherEngineSteps) => {
      const changeableConfiguration = fromPartial<ZaaktypeConfiguration>({
        ...configuration,
        isProcessDefinitionChangeable: true,
      });

      it("offers the process definitions of every process engine", async () => {
        await setup(changeableConfiguration);

        const procesModel = await goToStep("gegevens.procesmodel");
        await user.click(
          within(procesModel).getByRole("combobox", { name: /procesmodel/i }),
        );

        expect(
          (await screen.findAllByRole("option")).map((option) =>
            option.textContent?.trim(),
          ),
        ).toEqual([
          "Generiek zaakafhandelmodel",
          "Ander zaakafhandelmodel",
          "Vergunningsproces",
          "Nieuw vergunningsproces",
        ]);
      });

      it("does not explain a lock", async () => {
        await setup(changeableConfiguration);

        const procesModel = await goToStep("gegevens.procesmodel");

        expect(
          within(procesModel).queryByText("zaps.step.procesmodel.locked"),
        ).not.toBeInTheDocument();
      });

      it("says that the process definition locks once the first zaak exists", async () => {
        await setup(changeableConfiguration);

        const procesModel = await goToStep("gegevens.procesmodel");

        expect(
          within(procesModel).getByText("zaps.step.procesmodel.changeable"),
        ).toBeInTheDocument();
      });

      it("stores a process definition of the other process engine, and shows the steps that it has use for", async () => {
        const { updateZaakafhandelparameters } = await setup(
          changeableConfiguration,
        );

        await goToStep("gegevens.procesmodel");
        await chooseProcessDefinition(otherEngineNaam);
        await waitFor(() => expectSteps(otherEngineSteps));
        await waitFor(() => expect(opslaan()).toBeEnabled());
        await user.click(opslaan());

        await waitFor(() =>
          expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalledWith(
            expect.objectContaining({
              processDefinition: expect.objectContaining({
                naam: otherEngineNaam,
              }),
            }),
            expect.anything(),
          ),
        );
      });

      it("locks the stored process definition and explains why when a zaak was created before the beheerder saved another one", async () => {
        const { updateZaakafhandelparameters } = await setup(
          changeableConfiguration,
          {
            savedConfiguration: changeableConfiguration,
            storedConfiguration: configuration,
          },
        );
        updateZaakafhandelparameters.mutationFn.mockRejectedValue(
          rejectedWith(PROCESS_DEFINITION_CANNOT_CHANGE),
        );

        await goToStep("gegevens.procesmodel");
        await chooseProcessDefinition(otherEngineNaam);
        await waitFor(() => expect(opslaan()).toBeEnabled());
        await user.click(opslaan());
        await closeTheErrorDialog();

        expect(
          await screen.findByText("zaps.step.procesmodel.locked"),
        ).toBeInTheDocument();
        const procesModelCombobox = within(
          screen.getByRole("tabpanel", { name: /gegevens.procesmodel/ }),
        ).getByRole("combobox", { name: /procesmodel/i });
        expect(procesModelCombobox).toHaveAttribute("aria-disabled", "true");
        await waitFor(() =>
          expect(procesModelCombobox).toHaveTextContent(
            configuration.processDefinition?.naam ?? "",
          ),
        );
      });

      it("shows the procesmodel step with the steps of the stored process definition when a zaak was created before the beheerder saved another one", async () => {
        const { updateZaakafhandelparameters } = await setup(
          changeableConfiguration,
          {
            savedConfiguration: changeableConfiguration,
            storedConfiguration: configuration,
          },
        );
        updateZaakafhandelparameters.mutationFn.mockRejectedValue(
          rejectedWith(PROCESS_DEFINITION_CANNOT_CHANGE),
        );

        await goToStep("gegevens.procesmodel");
        await chooseProcessDefinition(otherEngineNaam);
        await waitFor(() => expectSteps(otherEngineSteps));
        await goToStep("gegevens.algemeen");
        await user.click(opslaan());
        await closeTheErrorDialog();

        await waitFor(() => expectSteps(steps));
        expect(screen.getByRole("tab", { selected: true })).toHaveTextContent(
          "gegevens.procesmodel",
        );
      });

      it("keeps the chosen process definition open to change when the process definition still may change after that rejection", async () => {
        const { updateZaakafhandelparameters, readZaakafhandelparameters } =
          await setup(changeableConfiguration);
        updateZaakafhandelparameters.mutationFn.mockRejectedValue(
          rejectedWith(PROCESS_DEFINITION_CANNOT_CHANGE),
        );

        await goToStep("gegevens.procesmodel");
        await chooseProcessDefinition(otherEngineNaam);
        await waitFor(() => expect(opslaan()).toBeEnabled());
        await user.click(opslaan());
        await closeTheErrorDialog();

        await waitFor(() =>
          expect(readZaakafhandelparameters.queryFn).toHaveBeenCalled(),
        );
        await readZaakafhandelparameters.queryFn.mock.results[0].value;
        await settle();

        const procesModelCombobox = screen.getByRole("combobox", {
          name: /procesmodel/i,
        });
        expect(procesModelCombobox).not.toHaveAttribute(
          "aria-disabled",
          "true",
        );
        expect(procesModelCombobox).toHaveTextContent(otherEngineNaam);
      });

      it("does not read the configuration again when saving fails for another reason, and keeps the chosen process definition", async () => {
        const { updateZaakafhandelparameters, readZaakafhandelparameters } =
          await setup(changeableConfiguration);
        updateZaakafhandelparameters.mutationFn.mockRejectedValue(
          rejectedWith("msg.error.validation.generic"),
        );

        await goToStep("gegevens.procesmodel");
        await chooseProcessDefinition(otherEngineNaam);
        await waitFor(() => expect(opslaan()).toBeEnabled());
        await user.click(opslaan());
        await closeTheErrorDialog();

        await waitFor(() =>
          expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalled(),
        );
        await settle();
        expect(readZaakafhandelparameters.queryFn).not.toHaveBeenCalled();
        expect(
          screen.getByRole("combobox", { name: /procesmodel/i }),
        ).toHaveTextContent(otherEngineNaam);
      });

      it("keeps the chosen process definition when reading the configuration again fails after that rejection", async () => {
        const { updateZaakafhandelparameters, readZaakafhandelparameters } =
          await setup(changeableConfiguration);
        updateZaakafhandelparameters.mutationFn.mockRejectedValue(
          rejectedWith(PROCESS_DEFINITION_CANNOT_CHANGE),
        );
        readZaakafhandelparameters.queryFn.mockRejectedValue(
          new HttpErrorResponse({ status: 500 }),
        );
        testQueryClient.setQueryData(
          readZaakafhandelparameters.queryKey,
          changeableConfiguration,
        );

        await goToStep("gegevens.procesmodel");
        await chooseProcessDefinition(otherEngineNaam);
        await waitFor(() => expect(opslaan()).toBeEnabled());
        await user.click(opslaan());
        await closeTheErrorDialog();

        await waitFor(() =>
          expect(readZaakafhandelparameters.queryFn).toHaveBeenCalled(),
        );
        await settle();

        expect(
          screen.getByRole("combobox", { name: /procesmodel/i }),
        ).toHaveTextContent(otherEngineNaam);
      });

      it("does not let the beheerder save again until the configuration is read again after that rejection, so an older read cannot replace a newer save", async () => {
        const { updateZaakafhandelparameters, readZaakafhandelparameters } =
          await setup(changeableConfiguration);
        updateZaakafhandelparameters.mutationFn.mockRejectedValue(
          rejectedWith(PROCESS_DEFINITION_CANNOT_CHANGE),
        );
        let resolveStoredConfiguration: (
          storedConfiguration: ZaaktypeConfiguration,
        ) => void = () => {};
        readZaakafhandelparameters.queryFn.mockReturnValue(
          new Promise<ZaaktypeConfiguration>((resolve) => {
            resolveStoredConfiguration = resolve;
          }),
        );

        await goToStep("gegevens.procesmodel");
        await chooseProcessDefinition(otherEngineNaam);
        await waitFor(() => expect(opslaan()).toBeEnabled());
        await user.click(opslaan());
        await closeTheErrorDialog();

        await waitFor(() =>
          expect(readZaakafhandelparameters.queryFn).toHaveBeenCalled(),
        );
        await settle();
        expect(opslaan()).toBeDisabled();

        resolveStoredConfiguration(changeableConfiguration);
        await waitFor(() => expect(opslaan()).toBeEnabled());
      });
    },
  );

  describe("for a CMMN zaaktype version without zaken with changed task and action settings", () => {
    const changedCmmnConfiguration = fromPartial<ZaaktypeConfiguration>({
      ...cmmnConfiguration,
      isProcessDefinitionChangeable: true,
      humanTaskParameters: [
        {
          planItemDefinition: { id: "fakeTaskId", naam: "Taak" },
          actief: false,
          doorlooptijd: 7,
          defaultGroepId: "test-group-id",
          formulierDefinitieId: "ADVIES",
          referentieTabellen: [],
        },
      ],
      userEventListenerParameters: [
        {
          id: "INTAKE_AFRONDEN",
          naam: "Intake afronden",
          toelichting: "fakeStoredToelichting",
        },
      ],
    });

    it("stores another case definition with the default settings of its own tasks", async () => {
      const { updateZaakafhandelparameters } = await setup(
        changedCmmnConfiguration,
      );

      await goToStep("gegevens.procesmodel");
      await chooseProcessDefinition("Ander zaakafhandelmodel");
      await waitFor(() => expect(opslaan()).toBeEnabled());
      await user.click(opslaan());

      await waitFor(() =>
        expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalledWith(
          expect.objectContaining({
            processDefinition: otherCaseDefinition,
            humanTaskParameters: [
              expect.objectContaining({
                planItemDefinition: expect.objectContaining({
                  id: "fakeOtherTaskId",
                }),
                actief: true,
              }),
            ],
            userEventListenerParameters: [],
          }),
          expect.anything(),
        ),
      );
    });

    it("restores the stored settings when the beheerder chooses another process definition and then the stored one again", async () => {
      const { updateZaakafhandelparameters } = await setup(
        changedCmmnConfiguration,
      );

      await goToStep("gegevens.procesmodel");
      await chooseProcessDefinition("Vergunningsproces");
      await waitFor(() => expectSteps(bpmnProcessDefinitionSteps));
      await chooseProcessDefinition("Generiek zaakafhandelmodel");
      await waitFor(() => expectSteps(caseDefinitionSteps));
      await waitFor(() => expect(opslaan()).toBeEnabled());
      await user.click(opslaan());

      await waitFor(() =>
        expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalledWith(
          expect.objectContaining({
            processDefinition: caseDefinition,
            humanTaskParameters: [
              expect.objectContaining({ actief: false, doorlooptijd: 7 }),
            ],
            userEventListenerParameters: [
              expect.objectContaining({ toelichting: "fakeStoredToelichting" }),
            ],
          }),
          expect.anything(),
        ),
      );
    });
  });

  it.each([
    [
      "formulier definitions",
      new Promise<typeof formulierDefinities>(() => undefined),
      undefined,
    ],
    [
      "reference tables",
      undefined,
      new Promise<(typeof adviesReferentieTabel)[]>(() => undefined),
    ],
  ])(
    "does not let the beheerder save before the %s are loaded, so no task is stored without its default reference tables",
    async (
      _loading,
      formulierDefinitiesResponse,
      referentieTabellenResponse,
    ) => {
      await setup(cmmnConfiguration, {
        formulierDefinitiesResponse,
        referentieTabellenResponse,
      });

      await settle();

      expect(opslaan()).toBeDisabled();
    },
  );

  it.each(failingTaskLookups)(
    "lets the beheerder save a BPMN configuration when the %s cannot be loaded, because a BPMN process has no tasks that need them",
    async (_failing, failingResponse) => {
      await setup(bpmnConfiguration, {
        [failingResponse]: Promise.reject(new Error("fakeError")),
      });

      await waitFor(() => expect(opslaan()).toBeEnabled());
    },
  );

  it.each(failingTaskLookups)(
    "does not let the beheerder save a CMMN configuration when the %s cannot be loaded, so no task is stored without its default reference tables",
    async (_failing, failingResponse) => {
      await setup(cmmnConfiguration, {
        [failingResponse]: Promise.reject(new Error("fakeError")),
      });

      await settle();

      expect(opslaan()).toBeDisabled();
    },
  );

  it("keeps the stored reference tables when the beheerder chooses the stored process definition again before the formulier definitions are loaded", async () => {
    let resolveFormulierDefinities: (
      value: typeof formulierDefinities,
    ) => void = () => undefined;
    const { updateZaakafhandelparameters } = await setup(
      fromPartial<ZaaktypeConfiguration>({
        ...cmmnConfiguration,
        isProcessDefinitionChangeable: true,
        humanTaskParameters: [
          {
            planItemDefinition: { id: "fakeTaskId", naam: "Taak" },
            formulierDefinitieId: "ADVIES",
            actief: true,
            referentieTabellen: [
              { veld: "ADVIES", tabel: anderReferentieTabel },
            ],
          },
        ],
      }),
      {
        formulierDefinitiesResponse: new Promise(
          (resolve) => (resolveFormulierDefinities = resolve),
        ),
      },
    );

    await goToStep("gegevens.procesmodel");
    await chooseProcessDefinition("Vergunningsproces");
    await waitFor(() => expectSteps(bpmnProcessDefinitionSteps));
    await chooseProcessDefinition("Generiek zaakafhandelmodel");
    await waitFor(() => expectSteps(caseDefinitionSteps));
    resolveFormulierDefinities(formulierDefinities);
    await waitFor(() => expect(opslaan()).toBeEnabled());
    await user.click(opslaan());

    await waitFor(() =>
      expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalledWith(
        expect.objectContaining({
          humanTaskParameters: [
            expect.objectContaining({
              referentieTabellen: [
                { veld: "ADVIES", tabel: anderReferentieTabel },
              ],
            }),
          ],
        }),
        expect.anything(),
      ),
    );
  });

  it("stores the default reference table of each formulier field without opening the Taken step", async () => {
    const { updateZaakafhandelparameters } = await setup(
      fromPartial<ZaaktypeConfiguration>({
        ...cmmnConfiguration,
        humanTaskParameters: [
          {
            planItemDefinition: { id: "fakeTaskId", naam: "Taak" },
            formulierDefinitieId: "ADVIES",
            actief: true,
            referentieTabellen: [],
          },
        ],
      }),
    );

    await waitFor(() => expect(opslaan()).toBeEnabled());
    await user.click(opslaan());

    await waitFor(() =>
      expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalledWith(
        expect.objectContaining({
          humanTaskParameters: [
            expect.objectContaining({
              referentieTabellen: [
                { veld: "ADVIES", tabel: adviesReferentieTabel },
              ],
            }),
          ],
        }),
        expect.anything(),
      ),
    );
  });

  it("stores SmartDocuments switched off for the zaaktype once it is switched off in the koppelingen step", async () => {
    const { updateZaakafhandelparameters } = await setup(bpmnConfiguration);

    const koppelingen = await goToStep("gegevens.koppelingen");
    await user.click(
      within(koppelingen).getByRole("switch", {
        name: "title.smartdocuments.form",
      }),
    );
    await user.click(
      within(koppelingen).getByRole("button", { name: "actie.opslaan" }),
    );

    await waitFor(() =>
      expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalledWith(
        expect.objectContaining({
          smartDocuments: {
            isEnabledGlobally: true,
            isEnabledForZaaktype: false,
          },
        }),
        expect.anything(),
      ),
    );
  });

  it("marks the mail step of a BPMN zaaktype without a default zaakafzender as invalid and does not let the beheerder save it", async () => {
    await setup(
      fromPartial<ZaaktypeConfiguration>({
        ...bpmnConfiguration,
        zaakAfzenders: [
          { mail: "GEMEENTE", isSpeciaal: true, isDefaultMail: false },
        ],
      }),
    );

    await settle();

    expect(opslaan()).toBeDisabled();
    const mail = await goToStep("gegevens.mail");
    expect(within(mail).getByText("validators.required")).toBeVisible();
  });

  it("stores the mail settings of a BPMN zaaktype on save", async () => {
    const mailSettings = {
      zaakAfzenders: [
        { mail: "GEMEENTE", isSpeciaal: true, isDefaultMail: true },
        { mail: "fake@example.com", isSpeciaal: false, isDefaultMail: false },
      ],
      mailtemplateKoppelingen: [
        {
          mailtemplate: fromPartial<GeneratedType<"RestMailtemplate">>({
            id: 4,
            mail: "ZAAK_ALGEMEEN",
            mailTemplateNaam: "fakeMailtemplate",
          }),
        },
        {
          mailtemplate: fromPartial<GeneratedType<"RestMailtemplate">>({
            id: 5,
            mail: "ZAAK_ALGEMEEN",
            mailTemplateNaam: "fakeMailtemplateOfSameMailKind",
          }),
        },
      ],
      automaticEmailConfirmation: {
        isEnabled: true,
        templateName: "fakeTemplate",
        emailSender: "GEMEENTE",
        emailReply: "fake@example.com",
      },
    };
    const { updateZaakafhandelparameters } = await setup(
      fromPartial<ZaaktypeConfiguration>({
        ...bpmnConfiguration,
        ...mailSettings,
      }),
    );

    await waitFor(() => expect(opslaan()).toBeEnabled());
    await user.click(opslaan());

    await waitFor(() =>
      expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalledWith(
        expect.objectContaining({
          zaakAfzenders: mailSettings.zaakAfzenders.map((zaakAfzender) =>
            expect.objectContaining(zaakAfzender),
          ),
          mailtemplateKoppelingen: mailSettings.mailtemplateKoppelingen,
          automaticEmailConfirmation: expect.objectContaining(
            mailSettings.automaticEmailConfirmation,
          ),
        }),
        expect.anything(),
      ),
    );
  });

  it("stores the deadline warning window that a beheerder sets for a BPMN zaaktype", async () => {
    const { updateZaakafhandelparameters } = await setup(bpmnConfiguration);

    const algemeen = screen.getByRole("tabpanel", {
      name: /gegevens.algemeen/,
    });
    await user.type(
      within(algemeen).getByLabelText(
        /uiterlijke-einddatum-afdoening-waarschuwing/i,
      ),
      "2",
    );
    await user.click(
      within(algemeen).getByRole("button", { name: "actie.opslaan" }),
    );

    await waitFor(() =>
      expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalledWith(
        expect.objectContaining({
          uiterlijkeEinddatumAfdoeningWaarschuwing: 2,
        }),
        expect.anything(),
      ),
    );
  });

  describe("for a configuration that was never saved", () => {
    it("first shows only the process model step, without the option to save", async () => {
      await setup(unsavedConfiguration);

      expectSteps(["gegevens.procesmodel"]);
      expect(opslaan()).toBeDisabled();
    });

    it.each([
      ["Generiek zaakafhandelmodel", caseDefinitionSteps],
      ["Vergunningsproces", bpmnProcessDefinitionSteps],
    ])(
      "shows the steps that %s has use for once it is chosen",
      async (naam, steps) => {
        await setup(unsavedConfiguration);

        await chooseProcessDefinition(naam);

        await waitFor(() => expectSteps(steps));
      },
    );

    async function saveAsBpmnConfiguration() {
      await chooseProcessDefinition("Vergunningsproces");
      const algemeen = await goToStep("gegevens.algemeen");
      await user.click(
        within(algemeen).getByRole("combobox", { name: /^groep.standaard$/i }),
      );
      await user.click(
        await screen.findByRole("option", { name: "test-group" }),
      );
      await waitFor(() => expect(opslaan()).toBeEnabled());
      await user.click(opslaan());
    }

    it("follows the backend after saving, and no longer lets the beheerder choose another process definition when it does not allow it", async () => {
      await setup(unsavedConfiguration, {
        savedConfiguration: bpmnConfiguration,
      });

      await saveAsBpmnConfiguration();
      const procesModel = await goToStep("gegevens.procesmodel");

      await waitFor(() =>
        expect(
          within(procesModel).getByRole("combobox", { name: /procesmodel/i }),
        ).toHaveAttribute("aria-disabled", "true"),
      );
    });

    it("follows the backend after saving, and keeps letting the beheerder choose another process definition when it allows it", async () => {
      const { updateZaakafhandelparameters } = await setup(
        unsavedConfiguration,
        {
          savedConfiguration: fromPartial<ZaaktypeConfiguration>({
            ...bpmnConfiguration,
            isProcessDefinitionChangeable: true,
          }),
        },
      );

      await saveAsBpmnConfiguration();
      await waitFor(() =>
        expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalled(),
      );
      const procesModel = await goToStep("gegevens.procesmodel");

      await waitFor(() =>
        expect(
          within(procesModel).getByText("Vergunningsproces"),
        ).toBeInTheDocument(),
      );
      expect(
        within(procesModel).getByRole("combobox", { name: /procesmodel/i }),
      ).not.toHaveAttribute("aria-disabled", "true");
    });

    it("keeps the filled in settings when the beheerder goes back to the process model step and chooses another process definition", async () => {
      await setup(unsavedConfiguration);

      await chooseProcessDefinition("Vergunningsproces");
      const algemeen = await goToStep("gegevens.algemeen");
      await user.type(
        within(algemeen).getByRole("textbox", { name: /productaanvraagtype/i }),
        "fakeProductaanvraagtype",
      );
      await goToStep("gegevens.procesmodel");
      await chooseProcessDefinition("Generiek zaakafhandelmodel");
      await waitFor(() => expectSteps(caseDefinitionSteps));

      const algemeenOfCaseDefinition = await goToStep("gegevens.algemeen");

      expect(
        within(algemeenOfCaseDefinition).getByRole("textbox", {
          name: /productaanvraagtype/i,
        }),
      ).toHaveValue("fakeProductaanvraagtype");
    });
  });

  describe("saving a configuration", () => {
    it("sends one store request when the beheerder double-clicks Opslaan", async () => {
      const { updateZaakafhandelparameters } = await setup(cmmnConfiguration);
      updateZaakafhandelparameters.mutationFn.mockReturnValue(
        new Promise(() => {}),
      );

      await waitFor(() => expect(opslaan()).toBeEnabled());
      await userEvent.setup({ delay: null }).dblClick(opslaan());
      await settle();

      expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalledTimes(1);
    });

    it("does not let the beheerder save again until the store request is answered", async () => {
      const { updateZaakafhandelparameters } = await setup(cmmnConfiguration);
      let resolveSavedConfiguration: (
        savedConfiguration: ZaaktypeConfiguration,
      ) => void = () => {};
      updateZaakafhandelparameters.mutationFn.mockReturnValue(
        new Promise<ZaaktypeConfiguration>((resolve) => {
          resolveSavedConfiguration = resolve;
        }),
      );

      await waitFor(() => expect(opslaan()).toBeEnabled());
      await user.click(opslaan());
      await settle();
      expect(opslaan()).toBeDisabled();

      resolveSavedConfiguration(cmmnConfiguration);
      await waitFor(() => expect(opslaan()).toBeEnabled());
    });

    it("lets the beheerder save again after a failed store request", async () => {
      const { updateZaakafhandelparameters } = await setup(cmmnConfiguration);
      updateZaakafhandelparameters.mutationFn.mockRejectedValueOnce(
        rejectedWith("msg.error.validation.generic"),
      );

      await waitFor(() => expect(opslaan()).toBeEnabled());
      await user.click(opslaan());
      await closeTheErrorDialog();
      await waitFor(() => expect(opslaan()).toBeEnabled());
      await user.click(opslaan());

      await waitFor(() =>
        expect(updateZaakafhandelparameters.mutationFn).toHaveBeenCalledTimes(
          2,
        ),
      );
    });
  });
});
