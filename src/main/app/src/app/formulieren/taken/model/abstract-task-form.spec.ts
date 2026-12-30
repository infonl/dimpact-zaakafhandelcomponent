/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component } from "@angular/core";
import { DeferBlockBehavior } from "@angular/core/testing";
import { FormBuilder, FormGroup } from "@angular/forms";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, within } from "@testing-library/angular";
import { of } from "rxjs";
import { fromPartial } from "../../../../test-helpers";
import { ZacComposedForm } from "../../../shared/form/composed-form/composed-form.component";
import { FormField } from "../../../shared/form/composed-form/form-field.types";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { AbstractTaskForm } from "./abstract-task-form";

class TestForm extends AbstractTaskForm {
  requestForm(_zaak: GeneratedType<"RestZaak">): FormField[] {
    return [
      {
        type: "input",
        key: "inputField",
        label: "input-label",
        control: this.formBuilder.control(""),
      },
      {
        type: "textarea",
        key: "textareaField",
        label: "textarea-label",
        control: this.formBuilder.control(""),
      },
      {
        type: "date",
        key: "dateField",
        label: "date-label",
        control: this.formBuilder.control(null),
      },
      {
        type: "select",
        key: "selectField",
        label: "select-label",
        options: [{ key: "a", value: "Option A" }],
        control: this.formBuilder.control(null),
      },
      {
        type: "radio",
        key: "radioField",
        label: "radio-label",
        options: ["option-1", "option-2"],
        control: this.formBuilder.control(null),
      },
      {
        type: "checkbox",
        key: "checkboxField",
        label: "checkbox-label",
        control: this.formBuilder.control(false),
      },
      {
        type: "auto-complete",
        key: "autoCompleteField",
        label: "auto-complete-label",
        options: [{ id: "1", naam: "User A" }],
        control: this.formBuilder.control(null),
      },
      {
        type: "documents",
        key: "documentsField",
        label: "documents-label",
        options: of([]),
      },
      {
        type: "html-editor",
        key: "htmlEditorField",
        label: "html-editor-label",
        variables: [],
        control: this.formBuilder.control("<p>some html</p>"),
      },
      {
        type: "plain-text",
        key: "plainTextField",
        label: "plain-text-label",
        control: this.formBuilder.control("some text"),
      },
      {
        type: "input",
        key: "hiddenField",
        label: "hidden-label",
        hidden: true,
        control: this.formBuilder.control("hidden-value"),
      },
    ];
  }

  handleForm(
    _taak: GeneratedType<"RestTask">,
  ): Promise<FormField[]> | FormField[] {
    return [];
  }
}

@Component({
  imports: [ZacComposedForm],
  template: `<zac-composed-form [form]="form" [fields]="fields" />`,
})
class TestFormHostComponent {
  protected readonly fields = new TestForm().requestForm(
    fromPartial<GeneratedType<"RestZaak">>({ uuid: "zaak-uuid" }),
  );
  protected readonly form = new FormGroup(
    Object.fromEntries(
      this.fields.map(({ key, control }) => [
        key,
        control ?? new FormBuilder().control(null),
      ]),
    ),
  );
}

describe(AbstractTaskForm.name, () => {
  const renderRequestForm = () =>
    render(TestFormHostComponent, {
      providers: [provideTranslateService()],
      deferBlockBehavior: DeferBlockBehavior.Playthrough,
    });

  describe("requestForm rendering", () => {
    it("should render an input field", async () => {
      await renderRequestForm();

      expect(
        screen.getByRole("textbox", { name: "Input-label" }),
      ).toHaveAttribute("type", "text");
    });

    it("should render a textarea field", async () => {
      await renderRequestForm();

      expect(
        screen.getByRole("textbox", { name: "Textarea-label" }),
      ).toBeInstanceOf(HTMLTextAreaElement);
    });

    it("should render a date field", async () => {
      await renderRequestForm();

      expect(screen.getByLabelText("Date-label")).toHaveAttribute(
        "type",
        "date",
      );
    });

    it("should render a select field", async () => {
      await renderRequestForm();

      expect(
        screen.getByRole("combobox", { name: /Select-label/ }),
      ).toBeInTheDocument();
    });

    it("should render a radio group", async () => {
      await renderRequestForm();

      const radioGroup = screen.getByRole("radiogroup");

      expect(
        within(radioGroup).getByRole("radio", { name: "option-1" }),
      ).toBeInTheDocument();
      expect(
        within(radioGroup).getByRole("radio", { name: "option-2" }),
      ).toBeInTheDocument();
    });

    it("should render a checkbox", async () => {
      await renderRequestForm();

      expect(
        screen.getByRole("checkbox", { name: "Checkbox-label" }),
      ).toBeInTheDocument();
    });

    it("should render an auto-complete field", async () => {
      await renderRequestForm();

      expect(
        screen.getByRole("combobox", { name: "Auto-complete-label" }),
      ).toHaveAttribute("aria-autocomplete", "list");
    });

    it("should render a documents field", async () => {
      await renderRequestForm();

      expect(screen.getByText("documents-label")).toBeInTheDocument();
      expect(screen.getByRole("table")).toBeInTheDocument();
    });

    it("should render an html-editor field", async () => {
      await renderRequestForm();

      expect(await screen.findByText("Html-editor-label")).toBeInTheDocument();
      expect(screen.getByText("some html")).toBeInTheDocument();
    });

    it("should render a plain-text field", async () => {
      await renderRequestForm();

      expect(screen.getByText("plain-text-label")).toBeInTheDocument();
      expect(screen.getByText("some text")).toBeInTheDocument();
    });

    it("should not render hidden fields", async () => {
      await renderRequestForm();

      expect(screen.queryByText(/hidden-label/i)).not.toBeInTheDocument();
      expect(
        screen.queryByDisplayValue("hidden-value"),
      ).not.toBeInTheDocument();
    });
  });
});
