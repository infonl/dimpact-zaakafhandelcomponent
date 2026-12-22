/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideHttpClient, withXhr } from "@angular/common/http";
import { TestBed } from "@angular/core/testing";
import { FormControl, FormGroup } from "@angular/forms";
import { provideRouter } from "@angular/router";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { lastValueFrom, Observable } from "rxjs";
import { testQueryClient } from "../../../../../setupJest";
import { createQueryOptions, fromPartial } from "../../../../test-helpers";
import { InformatieObjectenService } from "../../../informatie-objecten/informatie-objecten.service";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { GoedkeurenTaskForm } from "./goedkeuren-task-form";

describe(GoedkeurenTaskForm.name, () => {
  let formulier: GoedkeurenTaskForm;
  let informatieObjectenService: InformatieObjectenService;
  let listEnkelvoudigInformatieobjectenSpy: jest.SpyInstance;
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
        provideHttpClient(withXhr()),
        provideRouter([]),
      ],
    });

    informatieObjectenService = TestBed.inject(InformatieObjectenService);
    listEnkelvoudigInformatieobjectenSpy = jest
      .spyOn(informatieObjectenService, "listEnkelvoudigInformatieobjecten")
      .mockReturnValue(createQueryOptions([]) as never);

    translateService = TestBed.inject(TranslateService);
    jest.spyOn(translateService, "instant").mockReturnValue("translated-value");

    formulier = TestBed.inject(GoedkeurenTaskForm);
  });

  describe("requestForm", () => {
    describe("field structure", () => {
      it("should return exactly 2 fields", async () => {
        const fields = await formulier.requestForm(mockZaak);

        expect(fields.length).toBe(2);
      });

      it("should return fields in the expected order", async () => {
        const fields = await formulier.requestForm(mockZaak);

        expect(fields.map((f) => f.key)).toEqual([
          "vraag",
          "relevanteDocumenten",
        ]);
      });

      it("should render vraag as a textarea", async () => {
        const fields = await formulier.requestForm(mockZaak);

        expect(fields.find((f) => f.key === "vraag")?.type).toBe("textarea");
      });

      it("should render relevanteDocumenten as documents", async () => {
        const fields = await formulier.requestForm(mockZaak);

        expect(fields.find((f) => f.key === "relevanteDocumenten")?.type).toBe(
          "documents",
        );
      });
    });

    describe("vraag field", () => {
      it("should initialize vraag as empty string", async () => {
        const fields = await formulier.requestForm(mockZaak);

        expect(fields.find((f) => f.key === "vraag")?.control?.value).toBe("");
      });

      it("should require vraag", async () => {
        const fields = await formulier.requestForm(mockZaak);

        const control = fields.find((f) => f.key === "vraag")?.control;
        control?.setValue("");
        control?.markAsTouched();

        expect(control?.errors?.["required"]).toBeDefined();
      });

      it("should enforce maxLength of 1000 on vraag", async () => {
        const fields = await formulier.requestForm(mockZaak);

        const control = fields.find((f) => f.key === "vraag")?.control;
        control?.setValue("a".repeat(1001));

        expect(control?.errors?.["maxlength"]).toBeDefined();
      });

      it("should accept a valid vraag within 1000 characters", async () => {
        const fields = await formulier.requestForm(mockZaak);

        const control = fields.find((f) => f.key === "vraag")?.control;
        control?.setValue("a".repeat(1000));

        expect(control?.errors).toBeNull();
      });
    });

    describe("relevanteDocumenten field", () => {
      it("should fetch documents as an Observable (not awaited) for the zaak", async () => {
        await formulier.requestForm(mockZaak);

        expect(
          informatieObjectenService.listEnkelvoudigInformatieobjecten,
        ).toHaveBeenCalledWith({ zaakUUID: "zaak-uuid" });
      });

      it("should expose the fetched documents as an Observable in options", async () => {
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([mockDocument1, mockDocument2]) as never,
        );

        const fields = await formulier.requestForm(mockZaak);

        const field = fields.find((f) => f.key === "relevanteDocumenten");
        const options = "options" in field! ? field.options : null;
        const documenten = await lastValueFrom(
          options as Observable<
            GeneratedType<"RestEnkelvoudigInformatieobject">[]
          >,
        );
        expect(documenten).toEqual([mockDocument1, mockDocument2]);
      });

      it("should filter out documents that are already signed", async () => {
        const signedDocument = fromPartial<
          GeneratedType<"RestEnkelvoudigInformatieobject">
        >({
          uuid: "doc-uuid-signed",
          titel: "Signed document",
          ondertekening: { soort: "digitaal", datum: "2026-01-01" },
        });
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([
            mockDocument1,
            signedDocument,
            mockDocument2,
          ]) as never,
        );

        const fields = await formulier.requestForm(mockZaak);

        const field = fields.find((f) => f.key === "relevanteDocumenten");
        const options = "options" in field! ? field.options : null;
        const documenten = await lastValueFrom(
          options as Observable<
            GeneratedType<"RestEnkelvoudigInformatieobject">[]
          >,
        );
        expect(documenten).toEqual([mockDocument1, mockDocument2]);
      });

      it("should not have a control (display-only field)", async () => {
        const fields = await formulier.requestForm(mockZaak);

        expect(
          fields.find((f) => f.key === "relevanteDocumenten")?.control,
        ).toBeUndefined();
      });
    });
  });

  describe("handleForm", () => {
    const mockTaak = fromPartial<GeneratedType<"RestTask">>({
      zaakUuid: "zaak-uuid",
      zaakIdentificatie: "ZAAK-2026-001",
      status: "TOEGEKEND",
      rechten: { canWijzigen: true },
      taakdata: {},
    });

    describe("field structure", () => {
      it("should return exactly 4 fields", async () => {
        const fields = await formulier.handleForm(mockTaak);

        expect(fields.length).toBe(4);
      });

      it("should return fields in the expected order", async () => {
        const fields = await formulier.handleForm(mockTaak);

        expect(fields.map((f) => f.key)).toEqual([
          "intro",
          "vraag",
          "ondertekenen",
          "goedkeuren",
        ]);
      });

      it("should render intro as plain-text", async () => {
        const fields = await formulier.handleForm(mockTaak);

        expect(fields.find((f) => f.key === "intro")?.type).toBe("plain-text");
      });

      it("should render vraag as plain-text", async () => {
        const fields = await formulier.handleForm(mockTaak);

        expect(fields.find((f) => f.key === "vraag")?.type).toBe("plain-text");
      });

      it("should render ondertekenen as documents", async () => {
        const fields = await formulier.handleForm(mockTaak);

        expect(fields.find((f) => f.key === "ondertekenen")?.type).toBe(
          "documents",
        );
      });

      it("should render goedkeuren as radio", async () => {
        const fields = await formulier.handleForm(mockTaak);

        expect(fields.find((f) => f.key === "goedkeuren")?.type).toBe("radio");
      });
    });

    describe("intro field", () => {
      it("should translate msg.goedkeuring.behandelen with zaaknummer", async () => {
        await formulier.handleForm(mockTaak);

        expect(translateService.instant).toHaveBeenCalledWith(
          "msg.goedkeuring.behandelen",
          { zaaknummer: "ZAAK-2026-001" },
        );
      });

      it("should set intro control value to translated string", async () => {
        const fields = await formulier.handleForm(mockTaak);

        expect(fields.find((f) => f.key === "intro")?.control?.value).toBe(
          "translated-value",
        );
      });
    });

    describe("vraag field", () => {
      it("should have label vraag", async () => {
        const fields = await formulier.handleForm(mockTaak);

        expect(fields.find((f) => f.key === "vraag")?.label).toBe("vraag");
      });
    });

    describe("ondertekenen field", () => {
      it("should fetch relevanteDocumenten by UUID from taakdata", async () => {
        const taakWithDocumenten = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: { relevanteDocumenten: "doc-uuid-1;doc-uuid-2" },
        });

        await formulier.handleForm(taakWithDocumenten);

        expect(
          informatieObjectenService.listEnkelvoudigInformatieobjecten,
        ).toHaveBeenCalledWith({
          zaakUUID: "zaak-uuid",
          informatieobjectUUIDs: ["doc-uuid-1", "doc-uuid-2"],
        });
      });

      it("should fetch with empty UUIDs when relevanteDocumenten taakdata is absent", async () => {
        await formulier.handleForm(mockTaak);

        expect(
          informatieObjectenService.listEnkelvoudigInformatieobjecten,
        ).toHaveBeenCalledWith({
          zaakUUID: "zaak-uuid",
          informatieobjectUUIDs: [],
        });
      });

      it("should fetch with empty UUIDs when taakdata is undefined", async () => {
        const taakWithoutData = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: undefined,
        });

        await formulier.handleForm(taakWithoutData);

        expect(
          informatieObjectenService.listEnkelvoudigInformatieobjecten,
        ).toHaveBeenCalledWith({
          zaakUUID: "zaak-uuid",
          informatieobjectUUIDs: [],
        });
      });

      it("should set ondertekenen options to fetched documents", async () => {
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([mockDocument1, mockDocument2]) as never,
        );

        const fields = await formulier.handleForm(mockTaak);

        const field = fields.find((f) => f.key === "ondertekenen");
        expect("options" in field! ? field.options : []).toEqual([
          mockDocument1,
          mockDocument2,
        ]);
      });

      it("should pre-check documents that were previously signed (ondertekenen taakdata)", async () => {
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([mockDocument1, mockDocument2]) as never,
        );
        const taakWithSigned = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: { ondertekenen: "doc-uuid-1" },
        });

        const fields = await formulier.handleForm(taakWithSigned);

        const control = fields.find((f) => f.key === "ondertekenen")?.control;
        expect(control?.value).toEqual([mockDocument1]);
      });

      it("should not pre-check documents that were not previously signed", async () => {
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([mockDocument1, mockDocument2]) as never,
        );
        const taakWithSigned = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: { ondertekenen: "doc-uuid-1" },
        });

        const fields = await formulier.handleForm(taakWithSigned);

        const control = fields.find((f) => f.key === "ondertekenen")?.control;
        expect(control?.value).not.toContainEqual(mockDocument2);
      });

      it("should filter out documents that are already signed", async () => {
        const signedDocument = fromPartial<
          GeneratedType<"RestEnkelvoudigInformatieobject">
        >({
          uuid: "doc-uuid-signed",
          titel: "Signed document",
          ondertekening: { soort: "digitaal", datum: "2026-01-01" },
        });
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([
            mockDocument1,
            signedDocument,
            mockDocument2,
          ]) as never,
        );

        const fields = await formulier.handleForm(mockTaak);

        const field = fields.find((f) => f.key === "ondertekenen");
        expect("options" in field! ? field.options : []).toEqual([
          mockDocument1,
          mockDocument2,
        ]);
      });

      it("should not pre-check a previously-checked document that has since been signed", async () => {
        const signedDocument = fromPartial<
          GeneratedType<"RestEnkelvoudigInformatieobject">
        >({
          uuid: "doc-uuid-signed",
          titel: "Signed document",
          ondertekening: { soort: "digitaal", datum: "2026-01-01" },
        });
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([mockDocument1, signedDocument]) as never,
        );
        const taakWithSigned = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: { ondertekenen: "doc-uuid-signed" },
        });

        const fields = await formulier.handleForm(taakWithSigned);

        const control = fields.find((f) => f.key === "ondertekenen")?.control;
        expect(control?.value).toEqual([]);
      });

      it("should list only the signed documents from the ondertekenen taakdata when the taak is afgerond", async () => {
        const signedDocument = fromPartial<
          GeneratedType<"RestEnkelvoudigInformatieobject">
        >({
          uuid: "doc-uuid-1",
          titel: "Signed document",
          ondertekening: { soort: "digitaal", datum: "2026-01-01" },
        });
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([signedDocument, mockDocument2]) as never,
        );
        const afgerondeTaak = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          status: "AFGEROND",
          taakdata: {
            relevanteDocumenten: "doc-uuid-1;doc-uuid-2",
            ondertekenen: "doc-uuid-1;doc-uuid-2",
          },
        });

        const fields = await formulier.handleForm(afgerondeTaak);

        const field = fields.find((f) => f.key === "ondertekenen");
        expect("options" in field! ? field.options : []).toEqual([
          signedDocument,
        ]);
        expect(field?.control?.value).toEqual([signedDocument]);
      });

      it("should fetch only the ondertekenen uuids when the taak is afgerond", async () => {
        const afgerondeTaak = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          status: "AFGEROND",
          taakdata: {
            relevanteDocumenten: "doc-uuid-1;doc-uuid-2",
            ondertekenen: "doc-uuid-1",
          },
        });

        await formulier.handleForm(afgerondeTaak);

        expect(
          informatieObjectenService.listEnkelvoudigInformatieobjecten,
        ).toHaveBeenCalledWith({
          zaakUUID: "zaak-uuid",
          informatieobjectUUIDs: ["doc-uuid-1"],
        });
      });

      it("should omit a document that was put forward for signing but is not signed", async () => {
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([mockDocument1, mockDocument2]) as never,
        );
        const afgerondeTaak = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          status: "AFGEROND",
          taakdata: { ondertekenen: "doc-uuid-1;doc-uuid-2" },
        });

        const fields = await formulier.handleForm(afgerondeTaak);

        const field = fields.find((f) => f.key === "ondertekenen");
        expect("options" in field! ? field.options : []).toEqual([]);
      });

      it("should list the signed documents when the user may not edit the taak", async () => {
        const signedDocument = fromPartial<
          GeneratedType<"RestEnkelvoudigInformatieobject">
        >({
          uuid: "doc-uuid-1",
          titel: "Signed document",
          ondertekening: { soort: "digitaal", datum: "2026-01-01" },
        });
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([signedDocument]) as never,
        );
        const readonlyTaak = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          rechten: { canWijzigen: false },
          taakdata: { ondertekenen: "doc-uuid-1" },
        });

        const fields = await formulier.handleForm(readonlyTaak);

        const field = fields.find((f) => f.key === "ondertekenen");
        expect("options" in field! ? field.options : []).toEqual([
          signedDocument,
        ]);
      });

      it("should initialize ondertekenen as empty when no documents were previously signed", async () => {
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([mockDocument1, mockDocument2]) as never,
        );

        const fields = await formulier.handleForm(mockTaak);

        const control = fields.find((f) => f.key === "ondertekenen")?.control;
        expect(control?.value).toEqual([]);
      });
    });

    describe("goedkeuren field", () => {
      it("should have the stored goedkeuren options", async () => {
        const fields = await formulier.handleForm(mockTaak);

        const field = fields.find((f) => f.key === "goedkeuren");
        expect(field && "options" in field ? field.options : []).toEqual([
          "goedkeuren.AKKOORD",
          "goedkeuren.NIET_AKKOORD",
          "goedkeuren.GEDEELTELIJK_AKKOORD",
        ]);
      });

      it("should require goedkeuren", async () => {
        const fields = await formulier.handleForm(mockTaak);

        const control = fields.find((f) => f.key === "goedkeuren")?.control;
        control?.setValue(null);
        control?.markAsTouched();

        expect(control?.errors?.["required"]).toBeDefined();
      });

      it("should pre-fill goedkeuren from taakdata", async () => {
        const taakWithGoedkeuren = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: { goedkeuren: "goedkeuren.AKKOORD" },
        });

        const fields = await formulier.handleForm(taakWithGoedkeuren);

        expect(fields.find((f) => f.key === "goedkeuren")?.control?.value).toBe(
          "goedkeuren.AKKOORD",
        );
      });

      it("should have no goedkeuren pre-filled when taakdata is empty", async () => {
        const fields = await formulier.handleForm(mockTaak);

        expect(
          fields.find((f) => f.key === "goedkeuren")?.control?.value,
        ).toBeFalsy();
      });
    });

    describe("onTaskCompleted", () => {
      const signedDocument = fromPartial<
        GeneratedType<"RestEnkelvoudigInformatieobject">
      >({
        uuid: "doc-uuid-1",
        titel: "Signed document",
        ondertekening: { soort: "digitaal", datum: "2026-01-01" },
      });

      it("should narrow the ondertekenen field to the signed documents", async () => {
        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([mockDocument1, mockDocument2]) as never,
        );
        const fields = await formulier.handleForm(mockTaak);
        const form = new FormGroup({
          ondertekenen: fields.find((f) => f.key === "ondertekenen")
            ?.control as FormControl,
        });

        listEnkelvoudigInformatieobjectenSpy.mockReturnValue(
          createQueryOptions([signedDocument, mockDocument2]) as never,
        );
        const completedTaak = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          status: "AFGEROND",
          taakdata: { ondertekenen: "doc-uuid-1;doc-uuid-2" },
        });

        const completedFields = await formulier.onTaskCompleted(
          completedTaak,
          form,
          fields,
        );

        const field = completedFields.find((f) => f.key === "ondertekenen");
        expect("options" in field! ? field.options : []).toEqual([
          signedDocument,
        ]);
        expect(form.get("ondertekenen")?.value).toEqual([signedDocument]);
      });

      it("should do nothing when the form has no ondertekenen field", async () => {
        const form = new FormGroup({});

        expect(await formulier.onTaskCompleted(mockTaak, form, [])).toEqual([]);

        expect(
          informatieObjectenService.listEnkelvoudigInformatieobjecten,
        ).not.toHaveBeenCalled();
      });
    });
  });
});
