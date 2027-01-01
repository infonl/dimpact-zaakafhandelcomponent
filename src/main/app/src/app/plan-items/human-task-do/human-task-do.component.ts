/*
 * SPDX-FileCopyrightText: 2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import {
  Component,
  DestroyRef,
  effect,
  inject,
  input,
  OnInit,
  output,
  signal,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import {
  FormBuilder,
  FormControl,
  FormGroup,
  Validators,
} from "@angular/forms";
import { MatIconButton } from "@angular/material/button";
import { MatDivider } from "@angular/material/divider";
import { MatIcon } from "@angular/material/icon";
import { MatProgressSpinner } from "@angular/material/progress-spinner";
import { MatDrawer } from "@angular/material/sidenav";
import { MatToolbar } from "@angular/material/toolbar";
import { TranslatePipe } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import { FoutAfhandelingService } from "src/app/fout-afhandeling/fout-afhandeling.service";
import { toApiDate } from "../../date-time";
import { TaakFormulierenService } from "../../formulieren/taken/taak-formulieren.service";
import { mapFormGroupToTaskData } from "../../formulieren/taken/taak.utils";
import { IdentityService } from "../../identity/identity.service";
import { ZacComposedForm } from "../../shared/form/composed-form/composed-form.component";
import {
  FormConfig,
  FormField,
} from "../../shared/form/composed-form/form-field.types";
import { GeneratedType } from "../../shared/utils/generated-types";
import { PlanItemsService } from "../plan-items.service";

@Component({
  selector: "zac-human-task-do",
  imports: [
    MatDivider,
    MatIcon,
    MatIconButton,
    MatProgressSpinner,
    MatToolbar,
    TranslatePipe,
    ZacComposedForm,
  ],
  standalone: true,
  templateUrl: "./human-task-do.component.html",
  styleUrl: "./human-task-do.component.less",
})
export class HumanTaskDoComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  private readonly planItemsService = inject(PlanItemsService);
  private readonly identityService = inject(IdentityService);
  private readonly foutAfhandelingService = inject(FoutAfhandelingService);
  private readonly taakFormulierenService = inject(TaakFormulierenService);
  private readonly formBuilder = inject(FormBuilder);
  private readonly queryClient = inject(QueryClient);

  readonly planItem = input<GeneratedType<"RestPlanItem"> | null | undefined>(
    null,
  );
  readonly sideNav = input.required<MatDrawer>();
  readonly zaak = input.required<GeneratedType<"RestZaak">>();
  readonly done = output();

  private readonly selectedGroupId = signal<string | undefined>(undefined);

  private readonly usersQuery = injectQuery(() => ({
    ...this.identityService.listUsersInGroup(this.selectedGroupId() ?? ""),
    enabled: !!this.selectedGroupId(),
  }));

  protected readonly doHumanTaskPlanItemMutation = injectMutation(() => ({
    ...this.planItemsService.doHumanTaskPlanItem(),
    onSuccess: () => this.done.emit(),
  }));

  protected form = this.formBuilder.group({});
  protected readonly formFields = signal<FormField[]>([]);

  protected formConfig: FormConfig = {
    submitLabel: "actie.starten",
  };

  constructor() {
    effect(() => {
      const users = this.usersQuery.data();
      if (!users) return;
      this.updateUserOptions(users);
    });
  }

  ngOnInit() {
    void this.addHumanTaskFields();
  }

  private async addHumanTaskFields() {
    const planItem = this.planItem();
    if (planItem?.type !== "HUMAN_TASK") {
      return;
    }

    try {
      const formFields =
        await this.taakFormulierenService.getAngularRequestFormBuilder(
          this.zaak(),
          planItem,
        );

      formFields.forEach((formField) => {
        this.form.addControl(
          formField.key,
          formField.control ?? this.formBuilder.control(null),
        );
      });

      this.formFields.update((fields) => [
        ...fields,
        ...formFields,
        {
          type: "plain-text",
          key: "actie.taak.toewijzing",
          label: "actie.taak.toewijzing",
        },
      ]);

      const groupControl =
        this.formBuilder.control<GeneratedType<"RestGroup"> | null>(null, [
          Validators.required,
        ]);
      this.form.addControl("group", groupControl);

      const zaaktypeOmschrijving = this.zaak().zaaktype.omschrijving;
      if (!zaaktypeOmschrijving) {
        throw new Error("The zaaktype has no omschrijving");
      }
      const groups = await this.queryClient.query(
        this.identityService.listBehandelaarGroupsForZaaktype(
          zaaktypeOmschrijving,
        ),
      );

      if (planItem.groepId) {
        const defaultGroup = groups.find(
          (group) => group.id === planItem.groepId,
        );
        if (defaultGroup) {
          groupControl.setValue(defaultGroup);
        }
      }

      const userControl =
        this.formBuilder.control<GeneratedType<"RestUser"> | null>(null, []);
      this.form.addControl("user", userControl);
      userControl.disable();
      this.formFields.update((fields) => [
        ...fields,
        {
          type: "auto-complete",
          key: "group",
          label: "actie.taak.toekennen.groep",
          options: groups,
          optionDisplayValue: "naam",
        },
        {
          type: "auto-complete",
          key: "user",
          label: "actie.taak.toekennen.medewerker",
          options: [],
          optionDisplayValue: "naam",
        },
      ]);

      if (groupControl.value) {
        userControl.enable();
        this.selectedGroupId.set(groupControl.value.id);
      }
      groupControl.valueChanges
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe((value) => {
          userControl.reset();
          if (!value) {
            userControl.disable();
            this.selectedGroupId.set(undefined);
            return;
          }
          userControl.enable();
          if (!value.id) return;
          this.selectedGroupId.set(value.id);
        });
    } catch (error) {
      // The query cache already shows the error dialog for a failed read.
      if (error instanceof HttpErrorResponse) return;
      this.foutAfhandelingService.openFoutDialog(
        error instanceof Error ? error.message : String(error),
      );
    }
  }

  private updateUserOptions(users: GeneratedType<"RestUser">[]) {
    this.formFields.update((fields) =>
      fields.map((field) =>
        field.type === "auto-complete" && field.key === "user"
          ? { ...field, options: users }
          : field,
      ),
    );
  }

  protected onFormCancel() {
    this.done.emit();
  }

  protected onFormSubmit(formGroup: FormGroup) {
    const planItem = this.planItem();
    const groupControl = this.form.get("group") as FormControl<
      GeneratedType<"RestGroup">
    > | null;
    if (!planItem || !groupControl) return;

    this.doHumanTaskPlanItemMutation.mutate({
      planItemInstanceId: planItem.id,
      groep: groupControl.value,
      medewerker: this.form.get("user")?.value,
      fataledatum: toApiDate(this.form.get("taakFataledatum")?.value),
      taakdata: mapFormGroupToTaskData(formGroup, {
        ignoreKeys: ["group", "user"],
      }),
    });
  }
}
