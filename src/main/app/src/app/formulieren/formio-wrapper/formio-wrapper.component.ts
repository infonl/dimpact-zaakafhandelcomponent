/*
 * SPDX-FileCopyrightText: 2024 Dimpact, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  AfterViewInit,
  booleanAttribute,
  Component,
  computed,
  DestroyRef,
  DOCUMENT,
  effect,
  ElementRef,
  EventEmitter,
  inject,
  input,
  OnInit,
  output,
  signal,
  untracked,
  viewChild,
  ViewEncapsulation,
} from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import {
  ExtendedComponentSchema,
  Formio,
  FormioAppConfig,
  FormioBaseComponent,
  FormioComponent,
  FormioHookOptions,
  FormioModule,
} from "@formio/angular";
import { catchError, from, of, ReplaySubject, switchMap } from "rxjs";
import { GeneratedType } from "../../shared/utils/generated-types";
import { FormioCustomFunctions } from "../formio-custom-functions/formio-custom-functions";
import { FormioBootstrapLoaderService } from "./formio-bootstrap-loader.service";
import { FORMIO_NL_TRANSLATIONS } from "./formio-wrapper.i18n-translations.nl";

const SELF_HOSTED_FORMIO_LIBRARIES_URL = "/assets/vendor/formio";

// The Content Security Policy of ZAC blocks the CDN of Form.io, so the scripts, styles and time zone data that
// Form.io loads at runtime come from ZAC itself. Formio.cdn is global, so this runs once, when this chunk loads.
// The declaration of Formio in @formio/js does not resolve, so the type of cdn is stated here.
(Formio as { cdn: { setBaseUrl(url: string): void } }).cdn.setBaseUrl(
  SELF_HOSTED_FORMIO_LIBRARIES_URL,
);

@Component({
  selector: "zac-formio-wrapper",
  imports: [FormioModule],
  standalone: true,
  templateUrl: "./formio-wrapper.component.html",
  styleUrl: "./formio-wrapper.component.less",
  providers: [
    {
      provide: FormioAppConfig,
      useValue: {
        appUrl: window.location.origin,
        apiUrl: window.location.origin,
      },
    },
  ],
  encapsulation: ViewEncapsulation.ShadowDom,
  host: { "(click)": "onClickInside($event)" },
})
export class FormioWrapperComponent implements OnInit, AfterViewInit {
  private readonly elementRef = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly document = inject(DOCUMENT);
  private readonly bootstrapLoader = inject(FormioBootstrapLoaderService);
  private readonly customFunctions = inject(FormioCustomFunctions);
  private readonly destroyRef = inject(DestroyRef);

  readonly form = input<unknown>();
  readonly zaak = input<GeneratedType<"RestZaak">>();
  readonly taak = input<GeneratedType<"RestTask">>();
  readonly options = input<FormioHookOptions>();
  readonly readOnly = input.required<boolean, unknown>({
    transform: booleanAttribute,
  });
  readonly submitPending = input.required<boolean, unknown>({
    transform: booleanAttribute,
  });
  readonly submitFailed = input(false, { transform: booleanAttribute });
  readonly formSubmit = output<FormioSubmitEvent>();
  readonly formChange = output<FormioChangeEvent>();
  readonly createDocument = output<FormioCustomEvent>();

  // Form.io's `submitDone` and `error` inputs subscribe to an EventEmitter, so these cannot be outputs.
  readonly submissionDone = new EventEmitter<object>();
  readonly submissionError = new EventEmitter<FormioSubmitError>();

  onClickInside(event: MouseEvent) {
    const path = event.composedPath();
    const isClickInsideChoicesWidget = path.some(
      (target) =>
        target instanceof Element && target.classList.contains("choices"),
    );
    if (isClickInsideChoicesWidget) {
      event.stopPropagation();
    }
  }

  readonly formioComponent = viewChild(FormioComponent);

  protected readonly stylesLoaded = signal(false);

  private static activeElementPatched = false;
  private readonly rebuild$ = new ReplaySubject<void>(1);
  protected readonly evalContext = signal<Record<string, unknown>>({});
  protected readonly evalContextReady = signal(false);
  protected readonly submission = computed(() => ({
    data: this.taak()?.taakdata ?? {},
  }));
  private evalContextSource?: {
    form: unknown;
    zaak?: GeneratedType<"RestZaak">;
  };
  private redrawDeferred = false;
  private wasSubmitPending = false;

  constructor() {
    effect(() => {
      const form = this.form();
      const zaak = this.zaak();
      this.taak();
      untracked(() => {
        // Not for `taak`: a rebuild tears the open form down, losing what the user typed.
        if (
          !this.evalContextSource ||
          this.evalContextSource.form !== form ||
          this.evalContextSource.zaak !== zaak
        ) {
          this.evalContextSource = { form, zaak };
          this.rebuild$.next();
        } else {
          this.refreshTaakInContext();
        }
      });
    });

    effect(() => {
      this.readOnly();
      untracked(() => this.applyReadOnly());
    });

    effect(() => {
      const submitPending = this.submitPending();
      untracked(() => this.followSubmit(submitPending));
    });
  }

  ngOnInit() {
    this.rebuild$
      .pipe(
        switchMap(() => {
          this.evalContextReady.set(false);
          const source = from(
            this.customFunctions.prepareFormContext(
              this.form(),
              this.taak()?.taakdata ?? {},
              this.zaak(),
              this.taak(),
            ),
          );
          return source.pipe(
            catchError((error) => {
              console.error("Failed to build form eval context:", error);
              return of({});
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((evalContext: Record<string, unknown>) => {
        this.evalContext.set(evalContext);
        this.evalContextReady.set(true);
      });

    void this.loadBootstrapStyles().then(() => this.stylesLoaded.set(true));
  }

  ngAfterViewInit() {
    if (FormioWrapperComponent.activeElementPatched) return;

    // Getting the document.activeElement from the Shadow DOM - Date field text-mask relies on this to determine if the input is focused
    const activeElementDescriptor = Object.getOwnPropertyDescriptor(
      Document.prototype,
      "activeElement",
    );
    if (!activeElementDescriptor?.get) return;

    const ownerDocument = this.document;
    Object.defineProperty(ownerDocument, "activeElement", {
      get() {
        let element = activeElementDescriptor.get?.call(
          ownerDocument,
        ) as Element | null;
        while (element?.shadowRoot?.activeElement) {
          element = element.shadowRoot.activeElement;
        }
        return element;
      },
      configurable: true,
    });
    FormioWrapperComponent.activeElementPatched = true;
  }

  private refreshTaakInContext() {
    this.evalContext.update((evalContext) => ({
      ...evalContext,
      taak: this.customFunctions.asContextValue(this.taak(), "taak"),
    }));

    const webform = this.formioComponent()?.formio as FormioWebform | undefined;
    if (!webform) return;
    // Form.io captured the context when it built the form, hence the webform's own copy.
    webform.options.evalContext = this.evalContext();

    // A redraw rebuilds the submit button, which would discard the spinner of a submit in flight.
    if (this.submitPending()) {
      this.redrawDeferred = true;
      return;
    }
    void webform.redraw();
  }

  // Form.io reads `readOnly` while building only, and its components render from `disabled` - hence both.
  private applyReadOnly() {
    const webform = this.formioComponent()?.formio as FormioWebform | undefined;
    if (!webform) return;

    webform.options.readOnly = this.readOnly();
    webform.everyComponent((component) => {
      component.options.readOnly = this.readOnly();
      component.disabled = this.readOnly();
    });
    void webform.redraw();
  }

  private followSubmit(submitPending: boolean) {
    // Form.io keeps the submit button spinning until it hears the outcome, and paints it green on
    // `submitDone` - so a failed submit has to be reported as an error instead.
    if (this.wasSubmitPending && !submitPending) {
      if (this.submitFailed()) {
        // Form.io renders its own translated `submitError` text, so this message is not displayed -
        // it only has to be a non-empty error for Form.io to mark the button as failed.
        this.submissionError.emit({ message: "submit failed" });
      } else {
        this.submissionDone.emit({});
      }
    }
    this.wasSubmitPending = submitPending;

    this.applySubmitPending();
    if (!submitPending && this.redrawDeferred) {
      this.redrawDeferred = false;
      void (
        this.formioComponent()?.formio as FormioWebform | undefined
      )?.redraw();
    }
  }

  /**
   * Locks the fields and the buttons while a submit is in flight. Deliberately does not redraw: a redraw rebuilds
   * the submit button and throws away the spinner Form.io is showing for this very submit.
   */
  private applySubmitPending() {
    const webform = this.formioComponent()?.formio as FormioWebform | undefined;
    if (!webform) return;

    const disabled = this.readOnly() || this.submitPending();
    webform.everyComponent((component) => {
      // Select and Tags override this setter to disable their Choices widget too.
      component.disabled = disabled;
      // Other components only stamp `disabled` onto the DOM while rendering, so push it onto the inputs.
      component.refs?.input?.forEach((input) =>
        component.setDisabled(input, disabled),
      );
      // A button keeps its element apart. Form.io works its disabled state out again on every change, from
      // `options.disabled` among others but not from a submit in flight, so the lock goes there too. Reading the
      // state back keeps a button disabled that the form disables itself, once the submit settles.
      if (component.refs?.button) {
        component.options.disabled = {
          ...component.options.disabled,
          [component.key]: disabled,
        };
        component.disabled = component.shouldDisabled;
        component.setDisabled(component.refs.button, component.shouldDisabled);
      }
    });
  }

  private async loadBootstrapStyles(): Promise<void> {
    const shadowRoot = this.elementRef.nativeElement.shadowRoot;
    if (!shadowRoot) return;

    try {
      const sheet = await this.bootstrapLoader.getBootstrapStyleSheet();
      shadowRoot.adoptedStyleSheets = [sheet, ...shadowRoot.adoptedStyleSheets];
    } catch (error) {
      // Allow form to render without Bootstrap styles
      console.error("Failed to load Bootstrap CSS:", error);
    }
  }

  onSubmit(event: object) {
    this.formSubmit.emit(event as FormioSubmitEvent);
  }

  onChange(event: object) {
    // Filter out form.io change events that do not contain data
    if ("data" in event && event.data)
      this.formChange.emit(event as FormioChangeEvent);
  }

  onFormioReady(formioBaseComponent: FormioBaseComponent) {
    const isDutch = navigator.language.toLowerCase().startsWith("nl");
    const formio = formioBaseComponent.formio as FormioInstance | undefined;
    if (!formio) {
      console.error(
        "Cannot load NL translations: formio instance is not available",
      );
      return;
    }
    formio.addLanguage("nl", FORMIO_NL_TRANSLATIONS, isDutch);
  }

  onCustomEvent(event: object) {
    if (this.isCreateDocumentEvent(event)) {
      this.createDocument.emit(event);
    }
  }

  private isCreateDocumentEvent(event: object): event is FormioCustomEvent {
    return "type" in event && event.type === "createDocument";
  }
}

/** `@formio/angular` types the live form instance as `any`. */
type FormioWebform = {
  options: { readOnly?: boolean; evalContext?: Record<string, unknown> };
  everyComponent(callback: (component: FormioLiveComponent) => void): void;
  redraw(): Promise<void>;
};

type FormioInstance = {
  addLanguage(
    code: string,
    translations: typeof FORMIO_NL_TRANSLATIONS,
    active: boolean,
  ): void;
};

type FormioLiveComponent = {
  key: string;
  options: { readOnly?: boolean; disabled?: Record<string, boolean> };
  disabled: boolean;
  readonly shouldDisabled: boolean;
  refs?: { input?: HTMLElement[]; button?: HTMLElement };
  setDisabled(element: HTMLElement, disabled: boolean): void;
};

export type FormioCustomEvent = {
  type: string;
  component: ExtendedComponentSchema;
  data: Record<string, string>;
  event?: Event;
};

export type FormioSubmitError = {
  message: string;
};

export type FormioSubmitEvent = {
  data: Record<string, string>;
  state: string;
};

export type FormioChangeEvent = {
  data: Record<string, string>;
};
