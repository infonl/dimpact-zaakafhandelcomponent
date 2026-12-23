/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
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
import { MatFormFieldModule } from "@angular/material/form-field";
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
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "../../shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { GeneratedType } from "../../shared/utils/generated-types";
import { required } from "../../shared/utils/required";
import { injectAfzenders } from "../../zaken/inject-afzenders";
import { MailService } from "../mail.service";

@Component({
  selector: "zac-mail-create",
  imports: [
    ReactiveFormsModule,
    MatToolbarModule,
    MatIconModule,
    MatButtonModule,
    MatDividerModule,
    MatExpansionPanelActionRow,
    MatFormFieldModule,
    TranslatePipe,
    ZacSelect,
    ZacFormActions,
    ZacInput,
    ZacDocuments,
    ZacHtmlEditor,
  ],
  standalone: true,
  templateUrl: "./mail-create.component.html",
  styleUrl: "./mail-create.component.less",
})
export class MailCreateComponent implements OnInit {
  private readonly informatieObjectenService = inject(
    InformatieObjectenService,
  );
  private readonly mailService = inject(MailService);
  private readonly mailtemplateService = inject(MailtemplateService);
  private readonly formBuilder = inject(FormBuilder);

  private readonly queryClient = inject(QueryClient);

  readonly zaak = input.required<GeneratedType<"RestZaak">>();
  readonly sideNav = input.required<MatDrawer>();

  protected readonly mailVerstuurd = output<boolean>();

  protected readonly sendMailMutation = injectMutation(() => ({
    ...this.mailService.sendMail(this.zaak().uuid),
    onSuccess: () => this.mailVerstuurd.emit(true),
    onError: () => this.mailVerstuurd.emit(false),
  }));

  protected confidentialityNotices =
    VertrouwelijkaanduidingToTranslationKeyPipe.selectList;

  protected form = this.formBuilder.group({
    verzender:
      this.formBuilder.control<GeneratedType<"RestZaakAfzender"> | null>(null, [
        Validators.required,
      ]),
    ontvanger: this.formBuilder.control("", [
      Validators.required,
      Validators.email,
      Validators.maxLength(200),
    ]),
    vertrouwelijkheidaanduiding: this.formBuilder.control<
      (typeof this.confidentialityNotices)[number] | null | undefined
    >(null, [Validators.required]),
    onderwerp: this.formBuilder.control("", [
      Validators.required,
      Validators.maxLength(100),
    ]),
    body: this.formBuilder.control("", [Validators.required]),
    bijlagen: this.formBuilder.control<
      GeneratedType<"RestEnkelvoudigInformatieobject">[]
    >([], []),
  });

  private readonly afzendersQuery = injectAfzenders(
    () => this.zaak().uuid,
    () => this.form.controls.verzender,
  );

  protected readonly verzenderOptions = computed(
    () => this.afzendersQuery.data() ?? [],
  );
  protected readonly contactEmailAddress = injectContactEmail(this.zaak);
  protected readonly variabelen = signal<string[]>([]);
  private readonly documentsQuery = injectQuery(() =>
    this.informatieObjectenService.listEnkelvoudigInformatieobjecten({
      zaakUUID: this.zaak().uuid,
    }),
  );
  protected readonly documents = computed(
    () => this.documentsQuery.data() ?? [],
  );

  ngOnInit() {
    this.queryClient
      .query(
        this.mailtemplateService.findMailtemplate(
          "ZAAK_ALGEMEEN",
          this.zaak().uuid,
        ),
      )
      .then((mailTemplate) => {
        if (!mailTemplate) return;
        this.form.patchValue({
          onderwerp: mailTemplate.onderwerp,
          body: mailTemplate.body,
        });
        this.variabelen.set(mailTemplate.variabelen ?? []);
      })
      .catch(() => undefined);
  }

  onFormSubmit() {
    const { value } = this.form;

    this.sendMailMutation.mutate({
      ...value,
      verzender: required(value.verzender?.mail, "verzender"),
      replyTo: value.verzender?.replyTo,
      vertrouwelijkheidaanduiding: required(
        value.vertrouwelijkheidaanduiding,
        "vertrouwelijkheidaanduiding",
      ).value,
      ontvanger: required(value.ontvanger, "ontvanger"),
      onderwerp: required(value.onderwerp, "onderwerp"),
      body: required(value.body, "body"),
      bijlagen: value.bijlagen?.map(({ uuid }) => uuid).join(";"),
      shouldCreateDocumentFromMail: true,
    });
  }

  protected setOntvanger() {
    this.form.controls.ontvanger.setValue(this.contactEmailAddress() ?? null);
  }
}
