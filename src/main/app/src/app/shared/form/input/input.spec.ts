/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators,
} from "@angular/forms";
import { MatFormFieldModule } from "@angular/material/form-field";
import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ZacInput } from "./input";

type TestForm = {
  name: FormControl<string | null>;
  age: FormControl<number | null>;
  email: FormControl<string | null>;
  description: FormControl<string | null>;
};

type TestInputs = {
  form?: FormGroup<TestForm>;
  key?: keyof TestForm;
  label?: string;
  type?: "text" | "number" | "digits";
  readonly?: boolean;
  displayValue?: () => string;
};

const createTestForm = () =>
  new FormGroup<TestForm>({
    name: new FormControl<string | null>(null),
    age: new FormControl<number | null>(null),
    email: new FormControl<string | null>(null),
    description: new FormControl<string | null>(null),
  });

const renderInput = async (
  inputs: TestInputs = {},
  translations: Record<string, string> = {},
) => {
  const form = inputs.form ?? createTestForm();
  const { rerender } = await render(
    ZacInput<TestForm, keyof TestForm, string | number | null, () => string>,
    {
      inputs: { key: "name", ...inputs, form },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        const translateService = testBed.inject(TranslateService);
        translateService.setTranslation("en", translations);
        translateService.use("en");
      },
    },
  );
  return { form, rerender, user: userEvent.setup() };
};

const textInput = () => screen.getByRole("textbox");
const numberInput = () => screen.getByRole("spinbutton");

describe(ZacInput.name, () => {
  describe("Basic functionality", () => {
    it("should display the input field", async () => {
      await renderInput();

      expect(textInput()).toBeInTheDocument();
    });

    it("should name the input after its key", async () => {
      await renderInput();

      expect(textInput()).toHaveAccessibleName("Name");
    });

    it("should bind to the form control", async () => {
      const { form, user } = await renderInput();

      await user.type(textInput(), "John Doe");

      expect(form.controls.name.value).toBe("John Doe");
    });

    it("should update the input when form control value changes", async () => {
      const { form } = await renderInput();

      form.controls.name.setValue("Jane Doe");

      expect(await screen.findByDisplayValue("Jane Doe")).toBe(textInput());
    });
  });

  describe("Label display", () => {
    const translations = { name: "Test field label" };

    it("should display translated key as label when no label is provided", async () => {
      await renderInput({}, translations);

      expect(textInput()).toHaveAccessibleName("Test field label");
    });

    it("should display custom label when provided", async () => {
      await renderInput({ label: "Custom Name Label" }, translations);

      expect(textInput()).toHaveAccessibleName("Custom Name Label");
    });
  });

  describe("Input types", () => {
    it("should default to text type", async () => {
      await renderInput();

      expect(textInput()).toHaveAttribute("type", "text");
    });

    it("should set number type when specified", async () => {
      await renderInput({ key: "age", type: "number" });

      expect(numberInput()).toHaveAttribute("type", "number");
    });

    it("should automatically set number type when min validators are present", async () => {
      const form = createTestForm();
      form.controls.age.addValidators(Validators.min(0));
      await renderInput({ form, key: "age" });

      expect(numberInput()).toHaveAttribute("type", "number");
    });

    it("should automatically set number type when max validators are present", async () => {
      const form = createTestForm();
      form.controls.age.addValidators(Validators.max(0));
      await renderInput({ form, key: "age" });

      expect(numberInput()).toHaveAttribute("type", "number");
    });
  });

  describe("Validation", () => {
    it("should apply maxlength constraint", async () => {
      const form = createTestForm();
      form.controls.name.addValidators(Validators.maxLength(10));
      const { user } = await renderInput({ form });

      await user.type(textInput(), "This is too long for the maxlength");

      expect(textInput()).toHaveValue("This is to");
      expect(form.controls.name.value).toBe("This is to");
    });

    it("rejects a value of only spaces when the field is required", async () => {
      const form = createTestForm();
      form.controls.name.addValidators(Validators.required);
      const { user } = await renderInput({ form });

      await user.type(textInput(), "   ");

      expect(form.controls.name.errors).toEqual({ required: true });
    });

    it("accepts a value of only spaces when the field is optional", async () => {
      const { form, user } = await renderInput();

      await user.type(textInput(), "   ");

      expect(form.controls.name.value).toBe("   ");
      expect(form.controls.name.errors).toBeNull();
    });

    it("rejects a value of only spaces after its validators are replaced by required", async () => {
      const { form, user } = await renderInput();
      await user.type(textInput(), "   ");

      form.controls.name.setValidators([Validators.required]);
      form.controls.name.updateValueAndValidity();

      await waitFor(() =>
        expect(form.controls.name.errors).toEqual({ required: true }),
      );
    });

    it("accepts a value of only spaces once the field is no longer required", async () => {
      const form = createTestForm();
      form.controls.name.addValidators(Validators.required);
      const { user } = await renderInput({ form });

      form.controls.name.removeValidators(Validators.required);
      await user.type(textInput(), "   ");

      expect(form.controls.name.errors).toBeNull();
    });

    it("should apply min/max constraints for number inputs", async () => {
      const form = createTestForm();
      form.controls.age.addValidators([Validators.min(0), Validators.max(120)]);
      const { user } = await renderInput({ form, key: "age", type: "number" });

      await user.type(numberInput(), "150");

      expect(numberInput()).toHaveAttribute("min", "0");
      expect(numberInput()).toHaveAttribute("max", "120");
      expect(form.controls.age.value).toBe(150);
      expect(form.controls.age.errors).toEqual({
        max: { max: 120, actual: 150 },
      });
    });
  });

  describe("Value type", () => {
    it("writes a number to a control with a min or max validator", async () => {
      const form = createTestForm();
      form.controls.age.addValidators(Validators.min(0));
      const { user } = await renderInput({ form, key: "age" });

      await user.type(numberInput(), "42");

      expect(form.controls.age.value).toBe(42);
    });

    it("keeps the leading zeros of an identifier of type digits, also with a min or max validator", async () => {
      const form = createTestForm();
      form.controls.name.addValidators(Validators.max(9999));
      const { user } = await renderInput({ form, type: "digits" });

      await user.type(numberInput(), "0344");

      expect(form.controls.name.value).toBe("0344");
    });

    it("can clear a number, also when it is 0", async () => {
      const { form, user } = await renderInput({ key: "age", type: "number" });
      await user.type(numberInput(), "0");
      expect(form.controls.age.value).toBe(0);

      await user.click(screen.getByRole("button"));

      expect(form.controls.age.value).toBeNull();
    });
  });

  describe("Readonly mode", () => {
    it("should be editable by default", async () => {
      await renderInput();

      expect(textInput()).not.toHaveAttribute("readonly");
    });

    it("should be readonly when readonly input is true", async () => {
      await renderInput({ readonly: true });

      expect(textInput()).toHaveAttribute("readonly");
    });

    it("should be readonly when displayValue is set", async () => {
      await renderInput({ displayValue: () => "name" });

      expect(textInput()).toHaveAttribute("readonly");
    });
  });

  describe("Display value functionality", () => {
    it("should hide input when displayValue is set", async () => {
      await renderInput({ displayValue: () => "name" });

      expect(textInput()).toHaveClass("hide-gt-xs");
    });
  });

  describe("Clear button", () => {
    it("should show clear button when input has value and is not readonly", async () => {
      const { user } = await renderInput();

      await user.type(textInput(), "Test value");

      expect(screen.getByRole("button")).toHaveTextContent("clear");
    });

    it("should not show clear button when input is empty", async () => {
      await renderInput();

      expect(screen.queryByRole("button")).not.toBeInTheDocument();
    });

    it("should not show clear button when input is readonly", async () => {
      const form = createTestForm();
      form.controls.name.setValue("Test value");
      await renderInput({ form, readonly: true });

      expect(screen.queryByRole("button")).not.toBeInTheDocument();
    });

    it("should clear the input when clear button is clicked", async () => {
      const { form, user } = await renderInput();
      await user.type(textInput(), "Test value");

      await user.click(screen.getByRole("button"));

      expect(form.controls.name.value).toBeNull();
    });
  });

  describe("Input event handling", () => {
    it("should reset control to null when text input is cleared", async () => {
      const { form, user } = await renderInput();
      await user.type(textInput(), "Test value");

      await user.clear(textInput());

      expect(form.controls.name.value).toBeNull();
    });

    it("should reset control to null when number input is cleared", async () => {
      const { form, user } = await renderInput({ key: "age", type: "number" });
      await user.type(numberInput(), "123");
      expect(form.controls.age.value).toBe(123);

      await user.clear(numberInput());

      expect(form.controls.age.value).toBeNull();
    });
  });

  describe("Character counter", () => {
    it("should show character counter when maxlength is set", async () => {
      const form = createTestForm();
      form.controls.description.addValidators(Validators.maxLength(100));
      const { user } = await renderInput({ form, key: "description" });

      await user.type(textInput(), "Test description");

      expect(screen.getByText("16 / 100")).toBeInTheDocument();
    });

    it("should not show character counter when maxlength is not set", async () => {
      const { user } = await renderInput({ key: "description" });

      await user.type(textInput(), "Test description");

      expect(screen.queryByText(/\d+ \/ \d+/)).not.toBeInTheDocument();
    });
  });

  describe("Error messages", () => {
    it("should display error message when form control has errors", async () => {
      const form = createTestForm();
      form.controls.email.addValidators(Validators.required);
      form.controls.email.markAsTouched();
      form.controls.email.updateValueAndValidity();
      await renderInput({ form, key: "email" });

      expect(textInput()).toBeInvalid();
      expect(screen.getByText("validators.required")).toBeInTheDocument();
    });

    it("should not display error message when form control has no errors", async () => {
      await renderInput({ key: "email" });

      expect(textInput()).toBeValid();
      expect(screen.queryByText(/^validators\./)).not.toBeInTheDocument();
    });
  });

  describe("Content projection", () => {
    const renderWithContent = (content: string) =>
      render(`<zac-input [form]="form" key="name">${content}</zac-input>`, {
        imports: [ZacInput, ReactiveFormsModule, MatFormFieldModule],
        providers: [provideTranslateService()],
        componentProperties: { form: createTestForm() },
      });

    it("should project mat-label content", async () => {
      await renderWithContent("<mat-label>Projected label</mat-label>");

      expect(textInput()).toHaveAccessibleName("Projected label");
    });

    it("should project mat-hint content", async () => {
      await renderWithContent("<mat-hint>Projected hint</mat-hint>");

      expect(screen.getByText("Projected hint")).toBeInTheDocument();
    });

    it("should project suffix content", async () => {
      await renderWithContent(`<button type="button">Zoeken</button>`);

      expect(
        screen.getByRole("button", { name: "Zoeken" }),
      ).toBeInTheDocument();
    });
  });
});
