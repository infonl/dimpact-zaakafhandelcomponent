/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  effect,
  inject,
  input,
  signal,
  untracked,
} from "@angular/core";
import {
  FormBuilder,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
} from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatCardModule } from "@angular/material/card";
import { MatChipsModule } from "@angular/material/chips";
import { MatDividerModule } from "@angular/material/divider";
import { MatIconModule } from "@angular/material/icon";
import { MatSlideToggleModule } from "@angular/material/slide-toggle";
import { MatTreeModule } from "@angular/material/tree";
import { TranslatePipe } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
} from "@tanstack/angular-query-experimental";
import { InformatieObjectenService } from "src/app/informatie-objecten/informatie-objecten.service";
import { trackControl } from "src/app/shared/form/control-state";
import { GeneratedType } from "src/app/shared/utils/generated-types";
import {
  SmartDocumentsService,
  TemplateMapping,
} from "../../smart-documents.service";
import { SmartDocumentsFormItemComponent } from "./smart-documents-form-item/smart-documents-form-item.component";

type Template = GeneratedType<"RestMappedSmartDocumentsTemplate"> & {
  parentGroupId?: string;
};
type TemplateGroup = { id: string; name: string; templates: Template[] };

@Component({
  selector: "zac-smart-documents-form",
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatCardModule,
    MatChipsModule,
    MatDividerModule,
    MatIconModule,
    MatSlideToggleModule,
    MatTreeModule,
    TranslatePipe,
    SmartDocumentsFormItemComponent,
  ],
  standalone: true,
  templateUrl: "./smart-documents-form.component.html",
  styleUrl: "./smart-documents-form.component.less",
})
export class SmartDocumentsFormComponent {
  private readonly smartDocumentsService = inject(SmartDocumentsService);
  private readonly informatieObjectenService = inject(
    InformatieObjectenService,
  );
  private readonly formBuilder = inject(FormBuilder);

  readonly zaakTypeUuid = input.required<string>();
  readonly enabledGlobally = input.required<boolean>();
  readonly enabledForZaaktype = input(false);

  enabledForZaaktypeForm = new FormGroup({
    enabledForZaaktype: new FormControl<boolean>(false),
  });

  private readonly readEnabledForZaaktypeForm = trackControl(
    signal(this.enabledForZaaktypeForm),
  );
  protected readonly isEnabledForZaaktype = this.readEnabledForZaaktypeForm(
    (form) => form.value.enabledForZaaktype,
  );

  get enabledForZaaktypeValue(): boolean {
    return (
      this.enabledGlobally() &&
      Boolean(this.enabledForZaaktypeForm.value.enabledForZaaktype)
    );
  }

  formGroup = this.formBuilder.group({});

  currentTemplateMappings: GeneratedType<"RestMappedSmartDocumentsTemplateGroup">[] =
    [];
  readonly informationObjectTypes = signal<
    GeneratedType<"RestInformatieobjecttype">[]
  >([]);

  newTemplateMappings: GeneratedType<"RestMappedSmartDocumentsTemplateGroup">[] =
    [];

  constructor() {
    effect(() => this.prepareDatasource());
    effect(() => {
      const enabledForZaaktype = this.enabledForZaaktype();
      untracked(() =>
        this.enabledForZaaktypeForm.controls.enabledForZaaktype.setValue(
          enabledForZaaktype,
        ),
      );
    });
  }

  private prepareDatasource() {
    const allSmartDocumentTemplateGroups: GeneratedType<"RestMappedSmartDocumentsTemplateGroup">[] =
      this.smartDocumentsService.addParentIdsToTemplates(
        this.convertApiData(this.allSmartDocumentTemplateGroupsQuery.data()),
      );

    this.currentTemplateMappings =
      this.smartDocumentsService.addParentIdsToTemplates(
        this.convertApiData(this.currentTemplateMappingsQuery.data()),
      );

    const informationObjectTypesQueryData =
      this.informationObjectTypesQuery.data();
    if (informationObjectTypesQueryData) {
      this.informationObjectTypes.set(informationObjectTypesQueryData);
    }

    this.newTemplateMappings = this.smartDocumentsService.addTemplateMappings(
      allSmartDocumentTemplateGroups,
      this.smartDocumentsService.getTemplateMappings(
        this.currentTemplateMappings,
      ),
    );

    this.templateGroups.set(
      this.smartDocumentsService.flattenGroups(this.newTemplateMappings),
    );
  }

  private readonly allSmartDocumentTemplateGroupsQuery = injectQuery(() =>
    this.smartDocumentsService.getAllSmartDocumentsTemplateGroups(),
  );

  private readonly currentTemplateMappingsQuery = injectQuery(() =>
    this.smartDocumentsService.getTemplatesMappingQuery(this.zaakTypeUuid()),
  );

  private readonly informationObjectTypesQuery = injectQuery(() =>
    this.informatieObjectenService.listInformatieobjecttypes(
      this.zaakTypeUuid(),
    ),
  );

  protected readonly templateGroups = signal<TemplateGroup[]>([]);

  protected readonly childrenOf = (node: TemplateGroup | Template) =>
    "templates" in node ? node.templates : [];

  protected readonly isGroup = (_: number, node: TemplateGroup | Template) =>
    "templates" in node;

  private convertApiData(
    data?: GeneratedType<
      | "RestSmartDocumentsTemplateGroup"
      | "RestMappedSmartDocumentsTemplateGroup"
    >[],
  ): GeneratedType<"RestMappedSmartDocumentsTemplateGroup">[] {
    if (!data) return [];
    return data.map((group) => ({
      ...group,
      templates:
        group.templates?.map((template) => ({
          ...template,
          informatieObjectTypeUUID:
            "informatieObjectTypeUUID" in template
              ? template.informatieObjectTypeUUID
              : "",
        })) ?? undefined,
      groups: group.groups ? this.convertApiData(group.groups) : undefined,
    }));
  }

  protected hasSelected({ templates }: TemplateGroup) {
    return templates.some((template) => template.informatieObjectTypeUUID);
  }

  handleMatTreeNodeChange({
    id,
    parentGroupId,
    informatieObjectTypeUUID,
  }: TemplateMapping) {
    const changedNodes = this.templateGroups()
      .flatMap(({ templates }) => templates)
      .filter(
        (template) =>
          template.id === id && template.parentGroupId === parentGroupId,
      );

    for (const templateNode of changedNodes) {
      templateNode.informatieObjectTypeUUID = informatieObjectTypeUUID || "";
    }

    if (!changedNodes.length) {
      throw new Error(
        `Node not found: ${JSON.stringify({ id, parentGroupId })}`,
      );
    }
  }

  private readonly storeTemplatesMappingMutation = injectMutation(() =>
    this.smartDocumentsService.storeTemplatesMapping(this.zaakTypeUuid()),
  );

  public saveSmartDocumentsMapping() {
    this.storeTemplatesMappingMutation.mutate(
      this.smartDocumentsService.getOnlyMappedTemplates(
        this.newTemplateMappings,
      ),
    );
  }
}
