/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  effect,
  inject,
  input,
  OnDestroy,
  OnInit,
  output,
  signal,
} from "@angular/core";
import { FormBuilder, ReactiveFormsModule, Validators } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatDialog } from "@angular/material/dialog";
import { MatDividerModule } from "@angular/material/divider";
import { MatExpansionModule } from "@angular/material/expansion";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatIconModule } from "@angular/material/icon";
import { MatDrawer } from "@angular/material/sidenav";
import { MatToolbarModule } from "@angular/material/toolbar";
import { TranslatePipe, TranslateService } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import {
  catchError,
  EMPTY,
  from,
  map,
  Observable,
  of,
  startWith,
  Subject,
  switchMap,
  takeUntil,
} from "rxjs";
import { SmartDocumentsService } from "src/app/admin/smart-documents.service";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "src/app/shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { now, PickedDate, toApiDate } from "../../date-time";
import { IdentityService } from "../../identity/identity.service";
import { ZacAutoComplete } from "../../shared/form/auto-complete/auto-complete";
import { ZacDate } from "../../shared/form/date/date";
import { ZacFormActions } from "../../shared/form/form-actions/form-actions.component";
import { ZacInput } from "../../shared/form/input/input";
import {
  NotificationDialogComponent,
  NotificationDialogData,
} from "../../shared/notification-dialog/notification-dialog.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { InformatieObjectenService } from "../informatie-objecten.service";

@Component({
  selector: "zac-informatie-object-create-attended",
  templateUrl: "./informatie-object-create-attended.component.html",
  styleUrls: ["./informatie-object-create-attended.component.less"],
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDividerModule,
    MatExpansionModule,
    MatFormFieldModule,
    MatIconModule,
    MatToolbarModule,
    TranslatePipe,
    ZacAutoComplete,
    ZacDate,
    ZacInput,
    ZacFormActions,
  ],
  providers: [VertrouwelijkaanduidingToTranslationKeyPipe],
})
export class InformatieObjectCreateAttendedComponent
  implements OnInit, OnDestroy
{
  private readonly smartDocumentsService = inject(SmartDocumentsService);
  private readonly informatieObjectenService = inject(
    InformatieObjectenService,
  );
  private readonly identityService = inject(IdentityService);
  private readonly vertrouwelijkaanduidingToTranslationKeyPipe = inject(
    VertrouwelijkaanduidingToTranslationKeyPipe,
  );
  private readonly translateService = inject(TranslateService);
  private readonly dialog = inject(MatDialog);
  private readonly formBuilder = inject(FormBuilder);
  private readonly queryClient = inject(QueryClient);

  readonly zaak = input.required<GeneratedType<"RestZaak">>();
  readonly taak = input<GeneratedType<"RestTask">>();
  readonly sideNav = input.required<MatDrawer>();
  readonly smartDocumentsGroupId = input<string>();
  readonly smartDocumentsTemplateId = input<string>();
  readonly document =
    output<GeneratedType<"RestDocumentCreationAttendedData">>();

  private readonly destroy$ = new Subject<void>();

  protected readonly form = this.formBuilder.group({
    templateGroup:
      this.formBuilder.control<GeneratedType<"RestMappedSmartDocumentsTemplateGroup"> | null>(
        null,
        [Validators.required],
      ),
    template:
      this.formBuilder.control<GeneratedType<"RestMappedSmartDocumentsTemplate"> | null>(
        null,
        [Validators.required],
      ),
    title: this.formBuilder.control<string | null>(null, [
      Validators.required,
      Validators.maxLength(100),
    ]),
    description: this.formBuilder.control<string | null>(null, [
      Validators.maxLength(100),
    ]),
    informationObjectType: this.formBuilder.control<string | null>(null),
    confidentiality: this.formBuilder.control<string | null>(null),
    creationDate: this.formBuilder.control<PickedDate | null>(now(), [
      Validators.required,
    ]),
    author: this.formBuilder.control<string | null>(null, [
      Validators.required,
      Validators.pattern("\\S.*"),
      Validators.maxLength(50),
    ]),
    taskId: this.formBuilder.control<string | null>(null),
  });

  protected readonly templateGroups = signal<
    Observable<GeneratedType<"RestMappedSmartDocumentsTemplateGroup">[]>
  >(of([]));
  protected readonly templates = signal<
    GeneratedType<"RestMappedSmartDocumentsTemplate">[]
  >([]);

  private readonly loggedInUserQuery = injectQuery(() =>
    this.identityService.readLoggedInUser(),
  );

  protected readonly createDocumentMutation = injectMutation(() =>
    this.informatieObjectenService.createDocumentAttendedMutation(),
  );

  constructor() {
    effect(() => {
      this.form.controls.author.setValue(
        this.loggedInUserQuery.data()?.naam ?? null,
      );
    });
  }

  async ngOnInit() {
    void this.queryClient
      .query(this.informatieobjecttypesQuery())
      .catch(() => undefined);

    this.form.controls.template.disable();
    this.form.controls.informationObjectType.disable();
    this.form.controls.confidentiality.disable();

    const templateGroupsFetcher: Observable<
      GeneratedType<"RestMappedSmartDocumentsTemplateGroup">[]
    > = from(
      this.queryClient.query(
        this.smartDocumentsService.getTemplatesMappingQuery(
          this.zaak().zaaktype.uuid,
        ),
      ),
    ).pipe(startWith([]));
    this.templateGroups.set(templateGroupsFetcher);

    this.form.controls.templateGroup.valueChanges
      .pipe(takeUntil(this.destroy$))
      .subscribe((value) => {
        this.templates.set(value?.templates ?? []);

        if (this.smartDocumentsTemplateId() !== undefined) {
          const smartDocumentsTemplate = this.templates().find(
            ({ id }) => id === this.smartDocumentsTemplateId(),
          );
          if (smartDocumentsTemplate) {
            this.form.controls.template.setValue(smartDocumentsTemplate);
            this.form.controls.template.disable();
            return;
          }
        }

        if (!value?.templates) {
          this.form.controls.template.setValue(null);
          this.form.controls.template.disable();
          return;
        }

        this.form.controls.template.enable();

        if (value.templates.length !== 1) return;

        this.form.controls.template.setValue(value.templates.at(0) ?? null);
        this.form.controls.template.disable();
      });

    this.form.controls.template.valueChanges
      .pipe(
        takeUntil(this.destroy$),
        switchMap((value) => {
          if (!value?.informatieObjectTypeUUID) {
            this.form.controls.informationObjectType.setValue(null);
            this.form.controls.confidentiality.setValue(null);
            return EMPTY;
          }
          return from(
            this.queryClient.query({
              ...this.informatieobjecttypesQuery(),
              staleTime: "static",
            }),
          ).pipe(
            map((types) => ({ value, types })),
            catchError(() => EMPTY),
          );
        }),
      )
      .subscribe(({ value, types }) => {
        const infoObjectType = types.find(
          (type) => type.uuid === value.informatieObjectTypeUUID,
        );

        if (!infoObjectType) return;

        this.form.controls.informationObjectType.setValue(
          infoObjectType.omschrijving ?? null,
        );
        this.form.controls.confidentiality.setValue(
          this.translateService.instant(
            this.vertrouwelijkaanduidingToTranslationKeyPipe.transform(
              infoObjectType.vertrouwelijkheidaanduiding,
            ),
          ),
        );
      });

    templateGroupsFetcher
      .pipe(takeUntil(this.destroy$))
      .subscribe((templateGroups) => {
        if (this.smartDocumentsGroupId() !== undefined) {
          const smartDocumentsTemplateGroup = templateGroups.find(
            ({ id }) => id === this.smartDocumentsGroupId(),
          );
          if (smartDocumentsTemplateGroup) {
            this.form.controls.templateGroup.setValue(
              smartDocumentsTemplateGroup,
            );
            this.form.controls.templateGroup.disable();
            return;
          }
        }
      });
  }

  private informatieobjecttypesQuery() {
    return this.informatieObjectenService.listInformatieobjecttypes(
      this.zaak().zaaktype.uuid,
    );
  }

  protected onFormSubmit(formData?: typeof this.form) {
    const values = formData?.getRawValue();

    if (!formData?.valid || !values) {
      void this.sideNav().close();
      return;
    }

    const data: GeneratedType<"RestDocumentCreationAttendedData"> = {
      author: values.author!,
      smartDocumentsTemplateGroupId: values.templateGroup!.id,
      smartDocumentsTemplateId: values.template!.id,
      title: values.title!,
      creationDate: toApiDate(values.creationDate)!,
      description: values.description,
      zaakUuid: this.zaak().uuid,
      taskId: this.taak()?.id,
    };

    this.createDocumentMutation.mutate(data, {
      onSuccess: ({ redirectURL, message }) => {
        if (!redirectURL) {
          this.dialog.open(NotificationDialogComponent, {
            data: new NotificationDialogData(message!),
          });
          return;
        }

        this.document.emit(data);
        window.open(redirectURL);
      },
    });
  }

  ngOnDestroy() {
    this.destroy$.next();
    this.destroy$.complete();
  }
}
