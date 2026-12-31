/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
import { ElementRef } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { Formio } from "@formio/angular";
import {
  configure,
  render,
  RenderComponentOptions,
  waitFor,
  within,
} from "@testing-library/angular";
import { userEvent } from "@testing-library/user-event";
import { flushMicrotasks, fromPartial } from "src/test-helpers";
import { sleep } from "../../../../setupJest";
import { GeneratedType } from "../../shared/utils/generated-types";
import { FormioCustomFunctions } from "../formio-custom-functions/formio-custom-functions";
import { FormioBootstrapLoaderService } from "./formio-bootstrap-loader.service";
import { FormioWrapperComponent } from "./formio-wrapper.component";

describe(FormioWrapperComponent.name, () => {
  describe("used without its template", () => {
    let component: FormioWrapperComponent;
    let bootstrapLoader: FormioBootstrapLoaderService;
    let mockElementRef: ElementRef<{
      shadowRoot: { adoptedStyleSheets: CSSStyleSheet[] } | null;
    }>;

    beforeEach(() => {
      mockElementRef = {
        nativeElement: {
          shadowRoot: {
            adoptedStyleSheets: [],
          },
        },
      };

      // eslint-disable-next-line no-restricted-syntax -- these tests inject the component class as a provider and render nothing
      TestBed.configureTestingModule({
        providers: [
          FormioWrapperComponent,
          { provide: ElementRef, useValue: mockElementRef },
          {
            provide: FormioCustomFunctions,
            useValue: {
              prepareFormContext: jest.fn().mockResolvedValue({}),
              asContextValue: jest.fn((value: unknown) => value),
            },
          },
        ],
      });

      component = TestBed.inject(FormioWrapperComponent);
      bootstrapLoader = TestBed.inject(FormioBootstrapLoaderService);

      jest
        .spyOn(bootstrapLoader, "getBootstrapStyleSheet")
        .mockResolvedValue(new CSSStyleSheet());
    });

    describe(FormioWrapperComponent.prototype.onChange.name, () => {
      it(`should emit events that has data`, () => {
        const event = { data: "value" };
        const listener = jest.spyOn(component.formChange, "emit");

        component.onChange(event);

        expect(listener).toHaveBeenCalledTimes(1);
        expect(listener).toHaveBeenCalledWith(event);
      });

      it(`should filter out events without data`, () => {
        const event = { key: "value" };
        const listener = jest.spyOn(component.formChange, "emit");

        component.onChange(event);

        expect(listener).toHaveBeenCalledTimes(0);
      });
    });

    describe(FormioWrapperComponent.prototype.onSubmit.name, () => {
      it("should not report the submission as done before it has settled", () => {
        const listener = jest.spyOn(component.submissionDone, "emit");

        component.onSubmit({ data: {}, state: "submitted" });

        expect(listener).not.toHaveBeenCalled();
      });
    });

    describe("Bootstrap CSS loading", () => {
      async function initialise() {
        component.ngOnInit();
        for (let turn = 0; turn < 5; turn++) await flushMicrotasks();
      }

      it("should load Bootstrap CSS on init", async () => {
        await initialise();

        expect(bootstrapLoader.getBootstrapStyleSheet).toHaveBeenCalledTimes(1);
      });

      it("should adopt Bootstrap stylesheet into shadow DOM", async () => {
        const mockSheet = new CSSStyleSheet();
        jest
          .spyOn(bootstrapLoader, "getBootstrapStyleSheet")
          .mockResolvedValue(mockSheet);

        await initialise();

        expect(
          mockElementRef.nativeElement.shadowRoot?.adoptedStyleSheets,
        ).toContain(mockSheet);
      });

      it("should not load the stylesheet when there is no shadow DOM to put it in", async () => {
        mockElementRef.nativeElement.shadowRoot = null;

        await initialise();

        expect(bootstrapLoader.getBootstrapStyleSheet).not.toHaveBeenCalled();
      });

      it("should handle errors gracefully", async () => {
        const consoleSpy = jest.spyOn(console, "error").mockImplementation();
        jest
          .spyOn(bootstrapLoader, "getBootstrapStyleSheet")
          .mockRejectedValue(new Error("Failed to load"));

        await initialise();

        expect(consoleSpy).toHaveBeenCalledWith(
          "Failed to load Bootstrap CSS:",
          expect.any(Error),
        );
        consoleSpy.mockRestore();
      });
    });

    describe(FormioWrapperComponent.prototype.onClickInside.name, () => {
      it("should stop propagation when clicking inside a .choices widget (to prevent closing)", () => {
        const choicesElement = document.createElement("div");
        choicesElement.classList.add("choices");
        const event = fromPartial<MouseEvent>({
          composedPath: () => [choicesElement, document, window],
          stopPropagation: jest.fn(),
        });

        component.onClickInside(event);

        expect(event.stopPropagation).toHaveBeenCalledTimes(1);
      });

      it("should NOT stop propagation when clicking outside the widget (to allow closing)", () => {
        const event = fromPartial<MouseEvent>({
          composedPath: () => [document.createElement("div")],
          stopPropagation: jest.fn(),
        });

        component.onClickInside(event);

        expect(event.stopPropagation).not.toHaveBeenCalled();
      });

      it("should handle elements without classList gracefully", () => {
        const mockElementNoClassList = {};
        const event = fromPartial<MouseEvent>({
          composedPath: () => [mockElementNoClassList],
          stopPropagation: jest.fn(),
        });

        component.onClickInside(event);

        expect(event.stopPropagation).not.toHaveBeenCalled();
      });
    });

    describe(FormioWrapperComponent.prototype.onFormioReady.name, () => {
      let addLanguageSpy: jest.Mock;
      let mockFormioBaseComponent: { formio: { addLanguage: jest.Mock } };

      beforeEach(() => {
        addLanguageSpy = jest.fn();
        mockFormioBaseComponent = {
          formio: { addLanguage: addLanguageSpy },
        };
      });

      it("should register Dutch translations and activate them when browser language is 'nl'", () => {
        jest.spyOn(navigator, "language", "get").mockReturnValue("nl");

        component.onFormioReady(mockFormioBaseComponent as never);

        expect(addLanguageSpy).toHaveBeenCalledWith(
          "nl",
          expect.any(Object),
          true,
        );
      });

      it("should register Dutch translations and activate them when browser language is 'nl-NL'", () => {
        jest.spyOn(navigator, "language", "get").mockReturnValue("nl-NL");

        component.onFormioReady(mockFormioBaseComponent as never);

        expect(addLanguageSpy).toHaveBeenCalledWith(
          "nl",
          expect.any(Object),
          true,
        );
      });

      it("should register Dutch translations but not activate them when browser language is 'en'", () => {
        jest.spyOn(navigator, "language", "get").mockReturnValue("en");

        component.onFormioReady(mockFormioBaseComponent as never);

        expect(addLanguageSpy).toHaveBeenCalledWith(
          "nl",
          expect.any(Object),
          false,
        );
      });

      it("should pass the actual Dutch translation object with correct translations", () => {
        jest.spyOn(navigator, "language", "get").mockReturnValue("nl");

        component.onFormioReady(mockFormioBaseComponent as never);

        const [, translations] = addLanguageSpy.mock.calls[0] as [
          string,
          Record<string, string>,
        ];
        expect(translations.required).toBe("{{field}} is verplicht.");
        expect(translations.submit).toBe("Indienen");
        expect(translations.next).toBe("Volgende");
        expect(translations.previous).toBe("Vorige");
        expect(translations.cancel).toBe("Annuleren");
        expect(translations.invalid_email).toBe(
          "{{field}} moet een geldig e-mailadres zijn.",
        );
        expect(translations.minLength).toBe(
          "{{field}} moet minimaal {{length}} tekens bevatten.",
        );
        expect(translations.maxLength).toBe(
          "{{field}} mag maximaal {{length}} tekens bevatten.",
        );
        expect(translations.january).toBe("Januari");
        expect(translations.december).toBe("December");
      });

      it("should not throw when formio is null", () => {
        const nullFormio = { formio: null };

        expect(() =>
          component.onFormioReady(nullFormio as never),
        ).not.toThrow();
      });
    });
  });

  describe("rendering a Form.io form", () => {
    const form = {
      display: "form",
      components: [
        { type: "textfield", key: "naam", label: "Naam", input: true },
        {
          type: "content",
          key: "context",
          html: "<p>Zaak {{ zaak.identificatie }}, taak {{ taak.naam }}</p>",
          input: false,
        },
        {
          type: "button",
          key: "submit",
          label: "Opslaan",
          action: "submit",
          input: true,
        },
      ],
    };
    const otherForm = {
      display: "form",
      components: [
        { type: "textfield", key: "adres", label: "Adres", input: true },
      ],
    };
    const zaak = fromPartial<GeneratedType<"RestZaak">>({
      identificatie: "fakeZaakIdentificatie1",
    });
    const otherZaak = fromPartial<GeneratedType<"RestZaak">>({
      identificatie: "fakeZaakIdentificatie2",
    });
    const taak = fromPartial<GeneratedType<"RestTask">>({
      naam: "fakeTaakNaam1",
      taakdata: { naam: "fakeNaam1" },
    });
    const otherTaak = fromPartial<GeneratedType<"RestTask">>({
      naam: "fakeTaakNaam2",
      taakdata: { naam: "fakeNaam2" },
    });
    const submitDoneMessage = "Inzending voltooid.";
    const submitErrorMessage =
      "Controleer het formulier en corrigeer alle fouten voordat u indient.";

    let prepareFormContext: jest.Mock;
    let asContextValue: jest.Mock;
    let getBootstrapStyleSheet: jest.Mock;

    // Testing Library prints the container into the message of a failed query, and cannot print
    // the shadow root that holds the form - that would replace every failure with a TypeError.
    beforeAll(() =>
      configure({
        dom: { getElementError: (message) => new Error(message ?? "") },
      }),
    );
    afterAll(() => configure({ dom: {} }));

    beforeEach(() => {
      jest.spyOn(navigator, "language", "get").mockReturnValue("nl-NL");
      prepareFormContext = jest.fn(
        (
          _form: unknown,
          _taakdata: Record<string, unknown>,
          contextZaak?: object,
          contextTaak?: object,
        ) => Promise.resolve({ zaak: contextZaak, taak: contextTaak }),
      );
      asContextValue = jest.fn((value: unknown) => value);
      getBootstrapStyleSheet = jest.fn().mockResolvedValue(new CSSStyleSheet());
    });

    async function renderFormioWrapper(
      inputs: RenderComponentOptions<FormioWrapperComponent>["inputs"] = {},
    ) {
      const formSubmit = jest.fn();
      const submissionDone = jest.fn();
      const submissionError = jest.fn();
      const createDocument = jest.fn();
      const on = {
        formSubmit,
        submissionDone,
        submissionError,
        createDocument,
      };
      const { fixture, rerender } = await render(FormioWrapperComponent, {
        inputs: {
          form,
          zaak,
          taak,
          readOnly: false,
          submitPending: false,
          ...inputs,
        },
        on,
        providers: [
          {
            provide: FormioCustomFunctions,
            useValue: { prepareFormContext, asContextValue },
          },
          {
            provide: FormioBootstrapLoaderService,
            useValue: { getBootstrapStyleSheet },
          },
        ],
      });
      const formio = within(
        (fixture.nativeElement as HTMLElement)
          .shadowRoot as unknown as HTMLElement,
      );

      return {
        fixture,
        formio,
        changeInputs: (
          changedInputs: RenderComponentOptions<FormioWrapperComponent>["inputs"],
        ) => rerender({ inputs: changedInputs, on, partialUpdate: true }),
        user: userEvent.setup(),
        formSubmit,
        submissionDone,
        submissionError,
        createDocument,
      };
    }

    async function renderOpenForm(
      inputs: RenderComponentOptions<FormioWrapperComponent>["inputs"] = {},
    ) {
      const view = await renderFormioWrapper(inputs);
      // Form.io draws the form again to fill in the taakdata, and loses a click on the form that it replaces
      const textbox = await view.formio.findByDisplayValue("fakeNaam1");
      return { ...view, textbox };
    }

    async function renderFormWithSubmitInFlight(
      inputs: RenderComponentOptions<FormioWrapperComponent>["inputs"] = {},
    ) {
      const view = await renderOpenForm(inputs);
      await view.user.click(
        view.formio.getByRole("button", { name: "Opslaan" }),
      );
      if (!inputs.readOnly)
        await waitFor(() => expect(view.formSubmit).toHaveBeenCalledTimes(1));
      await view.changeInputs({ submitPending: true });
      await waitFor(() =>
        expect(
          view.formio.getByRole("button", { name: "Opslaan" }),
        ).toBeDisabled(),
      );
      return view;
    }

    describe("the active element of the document", () => {
      it("should be the focused field inside the shadow DOM, on which the date fields of Form.io rely", async () => {
        const { user, textbox } = await renderOpenForm();

        await user.click(textbox);

        expect(textbox).toHaveFocus();
      });
    });

    describe("a form that is built", () => {
      it("should wait for the Bootstrap styles, so that the user never sees the form without them", async () => {
        let finishLoading!: (styleSheet: CSSStyleSheet) => void;
        getBootstrapStyleSheet.mockReturnValue(
          new Promise<CSSStyleSheet>((resolve) => (finishLoading = resolve)),
        );
        const { formio } = await renderFormioWrapper();
        await sleep();
        expect(formio.queryByRole("textbox")).not.toBeInTheDocument();

        finishLoading(new CSSStyleSheet());

        expect(await formio.findByRole("textbox")).toBeInTheDocument();
      });

      it("should be shown without the Bootstrap styles when these cannot be loaded", async () => {
        jest.spyOn(console, "error").mockImplementation();
        getBootstrapStyleSheet.mockRejectedValue(new Error("Failed to load"));

        const { formio } = await renderFormioWrapper();

        expect(await formio.findByRole("textbox")).toBeInTheDocument();
      });

      it("should render nothing while there is no form", async () => {
        const { fixture, formio } = await renderFormioWrapper({
          form: undefined,
        });
        await fixture.whenStable();

        expect(formio.queryByRole("textbox")).not.toBeInTheDocument();
      });

      it("should render the fields of the form, filled in with the taakdata of the taak", async () => {
        const { formio } = await renderFormioWrapper();

        expect(
          await formio.findByDisplayValue("fakeNaam1"),
        ).toHaveAccessibleName("Naam");
      });

      it("should build an empty form when the taak carries no taakdata", async () => {
        const taakWithoutTaakdata = fromPartial<GeneratedType<"RestTask">>({
          naam: "fakeTaakNaam1",
          taakdata: null,
        });

        const { formio } = await renderFormioWrapper({
          taak: taakWithoutTaakdata,
        });

        expect(
          await formio.findByRole("textbox", { name: "Naam" }),
        ).toHaveValue("");
        expect(prepareFormContext).toHaveBeenCalledWith(
          form,
          {},
          zaak,
          taakWithoutTaakdata,
        );
      });

      it("should build the eval context once, from the form, the taakdata, the zaak and the taak", async () => {
        const { formio } = await renderFormioWrapper();

        expect(
          await formio.findByText(
            "Zaak fakeZaakIdentificatie1, taak fakeTaakNaam1",
          ),
        ).toBeInTheDocument();
        expect(prepareFormContext).toHaveBeenCalledTimes(1);
        expect(prepareFormContext).toHaveBeenCalledWith(
          form,
          { naam: "fakeNaam1" },
          zaak,
          taak,
        );
      });

      it("should hand over what the user entered when the user submits the form", async () => {
        const { formio, user, formSubmit } = await renderFormioWrapper();
        const textbox = await formio.findByDisplayValue("fakeNaam1");

        await user.clear(textbox);
        await user.type(textbox, "fakeTekst");
        await user.click(formio.getByRole("button", { name: "Opslaan" }));

        expect(formSubmit).toHaveBeenCalledWith(
          expect.objectContaining({
            data: expect.objectContaining({ naam: "fakeTekst" }),
            state: "submitted",
          }),
        );
      });
    });

    describe("a library that Form.io loads when a field needs it", () => {
      function formWith(component: Record<string, unknown>) {
        return {
          display: "form",
          components: [
            { key: "veld", label: "Veld", input: true, ...component },
          ],
        };
      }

      function loadedScripts() {
        return Array.from(
          // Form.io adds the scripts of its widgets to the head of the document, which has no role.
          // eslint-disable-next-line testing-library/no-node-access
          document.head.querySelectorAll<HTMLScriptElement>("script[src]"),
        ).map((script) => script.getAttribute("src"));
      }

      it("should load the calendar of a date and time field from ZAC itself, which the Content-Security-Policy allows, and not from the CDN of Form.io", async () => {
        const { formio } = await renderFormioWrapper({
          form: formWith({ type: "datetime" }),
        });
        expect(await formio.findByText("Veld")).toBeInTheDocument();

        await waitFor(() =>
          expect(loadedScripts()).toContain(
            "/assets/vendor/formio/flatpickr-formio/flatpickr.min.js",
          ),
        );
      });

      it("should load the shortcut buttons of a date and time field from ZAC itself", async () => {
        const { formio } = await renderFormioWrapper({
          form: formWith({
            type: "datetime",
            shortcutButtons: [
              { label: "Vandaag", onClick: "date = new Date()" },
            ],
          }),
        });
        expect(await formio.findByText("Veld")).toBeInTheDocument();

        await waitFor(() =>
          expect(loadedScripts()).toContain(
            "/assets/vendor/formio/shortcut-buttons-flatpickr/shortcut-buttons-flatpickr.min.js",
          ),
        );
      });

      it("should point every Form.io library URL at ZAC instead of the CDN of Form.io, including the time zones of a date and time field", async () => {
        // Form.io fetches the time zones only once flatpickr runs, and jsdom runs no script that Form.io adds.
        await renderFormioWrapper();

        const { cdn } = Formio as {
          cdn: { libs: object } & Record<string, string>;
        };
        const libraryUrls = Object.keys(cdn.libs).map(
          (library) => cdn[library],
        );
        expect(libraryUrls).toContain("/assets/vendor/formio/moment-timezone");
        for (const libraryUrl of libraryUrls) {
          expect(libraryUrl).toMatch(/^\/assets\/vendor\/formio\//);
        }
      });
    });

    describe("a button that creates a document", () => {
      it("should hand over a click on it", async () => {
        const { formio, user, createDocument } = await renderFormioWrapper({
          form: {
            ...form,
            components: [
              ...form.components,
              {
                type: "button",
                key: "createDocument",
                label: "Document maken",
                action: "event",
                event: "createDocument",
                input: true,
              },
            ],
          },
        });

        expect(await formio.findByDisplayValue("fakeNaam1")).toBeEnabled();

        await user.click(
          formio.getByRole("button", { name: "Document maken" }),
        );

        expect(createDocument).toHaveBeenCalledWith(
          expect.objectContaining({ type: "createDocument" }),
        );
      });
    });

    describe("a form or zaak that changes", () => {
      it("should rebuild the form for a new form", async () => {
        const { changeInputs, formio } = await renderOpenForm();

        await changeInputs({ form: otherForm });
        await waitFor(() =>
          expect(prepareFormContext).toHaveBeenCalledTimes(2),
        );

        expect(
          await formio.findByRole("textbox", { name: "Adres" }),
        ).toBeInTheDocument();
        expect(
          formio.queryByRole("textbox", { name: "Naam" }),
        ).not.toBeInTheDocument();
        expect(prepareFormContext).toHaveBeenCalledTimes(2);
      });

      it("should rebuild the form with a new eval context for a new zaak", async () => {
        const { changeInputs, formio } = await renderFormioWrapper();
        const textbox = await formio.findByDisplayValue("fakeNaam1");

        await changeInputs({ zaak: otherZaak });

        await waitFor(() => expect(textbox).not.toBeInTheDocument());
        expect(
          await formio.findByText(
            "Zaak fakeZaakIdentificatie2, taak fakeTaakNaam1",
          ),
        ).toBeInTheDocument();
        expect(prepareFormContext).toHaveBeenCalledTimes(2);
        expect(prepareFormContext).toHaveBeenLastCalledWith(
          form,
          { naam: "fakeNaam1" },
          otherZaak,
          taak,
        );
      });

      it("should keep what the user entered when a new zaak rebuilds the form", async () => {
        const { changeInputs, formio, user } = await renderFormioWrapper();
        const textbox = await formio.findByDisplayValue("fakeNaam1");
        await user.clear(textbox);
        await user.type(textbox, "fakeTekst");

        await changeInputs({ zaak: otherZaak });
        await waitFor(() => expect(textbox).not.toBeInTheDocument());

        expect(await formio.findByDisplayValue("fakeTekst")).not.toBe(textbox);
      });

      it("should rebuild the form once when the form and the zaak change together", async () => {
        const { changeInputs, formio } = await renderOpenForm();

        await changeInputs({ form: otherForm, zaak: otherZaak });
        await waitFor(() =>
          expect(prepareFormContext).toHaveBeenCalledTimes(2),
        );

        expect(
          await formio.findByRole("textbox", { name: "Adres" }),
        ).toBeInTheDocument();
        expect(prepareFormContext).toHaveBeenCalledTimes(2);
        expect(prepareFormContext).toHaveBeenLastCalledWith(
          otherForm,
          { naam: "fakeNaam1" },
          otherZaak,
          taak,
        );
      });

      it("should rebuild the form from the new taak when the zaak and the taak change together", async () => {
        const { changeInputs, formio } = await renderOpenForm();

        await changeInputs({ zaak: otherZaak, taak: otherTaak });

        expect(
          await formio.findByText(
            "Zaak fakeZaakIdentificatie2, taak fakeTaakNaam2",
          ),
        ).toBeInTheDocument();
        expect(
          await formio.findByDisplayValue("fakeNaam2"),
        ).toHaveAccessibleName("Naam");
        expect(prepareFormContext).toHaveBeenCalledTimes(2);
        expect(prepareFormContext).toHaveBeenLastCalledWith(
          form,
          { naam: "fakeNaam2" },
          otherZaak,
          otherTaak,
        );
        expect(asContextValue).not.toHaveBeenCalled();
      });

      it("should not rebuild the form when only the read-only state changes", async () => {
        const { changeInputs, formio } = await renderOpenForm();

        await changeInputs({ readOnly: true });
        await waitFor(() =>
          expect(formio.getByRole("textbox", { name: "Naam" })).toBeDisabled(),
        );

        expect(prepareFormContext).toHaveBeenCalledTimes(1);
      });

      it("should not rebuild the form for a submit", async () => {
        const { changeInputs, submissionDone } =
          await renderFormWithSubmitInFlight();

        await changeInputs({ submitPending: false });
        await waitFor(() => expect(submissionDone).toHaveBeenCalledTimes(1));

        expect(prepareFormContext).toHaveBeenCalledTimes(1);
      });

      it("should build the form from a taak that changed before the form arrived", async () => {
        const { changeInputs, formio } = await renderFormioWrapper({
          form: undefined,
        });
        await changeInputs({ taak: otherTaak });
        await waitFor(() =>
          expect(asContextValue).toHaveBeenCalledWith(otherTaak, "taak"),
        );

        await changeInputs({ form });

        expect(
          await formio.findByDisplayValue("fakeNaam2"),
        ).toHaveAccessibleName("Naam");
        expect(prepareFormContext).toHaveBeenLastCalledWith(
          form,
          { naam: "fakeNaam2" },
          zaak,
          otherTaak,
        );
      });
    });

    describe("a new taak for a form that is open", () => {
      it("should show the new taak in the form without rebuilding the eval context", async () => {
        const { changeInputs, formio } = await renderOpenForm();

        await changeInputs({ taak: otherTaak });

        expect(
          await formio.findByText(
            "Zaak fakeZaakIdentificatie1, taak fakeTaakNaam2",
          ),
        ).toBeInTheDocument();
        expect(asContextValue).toHaveBeenCalledWith(otherTaak, "taak");
        expect(prepareFormContext).toHaveBeenCalledTimes(1);
      });

      it("should replace what the user entered with the taakdata of the new taak", async () => {
        const { changeInputs, formio, user } = await renderFormioWrapper();
        const textbox = await formio.findByDisplayValue("fakeNaam1");
        await user.clear(textbox);
        await user.type(textbox, "fakeTekst");

        await changeInputs({ taak: otherTaak });

        expect(
          await formio.findByDisplayValue("fakeNaam2"),
        ).toHaveAccessibleName("Naam");
      });

      it("should hold the new taak back while a submit is in flight, and show it once the submit settles", async () => {
        const { changeInputs, formio } = await renderFormWithSubmitInFlight();

        await changeInputs({ taak: otherTaak });
        await waitFor(() =>
          expect(asContextValue).toHaveBeenCalledWith(otherTaak, "taak"),
        );

        expect(
          formio.getByText("Zaak fakeZaakIdentificatie1, taak fakeTaakNaam1"),
        ).toBeInTheDocument();

        await changeInputs({ submitPending: false });

        expect(
          await formio.findByText(
            "Zaak fakeZaakIdentificatie1, taak fakeTaakNaam2",
          ),
        ).toBeInTheDocument();
      });

      it("should show a new taak that arrives together with the end of the submit, and report the submit as done", async () => {
        const { changeInputs, formio, submissionDone } =
          await renderFormWithSubmitInFlight();

        await changeInputs({ taak: otherTaak, submitPending: false });

        expect(
          await formio.findByText(
            "Zaak fakeZaakIdentificatie1, taak fakeTaakNaam2",
          ),
        ).toBeInTheDocument();
        expect(await formio.findByText(submitDoneMessage)).toBeInTheDocument();
        expect(submissionDone).toHaveBeenCalledTimes(1);
      });

      it("should show the latest of several taken that arrive while a submit is in flight", async () => {
        const latestTaak = fromPartial<GeneratedType<"RestTask">>({
          naam: "fakeTaakNaam3",
          taakdata: { naam: "fakeNaam3" },
        });
        const { changeInputs, formio } = await renderFormWithSubmitInFlight();

        await changeInputs({ taak: otherTaak });
        await waitFor(() =>
          expect(asContextValue).toHaveBeenCalledWith(otherTaak, "taak"),
        );
        await changeInputs({ taak: latestTaak });
        await waitFor(() =>
          expect(asContextValue).toHaveBeenCalledWith(latestTaak, "taak"),
        );

        await changeInputs({ submitPending: false });

        expect(
          await formio.findByText(
            "Zaak fakeZaakIdentificatie1, taak fakeTaakNaam3",
          ),
        ).toBeInTheDocument();
      });

      it("should report nothing for a new taak that arrives without a submit", async () => {
        const { changeInputs, formio, submissionDone, submissionError } =
          await renderOpenForm();

        await changeInputs({ taak: otherTaak });
        expect(
          await formio.findByText(
            "Zaak fakeZaakIdentificatie1, taak fakeTaakNaam2",
          ),
        ).toBeInTheDocument();

        expect(submissionDone).not.toHaveBeenCalled();
        expect(submissionError).not.toHaveBeenCalled();
      });
    });

    describe("a read-only form", () => {
      it("should build a read-only form with disabled fields and a disabled submit button", async () => {
        const { formio, textbox } = await renderOpenForm({ readOnly: true });

        expect(textbox).toBeDisabled();
        expect(formio.getByRole("button", { name: "Opslaan" })).toBeDisabled();
      });

      it("should disable the fields and the submit button of an open form that becomes read-only", async () => {
        const { changeInputs, formio } = await renderOpenForm();

        await changeInputs({ readOnly: true });

        await waitFor(() =>
          expect(formio.getByRole("textbox", { name: "Naam" })).toBeDisabled(),
        );
        expect(formio.getByRole("button", { name: "Opslaan" })).toBeDisabled();
      });

      it("should enable the fields again once the form is no longer read-only", async () => {
        const { changeInputs, formio } = await renderOpenForm({
          readOnly: true,
        });

        await changeInputs({ readOnly: false });

        await waitFor(() =>
          expect(formio.getByRole("textbox", { name: "Naam" })).toBeEnabled(),
        );
        expect(formio.getByRole("button", { name: "Opslaan" })).toBeEnabled();
      });

      it("should treat an empty readOnly attribute as read-only", async () => {
        const { changeInputs, formio } = await renderOpenForm();

        await changeInputs({ readOnly: "" });

        await waitFor(() =>
          expect(formio.getByRole("textbox", { name: "Naam" })).toBeDisabled(),
        );
      });

      it("should build the form with the read-only state that holds once the form arrives", async () => {
        const { changeInputs, formio } = await renderFormioWrapper({
          form: undefined,
        });
        await changeInputs({ readOnly: true });

        await changeInputs({ form });

        expect(
          await formio.findByRole("textbox", { name: "Naam" }),
        ).toBeDisabled();
      });
    });

    describe("a submit in flight", () => {
      it("should lock the fields without redrawing the form, which would discard the spinner on the submit button", async () => {
        const { changeInputs, formio } = await renderFormioWrapper();
        const textbox = await formio.findByDisplayValue("fakeNaam1");

        await changeInputs({ submitPending: true });
        await waitFor(() => expect(textbox).toBeDisabled());

        expect(formio.getByRole("textbox", { name: "Naam" })).toBe(textbox);
      });

      it("should disable the submit button without redrawing it, which would discard its spinner", async () => {
        const { changeInputs, formio, user } = await renderOpenForm();
        await user.click(formio.getByRole("button", { name: "Opslaan" }));
        const submittingButton = formio.getByRole("button", {
          name: "Opslaan",
        });

        await changeInputs({ submitPending: true });
        await waitFor(() => expect(submittingButton).toBeDisabled());

        expect(formio.getByRole("button", { name: "Opslaan" })).toBe(
          submittingButton,
        );
      });

      it("should keep the submit button disabled while the submit is in flight, also after Form.io reports a change", async () => {
        const { changeInputs, formio, user, formSubmit, textbox } =
          await renderOpenForm();
        await user.type(textbox, "fakeTekst");
        await user.click(formio.getByRole("button", { name: "Opslaan" }));
        await waitFor(() => expect(formSubmit).toHaveBeenCalledTimes(1));
        await changeInputs({ submitPending: true });
        await waitFor(() =>
          expect(
            formio.getByRole("button", { name: "Opslaan" }),
          ).toBeDisabled(),
        );

        // Form.io reports a change shortly after a submit, debounced
        await sleep(300);

        expect(formio.getByRole("button", { name: "Opslaan" })).toBeDisabled();
      });

      it("should not hand over a second click on the submit button while the submit is in flight", async () => {
        const { changeInputs, formio, user, formSubmit, textbox } =
          await renderOpenForm();
        await user.type(textbox, "fakeTekst");
        await user.click(formio.getByRole("button", { name: "Opslaan" }));
        await waitFor(() => expect(formSubmit).toHaveBeenCalledTimes(1));
        await changeInputs({ submitPending: true });
        await waitFor(() =>
          expect(
            formio.getByRole("button", { name: "Opslaan" }),
          ).toBeDisabled(),
        );
        await sleep(300);

        await user.click(formio.getByRole("button", { name: "Opslaan" }));
        await sleep(300);

        expect(formSubmit).toHaveBeenCalledTimes(1);
      });

      it("should hand over a click on the submit button again once the submit settles", async () => {
        const { changeInputs, formio, user, formSubmit, textbox } =
          await renderOpenForm();
        await user.type(textbox, "fakeTekst");
        await user.click(formio.getByRole("button", { name: "Opslaan" }));
        await waitFor(() => expect(formSubmit).toHaveBeenCalledTimes(1));
        await changeInputs({ submitPending: true });
        await waitFor(() =>
          expect(
            formio.getByRole("button", { name: "Opslaan" }),
          ).toBeDisabled(),
        );
        await changeInputs({ submitPending: false });
        await waitFor(() =>
          expect(formio.getByRole("button", { name: "Opslaan" })).toBeEnabled(),
        );

        await user.click(formio.getByRole("button", { name: "Opslaan" }));

        await waitFor(() => expect(formSubmit).toHaveBeenCalledTimes(2));
      });

      it("should keep the submit button of a read-only form disabled after the submit settles", async () => {
        const { changeInputs, formio, submissionDone } =
          await renderFormWithSubmitInFlight({
            readOnly: true,
          });

        await changeInputs({ submitPending: false });
        await waitFor(() => expect(submissionDone).toHaveBeenCalledTimes(1));

        expect(formio.getByRole("button", { name: "Opslaan" })).toBeDisabled();
      });

      describe("a button that the form disables itself", () => {
        const formWithDisabledButton = {
          ...form,
          components: [
            ...form.components,
            {
              type: "button",
              key: "createDocument",
              label: "Document maken",
              action: "event",
              event: "createDocument",
              input: true,
              disabled: true,
            },
          ],
        };

        it("should stay disabled after the submit settles", async () => {
          const { changeInputs, formio } = await renderFormWithSubmitInFlight({
            form: formWithDisabledButton,
          });

          await changeInputs({ submitPending: false });
          await waitFor(() =>
            expect(
              formio.getByRole("button", { name: "Opslaan" }),
            ).toBeEnabled(),
          );

          expect(
            formio.getByRole("button", { name: "Document maken" }),
          ).toBeDisabled();
        });

        it("should not hand over a click after the submit settles", async () => {
          const { changeInputs, formio, user, createDocument } =
            await renderFormWithSubmitInFlight({
              form: formWithDisabledButton,
            });
          await changeInputs({ submitPending: false });
          await waitFor(() =>
            expect(
              formio.getByRole("button", { name: "Opslaan" }),
            ).toBeEnabled(),
          );

          await user.click(
            formio.getByRole("button", { name: "Document maken" }),
          );

          expect(createDocument).not.toHaveBeenCalled();
        });
      });

      it("should unlock the fields once the submit settles", async () => {
        const { changeInputs, formio } = await renderFormWithSubmitInFlight();

        await changeInputs({ submitPending: false });

        await waitFor(() =>
          expect(formio.getByRole("textbox", { name: "Naam" })).toBeEnabled(),
        );
      });

      it("should keep a read-only form locked after the submit settles", async () => {
        const { changeInputs, formio, submissionDone } =
          await renderFormWithSubmitInFlight({
            readOnly: true,
          });

        await changeInputs({ submitPending: false });
        await waitFor(() => expect(submissionDone).toHaveBeenCalledTimes(1));

        expect(formio.getByRole("textbox", { name: "Naam" })).toBeDisabled();
      });

      it("should report a submit that settles to Form.io as done, which confirms it on the submit button", async () => {
        const { changeInputs, formio, submissionDone, submissionError } =
          await renderFormWithSubmitInFlight();

        await changeInputs({ submitPending: false });

        expect(await formio.findByText(submitDoneMessage)).toBeInTheDocument();
        expect(submissionDone).toHaveBeenCalledTimes(1);
        expect(submissionDone).toHaveBeenCalledWith({});
        expect(submissionError).not.toHaveBeenCalled();
      });

      it("should report a submit that failed to Form.io as an error, not as done", async () => {
        const { changeInputs, formio, submissionDone, submissionError } =
          await renderFormWithSubmitInFlight();

        await changeInputs({ submitFailed: true, submitPending: false });

        expect(await formio.findByText(submitErrorMessage)).toBeInTheDocument();
        expect(formio.queryByText(submitDoneMessage)).not.toBeInTheDocument();
        expect(submissionError).toHaveBeenCalledWith(
          expect.objectContaining({ message: "submit failed" }),
        );
        expect(submissionDone).not.toHaveBeenCalled();
      });

      it("should report nothing while the submit is still running", async () => {
        const { submissionDone, submissionError } =
          await renderFormWithSubmitInFlight();

        expect(submissionDone).not.toHaveBeenCalled();
        expect(submissionError).not.toHaveBeenCalled();
      });

      it("should report nothing for a submit the form never made", async () => {
        const { submissionDone, submissionError } = await renderOpenForm();

        expect(submissionDone).not.toHaveBeenCalled();
        expect(submissionError).not.toHaveBeenCalled();
      });

      it("should report nothing when only submitFailed changes", async () => {
        const { changeInputs, formio, submissionDone, submissionError } =
          await renderOpenForm();

        await changeInputs({ submitFailed: true });
        await changeInputs({ readOnly: true });
        await waitFor(() =>
          expect(formio.getByRole("textbox", { name: "Naam" })).toBeDisabled(),
        );

        expect(submissionDone).not.toHaveBeenCalled();
        expect(submissionError).not.toHaveBeenCalled();
      });

      it("should not throw when a submit settles before Form.io has built the form", async () => {
        const { fixture, changeInputs, submissionDone } =
          await renderFormioWrapper({
            form: undefined,
            submitPending: true,
          });

        await changeInputs({ submitPending: false });

        // eslint-disable-next-line no-restricted-syntax -- waitFor swallows an error that change detection throws, and that error is what this test guards against
        expect(() => fixture.detectChanges()).not.toThrow();
        expect(submissionDone).toHaveBeenCalledTimes(1);
      });

      it("should report every submit once when the form is submitted twice", async () => {
        const { changeInputs, formio, user, submissionDone } =
          await renderFormWithSubmitInFlight();
        await changeInputs({ submitPending: false });
        await waitFor(() => expect(submissionDone).toHaveBeenCalledTimes(1));

        await user.click(formio.getByRole("button", { name: "Opslaan" }));
        await changeInputs({ submitPending: true });
        await waitFor(() =>
          expect(
            formio.getByRole("button", { name: "Opslaan" }),
          ).toBeDisabled(),
        );
        await changeInputs({ submitPending: false });

        await waitFor(() => expect(submissionDone).toHaveBeenCalledTimes(2));
      });

      it("should report a successful submit as done after a failed one", async () => {
        const { changeInputs, formio, user, submissionDone, submissionError } =
          await renderFormWithSubmitInFlight();
        await changeInputs({ submitFailed: true, submitPending: false });
        await waitFor(() => expect(submissionError).toHaveBeenCalledTimes(1));

        await user.click(formio.getByRole("button", { name: "Opslaan" }));
        await changeInputs({ submitFailed: false, submitPending: true });
        await waitFor(() =>
          expect(
            formio.getByRole("button", { name: "Opslaan" }),
          ).toBeDisabled(),
        );
        await changeInputs({ submitPending: false });

        await waitFor(() => expect(submissionDone).toHaveBeenCalledTimes(1));
        expect(submissionError).toHaveBeenCalledTimes(1);
      });

      it("should report a submit that started before the form was rendered", async () => {
        const { changeInputs, submissionDone } = await renderOpenForm({
          submitPending: true,
        });

        await changeInputs({ submitPending: false });

        await waitFor(() => expect(submissionDone).toHaveBeenCalledTimes(1));
      });

      it("should keep the fields locked when the submit settles and the form becomes read-only at the same time", async () => {
        const { changeInputs, formio, submissionDone } =
          await renderFormWithSubmitInFlight();

        await changeInputs({ readOnly: true, submitPending: false });

        await waitFor(() => expect(submissionDone).toHaveBeenCalledTimes(1));
        expect(formio.getByRole("textbox", { name: "Naam" })).toBeDisabled();
      });

      it("should unlock the fields when the submit settles and the form stops being read-only at the same time", async () => {
        const { changeInputs, formio } = await renderFormWithSubmitInFlight({
          readOnly: true,
        });

        await changeInputs({ readOnly: false, submitPending: false });

        await waitFor(() =>
          expect(formio.getByRole("textbox", { name: "Naam" })).toBeEnabled(),
        );
      });
    });
  });
});
