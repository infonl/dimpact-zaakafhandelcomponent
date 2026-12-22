/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { DestroyRef } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { sleep, testQueryClient } from "../../../../../setupJest";
import { createQueryOptions, fromPartial } from "../../../../test-helpers";
import { InformatieObjectenService } from "../../../informatie-objecten/informatie-objecten.service";
import { FormField } from "../../../shared/form/composed-form/form-field.types";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { ZakenService } from "../../../zaken/zaken.service";
import { ExternAdviesMailTaskForm } from "./extern-advies-mail-task-form";

function afzendersQuery(afzenders: GeneratedType<"RestZaakAfzender">[]) {
  return {
    ...createQueryOptions(afzenders),
    queryKey: ["fakeAfzenders"],
  } as never;
}

describe(ExternAdviesMailTaskForm.name, () => {
  let formulier: ExternAdviesMailTaskForm;
  let zakenService: ZakenService;
  let httpTestingController: HttpTestingController;
  let informatieObjectenService: InformatieObjectenService;

  const mockZaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "zaak-uuid",
  });

  const mockAfzender = fromPartial<GeneratedType<"RestZaakAfzender">>({
    mail: "afzender@example.com",
    replyTo: "reply@example.com",
    suffix: "Afdeling X",
  });

  const mockDefaultAfzender = fromPartial<GeneratedType<"RestZaakAfzender">>({
    mail: "default@example.com",
    replyTo: "default-reply@example.com",
    suffix: "Default afdeling",
    isDefaultMail: true,
  });

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService()],
    });
    httpTestingController = TestBed.inject(HttpTestingController);

    zakenService = TestBed.inject(ZakenService);
    informatieObjectenService = TestBed.inject(InformatieObjectenService);

    jest
      .spyOn(zakenService, "listAfzendersVoorZaak")
      .mockReturnValue(afzendersQuery([]));
    jest
      .spyOn(informatieObjectenService, "listEnkelvoudigInformatieobjecten")
      .mockReturnValue(createQueryOptions([]) as never);

    formulier = TestBed.inject(ExternAdviesMailTaskForm);
  });

  async function requestForm(
    zaak: GeneratedType<"RestZaak">,
    mailtemplate: GeneratedType<"RestMailtemplate"> | null = fromPartial<
      GeneratedType<"RestMailtemplate">
    >({ body: "mail-template-body", variabelen: [] }),
  ) {
    const fields = formulier.requestForm(zaak);
    await sleep();
    httpTestingController
      .match(`/rest/mailtemplates/TAAK_ADVIES_EXTERN/${zaak.uuid}`)
      .forEach((request) => request.flush(mailtemplate));
    return fields;
  }

  it("opens with an empty body when there is no mail template", async () => {
    const fields = await requestForm(mockZaak, null);

    expect(fields.find(({ key }) => key === "body")?.control?.value).toBe("");
  });

  it("ties none of its subscriptions to the application, so they end with the form", async () => {
    const onApplicationDestroy = jest.spyOn(
      TestBed.inject(DestroyRef),
      "onDestroy",
    );

    await requestForm(mockZaak);

    expect(onApplicationDestroy).not.toHaveBeenCalled();
  });

  describe("requestForm (_initStartForm)", () => {
    let fields: FormField[];

    beforeEach(async () => {
      fields = await requestForm(mockZaak);
    });

    describe("service calls", () => {
      it("should call listAfzendersVoorZaak with the zaak uuid", () => {
        expect(zakenService.listAfzendersVoorZaak).toHaveBeenCalledWith(
          "zaak-uuid",
        );
      });

      it("should reuse the mailtemplate it already fetched for the zaak", async () => {
        await formulier.requestForm(mockZaak);

        httpTestingController.expectNone(
          "/rest/mailtemplates/TAAK_ADVIES_EXTERN/zaak-uuid",
        );
      });

      it("should call listEnkelvoudigInformatieobjecten with the zaak uuid for bijlagen", () => {
        expect(
          informatieObjectenService.listEnkelvoudigInformatieobjecten,
        ).toHaveBeenCalledWith({ zaakUUID: "zaak-uuid" });
      });
    });

    describe("adviseur field", () => {
      it("should exist in the form", () => {
        expect(fields.find((f) => f.key === "adviseur")).toBeDefined();
      });

      it("should be required", () => {
        const control = fields.find((f) => f.key === "adviseur")?.control;
        control?.setValue("");
        control?.markAsTouched();
        expect(control?.errors?.required).toBeDefined();
      });

      it("should enforce maxlength of 1000", () => {
        const control = fields.find((f) => f.key === "adviseur")?.control;
        control?.setValue("a".repeat(1001));
        expect(control?.errors?.maxlength).toBeDefined();
      });
    });

    describe("verzender field", () => {
      it("should exist in the form", () => {
        expect(fields.find((f) => f.key === "verzender")).toBeDefined();
      });

      it("should be required", () => {
        const control = fields.find((f) => f.key === "verzender")?.control;
        control?.setValue(null);
        control?.markAsTouched();
        expect(control?.errors?.required).toBeDefined();
      });

      it("should pre-fill with the default afzender mail string", async () => {
        jest
          .spyOn(zakenService, "listAfzendersVoorZaak")
          .mockReturnValue(afzendersQuery([mockAfzender, mockDefaultAfzender]));
        fields = await requestForm(mockZaak);
        const control = fields.find((f) => f.key === "verzender")?.control;
        expect((control?.value as { mail?: string } | null)?.mail).toBe(
          mockDefaultAfzender.mail,
        );
      });

      it("should remain null when no default afzender exists", () => {
        const control = fields.find((f) => f.key === "verzender")?.control;
        expect(control?.value).toBeNull();
      });

      it("should have options from listAfzendersVoorZaak", async () => {
        jest
          .spyOn(zakenService, "listAfzendersVoorZaak")
          .mockReturnValue(afzendersQuery([mockAfzender, mockDefaultAfzender]));
        fields = await requestForm(mockZaak);
        const field = fields.find((f) => f.key === "verzender");
        expect(
          "options" in field! ? (field.options as unknown[]).length : 0,
        ).toBe(2);
      });

      it("offers the suffix of a cached afzender as a translation key, so that the task form shows the same label as a component", async () => {
        jest.mocked(zakenService.listAfzendersVoorZaak).mockRestore();
        testQueryClient.setQueryData(
          ["/rest/zaken/zaak/{uuid}/afzender", { path: { uuid: "zaak-uuid" } }],
          [
            fromPartial<GeneratedType<"RestZaakAfzender">>({
              mail: "afzender@example.com",
              suffix: "gegevens.mail.afzender.MEDEWERKER",
            }),
          ],
        );

        fields = await requestForm(mockZaak);

        const field = fields.find((f) => f.key === "verzender");
        expect("options" in field! && field.options).toEqual([
          expect.objectContaining({
            suffix: "gegevens.mail.afzender.medewerker",
          }),
        ]);
      });
    });

    describe("replyTo field", () => {
      it("should exist in the form", () => {
        expect(fields.find((f) => f.key === "replyTo")).toBeDefined();
      });

      it("should not be required", () => {
        const control = fields.find((f) => f.key === "replyTo")?.control;
        control?.markAsTouched();
        expect(control?.errors?.required).toBeUndefined();
      });
    });

    describe("emailadres field", () => {
      it("should exist in the form", () => {
        expect(fields.find((f) => f.key === "emailadres")).toBeDefined();
      });

      it("should be required", () => {
        const control = fields.find((f) => f.key === "emailadres")?.control;
        control?.setValue("");
        control?.markAsTouched();
        expect(control?.errors?.required).toBeDefined();
      });

      it("should reject an invalid email address", () => {
        const control = fields.find((f) => f.key === "emailadres")?.control;
        control?.setValue("not-an-email");
        expect(control?.errors?.email).toBeDefined();
      });

      it("should accept a valid email address", () => {
        const control = fields.find((f) => f.key === "emailadres")?.control;
        control?.setValue("valid@example.com");
        expect(control?.errors).toBeNull();
      });

      it("should pre-fill with zaakSpecificContactDetails emailAddress when present", async () => {
        const zaakWithContactEmail = fromPartial<GeneratedType<"RestZaak">>({
          uuid: "zaak-uuid",
          zaakSpecificContactDetails: { emailAddress: "contact@example.com" },
        });
        const formFields = await requestForm(zaakWithContactEmail);
        expect(
          formFields.find((f) => f.key === "emailadres")?.control?.value,
        ).toBe("contact@example.com");
      });

      it("should load emailadres from initiator contact details when no zaakSpecificContactDetails emailAddress", async () => {
        const zaakWithInitiator = fromPartial<GeneratedType<"RestZaak">>({
          uuid: "zaak-uuid",
          initiatorIdentificatie: { temporaryPersonId: "person-123" },
        });
        const formFields = await requestForm(zaakWithInitiator);
        await sleep();
        httpTestingController
          .expectOne("/rest/klanten/contactdetails/person/person-123")
          .flush(
            fromPartial<GeneratedType<"RestContactDetails">>({
              emailadres: "initiator@example.com",
            }),
          );
        await sleep();
        TestBed.tick();
        await sleep();
        TestBed.tick();
        expect(
          formFields.find((f) => f.key === "emailadres")?.control?.value,
        ).toBe("initiator@example.com");
      });

      it("should leave emailadres null when neither contact details nor initiator temporaryPersonId is set", async () => {
        const zaakWithoutEmail = fromPartial<GeneratedType<"RestZaak">>({
          uuid: "zaak-uuid",
        });
        const formFields = await requestForm(zaakWithoutEmail);
        expect(
          formFields.find((f) => f.key === "emailadres")?.control?.value,
        ).toBeNull();
      });
    });

    describe("body field", () => {
      it("should be an html-editor field", () => {
        expect(fields.find((f) => f.key === "body")?.type).toBe("html-editor");
      });

      it("should be required", () => {
        const control = fields.find((f) => f.key === "body")?.control;
        control?.setValue("");
        control?.markAsTouched();
        expect(control?.errors?.required).toBeDefined();
      });

      it("should wire the mailtemplate body to the body field", () => {
        expect(fields.find((f) => f.key === "body")?.control?.value).toBe(
          "mail-template-body",
        );
      });
    });

    describe("bijlagen field", () => {
      it("should be a documents field", () => {
        expect(fields.find((f) => f.key === "bijlagen")?.type).toBe(
          "documents",
        );
      });
    });

    describe("verzender → replyTo subscription", () => {
      it("should update replyTo when verzender changes to a known afzender", async () => {
        jest
          .spyOn(zakenService, "listAfzendersVoorZaak")
          .mockReturnValue(afzendersQuery([mockAfzender, mockDefaultAfzender]));
        fields = await requestForm(mockZaak);

        const verzenderControl = fields.find(
          (f) => f.key === "verzender",
        )?.control;
        const replyToControl = fields.find((f) => f.key === "replyTo")?.control;

        verzenderControl?.setValue(
          fromPartial<GeneratedType<"RestZaakAfzender">>({
            mail: "afzender@example.com",
            replyTo: "reply@example.com",
          }),
        );

        expect(replyToControl?.value).toBe("reply@example.com");
      });

      it("should set replyTo to null when verzender is cleared", async () => {
        fields = await requestForm(mockZaak);
        fields.find((f) => f.key === "verzender")?.control?.setValue(null);
        expect(
          fields.find((f) => f.key === "replyTo")?.control?.value,
        ).toBeNull();
      });
    });
  });

  describe("handleForm (_initBehandelForm)", () => {
    describe("field types and readonly state (editable mode)", () => {
      let fields: FormField[];

      beforeEach(async () => {
        fields = await formulier.handleForm(
          fromPartial<GeneratedType<"RestTask">>({
            taakdata: {},
            status: "OPEN" as GeneratedType<"TaakStatus">,
            rechten: fromPartial({ canWijzigen: true }),
          }),
        );
      });

      it("should render adviseur as plain-text", () => {
        expect(fields.find((f) => f.key === "adviseur")?.type).toBe(
          "plain-text",
        );
      });

      it("should render verzender as plain-text", () => {
        expect(fields.find((f) => f.key === "verzender")?.type).toBe(
          "plain-text",
        );
      });

      it("should render emailadres as plain-text", () => {
        expect(fields.find((f) => f.key === "emailadres")?.type).toBe(
          "plain-text",
        );
      });

      it("should render body as plain-text", () => {
        expect(fields.find((f) => f.key === "body")?.type).toBe("plain-text");
      });

      it("should render externAdvies as a textarea (not readonly)", () => {
        const field = fields.find((f) => f.key === "externAdvies");
        expect(field?.type).toBe("textarea");
        expect(field?.readonly).toBe(false);
      });

      it("should require externAdvies", () => {
        const control = fields.find((f) => f.key === "externAdvies")?.control;
        control?.setValue("");
        control?.markAsTouched();
        expect(control?.errors?.required).toBeDefined();
      });

      it("should enforce maxlength of 1000 on externAdvies", () => {
        const control = fields.find((f) => f.key === "externAdvies")?.control;
        control?.setValue("a".repeat(1001));
        expect(control?.errors?.maxlength).toBeDefined();
      });
    });

    describe("externAdvies pre-fill from taakdata", () => {
      it("should pre-fill externAdvies when taakdata contains a previously saved value", async () => {
        const fields = await formulier.handleForm(
          fromPartial<GeneratedType<"RestTask">>({
            taakdata: { externAdvies: "eerder opgeslagen advies" },
            status: "OPEN" as GeneratedType<"TaakStatus">,
            rechten: fromPartial({ canWijzigen: true }),
          }),
        );
        expect(
          fields.find((f) => f.key === "externAdvies")?.control?.value,
        ).toBe("eerder opgeslagen advies");
      });

      it("should initialize externAdvies as null when taakdata is empty", async () => {
        const fields = await formulier.handleForm(
          fromPartial<GeneratedType<"RestTask">>({
            taakdata: {},
            status: "OPEN" as GeneratedType<"TaakStatus">,
            rechten: fromPartial({ canWijzigen: true }),
          }),
        );
        expect(
          fields.find((f) => f.key === "externAdvies")?.control?.value,
        ).toBeNull();
      });
    });

    describe("readonly mode", () => {
      it("should render externAdvies as readonly when task is AFGEROND", async () => {
        const fields = await formulier.handleForm(
          fromPartial<GeneratedType<"RestTask">>({
            taakdata: {},
            status: "AFGEROND",
            rechten: fromPartial({ canWijzigen: true }),
          }),
        );
        expect(fields.find((f) => f.key === "externAdvies")?.readonly).toBe(
          true,
        );
      });
    });
  });
});
