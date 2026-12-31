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
import { ConfiguratieService } from "../../configuratie/configuratie.service";
import { UtilService } from "../../core/service/util.service";
import { toApiDate, today } from "../../date-time";
import { IdentityService } from "../../identity/identity.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { InformatieObjectenService } from "../informatie-objecten.service";
import { InformatieObjectEditComponent } from "./informatie-object-edit.component";

describe(InformatieObjectEditComponent.name, () => {
  const mockSideNav = fromPartial<MatDrawer>({
    close: jest.fn(),
  });

  const enkelvoudigInformatieObjectVersieGegevens = fromPartial<
    GeneratedType<"RestEnkelvoudigInformatieObjectVersieGegevens">
  >({
    uuid: "123",
    titel: "Test Title",
    beschrijving: "Test Description",
    vertrouwelijkheidaanduiding: "INTERN",
    informatieobjectTypeUUID: "456",
    auteur: "Test Author",
    bestandsnaam: "Test File Name",
    formaat: "Test Format",
    taal: fromPartial<GeneratedType<"RestTaal">>({ naam: "Nederlands" }),
    ontvangstdatum: "2026-01-29",
    toelichting: "Test Explanation",
    verzenddatum: "2026-01-30",
    status: "IN_BEWERKING",
    file: "file",
  });

  const mockInformatieObjectTypes = [
    fromPartial<GeneratedType<"RestInformatieobjecttype">>({
      uuid: "456",
      omschrijving: "Test Type",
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

  const updateUrl = `/rest/informatieobjecten/informatieobject/${String(enkelvoudigInformatieObjectVersieGegevens.uuid)}?zaak=test-zaak-uuid`;

  const mockFormInput = {
    bestand: mockFile,
    titel: "Test Title",
    beschrijving: "Test Description",
    taal: mockTalen[0],
    status: { label: "In bewerking", value: "IN_BEWERKING" },
    informatieobjectType: mockInformatieObjectTypes[0],
    vertrouwelijkheidaanduiding: {
      label: "vertrouwelijkheidaanduiding.intern",
      value: "INTERN",
    },
    auteur: "Test Author",
    toelichting: "Test Explanation",
  } satisfies Parameters<
    InformatieObjectEditComponent["form"]["patchValue"]
  >[0];

  const submitButton = () =>
    screen.getByRole("button", { name: "actie.toevoegen" });
  const cancelButton = () =>
    screen.getByRole("button", { name: "actie.annuleren" });
  const statusField = () => screen.getByRole("combobox", { name: /Status/ });

  async function renderEdit(
    infoObject?: GeneratedType<"RestEnkelvoudigInformatieObjectVersieGegevens">,
  ) {
    const { fixture } = await render(InformatieObjectEditComponent, {
      inputs: { sideNav: mockSideNav, zaakUuid: "test-zaak-uuid", infoObject },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        testQueryClient.setQueryData(
          testBed.inject(IdentityService).readLoggedInUser().queryKey,
          { username: "1234", naam: "Test User" },
        );
        testQueryClient.setQueryData(
          testBed
            .inject(InformatieObjectenService)
            .listInformatieobjecttypesForZaak("test-zaak-uuid").queryKey,
          mockInformatieObjectTypes,
        );
        testQueryClient.setQueryData(
          testBed.inject(ConfiguratieService).listTalen().queryKey,
          mockTalen,
        );
      },
    });
    const component = fixture.componentInstance;
    return { component, form: component["form"], user: userEvent.setup() };
  }

  async function renderEditOfDocument() {
    const view = await renderEdit(enkelvoudigInformatieObjectVersieGegevens);
    await waitFor(() =>
      expect(view.form.controls.informatieobjectType.value).toEqual(
        mockInformatieObjectTypes[0],
      ),
    );
    return view;
  }

  async function renderFilledIn() {
    const view = await renderEditOfDocument();
    view.form.patchValue(mockFormInput);
    view.form.markAsDirty();
    await waitFor(() => expect(submitButton()).toBeEnabled());
    return view;
  }

  async function submitDocument() {
    const view = await renderFilledIn();
    await view.user.click(submitButton());
    const request = await waitFor(() =>
      TestBed.inject(HttpTestingController).expectOne(updateUrl),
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
      await renderEdit();

      for (const label of [
        "Bestandsnaam",
        "Titel",
        "Beschrijving",
        "Informatieobject-type",
        "Vertrouwelijkheidaanduiding",
        "Status",
        "Auteur",
        "Taal",
        "Ontvangstdatum",
        "Verzenddatum",
        "Toelichting",
      ]) {
        expect(screen.getByLabelText(label)).toBeInTheDocument();
      }
    });

    it("should display submit and cancel buttons", async () => {
      await renderEdit();

      expect(submitButton()).toBeInTheDocument();
      expect(cancelButton()).toBeInTheDocument();
    });
  });

  describe("when no `infoObject` is present", () => {
    it("should not call `identityService.readLoggedInUser`", async () => {
      const query = jest.spyOn(testQueryClient, "query");

      await renderEdit();

      expect(query).not.toHaveBeenCalledWith(
        expect.objectContaining({
          queryKey: TestBed.inject(IdentityService).readLoggedInUser().queryKey,
        }),
      );
    });

    it("should display empty form fields", async () => {
      await renderEdit();

      for (const label of [
        "Bestandsnaam",
        "Titel",
        "Beschrijving",
        "Auteur",
        "Ontvangstdatum",
        "Verzenddatum",
        "Toelichting",
      ]) {
        expect(screen.getByLabelText(label)).toHaveValue("");
      }
    });
  });

  describe("when an `infoObject` is passed", () => {
    it("reads the logged-in user when no author is set on the infoObject", async () => {
      const query = jest.spyOn(testQueryClient, "query");

      await renderEdit({
        ...enkelvoudigInformatieObjectVersieGegevens,
        auteur: null,
      });

      await waitFor(() =>
        expect(screen.getByLabelText("Auteur")).toHaveValue("Test User"),
      );
      expect(query).toHaveBeenCalledWith(
        expect.objectContaining({
          queryKey: TestBed.inject(IdentityService).readLoggedInUser().queryKey,
        }),
      );
    });

    it("selects the informatieobjecttype of the document", async () => {
      await renderEditOfDocument();

      expect(
        screen.getByRole("combobox", { name: /Informatieobject-type/ }),
      ).toHaveTextContent("Test Type");
    });
  });

  describe("Form interactions", () => {
    it("should update titel input when file is selected", async () => {
      const { form } = await renderEdit();

      form.controls.bestand.setValue(mockFile);

      await waitFor(() =>
        expect(screen.getByLabelText("Titel")).toHaveValue("test-file"),
      );
    });

    it("should disable verzenddatum and status when ontvangstdatum is set", async () => {
      const { user } = await renderEdit();
      expect(screen.getByLabelText("Verzenddatum")).toBeEnabled();

      await user.type(
        screen.getByLabelText("Ontvangstdatum"),
        required(toApiDate(today()), "date"),
      );

      expect(screen.getByLabelText("Verzenddatum")).toBeDisabled();
      expect(statusField()).toHaveAttribute("aria-disabled", "true");
    });
  });

  describe("Submit", () => {
    it("adds the new version with a PUT of the document naming its zaak, sending the file and the metadata", async () => {
      const { request, formData } = await submitDocument();

      expect(request.request.method).toBe("PUT");
      expect(request.request.body).toBeInstanceOf(FormData);
      expect(formData.titel).toBe(mockFormInput.titel);
      expect(formData.beschrijving).toBe(mockFormInput.beschrijving);
      expect(formData.auteur).toBe(mockFormInput.auteur);
      expect(formData.toelichting).toBe(mockFormInput.toelichting);
      expect(formData.status).toBe("IN_BEWERKING");
      expect(formData.bestandsnaam).toBe(mockFile.name);
      expect(formData.file).toBeInstanceOf(File);
      expect(JSON.parse(formData.taal as string)).toEqual(mockTalen[0]);
      expect(formData).not.toHaveProperty("uuid");
      expect(formData).not.toHaveProperty("zaakUuid");
    });

    it("sends the verzenddatum and ontvangstdatum of the document on their days", async () => {
      const { formData } = await submitDocument();

      expect(formData.verzenddatum).toBe("2026-01-30");
      expect(formData.ontvangstdatum).toBe("2026-01-29");
    });

    it("sends the status even though the status control is disabled because the document has an ontvangstdatum", async () => {
      const { formData } = await submitDocument();

      expect(statusField()).toHaveAttribute("aria-disabled", "true");
      expect(formData.status).toBe("IN_BEWERKING");
    });

    it("emits the updated document after a successful update", async () => {
      const { component, request } = await submitDocument();
      const emitSpy = jest.spyOn(component["document"], "emit");
      const updatedDocument = fromPartial<
        GeneratedType<"RestEnkelvoudigInformatieobject">
      >({ uuid: "123", versie: 2 });

      request.flush(updatedDocument);

      await waitFor(() =>
        expect(emitSpy).toHaveBeenCalledWith(updatedDocument),
      );
    });

    it("closes the side nav after a successful update", async () => {
      const { request } = await submitDocument();
      expect(mockSideNav.close).not.toHaveBeenCalled();

      request.flush({});

      await waitFor(() => expect(mockSideNav.close).toHaveBeenCalled());
    });

    it("disables the submit button while the new version is being uploaded", async () => {
      const { user } = await renderFilledIn();
      expect(submitButton()).toBeEnabled();

      await user.click(submitButton());

      await waitFor(() => expect(submitButton()).toBeDisabled());
      TestBed.inject(HttpTestingController).expectOne(updateUrl);
    });
  });

  describe("Upload progress", () => {
    it("reports how much of the new version has been uploaded to the global progress indicator", async () => {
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
      request.flush({});

      await waitFor(() => expect(utilService.progress()).toBeNull());
    });

    it("stops reporting progress when the new version is refused because it is too large", async () => {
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
    it("should reset form and close side nav when cancel button is clicked", async () => {
      const { user } = await renderEdit();
      await user.type(screen.getByLabelText("Titel"), "Test Title");

      await user.click(cancelButton());

      expect(mockSideNav.close).toHaveBeenCalled();
      expect(screen.getByLabelText("Titel")).toHaveValue("");
    });
  });

  describe("Submit button behavior", () => {
    async function selectFile(form: InformatieObjectEditComponent["form"]) {
      form.controls.bestand.setValue(mockFile);
      form.controls.bestand.markAsDirty();
      await waitFor(() => expect(submitButton()).toBeEnabled());
    }

    describe("when no changes are made", () => {
      it("should keep submit button disabled", async () => {
        await renderEditOfDocument();

        expect(submitButton()).toBeDisabled();
      });
    });

    describe("when file is uploaded", () => {
      it("should enable submit button when file is selected", async () => {
        const { form } = await renderEditOfDocument();
        expect(submitButton()).toBeDisabled();

        await selectFile(form);

        expect(submitButton()).toBeEnabled();
      });

      it("should disable submit button when file is removed", async () => {
        const { form } = await renderEditOfDocument();
        await selectFile(form);

        form.controls.bestand.setValue(null);
        form.markAsPristine();

        await waitFor(() => expect(submitButton()).toBeDisabled());
      });
    });

    describe("when metadata is changed", () => {
      it("should enable submit button when title is changed", async () => {
        const { user } = await renderEditOfDocument();

        await user.type(screen.getByLabelText("Titel"), " changed");

        expect(submitButton()).toBeEnabled();
      });

      it("should enable submit button when description is changed", async () => {
        const { user } = await renderEditOfDocument();

        await user.type(screen.getByLabelText("Beschrijving"), " changed");

        expect(submitButton()).toBeEnabled();
      });

      describe("when both file and metadata are changed", () => {
        it("should keep submit button enabled", async () => {
          const { form, user } = await renderEditOfDocument();
          await selectFile(form);

          await user.type(screen.getByLabelText("Titel"), " changed");

          expect(submitButton()).toBeEnabled();
        });
      });

      describe("when form has validation errors", () => {
        it("should keep submit button disabled even with file selected", async () => {
          const { form, user } = await renderEditOfDocument();
          await selectFile(form);

          await user.clear(screen.getByLabelText("Titel"));

          expect(submitButton()).toBeDisabled();
        });

        it("should keep submit button disabled even with metadata changed", async () => {
          const { user } = await renderEditOfDocument();
          await user.type(screen.getByLabelText("Beschrijving"), " changed");
          expect(submitButton()).toBeEnabled();

          await user.clear(screen.getByLabelText("Titel"));

          expect(submitButton()).toBeDisabled();
        });
      });
    });
  });
});
