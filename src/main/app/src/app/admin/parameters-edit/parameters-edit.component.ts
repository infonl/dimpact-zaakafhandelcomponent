/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  computed,
  DoCheck,
  effect,
  inject,
  OnInit,
  signal,
  untracked,
  viewChild,
} from "@angular/core";
import { MatProgressSpinnerModule } from "@angular/material/progress-spinner";
import {
  MatSidenavContainer,
  MatSidenavModule,
} from "@angular/material/sidenav";
import { MatStepperModule } from "@angular/material/stepper";
import { ActivatedRoute } from "@angular/router";
import { TranslatePipe } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import { trackControl } from "../../shared/form/control-state";
import { SideNavComponent } from "../../shared/side-nav/side-nav.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { AdminComponent } from "../admin/admin.component";
import { SmartDocumentsFormComponent } from "../parameters-components/smart-documents-form/smart-documents-form.component";
import { ReferentieTabelService } from "../referentie-tabel.service";
import { ZaakafhandelParametersService } from "../zaakafhandel-parameters.service";
import { ParametersStepButtonsComponent } from "./parameters-step-buttons.component";
import {
  createActiesForm,
  createActiesFormForProcessDefinition,
} from "./steps/parameters-step-acties/acties-form";
import { ParametersStepActiesComponent } from "./steps/parameters-step-acties/parameters-step-acties.component";
import { ParametersStepAlgemeenComponent } from "./steps/parameters-step-algemeen/parameters-step-algemeen.component";
import { ParametersStepBeeindigingComponent } from "./steps/parameters-step-beeindiging/parameters-step-beeindiging.component";
import {
  createHumanTasksForm,
  createHumanTasksFormForProcessDefinition,
  syncReferentieTabellen,
} from "./steps/parameters-step-humantasks/human-tasks-form";
import { ParametersStepHumantasksComponent } from "./steps/parameters-step-humantasks/parameters-step-humantasks.component";
import { ParametersStepKoppelingenComponent } from "./steps/parameters-step-koppelingen/parameters-step-koppelingen.component";
import { ParametersStepMailComponent } from "./steps/parameters-step-mail/parameters-step-mail.component";
import { ParametersStepProcesModelComponent } from "./steps/parameters-step-proces-model/parameters-step-proces-model.component";
import {
  isSameProcessDefinition,
  ProcessDefinition,
  toProcessDefinition,
} from "./steps/parameters-step-proces-model/process-model-form";
import {
  applyProcessDefinition,
  toForm,
  toRestConfiguration,
  ZaaktypeConfigurationForm,
} from "./zaaktype-configuration-form";

const PROCESS_DEFINITION_CANNOT_CHANGE =
  "msg.error.process.definition.cannot.change";

@Component({
  templateUrl: "./parameters-edit.component.html",
  standalone: true,
  imports: [
    MatProgressSpinnerModule,
    MatSidenavModule,
    MatStepperModule,
    TranslatePipe,
    SideNavComponent,
    SmartDocumentsFormComponent,
    ParametersStepButtonsComponent,
    ParametersStepActiesComponent,
    ParametersStepAlgemeenComponent,
    ParametersStepBeeindigingComponent,
    ParametersStepHumantasksComponent,
    ParametersStepKoppelingenComponent,
    ParametersStepMailComponent,
    ParametersStepProcesModelComponent,
  ],
})
export class ParametersEditComponent
  extends AdminComponent
  implements OnInit, DoCheck
{
  readonly sideNavContainer =
    viewChild.required<MatSidenavContainer>("sideNavContainer");
  private readonly smartDocumentsForm = viewChild(SmartDocumentsFormComponent);

  private readonly zaakafhandelParametersService = inject(
    ZaakafhandelParametersService,
  );

  private readonly referentieTabelService = inject(ReferentieTabelService);
  private readonly queryClient = inject(QueryClient);
  private readonly formulierDefinitiesQuery = injectQuery(() =>
    this.zaakafhandelParametersService.listFormulierDefinities(),
  );
  private readonly referentieTabellenQuery = injectQuery(() =>
    this.referentieTabelService.listReferentieTabellen(),
  );

  protected readonly configuration = signal<
    GeneratedType<"RestZaaktypeConfiguration">
  >(inject(ActivatedRoute).snapshot.data["parameters"]);

  private readonly brpDoelbindingSetupEnabledQuery = injectQuery(() =>
    this.configuratieService.readBrpDoelbindingSetupEnabled(),
  );
  protected readonly brpDoelbindingSetupEnabled = computed(() =>
    this.brpDoelbindingSetupEnabledQuery.data(),
  );

  protected readonly form = signal<ZaaktypeConfigurationForm | null>(null);
  protected readonly processDefinition = signal<ProcessDefinition | null>(
    this.configuration().processDefinition ?? null,
  );
  /**
   * The stepper is rendered anew for each process definition, because it cannot add or remove steps once it is
   * rendered, and the steps depend on what the process definition has use for.
   */
  protected readonly stepperProcessDefinitions = computed(() => [
    this.processDefinition(),
  ]);
  protected readonly selectedIndex = signal(this.processDefinition() ? 1 : 0);

  private readonly readForm = trackControl(this.form);
  protected readonly invalid = this.readForm(({ controls }) => ({
    procesModel: controls.procesModel.invalid,
    algemeen: controls.algemeen.invalid,
    acties: controls.acties.invalid,
    mail: controls.mail.invalid,
    beeindiging: controls.beeindiging.invalid,
    koppelingen: controls.koppelingen.invalid,
  }));
  protected readonly enabled = this.readForm(({ controls }) => ({
    humanTasks: controls.humanTasks.enabled,
    acties: controls.acties.enabled,
    mail: controls.mail.enabled,
  }));
  private readonly formValid = this.readForm((form) => form.valid);

  private readonly isSaving = signal(false);

  protected readonly updateZaakafhandelparametersMutation = injectMutation(
    () => ({
      ...this.zaakafhandelParametersService.updateZaakafhandelparameters(
        this.configuration().zaaktype.uuid,
      ),
      onSuccess: (savedConfiguration) => {
        const smartDocumentsForm = this.smartDocumentsForm();
        if (smartDocumentsForm?.enabledForZaaktypeValue) {
          smartDocumentsForm.saveSmartDocumentsMapping();
        }
        this.showConfiguration(savedConfiguration);
      },
      onError: (error) => {
        if (error.error?.message !== PROCESS_DEFINITION_CANNOT_CHANGE) return;
        void this.showConfigurationIfProcessDefinitionLocked();
      },
      onSettled: () => this.isSaving.set(false),
    }),
  );

  private readonly isReadingStoredConfiguration = signal(false);

  private readonly areTaskLookupsLoaded = computed(
    () =>
      this.processDefinition()?.processEngine !== "CMMN" ||
      (this.formulierDefinitiesQuery.data() !== undefined &&
        this.referentieTabellenQuery.data() !== undefined),
  );

  protected readonly canSave = computed(
    () =>
      this.formValid() === true &&
      this.processDefinition() !== null &&
      this.areTaskLookupsLoaded() &&
      !this.updateZaakafhandelparametersMutation.isPending() &&
      !this.isSaving() &&
      !this.isReadingStoredConfiguration(),
  );

  constructor() {
    super();

    effect(() => {
      const isBrpDoelbindingSetupEnabled = this.brpDoelbindingSetupEnabled();
      if (isBrpDoelbindingSetupEnabled === undefined) return;

      untracked(() =>
        this.setForm(
          toForm(this.configuration(), { isBrpDoelbindingSetupEnabled }),
        ),
      );
    });

    effect(() => {
      const form = this.form();
      if (!form) return;
      if (!this.formulierDefinitiesQuery.data()) return;
      if (!this.referentieTabellenQuery.data()) return;

      untracked(() => this.syncReferentieTabellen(form));
    });
  }

  ngOnInit() {
    this.setupMenu("title.parameters.wijzigen");
  }

  ngDoCheck() {
    this.readForm.check();
  }

  protected opslaan(form: ZaaktypeConfigurationForm) {
    if (!this.canSave()) return;

    this.isSaving.set(true);
    this.updateZaakafhandelparametersMutation.mutate(
      toRestConfiguration(form, this.configuration(), {
        isSmartDocumentsEnabledForZaaktype:
          this.smartDocumentsForm()?.enabledForZaaktypeValue,
      }),
    );
  }

  private async showConfigurationIfProcessDefinitionLocked() {
    this.isReadingStoredConfiguration.set(true);
    const storedConfiguration = await this.queryClient
      .query(
        this.zaakafhandelParametersService.readZaakafhandelparameters(
          this.configuration().zaaktype.uuid,
        ),
      )
      .catch(() => null)
      .finally(() => this.isReadingStoredConfiguration.set(false));
    if (
      !storedConfiguration ||
      storedConfiguration.isProcessDefinitionChangeable
    )
      return;

    this.showConfiguration(storedConfiguration);
    this.processDefinition.set(storedConfiguration.processDefinition ?? null);
    this.selectedIndex.set(0);
  }

  private showConfiguration(
    configuration: GeneratedType<"RestZaaktypeConfiguration">,
  ) {
    this.configuration.set(configuration);
    this.setForm(
      toForm(configuration, {
        isBrpDoelbindingSetupEnabled:
          this.brpDoelbindingSetupEnabled() ?? false,
      }),
    );
  }

  private setForm(form: ZaaktypeConfigurationForm) {
    form.controls.procesModel.valueChanges.subscribe(() => {
      const processDefinition = toProcessDefinition(form.controls.procesModel);
      const zaaktypeConfiguration = this.configuration();
      const isStoredProcessDefinition =
        processDefinition !== null &&
        isSameProcessDefinition(
          processDefinition,
          zaaktypeConfiguration.processDefinition,
        );
      form.setControl(
        "humanTasks",
        isStoredProcessDefinition
          ? createHumanTasksForm(zaaktypeConfiguration.humanTaskParameters)
          : createHumanTasksFormForProcessDefinition(
              processDefinition,
              form.controls.algemeen.controls.defaultGroepId.value,
            ),
      );
      form.setControl(
        "acties",
        isStoredProcessDefinition
          ? createActiesForm(zaaktypeConfiguration.userEventListenerParameters)
          : createActiesFormForProcessDefinition(processDefinition),
      );
      this.syncReferentieTabellen(form);
      applyProcessDefinition(form, processDefinition);
      this.processDefinition.set(processDefinition);
    });

    this.form.set(form);
  }

  /**
   * The Taken step renders only once it is opened, so the container gives the human tasks their default reference
   * tables; otherwise a configuration saved without opening that step stores none.
   */
  private syncReferentieTabellen(form: ZaaktypeConfigurationForm) {
    const formulierDefinities = this.formulierDefinitiesQuery.data();
    const referentieTabellen = this.referentieTabellenQuery.data();
    if (!formulierDefinities || !referentieTabellen) return;

    for (const humanTaskForm of form.controls.humanTasks.controls) {
      syncReferentieTabellen(humanTaskForm, {
        formulierDefinities,
        referentieTabellen,
      });
    }
  }
}
