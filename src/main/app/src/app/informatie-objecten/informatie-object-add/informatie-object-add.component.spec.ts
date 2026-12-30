/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { HttpEventType } from "@angular/common/http";
import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MatDrawer } from "@angular/material/sidenav";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import { userEvent } from "@testing-library/user-event";
import { fromPartial, required } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { UtilService } from "../../core/service/util.service";
import { now, toApiDate, toPickedDate, today } from "../../date-time";
import { IdentityService } from "../../identity/identity.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { InformatieObjectenService } from "../informatie-objecten.service";
import { InformatieObjectAddComponent } from "./informatie-object-add.component";

describe(InformatieObjectAddComponent.name, () => {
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

  type FormInput = Parameters<
    InformatieObjectAddComponent["form"]["patchValue"]
  >[0];

  const submitButton = () =>
    screen.getByRole("button", { name: "actie.toevoegen" });

  async function renderAdd() {
    const { fixture } = await render(InformatieObjectAddComponent, {
      inputs: { sideNav: mockSideNav, zaakUuid: mockZaak.uuid },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        testQueryClient.setQueryData(
          testBed
            .inject(InformatieObjectenService)
            .listInformatieobjecttypesForZaak(mockZaak.uuid).queryKey,
          mockInformatieObjectTypes,
        );
        testQueryClient.setQueryData(
          testBed.inject(IdentityService).readLoggedInUser().queryKey,
          mockLoggedInUser,
        );
      },
    });
    const component = fixture.componentInstance;
    return { component, form: component["form"], user: userEvent.setup() };
  }

  async function renderFilledIn(formInput: FormInput = mockFormInput) {
    const view = await renderAdd();
    view.form.patchValue(formInput);
    view.form.markAsDirty();
    await waitFor(() => expect(submitButton()).toBeEnabled());
    return view;
  }

  async function submitDocument(formInput?: FormInput) {
    const view = await renderFilledIn(formInput);
    await view.user.click(submitButton());
    const request = await waitFor(() =>
      TestBed.inject(HttpTestingController).expectOne(
        `/rest/informatieobjecten/informatieobject/${mockZaak.uuid}/${mockZaak.uuid}?taakObject=false`,
      ),
    );
    return {
      ...view,
      request,
      formData: Object.fromEntries(
        (request.request.body as FormData).entries(),
      ),
    };
  }

  describe("Component initialization", () => {
    it("should display form fields", async () => {
      await renderAdd();

      for (const label of [
        "Bestandsnaam",
        "Titel",
        "Beschrijving",
        "Informatieobject-type",
        "Vertrouwelijkheidaanduiding",
        "Status",
        "Creatiedatum",
        "Auteur",
        "Taal",
        "Ontvangstdatum",
        "Verzenddatum",
      ]) {
        expect(screen.getByLabelText(label)).toBeInTheDocument();
      }
    });

    it("should display submit and cancel buttons", async () => {
      await renderAdd();

      expect(submitButton()).toBeInTheDocument();
      expect(
        screen.getByRole("button", { name: "actie.annuleren" }),
      ).toBeInTheDocument();
    });
  });

  describe("Form interactions", () => {
    it("should have creatiedatum prefilled with today", async () => {
      await renderAdd();

      expect(screen.getByLabelText("Creatiedatum")).toHaveValue(
        toApiDate(today()),
      );
    });

    it("should disable the verzenddatum and status when ontvangstdatum is set", async () => {
      const { user } = await renderAdd();
      expect(screen.getByLabelText("Verzenddatum")).toBeEnabled();

      await user.type(
        screen.getByLabelText("Ontvangstdatum"),
        required(toApiDate(today()), "date"),
      );

      expect(screen.getByLabelText("Verzenddatum")).toBeDisabled();
      expect(screen.getByRole("combobox", { name: /Status/ })).toHaveAttribute(
        "aria-disabled",
        "true",
      );
    });
  });

  describe("Submit adding document to a Zaak", () => {
    it("should call createEnkelvoudigInformatieobject when submit button is clicked", async () => {
      const { request, formData } = await submitDocument();

      expect(request.request.method).toEqual("POST");
      expect(request.request.body).toBeInstanceOf(FormData);
      expect(formData.titel).toBe(mockFormInput.titel);
      expect(formData.bestandsnaam).toBe(mockFile.name);
      expect(formData.status).toBe("IN_BEWERKING");
      expect(formData.file).toBeInstanceOf(File);
    });

    it("sends the creatiedatum and verzenddatum on the days that were picked", async () => {
      const { formData } = await submitDocument();

      expect(formData.creatiedatum).toBe("2025-09-24");
      expect(formData.verzenddatum).toBe("2025-09-25");
    });

    it("sends the ontvangstdatum on the day that was picked", async () => {
      const { formData } = await submitDocument({
        ...mockFormInput,
        ontvangstdatum: toPickedDate("2025-09-26"),
        verzenddatum: null,
      });

      expect(formData.ontvangstdatum).toBe("2025-09-26");
    });

    it("should emit document event after form add and submit", async () => {
      const { component, request } = await submitDocument();
      const emitSpy = jest.spyOn(component["document"], "emit");

      request.flush(null);

      await waitFor(() => expect(emitSpy).toHaveBeenCalled());
    });

    it("should close side nav after successful add", async () => {
      const { request } = await submitDocument();
      expect(mockSideNav.close).not.toHaveBeenCalled();

      request.flush(null);

      await waitFor(() => expect(mockSideNav.close).toHaveBeenCalled());
    });
  });

  describe("Upload progress", () => {
    it("reports how much of the document has been uploaded to the global progress indicator", async () => {
      const { request } = await submitDocument();
      const utilService = TestBed.inject(UtilService);

      expect(request.request.reportUploadProgress).toBe(true);
      expect(utilService.progress()).toEqual({
        percentage: 0,
        description: "msg.document.uploaden.voortgang",
      });

      request.event({
        type: HttpEventType.UploadProgress,
        loaded: 40,
        total: 100,
      });

      await waitFor(() =>
        expect(utilService.progress()).toEqual({
          percentage: 40,
          description: "msg.document.uploaden.voortgang",
        }),
      );
    });

    it("stops reporting progress once the upload has finished", async () => {
      const { request } = await submitDocument();
      const utilService = TestBed.inject(UtilService);

      request.event({
        type: HttpEventType.UploadProgress,
        loaded: 100,
        total: 100,
      });
      expect(utilService.progress()).not.toBeNull();
      request.flush(null);

      await waitFor(() => expect(utilService.progress()).toBeNull());
    });

    it("stops reporting progress when the upload is refused because the document is too large", async () => {
      const { request } = await submitDocument();
      const utilService = TestBed.inject(UtilService);

      request.event({
        type: HttpEventType.UploadProgress,
        loaded: 40,
        total: 100,
      });
      expect(utilService.progress()).not.toBeNull();
      request.flush(
        { message: "msg.error.file.size-exceeded" },
        { status: 413, statusText: "Payload Too Large" },
      );

      await waitFor(() => expect(utilService.progress()).toBeNull());
    });
  });

  describe("Reset", () => {
    it("should close side nav when cancel button is clicked", async () => {
      const { user } = await renderAdd();

      await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

      expect(mockSideNav.close).toHaveBeenCalled();
    });
  });

  describe("Adding multiple documents to a Zaak", () => {
    const addAnother = { ...mockFormInput, addOtherInfoObject: true };

    it("should not close the side nav", async () => {
      const { form, request } = await submitDocument(addAnother);

      request.flush(null);

      await waitFor(() => expect(form.value.bestand).toBeNull());
      expect(mockSideNav.close).not.toHaveBeenCalled();
    });

    it("should reset titel and bestand", async () => {
      const { form, request } = await submitDocument(addAnother);

      request.flush(null);

      await waitFor(() =>
        expect(form.value).toEqual(
          expect.objectContaining({
            bestand: null,
            titel: null,
          }),
        ),
      );
    });
  });

  describe("Submit when status is disabled by ontvangstdatum", () => {
    it("should include DEFINITIEF status in FormData even when the status control is disabled", async () => {
      const { formData } = await submitDocument({
        ...mockFormInput,
        verzenddatum: null,
        ontvangstdatum: now(),
      });

      expect(formData.status).toBe("DEFINITIEF");
    });
  });

  describe("Automatic vertrouwelijkheidaanduiding selection", () => {
    it.each([
      ["Test Type", "INTERN"],
      ["Confidential Type", "CONFIDENTIEEL"],
    ])(
      "should set the vertrouwelijkheidaanduiding when the informatieobjectType %s is selected to %s",
      async (informatieobjectType, vertrouwelijkheidaanduiding) => {
        const { form, user } = await renderAdd();

        await user.click(
          screen.getByRole("combobox", { name: /Informatieobject-type/ }),
        );
        await user.click(
          screen.getByRole("option", { name: informatieobjectType }),
        );

        expect(form.controls.vertrouwelijkheidaanduiding.value?.value).toBe(
          vertrouwelijkheidaanduiding,
        );
      },
    );
  });
});
