/**
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 * @jest-environment <rootDir>/jest-environment-browser-time-zone.js
 * @browser-time-zone America/New_York
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { FormGroup } from "@angular/forms";
import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { sleep, testQueryClient } from "../../../../../setupJest";
import { createQueryOptions, fromPartial } from "../../../../test-helpers";
import {
  isPickedDate,
  toApiDate,
  toPickedDate,
  today,
} from "../../../date-time";
import { InformatieObjectenService } from "../../../informatie-objecten/informatie-objecten.service";
import { FormField } from "../../../shared/form/composed-form/form-field.types";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { mapFormGroupToTaskData } from "../taak.utils";
import { DocumentVerzendenPostTaskForm } from "./document-verzenden-post-task-form";

describe(DocumentVerzendenPostTaskForm.name, () => {
  let formulier: DocumentVerzendenPostTaskForm;
  let informatieObjectenService: InformatieObjectenService;
  let httpTestingController: HttpTestingController;
  let listEnkelvoudigSpy: jest.SpyInstance;
  let translateService: TranslateService;

  const mockZaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "zaak-uuid",
  });

  const mockDocument1 = fromPartial<
    GeneratedType<"RestEnkelvoudigInformatieobject">
  >({ uuid: "doc-uuid-1", titel: "Document 1" });

  const mockDocument2 = fromPartial<
    GeneratedType<"RestEnkelvoudigInformatieobject">
  >({ uuid: "doc-uuid-2", titel: "Document 2" });

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideQueryClient(testQueryClient),
      ],
    });

    informatieObjectenService = TestBed.inject(InformatieObjectenService);
    httpTestingController = TestBed.inject(HttpTestingController);
    listEnkelvoudigSpy = jest
      .spyOn(informatieObjectenService, "listEnkelvoudigInformatieobjecten")
      .mockReturnValue(createQueryOptions([]) as never);

    translateService = TestBed.inject(TranslateService);
    jest.spyOn(translateService, "instant").mockReturnValue("translated-intro");

    formulier = TestBed.inject(DocumentVerzendenPostTaskForm);
  });

  async function requestForm(
    documenten: GeneratedType<"RestEnkelvoudigInformatieobject">[] = [],
  ) {
    const fields = formulier.requestForm(mockZaak);
    await sleep();
    httpTestingController
      .expectOne(
        "/rest/informatieobjecten/informatieobjecten/zaak/zaak-uuid/teVerzenden",
      )
      .flush(documenten);
    return fields;
  }

  describe("requestForm (_initStartForm)", () => {
    describe("field structure", () => {
      let fields: FormField[];

      beforeEach(async () => {
        fields = await requestForm();
      });

      it("should expose exactly 2 fields in order", () => {
        expect(fields.map((field) => field.key)).toEqual([
          "documentenVerzendenPost",
          "toelichting",
        ]);
      });

      it("should render documentenVerzendenPost as documents", () => {
        expect(
          fields.find((field) => field.key === "documentenVerzendenPost")?.type,
        ).toBe("documents");
      });

      it("should open documents in a new tab", () => {
        const field = fields.find(
          (field) => field.key === "documentenVerzendenPost",
        );
        expect(
          field && "viewDocumentInNewTab" in field
            ? field.viewDocumentInNewTab
            : null,
        ).toBe(true);
      });

      it("should render toelichting as a textarea", () => {
        expect(fields.find((field) => field.key === "toelichting")?.type).toBe(
          "textarea",
        );
      });
    });

    describe("documentenVerzendenPost field", () => {
      it("offers the cached documenten to send when the form opens again, because the maps keep them current", async () => {
        await requestForm([mockDocument1, mockDocument2]);

        const fields = await formulier.requestForm(mockZaak);
        await sleep();

        httpTestingController.expectNone(
          "/rest/informatieobjecten/informatieobjecten/zaak/zaak-uuid/teVerzenden",
        );
        const field = fields.find(
          (field) => field.key === "documentenVerzendenPost",
        );
        expect("options" in field! ? field.options : []).toEqual([
          mockDocument1,
          mockDocument2,
        ]);
      });

      it("should expose the fetched documents as selectable options", async () => {
        const fields = await requestForm([mockDocument1, mockDocument2]);

        const field = fields.find(
          (field) => field.key === "documentenVerzendenPost",
        );
        expect("options" in field! ? field.options : []).toEqual([
          mockDocument1,
          mockDocument2,
        ]);
      });

      it("should initialize the control as an empty array", async () => {
        const fields = await requestForm();

        expect(
          fields.find((field) => field.key === "documentenVerzendenPost")
            ?.control?.value,
        ).toEqual([]);
      });

      it("should require at least one selected document", async () => {
        const fields = await requestForm();

        const control = fields.find(
          (field) => field.key === "documentenVerzendenPost",
        )?.control;
        control?.setValue([]);
        control?.markAsTouched();

        expect(control?.errors?.["required"]).toBeDefined();
      });

      it("should be valid when at least one document is selected", async () => {
        const fields = await requestForm();

        const control = fields.find(
          (field) => field.key === "documentenVerzendenPost",
        )?.control;
        control?.setValue([mockDocument1]);

        expect(control?.errors).toBeNull();
      });
    });

    describe("toelichting field", () => {
      it("should initialize toelichting as null", async () => {
        const fields = await requestForm();

        expect(
          fields.find((field) => field.key === "toelichting")?.control?.value,
        ).toBeNull();
      });

      it("should enforce maxLength of 1000 on toelichting", async () => {
        const fields = await requestForm();

        const control = fields.find(
          (field) => field.key === "toelichting",
        )?.control;
        control?.setValue("a".repeat(1001));

        expect(control?.errors?.["maxlength"]).toBeDefined();
      });

      it("should accept toelichting within 1000 characters", async () => {
        const fields = await requestForm();

        const control = fields.find(
          (field) => field.key === "toelichting",
        )?.control;
        control?.setValue("a".repeat(1000));

        expect(control?.errors).toBeNull();
      });

      it("should accept an empty toelichting (not required)", async () => {
        const fields = await requestForm();

        const control = fields.find(
          (field) => field.key === "toelichting",
        )?.control;
        control?.setValue("");

        expect(control?.errors?.["required"]).toBeUndefined();
      });
    });
  });

  describe("handleForm (_initBehandelForm)", () => {
    const baseTaak = fromPartial<GeneratedType<"RestTask">>({
      zaakUuid: "zaak-uuid",
      taakdata: {},
      status: "OPEN" as GeneratedType<"TaakStatus">,
      rechten: fromPartial({ canWijzigen: true }),
    });

    describe("field structure", () => {
      let fields: FormField[];

      beforeEach(async () => {
        fields = await formulier.handleForm(baseTaak);
      });

      it("should expose exactly 3 fields in order", () => {
        expect(fields.map((field) => field.key)).toEqual([
          "intro",
          "documentenVerzendenPost",
          "verzenddatum",
        ]);
      });

      it("should render intro as plain-text", () => {
        expect(fields.find((field) => field.key === "intro")?.type).toBe(
          "plain-text",
        );
      });

      it("should render documentenVerzendenPost as documents", () => {
        expect(
          fields.find((field) => field.key === "documentenVerzendenPost")?.type,
        ).toBe("documents");
      });

      it("should render verzenddatum as a date field", () => {
        expect(fields.find((field) => field.key === "verzenddatum")?.type).toBe(
          "date",
        );
      });
    });

    describe("intro field", () => {
      it("should translate msg.document.verzenden.post.behandelen", async () => {
        await formulier.handleForm(baseTaak);

        expect(translateService.instant).toHaveBeenCalledWith(
          "msg.document.verzenden.post.behandelen",
        );
      });

      it("should set intro control value to the translated string", async () => {
        const fields = await formulier.handleForm(baseTaak);

        expect(
          fields.find((field) => field.key === "intro")?.control?.value,
        ).toBe("translated-intro");
      });
    });

    describe("documentenVerzendenPost field", () => {
      it("should be readonly", async () => {
        const fields = await formulier.handleForm(baseTaak);

        expect(
          fields.find((field) => field.key === "documentenVerzendenPost")
            ?.readonly,
        ).toBe(true);
      });

      it("should fetch documents by UUID from taakdata documentenVerzendenPost", async () => {
        const taakWithDocs = fromPartial<GeneratedType<"RestTask">>({
          ...baseTaak,
          taakdata: { documentenVerzendenPost: "doc-uuid-1;doc-uuid-2" },
        });
        listEnkelvoudigSpy.mockReturnValue(
          createQueryOptions([mockDocument1, mockDocument2]) as never,
        );

        await formulier.handleForm(taakWithDocs);

        expect(
          informatieObjectenService.listEnkelvoudigInformatieobjecten,
        ).toHaveBeenCalledWith({
          zaakUUID: "zaak-uuid",
          informatieobjectUUIDs: ["doc-uuid-1", "doc-uuid-2"],
        });
      });

      it("should pre-fill options and the control with the fetched documents", async () => {
        const taakWithDocs = fromPartial<GeneratedType<"RestTask">>({
          ...baseTaak,
          taakdata: { documentenVerzendenPost: "doc-uuid-1;doc-uuid-2" },
        });
        listEnkelvoudigSpy.mockReturnValue(
          createQueryOptions([mockDocument1, mockDocument2]) as never,
        );

        const fields = await formulier.handleForm(taakWithDocs);

        const field = fields.find(
          (field) => field.key === "documentenVerzendenPost",
        );
        expect("options" in field! ? field.options : []).toEqual([
          mockDocument1,
          mockDocument2,
        ]);
        expect(field?.control?.value).toEqual([mockDocument1, mockDocument2]);
      });

      it("should not fetch when taakdata has no documentenVerzendenPost", async () => {
        await formulier.handleForm(baseTaak);

        expect(
          informatieObjectenService.listEnkelvoudigInformatieobjecten,
        ).not.toHaveBeenCalled();
      });

      it("should expose an empty list and control when taakdata has no documentenVerzendenPost", async () => {
        const fields = await formulier.handleForm(baseTaak);

        const field = fields.find(
          (field) => field.key === "documentenVerzendenPost",
        );
        expect("options" in field! ? field.options : null).toEqual([]);
        expect(field?.control?.value).toEqual([]);
      });

      it("should expose an empty list when taakdata itself is undefined", async () => {
        const fields = await formulier.handleForm(
          fromPartial<GeneratedType<"RestTask">>({
            ...baseTaak,
            taakdata: undefined,
          }),
        );

        const field = fields.find(
          (field) => field.key === "documentenVerzendenPost",
        );
        expect("options" in field! ? field.options : null).toEqual([]);
        expect(field?.control?.value).toEqual([]);
        expect(
          informatieObjectenService.listEnkelvoudigInformatieobjecten,
        ).not.toHaveBeenCalled();
      });
    });

    describe("verzenddatum field", () => {
      it("should require verzenddatum", async () => {
        const fields = await formulier.handleForm(baseTaak);

        const control = fields.find(
          (field) => field.key === "verzenddatum",
        )?.control;
        control?.setValue(null);
        control?.markAsTouched();

        expect(control?.errors?.["required"]).toBeDefined();
      });

      it("should default verzenddatum to today when taakdata is empty", async () => {
        const fields = await formulier.handleForm(baseTaak);

        const value = fields.find((field) => field.key === "verzenddatum")
          ?.control?.value;
        expect(isPickedDate(value) && toApiDate(value)).toBe(
          toApiDate(today()),
        );
      });

      it("should pre-fill verzenddatum from taakdata when present", async () => {
        const taakWithDate = fromPartial<GeneratedType<"RestTask">>({
          ...baseTaak,
          taakdata: { verzenddatum: "2026-03-15" },
        });

        const fields = await formulier.handleForm(taakWithDate);

        const value = fields.find((field) => field.key === "verzenddatum")
          ?.control?.value;
        expect(isPickedDate(value) && toApiDate(value)).toBe("2026-03-15");
      });

      it("sends back an unchanged verzenddatum saved with a time as its date in Europe/Amsterdam, whatever the time zone of the browser", async () => {
        const taakWithLegacyDate = fromPartial<GeneratedType<"RestTask">>({
          ...baseTaak,
          taakdata: { verzenddatum: "2026-01-29T23:00:00.000Z" },
        });

        const fields = await formulier.handleForm(taakWithLegacyDate);
        const verzenddatum = fields.find(
          (field) => field.key === "verzenddatum",
        )?.control;
        const formGroup = new FormGroup({ verzenddatum: verzenddatum! });

        expect(mapFormGroupToTaskData(formGroup, {})).toEqual({
          verzenddatum: "2026-01-30",
        });
      });

      it("puts the picked verzenddatum in the task data as a date without a time", async () => {
        const fields = await formulier.handleForm(baseTaak);
        const verzenddatum = fields.find(
          (field) => field.key === "verzenddatum",
        )?.control;
        verzenddatum?.setValue(toPickedDate("2026-03-15"));

        const formGroup = new FormGroup({ verzenddatum: verzenddatum! });

        expect(mapFormGroupToTaskData(formGroup, {})).toEqual({
          verzenddatum: "2026-03-15",
        });
      });
    });

    describe("readonly mode", () => {
      it("should mark verzenddatum readonly when task is AFGEROND", async () => {
        const fields = await formulier.handleForm(
          fromPartial<GeneratedType<"RestTask">>({
            ...baseTaak,
            status: "AFGEROND" as GeneratedType<"TaakStatus">,
          }),
        );

        expect(
          fields.find((field) => field.key === "verzenddatum")?.readonly,
        ).toBe(true);
      });

      it("should mark verzenddatum readonly when user cannot wijzigen", async () => {
        const fields = await formulier.handleForm(
          fromPartial<GeneratedType<"RestTask">>({
            ...baseTaak,
            rechten: fromPartial({ canWijzigen: false }),
          }),
        );

        expect(
          fields.find((field) => field.key === "verzenddatum")?.readonly,
        ).toBe(true);
      });

      it("should mark verzenddatum readonly when rechten is missing", async () => {
        const fields = await formulier.handleForm(
          fromPartial<GeneratedType<"RestTask">>({
            ...baseTaak,
            rechten: undefined,
          }),
        );

        expect(
          fields.find((field) => field.key === "verzenddatum")?.readonly,
        ).toBe(true);
      });

      it("should keep verzenddatum editable when task is OPEN and user can wijzigen", async () => {
        const fields = await formulier.handleForm(baseTaak);

        expect(
          fields.find((field) => field.key === "verzenddatum")?.readonly,
        ).toBe(false);
      });
    });
  });
});
