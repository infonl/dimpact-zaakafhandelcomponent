/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { FormControl, FormGroup, Validators } from "@angular/forms";
import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ConfiguratieService } from "src/app/configuratie/configuratie.service";
import { fromPartial, required } from "src/test-helpers";
import { GeneratedType } from "../../utils/generated-types";
import { ZacFile } from "./file";

type AllowedFileType = GeneratedType<"RestAllowedFileType">;

type TestForm = {
  document: FormControl<File | null>;
};

const createMockFile = (
  name: string,
  size: number,
  type = "text/plain",
): File => {
  const file = new File(["test content"], name, { type });
  Object.defineProperty(file, "size", { value: size });
  return file;
};

const selectionOf = (file: File) =>
  fromPartial<Event>({
    target: fromPartial<HTMLInputElement>({ files: [file] }),
  });

const fileListOf = (...files: File[]) => files as unknown as FileList;

const renderFile = async ({
  control = new FormControl<File | null>(null),
  inputs = {},
  translations = {},
  readAllowedFileTypes = () =>
    Promise.resolve([
      { extension: ".txt", mediaType: "text/plain" },
      { extension: ".pdf", mediaType: "application/pdf" },
    ]),
}: {
  control?: FormControl<File | null>;
  inputs?: { label?: string; readonly?: boolean; maxFileSizeMB?: number };
  translations?: Record<string, string>;
  readAllowedFileTypes?: () => Promise<AllowedFileType[]>;
} = {}) => {
  const { fixture } = await render(ZacFile<TestForm, keyof TestForm>, {
    inputs: {
      form: new FormGroup<TestForm>({ document: control }),
      key: "document",
      ...inputs,
    },
    providers: [provideTranslateService()],
    configureTestBed: (testBed) => {
      const configuratieService = testBed.inject(ConfiguratieService);
      jest.spyOn(configuratieService, "readMaxFileSizeMB").mockReturnValue(
        fromPartial({
          queryKey: ["/rest/configuratie/max-file-size-mb"],
          queryFn: () => Promise.resolve(10),
        }),
      );
      jest
        .spyOn(configuratieService, "readAllowedFileTypesQuery")
        .mockReturnValue(
          fromPartial({
            queryKey: ["/rest/configuratie/file-types"],
            queryFn: readAllowedFileTypes,
          }),
        );

      const translateService = testBed.inject(TranslateService);
      translateService.setTranslation("en", translations);
      translateService.use("en");
    },
  });
  return {
    component: fixture.componentInstance,
    hostElement: fixture.nativeElement as HTMLElement,
    control,
    user: userEvent.setup(),
  };
};

const fileNameInput = () => screen.getByRole("textbox");

const renderFileOnceTypesLoaded = async (
  options: Parameters<typeof renderFile>[0] = {},
) => {
  const view = await renderFile(options);
  await waitFor(() => expect(fileNameInput()).toBeEnabled());
  return view;
};

// These tests are not perfect as they are calling internal (protected) methods -- e.g., `component['selectedFile']`
// It is (near) impossible to mock the actual file uploading so we fake it in these tests
describe(ZacFile.name, () => {
  describe("Basic functionality", () => {
    it("should name the field after its key", async () => {
      await renderFile();

      expect(fileNameInput()).toHaveAccessibleName("Document");
    });

    it("should display the input field", async () => {
      await renderFile();

      expect(fileNameInput()).toBeInTheDocument();
    });

    it("should be readonly by default", async () => {
      await renderFile();

      expect(fileNameInput()).toHaveAttribute("readonly");
    });
  });

  describe("Label display", () => {
    const translations = { document: "Test document label" };

    it("should display translated key as label when no label is provided", async () => {
      await renderFile({ translations });

      expect(fileNameInput()).toHaveAccessibleName("Test document label");
    });

    it("should display custom label when provided", async () => {
      await renderFile({
        inputs: { label: "Custom Document Label" },
        translations,
      });

      expect(fileNameInput()).toHaveAccessibleName("Custom Document Label");
    });
  });

  describe("File selection", () => {
    it("should handle file selection via input change event", async () => {
      const { component, control } = await renderFileOnceTypesLoaded();
      const file = createMockFile("test.txt", 1024);

      await component["selectedFile"](selectionOf(file));

      expect(control.value).toBe(file);
    });

    it("should handle file drop", async () => {
      const { component, control } = await renderFileOnceTypesLoaded();
      const file = createMockFile("test.txt", 1024);

      await component["droppedFile"](fileListOf(file));

      expect(control.value).toBe(file);
    });

    it("should not process empty file list", async () => {
      const file = createMockFile("test.txt", 1024);
      const { component, control } = await renderFileOnceTypesLoaded({
        control: new FormControl<File | null>(file),
      });

      await component["droppedFile"](fileListOf());

      expect(control.value).toBe(file);
    });
  });

  describe("File validation", () => {
    it("should validate file type", async () => {
      const { component, control } = await renderFileOnceTypesLoaded();

      await component["selectedFile"](
        selectionOf(createMockFile("test.doc", 1024)),
      );

      expect(control.errors).toEqual({ fileTypeInvalid: { type: "doc" } });
    });

    it("should validate file size", async () => {
      const { component, control } = await renderFileOnceTypesLoaded({
        inputs: { maxFileSizeMB: 1 },
      });

      await component["selectedFile"](
        selectionOf(createMockFile("test.txt", 2 * 1024 * 1024)),
      );

      expect(control.errors).toEqual({ fileTooLarge: { size: 2 } });
    });

    it("should validate empty file", async () => {
      const { component, control } = await renderFileOnceTypesLoaded();

      await component["selectedFile"](
        selectionOf(createMockFile("test.txt", 0)),
      );

      expect(control.errors).toEqual({ fileEmpty: true });
    });

    it("should accept valid file", async () => {
      const { component, control } = await renderFileOnceTypesLoaded({
        inputs: { maxFileSizeMB: 5 },
      });
      const file = createMockFile("test.txt", 1024);

      await component["selectedFile"](selectionOf(file));

      expect(control.value).toBe(file);
      expect(control.errors).toBeNull();
    });
  });

  describe("File reset functionality", () => {
    it("should reset file when reset button is clicked", async () => {
      const { control, user } = await renderFile({
        control: new FormControl<File | null>(createMockFile("test.txt", 1024)),
      });

      await user.click(screen.getByRole("button"));

      expect(control.value).toBeNull();
    });

    it("should clear the file name when file is reset", async () => {
      const { component, user } = await renderFileOnceTypesLoaded();
      await component["selectedFile"](
        selectionOf(createMockFile("test.txt", 1024)),
      );
      expect(fileNameInput()).toHaveValue("test");

      await user.click(screen.getByRole("button"));

      expect(fileNameInput()).toHaveValue("");
    });
  });

  describe("when the form clears the value", () => {
    it("accepts the same file again, so that a user can add it to a second document", async () => {
      const { component, control, user } = await renderFileOnceTypesLoaded();
      const fileInput = required(
        component["fileInput"](),
        "file input",
      ).nativeElement;
      const file = createMockFile("brief.txt", 1024);
      await user.upload(fileInput, file);
      expect(control.value).toBe(file);

      control.reset();
      await user.upload(fileInput, file);

      expect(control.value).toBe(file);
    });
  });

  describe("Button visibility", () => {
    it("should show upload button when no file is selected", async () => {
      await renderFile();

      expect(screen.getByRole("button")).toHaveTextContent("upload");
    });

    it("should show delete button when file is selected", async () => {
      await renderFile({
        control: new FormControl<File | null>(createMockFile("test.txt", 1024)),
      });

      expect(screen.getByRole("button")).toHaveTextContent("delete");
    });
  });

  describe("Required field validation", () => {
    it("should indicate required field", async () => {
      const { component } = await renderFile({
        control: new FormControl<File | null>(null, Validators.required),
      });

      expect(component["isRequired"]()).toBe(true);
    });

    it("should show required attribute on input", async () => {
      await renderFile({
        control: new FormControl<File | null>(null, Validators.required),
      });

      expect(fileNameInput()).toBeRequired();
    });
  });

  describe("File type restrictions", () => {
    it("should accept file with allowed extension", async () => {
      const { component, control } = await renderFileOnceTypesLoaded();
      const file = createMockFile("document.pdf", 1024, "application/pdf");

      await component["selectedFile"](selectionOf(file));

      expect(control.value).toBe(file);
      expect(control.errors).toBeNull();
    });
  });

  describe("File size restrictions", () => {
    it("should accept file within size limit", async () => {
      const { component, control } = await renderFileOnceTypesLoaded({
        inputs: { maxFileSizeMB: 2 },
      });
      const file = createMockFile("test.txt", 1024 * 1024);

      await component["selectedFile"](selectionOf(file));

      expect(control.value).toBe(file);
      expect(control.errors).toBeNull();
    });
  });

  describe("Display control updates", () => {
    it("should show the file name without extension", async () => {
      const { component } = await renderFileOnceTypesLoaded();

      await component["selectedFile"](
        selectionOf(createMockFile("test-document.txt", 1024)),
      );

      expect(fileNameInput()).toHaveValue("test-document");
    });

    it("should clear the file name when the form control is emptied", async () => {
      const { component, control } = await renderFileOnceTypesLoaded();
      await component["selectedFile"](
        selectionOf(createMockFile("test.txt", 1024)),
      );
      expect(fileNameInput()).toHaveValue("test");

      control.reset();

      expect(fileNameInput()).toHaveValue("");
    });
  });

  describe("Component lifecycle", () => {
    it("should handle destroy when no subscription exists", async () => {
      const { component } = await renderFile();

      expect(() => component.ngOnDestroy()).not.toThrow();
    });
  });

  describe("Readonly mode", () => {
    it("should be readonly when readonly input is true", async () => {
      await renderFile({ inputs: { readonly: true } });

      expect(fileNameInput()).toHaveAttribute("readonly");
    });
  });

  describe("Hint display", () => {
    it("should display hint with file size and formats", async () => {
      await renderFile({
        inputs: { maxFileSizeMB: 5 },
        translations: {
          "form.input.file.hint.max-size": "Max size: {{sizeInMB}}MB",
          "form.input.file.hint.formats": "Formats: {{formats}}",
        },
      });

      expect(await screen.findByText("Max size: 5MB")).toBeInTheDocument();
      expect(
        await screen.findByText("Formats: .txt, .pdf"),
      ).toBeInTheDocument();
    });
  });

  describe("While the allowed file types are loading", () => {
    const renderWhileLoading = () =>
      renderFile({
        readAllowedFileTypes: () => new Promise<AllowedFileType[]>(() => {}),
        translations: {
          "form.input.file.hint.formats": "Formats: {{formats}}",
          "form.input.file.hint.formats-loading": "Loading formats",
        },
      });

    it("should disable the field", async () => {
      await renderWhileLoading();

      expect(fileNameInput()).toBeDisabled();
    });

    it("should tell the user the allowed formats are being loaded", async () => {
      await renderWhileLoading();

      expect(screen.getByText("Loading formats")).toBeInTheDocument();
      expect(screen.queryByText(/Formats:/)).not.toBeInTheDocument();
    });

    it("should ignore a dropped file", async () => {
      const { component, control } = await renderWhileLoading();

      await component["droppedFile"](
        fileListOf(createMockFile("test.txt", 1024)),
      );

      expect(control.value).toBeNull();
    });

    it("should not open the file picker", async () => {
      const { component, user } = await renderWhileLoading();
      const fileInput = required(component["fileInput"](), "file input");
      const openPicker = jest.spyOn(fileInput.nativeElement, "click");

      await user.click(screen.getByRole("button"));

      expect(openPicker).not.toHaveBeenCalled();
    });
  });

  describe("When the allowed file types failed to load", () => {
    const renderAfterFailure = async () => {
      const view = await renderFile({
        readAllowedFileTypes: () =>
          Promise.reject(new Error("fakeNetworkFailure")),
        translations: {
          "form.input.file.hint.formats-loading": "Loading formats",
          "form.input.file.hint.formats-unavailable": "Formats unavailable",
        },
      });
      expect(
        await screen.findByText("Formats unavailable"),
      ).toBeInTheDocument();
      return view;
    };

    it("should keep the field disabled", async () => {
      await renderAfterFailure();

      expect(fileNameInput()).toBeDisabled();
    });

    it("should tell the user the allowed formats could not be loaded", async () => {
      await renderAfterFailure();

      expect(screen.queryByText("Loading formats")).not.toBeInTheDocument();
    });

    it("should ignore a dropped file", async () => {
      const { component, control } = await renderAfterFailure();

      await component["droppedFile"](
        fileListOf(createMockFile("test.txt", 1024)),
      );

      expect(control.value).toBeNull();
    });
  });

  describe("Once the allowed file types have loaded", () => {
    it("should enable the field and open the file picker", async () => {
      const { component, user } = await renderFileOnceTypesLoaded();
      const fileInput = required(component["fileInput"](), "file input");
      const openPicker = jest.spyOn(fileInput.nativeElement, "click");

      await user.click(screen.getByRole("button"));

      expect(fileNameInput()).toBeEnabled();
      expect(openPicker).toHaveBeenCalled();
    });

    it("should show an error for a dropped file of a disallowed type", async () => {
      const { component } = await renderFileOnceTypesLoaded({
        translations: {
          "validators.file-type-invalid": "Type {{type}} is not allowed",
        },
      });

      await component["droppedFile"](
        fileListOf(createMockFile("test.exe", 1024)),
      );

      expect(
        await screen.findByText("Type exe is not allowed"),
      ).toBeInTheDocument();
    });
  });

  describe("Removing the chosen file", () => {
    it("should not reopen the file picker", async () => {
      const { component, control, user } = await renderFileOnceTypesLoaded({
        control: new FormControl<File | null>(createMockFile("a.txt", 1024)),
      });
      const fileInput = required(component["fileInput"](), "file input");
      const openPicker = jest.spyOn(fileInput.nativeElement, "click");

      await user.click(screen.getByRole("button"));

      expect(control.value).toBeNull();
      expect(openPicker).not.toHaveBeenCalled();
    });
  });

  describe("Dismissing the operating system file picker", () => {
    it("should keep the native cancel event from reaching the surrounding form", async () => {
      const { component, hostElement } = await renderFile();
      const fileInput = required(component["fileInput"](), "file input");
      const cancelListener = jest.fn();
      hostElement.addEventListener("cancel", cancelListener);

      fileInput.nativeElement.dispatchEvent(
        new Event("cancel", { bubbles: true }),
      );

      expect(cancelListener).not.toHaveBeenCalled();
    });
  });
});
