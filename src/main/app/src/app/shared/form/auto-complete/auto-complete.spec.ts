/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FormControl, FormGroup, Validators } from "@angular/forms";
import { MatFormField, SubscriptSizing } from "@angular/material/form-field";
import { By } from "@angular/platform-browser";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ZacAutoComplete } from "./auto-complete";

type TestOption = {
  id: number;
  name: string;
};

type TestForm = {
  option: FormControl<TestOption | null>;
};

type DisplayValue = keyof TestOption | ((option: TestOption) => string);

const testOptions: TestOption[] = [
  { id: 1, name: "Alpha" },
  { id: 2, name: "Beta" },
  { id: 3, name: "Gamma" },
];

const createTestForm = () =>
  new FormGroup<TestForm>({
    option: new FormControl<TestOption | null>(null),
  });

const renderAutoComplete = async (
  inputs: {
    form?: FormGroup<TestForm>;
    label?: string;
    readonly?: boolean;
    optionDisplayValue?: DisplayValue;
    subscriptSizing?: SubscriptSizing;
  } = {},
) => {
  const form = inputs.form ?? createTestForm();
  const { fixture } = await render(
    ZacAutoComplete<TestForm, keyof TestForm, TestOption, DisplayValue>,
    {
      inputs: { key: "option", options: testOptions, ...inputs, form },
      providers: [provideTranslateService()],
    },
  );
  const formField = fixture.debugElement.query(By.directive(MatFormField))
    .componentInstance as MatFormField;
  return {
    component: fixture.componentInstance,
    form,
    formField,
    user: userEvent.setup(),
  };
};

const combobox = () => screen.getByRole("combobox");

describe(ZacAutoComplete.name, () => {
  describe("Basic rendering", () => {
    it("should name the field after its key", async () => {
      await renderAutoComplete();

      expect(combobox()).toHaveAccessibleName("Option");
    });

    it("should render the text input", async () => {
      await renderAutoComplete();

      expect(combobox()).toHaveAttribute("type", "text");
    });

    it("should show search icon button when no value is set", async () => {
      await renderAutoComplete();

      expect(screen.getByRole("button")).toHaveTextContent("search");
    });
  });

  describe("subscript sizing", () => {
    it("should keep a fixed hint height by default, so the fields of a form stay aligned", async () => {
      const { formField } = await renderAutoComplete();

      expect(formField.subscriptSizing).toBe("fixed");
    });

    it("should let a long hint grow the field when asked, so the hint does not run under the next field", async () => {
      const { formField } = await renderAutoComplete({
        subscriptSizing: "dynamic",
      });

      expect(formField.subscriptSizing).toBe("dynamic");
    });
  });

  describe("Label display", () => {
    it("should display custom label when provided", async () => {
      await renderAutoComplete({ label: "Mijn optie" });

      expect(combobox()).toHaveAccessibleName("Mijn optie");
    });
  });

  describe("Autocomplete options", () => {
    it("should show all options when the panel opens", async () => {
      const { user } = await renderAutoComplete({ optionDisplayValue: "name" });

      await user.click(combobox());

      expect(screen.getAllByRole("option")).toHaveLength(testOptions.length);
    });

    it("should filter options based on typed text", async () => {
      const { user } = await renderAutoComplete({ optionDisplayValue: "name" });

      await user.type(combobox(), "Alp");

      expect(screen.getByRole("option")).toHaveAccessibleName("Alpha");
    });

    it("should show all options when input is cleared after typing", async () => {
      const { user } = await renderAutoComplete({ optionDisplayValue: "name" });
      await user.type(combobox(), "Alp");
      expect(screen.getAllByRole("option")).toHaveLength(1);

      await user.clear(combobox());

      expect(screen.getAllByRole("option")).toHaveLength(testOptions.length);
    });
  });

  describe("Clear button", () => {
    it("should not show clear button when no value is set", async () => {
      await renderAutoComplete({ optionDisplayValue: "name" });

      expect(screen.getByRole("button")).not.toHaveTextContent("clear");
    });
  });

  describe("Disabled state", () => {
    it("should disable the control when readonly is true", async () => {
      const { form } = await renderAutoComplete({ readonly: true });

      expect(form.controls.option.disabled).toBe(true);
    });
  });

  describe("Validation errors", () => {
    it("should show error when field is required and touched with no value", async () => {
      const form = createTestForm();
      form.controls.option.addValidators(Validators.required);
      form.controls.option.markAsTouched();
      form.controls.option.updateValueAndValidity();
      await renderAutoComplete({ form });

      expect(combobox()).toBeInvalid();
      expect(screen.getByText("validators.required")).toBeInTheDocument();
    });
  });

  describe("reset()", () => {
    it("should clear the form control value and reset filtered options", async () => {
      const form = createTestForm();
      form.controls.option.setValue(testOptions[0]);
      const { component } = await renderAutoComplete({
        form,
        optionDisplayValue: "name",
      });

      component.reset();

      expect(form.controls.option.value).toBeNull();
      expect(component["filteredOptions"]()).toEqual(testOptions);
    });
  });
});
