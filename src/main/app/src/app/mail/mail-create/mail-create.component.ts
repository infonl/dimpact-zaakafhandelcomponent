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
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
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
import { UtilService } from "../../core/service/util.service";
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
import { injectAfzenders } from "../../zaken/inject-afzenders";
import { MailService } from "../mail.service";

@Component({
  selector: "zac-mail-create",
  templateUrl: "./mail-create.component.html",
  styleUrls: ["./mail-create.component.less"],
  standalone: true,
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
})
export class MailCreateComponent implements OnInit {
  private readonly informatieObjectenService = inject(
    InformatieObjectenService,
  );
  private readonly mailService = inject(MailService);
  private readonly mailtemplateService = inject(MailtemplateService);
  private readonly utilService = inject(UtilService);
  private readonly formBuilder = inject(FormBuilder);

  protected readonly zaak = input.required<GeneratedType<"RestZaak">>();
  protected readonly sideNav = input.required<MatDrawer>();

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
    mailtemplate:
      this.formBuilder.control<GeneratedType<"RestMailtemplate"> | null>(null),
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

  private readonly mailtemplatesQuery = injectQuery(() => ({
    ...this.mailtemplateService.listMailtemplatesOfZaak(this.zaak().uuid),
    enabled: this.zaak().isProcesGestuurd === true,
  }));
  protected readonly mailtemplates = computed(
    () => this.mailtemplatesQuery.data() ?? [],
  );
  protected readonly compareMailtemplate = (
    a?: GeneratedType<"RestMailtemplate"> | null,
    b?: GeneratedType<"RestMailtemplate"> | null,
  ) => a?.id === b?.id;

  private readonly queryClient = inject(QueryClient);

  constructor() {
    this.form.controls.mailtemplate.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((mailtemplate) => {
        if (mailtemplate) this.applyMailtemplate(mailtemplate);
      });
  }

  ngOnInit() {
    this.queryClient
      .query(
        this.mailtemplateService.findMailtemplate(
          "ZAAK_ALGEMEEN",
          this.zaak().uuid,
        ),
      )
      .then((mailtemplate) => {
        this.applyMailtemplate(mailtemplate);
        this.form.controls.mailtemplate.setValue(mailtemplate, {
          emitEvent: false,
        });
      })
      .catch(() => undefined);
  }

  private applyMailtemplate({
    onderwerp,
    body,
    variabelen,
  }: GeneratedType<"RestMailtemplate">) {
    this.form.patchValue({ onderwerp, body });
    this.variabelen.set(variabelen ?? []);
  }

  onFormSubmit() {
    const { mailtemplate: _mailtemplate, ...value } = this.form.value;

    this.sendMailMutation.mutate({
      ...value,
      verzender: value.verzender!.mail!,
      replyTo: value.verzender?.replyTo,
      vertrouwelijkheidaanduiding: value.vertrouwelijkheidaanduiding!.value,
      ontvanger: value.ontvanger!,
      onderwerp: value.onderwerp!,
      body: value.body!,
      bijlagen: value.bijlagen?.map(({ uuid }) => uuid).join(";"),
      shouldCreateDocumentFromMail: true,
    });
  }

  protected setOntvanger() {
    this.form.controls.ontvanger.setValue(this.contactEmailAddress() ?? null);
  }
}
