/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FormControl, FormGroup } from "@angular/forms";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { NEVER, Observable, of } from "rxjs";
import { InformatieObjectenService } from "src/app/informatie-objecten/informatie-objecten.service";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../utils/generated-types";
import { ZacDocuments } from "./documents";

type Document = GeneratedType<"RestEnkelvoudigInformatieobject">;

type TestForm = {
  documents: FormControl<Document[] | null>;
};

describe(ZacDocuments.name, () => {
  let component: ZacDocuments<TestForm, "documents", Document>;
  let componentRef: ComponentRef<typeof component>;
  let fixture: ComponentFixture<typeof component>;
  let loader: HarnessLoader;
  let informatieObjectenService: InformatieObjectenService;

  const makeDocument = (fields: Partial<Document> = {}): Document =>
    fromPartial<Document>({
      uuid: "doc-uuid-1",
      titel: "Test Document",
      bestandsnaam: "test.pdf",
      informatieobjectTypeOmschrijving: "Bijlage",
      status: "definitief",
      versie: 1,
      auteur: "Auteur",
      creatiedatum: "2026-01-01",
      bestandsomvang: 1024,
      ...fields,
    });

  const createTestForm = () =>
    new FormGroup<TestForm>({
      documents: new FormControl<Document[] | null>(null),
    });

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ZacDocuments],
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr()),
        provideRouter([]),
      ],
    }).compileComponents();

    informatieObjectenService = TestBed.inject(InformatieObjectenService);
    jest
      .spyOn(informatieObjectenService, "getDownloadURL")
      .mockReturnValue("/download/doc-uuid-1");

    fixture = TestBed.createComponent(
      ZacDocuments<TestForm, "documents", Document>,
    );
    component = fixture.componentInstance;
    componentRef = fixture.componentRef;
    loader = TestbedHarnessEnvironment.loader(fixture);

    componentRef.setInput("form", createTestForm());
    componentRef.setInput("key", "documents");
    componentRef.setInput("options", of([]));
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  });

const renderDocuments = async (
  inputs: {
    options?: Observable<Document[]>;
    label?: string;
    readonly?: boolean;
  } = {},
  selection: Document[] | null = null,
) => {
  const form = new FormGroup<TestForm>({
    documents: new FormControl<Document[] | null>(selection),
  });
  await render(ZacDocuments<TestForm, "documents", Document>, {
    inputs: {
      form,
      key: "documents",
      options: of([makeDocument()]),
      ...inputs,
    },
    providers: [provideTranslateService()],
    configureTestBed: (testBed) => {
      jest
        .spyOn(testBed.inject(InformatieObjectenService), "getDownloadURL")
        .mockReturnValue("/download/doc-uuid-1");
    },
  });
  return { control: form.controls.documents, user: userEvent.setup() };
};

const checkbox = () => screen.getByRole("checkbox");

describe(ZacDocuments.name, () => {
  describe("Label display", () => {
    it("should display the key as label when no label input is given", async () => {
      await renderDocuments();

      expect(screen.getByText("documents")).toBeInTheDocument();
    });

    it("should display custom label when provided", async () => {
      await renderDocuments({ label: "Bijlagen" });

      expect(screen.getByText("Bijlagen")).toBeInTheDocument();
    });
  });

  describe("Empty state", () => {
    it("should show geen gegevens message when no documents and not loading", async () => {
      await renderDocuments({ options: of([]) });

      expect(
        await screen.findByText("msg.geen.gegevens.gevonden"),
      ).toBeInTheDocument();
    });

    it("should show spinner when loading", async () => {
      await renderDocuments({ options: NEVER });

      expect(await screen.findByRole("progressbar")).toBeInTheDocument();
    });
  });

  describe("Document rows", () => {
    it("should render a row for each document", async () => {
      await renderDocuments();

      expect(
        await screen.findAllByRole("row", { name: /Test Document/ }),
      ).toHaveLength(1);
    });

    it("should show document title in the titel column", async () => {
      await renderDocuments();

      expect(
        await screen.findByRole("cell", { name: /Test Document/ }),
      ).toBeInTheDocument();
    });

    it("should render a view link with correct href", async () => {
      await renderDocuments();

      expect(
        await screen.findByRole("link", { name: "actie.document.bekijken" }),
      ).toHaveAttribute(
        "href",
        expect.stringContaining("/informatie-objecten/doc-uuid-1"),
      );
    });

    it("should render a download link via service", async () => {
      await renderDocuments();

      expect(
        await screen.findByRole("link", { name: "actie.downloaden" }),
      ).toHaveAttribute(
        "href",
        expect.stringContaining("/download/doc-uuid-1"),
      );
    });
  });

  describe("Selection", () => {
    it("should show checkbox when not readonly", async () => {
      await renderDocuments();

      expect(await screen.findByRole("checkbox")).toBeInTheDocument();
    });

    it("should hide checkbox when readonly", async () => {
      await renderDocuments({ readonly: true });

      expect(
        await screen.findByRole("cell", { name: /Test Document/ }),
      ).toBeInTheDocument();
      expect(screen.queryByRole("checkbox")).not.toBeInTheDocument();
    });

    it("should check documents that were in the form control before the first render", async () => {
      await renderDocuments({}, [makeDocument()]);

      expect(await screen.findByRole("checkbox")).toBeChecked();
    });

    it("should check the documents that are set on the form control later", async () => {
      const { control } = await renderDocuments();

      control.setValue([makeDocument()]);

      await waitFor(() => expect(checkbox()).toBeChecked());
    });

    it("should check documents on uuid, not on object identity", async () => {
      const { control } = await renderDocuments();

      control.setValue([
        makeDocument({ titel: "Andere titel, zelfde document" }),
      ]);

      await waitFor(() => expect(checkbox()).toBeChecked());
    });

    it("should uncheck a document that is removed from the form control", async () => {
      const { control } = await renderDocuments({}, [makeDocument()]);
      await waitFor(() => expect(checkbox()).toBeChecked());

      control.setValue([]);

      await waitFor(() => expect(checkbox()).not.toBeChecked());
    });

    it("should remove the document from the form control when unchecked", async () => {
      const { control, user } = await renderDocuments({}, [makeDocument()]);

      await user.click(await screen.findByRole("checkbox"));

      expect(control.value).toEqual([]);
    });

    it("should update form control when checkbox is toggled", async () => {
      const { control, user } = await renderDocuments();

      await user.click(await screen.findByRole("checkbox"));

      expect(control.value).toHaveLength(1);
    });

    it("should mark the form control as dirty when a checkbox is toggled", async () => {
      const { control, user } = await renderDocuments();
      expect(control.dirty).toBe(false);

      await user.click(await screen.findByRole("checkbox"));

      expect(control.dirty).toBe(true);
    });
  });
});
