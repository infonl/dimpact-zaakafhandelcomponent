/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { HarnessLoader } from "@angular/cdk/testing";
import { TestbedHarnessEnvironment } from "@angular/cdk/testing/testbed";
import { HttpEventType } from "@angular/common/http";
import { HttpTestingController } from "@angular/common/http/testing";
import { ComponentRef, provideZonelessChangeDetection } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { FormsModule, ReactiveFormsModule } from "@angular/forms";
import { MatButtonHarness } from "@angular/material/button/testing";
import { MatDatepickerInputHarness } from "@angular/material/datepicker/testing";
import { MatFormFieldHarness } from "@angular/material/form-field/testing";
import { MatIconModule } from "@angular/material/icon";
import { MatDrawer } from "@angular/material/sidenav";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { provideTranslateService } from "@ngx-translate/core";
import { provideTanStackQuery } from "@tanstack/angular-query";
import { screen } from "@testing-library/angular";
import { userEvent } from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { ConfiguratieService } from "../../configuratie/configuratie.service";
import { UtilService } from "../../core/service/util.service";
import { now, toApiDate, toPickedDate, today } from "../../date-time";
import { IdentityService } from "../../identity/identity.service";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "../../shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { GeneratedType } from "../../shared/utils/generated-types";
import { InformatieObjectenService } from "../informatie-objecten.service";
import { InformatieObjectAddComponent } from "./informatie-object-add.component";

describe(InformatieObjectAddComponent.name, () => {
  let component: InformatieObjectAddComponent;
  let componentRef: ComponentRef<InformatieObjectAddComponent>;
  let fixture: ComponentFixture<InformatieObjectAddComponent>;
  let loader: HarnessLoader;
  let identityService: IdentityService;
  let informatieObjectenService: InformatieObjectenService;
  let httpTestingController: HttpTestingController;

  const mockSideNav = fromPartial<MatDrawer>({
    close: jest.fn(),
  });

  const mockInformatieObjectTypes = [
    fromPartial<GeneratedType<"RestInformatieobjecttype">>({
      uuid: "456",
      omschrijving: "Test Type",
      vertrouwelijkheidaanduiding: "INTERN",
    }),
    fromPartial<GeneratedType<"RestInformatieobjecttype">>({
      uuid: "789",
      omschrijving: "Confidential Type",
      vertrouwelijkheidaanduiding: "CONFIDENTIEEL",
    }),
    fromPartial<GeneratedType<"RestInformatieobjecttype">>({
      uuid: "101",
      omschrijving: "Public Type",
      vertrouwelijkheidaanduiding: "OPENBAAR",
    }),
  ];

  const mockTalen = [
    fromPartial<GeneratedType<"RestTaal">>({
      id: "nl",
      naam: "Nederlands",
      code: "dut",
      name: "Dutch",
      local: "Nederlands",
    }),
  ];

  const mockFile = new File(["test content"], "test-file.txt", {
    type: "text/plain",
  });

  const mockZaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "b7e8f9a2-4c3d-11ee-bb2f-0242ac130003",
  });

  const mockLoggedInUser = fromPartial<GeneratedType<"RestUser">>({
    username: "1234",
    naam: "Test User",
  });

  const mockFormInput = {
    bestand: mockFile,
    titel: "Test Title",
    beschrijving: "Test Description",
    status: { label: "In bewerking", value: "IN_BEWERKING" },
    informatieobjectType: mockInformatieObjectTypes[0],
    creatiedatum: toPickedDate("2025-09-24"),
    ontvangstdatum: null,
    verzenddatum: toPickedDate("2025-09-25"),
    vertrouwelijkheidaanduiding: {
      label: "vertrouwelijkheidaanduiding.intern",
      value: "INTERN",
    },
    taal: mockTalen[0],
    auteur: "Test Author",
  } satisfies Parameters<InformatieObjectAddComponent["form"]["patchValue"]>[0];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [
        InformatieObjectAddComponent,
        FormsModule,
        ReactiveFormsModule,
        MatIconModule,
        NoopAnimationsModule,
        VertrouwelijkaanduidingToTranslationKeyPipe,
      ],
      providers: [
        provideTranslateService(),
        provideZonelessChangeDetection(),
        provideTanStackQuery(() => testQueryClient),
        VertrouwelijkaanduidingToTranslationKeyPipe,
      ],
    }).compileComponents();

    identityService = TestBed.inject(IdentityService);

    informatieObjectenService = TestBed.inject(InformatieObjectenService);
    testQueryClient.setQueryData(
      informatieObjectenService.listInformatieobjecttypesForZaak(mockZaak.uuid)
        .queryKey,
      mockInformatieObjectTypes,
    );

    httpTestingController = TestBed.inject(HttpTestingController);

    testQueryClient.setQueryData(
      identityService.readLoggedInUser().queryKey,
      mockLoggedInUser,
    );
    const configuratieService = TestBed.inject(ConfiguratieService);
    testQueryClient.setQueryData(
      configuratieService.readAllowedFileTypesQuery().queryKey,
      [],
    );
    testQueryClient.setQueryData(configuratieService.listTalen().queryKey, []);
    testQueryClient.setQueryData(
      configuratieService.readDefaultTaal().queryKey,
      fromPartial<GeneratedType<"RestTaal">>({}),
    );
    testQueryClient.setQueryData(
      configuratieService.readMaxFileSizeMB().queryKey,
      80,
    );

    fixture = TestBed.createComponent(InformatieObjectAddComponent);
    component = fixture.componentInstance;
    componentRef = fixture.componentRef;
    loader = TestbedHarnessEnvironment.loader(fixture);

    // Set required inputs
    componentRef.setInput("sideNav", mockSideNav);
    componentRef.setInput("zaakUuid", mockZaak.uuid);

    fixture.detectChanges();
  });

  describe("Component initialization", () => {
    it("should display form fields", async () => {
      const formFields = await loader.getAllHarnesses(MatFormFieldHarness);
      expect(formFields.length).toBeGreaterThanOrEqual(11);
    });

    it("should display submit and cancel buttons", async () => {
      const buttons = await loader.getAllHarnesses(MatButtonHarness);
      expect(buttons.length).toBeGreaterThanOrEqual(2);
    });
  });

  describe("Form interactions", () => {
    it("should have creatiedatum prefilled with today and disable verzenddatum and status when ontvangstdatum is set", async () => {
      const [creatiedatum] = await loader.getAllHarnesses(
        MatDatepickerInputHarness,
      );

      expect(await creatiedatum.getValue()).toBe(toApiDate(today()));
    });

    it("should disable the verzenddatum and status when ontvangstdatum is set", async () => {
      const [, ontvangstdatumInput, verzenddatumInput] =
        await loader.getAllHarnesses(MatDatepickerInputHarness);

      await ontvangstdatumInput.setValue(toApiDate(today())!);
      expect(await verzenddatumInput.isDisabled()).toBe(true);
    });
  });

  describe("Submit adding document to a Zaak", () => {
    beforeEach(() => {
      component["form"].patchValue(mockFormInput);
      component["form"].markAsDirty();
      fixture.detectChanges();
    });

    it("should call createEnkelvoudigInformatieobject when submit button is clicked", async () => {
      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.toevoegen" }));
      await new Promise(requestAnimationFrame);

      const req = httpTestingController.expectOne(
        `/rest/informatieobjecten/informatieobject/${mockZaak.uuid}/${mockZaak.uuid}?taakObject=false`,
      );

      expect(req.request.method).toEqual("POST");

      const data = req.request.body as FormData;
      expect(data).toBeInstanceOf(FormData);

      const formDataObject = Object.fromEntries(data.entries());
      expect(formDataObject.titel).toBe(mockFormInput.titel);
      expect(formDataObject.bestandsnaam).toBe(mockFile.name);
      expect(formDataObject.status).toBe("IN_BEWERKING");
      expect(formDataObject.file).toBeInstanceOf(File);
    });

    it("sends the creatiedatum and verzenddatum on the days that were picked", async () => {
      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.toevoegen" }));
      await new Promise(requestAnimationFrame);

      const request = httpTestingController.expectOne(
        `/rest/informatieobjecten/informatieobject/${mockZaak.uuid}/${mockZaak.uuid}?taakObject=false`,
      );
      const formDataObject = Object.fromEntries(
        (request.request.body as FormData).entries(),
      );
      expect(formDataObject.creatiedatum).toBe("2025-09-24");
      expect(formDataObject.verzenddatum).toBe("2025-09-25");
    });

    it("sends the ontvangstdatum on the day that was picked", async () => {
      component["form"].patchValue({
        ontvangstdatum: toPickedDate("2025-09-26"),
        verzenddatum: null,
      });
      fixture.detectChanges();

      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.toevoegen" }));
      await new Promise(requestAnimationFrame);

      const request = httpTestingController.expectOne(
        `/rest/informatieobjecten/informatieobject/${mockZaak.uuid}/${mockZaak.uuid}?taakObject=false`,
      );
      const formDataObject = Object.fromEntries(
        (request.request.body as FormData).entries(),
      );
      expect(formDataObject.ontvangstdatum).toBe("2025-09-26");
    });

    it("should emit document event after form add and submit", async () => {
      const emitSpy = jest.spyOn(component["document"], "emit");

      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.toevoegen" }));
      await new Promise(requestAnimationFrame);

      httpTestingController
        .expectOne(
          `/rest/informatieobjecten/informatieobject/${mockZaak.uuid}/${mockZaak.uuid}?taakObject=false`,
        )
        .flush(null);
      await sleep();

      expect(emitSpy).toHaveBeenCalled();
    });

    it("should close side nav after successful add", async () => {
      const sideNavCloseSpy = jest.spyOn(mockSideNav, "close");

      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.toevoegen" }));
      await new Promise(requestAnimationFrame);

      httpTestingController
        .expectOne(
          `/rest/informatieobjecten/informatieobject/${mockZaak.uuid}/${mockZaak.uuid}?taakObject=false`,
        )
        .flush(null);
      await sleep();

      expect(sideNavCloseSpy).toHaveBeenCalled();
    });
  });

  describe("Upload progress", () => {
    beforeEach(() => {
      component["form"].patchValue(mockFormInput);
      component["form"].markAsDirty();
      fixture.detectChanges();
    });

    const submitAndUpload = async () => {
      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.toevoegen" }));
      await new Promise(requestAnimationFrame);

      return httpTestingController.expectOne(
        `/rest/informatieobjecten/informatieobject/${mockZaak.uuid}/${mockZaak.uuid}?taakObject=false`,
      );
    };

    it("reports how much of the document has been uploaded to the global progress indicator", async () => {
      const utilService = TestBed.inject(UtilService);
      const request = await submitAndUpload();

      expect(request.request.reportProgress).toBe(true);
      expect(utilService.progress()).toEqual({
        percentage: 0,
        description: "msg.document.uploaden.voortgang",
      });

      request.event({
        type: HttpEventType.UploadProgress,
        loaded: 40,
        total: 100,
      });
      await sleep();

      expect(utilService.progress()).toEqual({
        percentage: 40,
        description: "msg.document.uploaden.voortgang",
      });
    });

    it("stops reporting progress once the upload has finished", async () => {
      const utilService = TestBed.inject(UtilService);
      const request = await submitAndUpload();

      request.event({
        type: HttpEventType.UploadProgress,
        loaded: 100,
        total: 100,
      });
      request.flush(null);
      await sleep();

      expect(utilService.progress()).toBeNull();
    });

    it("stops reporting progress when the upload is refused because the document is too large", async () => {
      const utilService = TestBed.inject(UtilService);
      const request = await submitAndUpload();

      request.event({
        type: HttpEventType.UploadProgress,
        loaded: 40,
        total: 100,
      });
      request.flush(
        { message: "msg.error.file.size-exceeded" },
        { status: 413, statusText: "Payload Too Large" },
      );
      await sleep();

      expect(utilService.progress()).toBeNull();
    });
  });

  describe("Reset", () => {
    it("should close side nav when cancel button is clicked", async () => {
      const sideNavCloseSpy = jest.spyOn(mockSideNav, "close");

      const cancelButton = await loader.getHarness(
        MatButtonHarness.with({ text: "actie.annuleren" }),
      );
      await cancelButton.click();

      expect(sideNavCloseSpy).toHaveBeenCalled();
    });
  });

  describe("Adding multiple documents to a Zaak", () => {
    beforeEach(() => {
      component["form"].patchValue({
        ...mockFormInput,
        addOtherInfoObject: true,
      });
      component["form"].markAsDirty();
      fixture.detectChanges();
    });

    it("should not close the side nav", async () => {
      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.toevoegen" }));
      await new Promise(requestAnimationFrame);

      httpTestingController
        .expectOne(
          `/rest/informatieobjecten/informatieobject/${mockZaak.uuid}/${mockZaak.uuid}?taakObject=false`,
        )
        .flush(null);
      await sleep();

      expect(mockSideNav.close).not.toHaveBeenCalled();
    });

    it("should reset titel and bestand", async () => {
      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.toevoegen" }));
      await new Promise(requestAnimationFrame);

      httpTestingController
        .expectOne(
          `/rest/informatieobjecten/informatieobject/${mockZaak.uuid}/${mockZaak.uuid}?taakObject=false`,
        )
        .flush(null);
      await sleep();

      expect(component["form"].value).toEqual(
        expect.objectContaining({
          bestand: null,
          titel: null,
        }),
      );
    });
  });

  describe("Submit when status is disabled by ontvangstdatum", () => {
    it("should include DEFINITIEF status in FormData even when the status control is disabled", async () => {
      component["form"].patchValue({
        bestand: mockFile,
        titel: "Test Title",
        taal: mockTalen[0],
        informatieobjectType: mockInformatieObjectTypes[0],
        vertrouwelijkheidaanduiding: {
          label: "vertrouwelijkheidaanduiding.intern",
          value: "INTERN",
        },
        auteur: "Test Author",
      });
      component["form"].controls.ontvangstdatum.setValue(now());
      component["form"].markAsDirty();
      fixture.detectChanges();

      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.toevoegen" }));
      await new Promise(requestAnimationFrame);

      const req = httpTestingController.expectOne(
        `/rest/informatieobjecten/informatieobject/${mockZaak.uuid}/${mockZaak.uuid}?taakObject=false`,
      );
      const formData = Object.fromEntries(
        (req.request.body as FormData).entries(),
      );
      expect(formData.status).toBe("DEFINITIEF");
    });
  });

  describe("Automatic vertrouwelijkheidaanduiding selection", () => {
    it("should set vertrouwelijkheidaanduiding to 'INTERN' when informatieobjectType with INTERN is selected", () => {
      component["form"].controls.informatieobjectType.setValue(
        mockInformatieObjectTypes[0],
      );

      const selectedValue =
        component["form"].controls.vertrouwelijkheidaanduiding.value;
      expect(selectedValue?.value).toBe("INTERN");
    });

    it("should set vertrouwelijkheidaanduiding to 'confidentieel' when informatieobjectType with CONFIDENTIEEL is selected", () => {
      component["form"].controls.informatieobjectType.setValue(
        mockInformatieObjectTypes[1],
      );

      const selectedValue =
        component["form"].controls.vertrouwelijkheidaanduiding.value;
      expect(selectedValue?.value).toBe("CONFIDENTIEEL");
    });
  });
});
