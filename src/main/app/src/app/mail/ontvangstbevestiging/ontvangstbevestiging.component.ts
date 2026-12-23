/*
 * SPDX-FileCopyrightText: 2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  computed,
  inject,
  input,
  OnInit,
  output,
  signal,
} from "@angular/core";
import { FormBuilder, ReactiveFormsModule, Validators } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatDividerModule } from "@angular/material/divider";
import { MatExpansionPanelActionRow } from "@angular/material/expansion";
import { MatIconModule } from "@angular/material/icon";
import { MatDrawer } from "@angular/material/sidenav";
import { MatToolbarModule } from "@angular/material/toolbar";
import { TranslatePipe } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import { InformatieObjectenService } from "../../informatie-objecten/informatie-objecten.service";
import { injectContactEmail } from "../../klanten/inject-contact-email";
import { MailtemplateService } from "../../mailtemplate/mailtemplate.service";
import { ZacDocuments } from "../../shared/form/documents/documents";
import { ZacFormActions } from "../../shared/form/form-actions/form-actions.component";
import { ZacHtmlEditor } from "../../shared/form/html-editor/html-editor";
import { ZacInput } from "../../shared/form/input/input";
import { ZacSelect } from "../../shared/form/select/select";
import { GeneratedType } from "../../shared/utils/generated-types";
import { required } from "../../shared/utils/required";
import { injectAfzenders } from "../../zaken/inject-afzenders";
import { MailService } from "../mail.service";

@Component({
  selector: "zac-ontvangstbevestiging",
  imports: [
    ReactiveFormsModule,
    MatToolbarModule,
    MatIconModule,
    MatButtonModule,
    MatDividerModule,
    MatExpansionPanelActionRow,
    TranslatePipe,
    ZacSelect,
    ZacFormActions,
    ZacInput,
    ZacDocuments,
    ZacHtmlEditor,
  ],
  standalone: true,
  templateUrl: "./ontvangstbevestiging.component.html",
})
export class OntvangstbevestigingComponent implements OnInit {
  private readonly queryClient = inject(QueryClient);
  private readonly informatieObjectenService = inject(
    InformatieObjectenService,
  );
  private readonly mailService = inject(MailService);
  private readonly mailtemplateService = inject(MailtemplateService);
  private readonly formBuilder = inject(FormBuilder);

  readonly sideNav = input.required<MatDrawer>();
  readonly zaak = input.required<GeneratedType<"RestZaak">>();

  protected readonly ontvangstBevestigd = output<boolean>();

  private readonly afzendersQuery = injectAfzenders(
    () => this.zaak().uuid,
    () => this.form.controls.verzender,
  );

  protected readonly afzenders = computed(
    () => this.afzendersQuery.data() ?? [],
  );
  protected readonly variables = signal<
    GeneratedType<"MailTemplateVariables">[]
  >([]);
  protected readonly contactEmailAddress = injectContactEmail(this.zaak);
  private readonly documentsQuery = injectQuery(() =>
    this.informatieObjectenService.listEnkelvoudigInformatieobjecten({
      zaakUUID: this.zaak().uuid,
    }),
  );
  protected readonly documents = computed(
    () => this.documentsQuery.data() ?? [],
  );

  protected readonly sendAcknowledgeReceiptMutation = injectMutation(() => ({
    ...this.mailService.sendAcknowledgeReceipt(this.zaak().uuid),
    onSuccess: () => this.ontvangstBevestigd.emit(true),
  }));

  protected readonly form = this.formBuilder.group({
    verzender:
      this.formBuilder.control<GeneratedType<"RestZaakAfzender"> | null>(null, [
        Validators.required,
      ]),
    ontvanger: this.formBuilder.control<string | null>(null, [
      Validators.required,
      Validators.maxLength(200),
      Validators.email,
    ]),
    onderwerp: this.formBuilder.control<string | null>(null, [
      Validators.required,
      Validators.maxLength(100),
    ]),
    body: this.formBuilder.control<string | null>(null, [Validators.required]),
    bijlagen: this.formBuilder.control<
      GeneratedType<"RestEnkelvoudigInformatieobject">[]
    >([]),
  });

  ngOnInit() {
    this.queryClient
      .query(
        this.mailtemplateService.findMailtemplate(
          "TAAK_ONTVANGSTBEVESTIGING",
          this.zaak().uuid,
        ),
      )
      .then((mailtemplate) => {
        if (!mailtemplate) return;
        this.form.controls.onderwerp.setValue(mailtemplate.onderwerp);
        this.form.controls.body.setValue(mailtemplate.body);
        this.variables.set(mailtemplate.variabelen ?? []);
      })
      .catch(() => undefined);
  }

  protected setOntvanger() {
    this.form.controls.ontvanger.setValue(this.contactEmailAddress() ?? null);
  }

  protected submit() {
    const { value } = this.form;
    this.sendAcknowledgeReceiptMutation.mutate({
      ...value,
      verzender: required(value.verzender?.mail, "verzender"),
      replyTo: value.verzender?.replyTo,
      ontvanger: required(value.ontvanger, "ontvanger"),
      onderwerp: required(value.onderwerp, "onderwerp"),
      body: required(value.body, "body"),
      bijlagen: value.bijlagen?.map(({ uuid }) => uuid).join(";"),
      shouldCreateDocumentFromMail: true,
      vertrouwelijkheidaanduiding: "OPENBAAR",
    });
  }
}
