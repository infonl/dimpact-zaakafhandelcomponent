/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import {
  booleanAttribute,
  Component,
  computed,
  effect,
  inject,
  input,
  OnDestroy,
  SecurityContext,
} from "@angular/core";
import {
  AbstractControl,
  ReactiveFormsModule,
  Validators,
} from "@angular/forms";
import { MatError, MatHint, MatLabel } from "@angular/material/form-field";
import { DomSanitizer } from "@angular/platform-browser";
import { TranslatePipe } from "@ngx-translate/core";
import { Editor, NgxEditorModule, toHTML, Toolbar } from "ngx-editor";
import { Schema } from "prosemirror-model";
import { Plugin } from "prosemirror-state";
import { CapitalizeFirstLetterPipe } from "../../pipes/capitalizeFirstLetter.pipe";
import { CustomValidators } from "../../validators/customValidators";
import { SingleInputFormField } from "../BaseFormField";
import { FormHelper } from "../helpers";
import { VariabelenKiesMenuComponent } from "./variabelen-kies-menu/variabelen-kies-menu.component";

const plainTextSchema = new Schema({
  nodes: {
    doc: { content: "text*" },
    paragraph: {
      content: "text*",
      group: "block",
      parseDOM: [{ tag: "p" }],
      toDOM: () => ["p", 0],
    },
    text: {},
  },
  marks: {},
});

// ngx-editor starts an empty value as a paragraph without checking the schema, which would put a <p> in the value.
const unwrapParagraphs = new Plugin({
  appendTransaction: (_transactions, _oldState, { doc, schema, tr }) => {
    if (doc.children.every((node) => node.isText)) return null;

    const text = doc.textContent;
    return tr.replaceWith(0, doc.content.size, text ? schema.text(text) : []);
  },
});

@Component({
  selector: "zac-html-editor",
  imports: [
    CapitalizeFirstLetterPipe,
    MatError,
    MatHint,
    MatLabel,
    NgxEditorModule,
    ReactiveFormsModule,
    TranslatePipe,
    VariabelenKiesMenuComponent,
  ],
  standalone: true,
  templateUrl: "./html-editor.html",
  styleUrl: "./html-editor.less",
})
export class ZacHtmlEditor<
  Form extends Record<string, AbstractControl>,
  Key extends keyof Form,
  Option extends Form[Key]["value"] = string | null,
>
  extends SingleInputFormField<Form, Key, Option>
  implements OnDestroy
{
  private readonly domSanitizer = inject(DomSanitizer);

  readonly isPlainText = input(false, { transform: booleanAttribute });
  protected readonly toolbar = input<Toolbar>([
    ["bold", "italic", "underline"],
    ["blockquote"],
    ["ordered_list", "bullet_list"],
    [{ heading: ["h1", "h2", "h3", "h4", "h5", "h6"] }],
    ["link", "image"],
    ["text_color", "background_color"],
    ["align_left", "align_center", "align_right", "align_justify"],
    [],
  ]);

  protected readonly computedToolbar = computed(() =>
    this.isPlainText() ? [] : this.toolbar(),
  );

  readonly variables = input<string[]>([]);

  protected readonly editor = computed(() => {
    if (!this.isPlainText()) return new Editor();

    return new Editor({
      keyboardShortcuts: false,
      inputRules: false,
      schema: plainTextSchema,
      plugins: [unwrapParagraphs],
    });
  });

  protected readonly maxlength = computed(() =>
    FormHelper.getValidatorValue("maxLength", this.control() ?? null),
  );

  constructor() {
    super();

    effect(() => {
      if (!this.isPlainText()) return;
      const control = this.control();
      control?.setValue(this.sanitizeInput(control.value ?? null));
    });

    effect(() => {
      const control = this.control();
      if (!control) return;

      if (!control.hasValidator(Validators.required)) return;

      if (!control.hasValidator(CustomValidators.nonEmptyHtmlElement)) {
        control.addValidators(CustomValidators.nonEmptyHtmlElement);
      }
    });

    // ngx-editor does not report a value set by code back to the form, so HTML in it would stay in the value.
    effect((onCleanup) => {
      if (!this.isPlainText()) return;

      const subscription = this.editor().valueChanges.subscribe((jsonDoc) => {
        const control = this.control();
        const text = toHTML(jsonDoc, plainTextSchema);
        if (!control || (control.value ?? "") === text) return;

        control.setValue(text as Option, { emitModelToViewChange: false });
      });
      onCleanup(() => subscription.unsubscribe());
    });
  }

  override ngOnDestroy() {
    this.editor().destroy();
    super.ngOnDestroy();
  }

  private sanitizeInput(value?: string | null) {
    return this.domSanitizer.sanitize(
      SecurityContext.HTML,
      value ?? null,
    ) as Option | null;
  }
}
