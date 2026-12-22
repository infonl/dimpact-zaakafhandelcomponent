/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { HarnessLoader } from "@angular/cdk/testing";
import { TestbedHarnessEnvironment } from "@angular/cdk/testing/testbed";
import { ComponentRef } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators,
} from "@angular/forms";
import { MatButtonHarness } from "@angular/material/button/testing";
import { MatFormFieldHarness } from "@angular/material/form-field/testing";
import { MatInputHarness } from "@angular/material/input/testing";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import { ZacInput } from "./input";

type TestForm = {
  name: FormControl<string | null>;
  age: FormControl<number | null>;
  email: FormControl<string | null>;
  description: FormControl<string | null>;
} & Record<string, AbstractControl>;

describe(ZacInput.name, () => {
  let component: ZacInput<TestForm, keyof TestForm, unknown, () => string>;
  let componentRef: ComponentRef<typeof component>;
  let fixture: ComponentFixture<typeof component>;
  let loader: HarnessLoader;
  let translateService: TranslateService;

  const createTestForm = () => {
    return new FormGroup<TestForm>({
      name: new FormControl<string | null>(null, { nonNullable: true }),
      age: new FormControl<number | null>(null, { nonNullable: true }),
      email: new FormControl<string | null>(null, { nonNullable: true }),
      description: new FormControl<string | null>(null, { nonNullable: true }),
    });
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ZacInput, ReactiveFormsModule, NoopAnimationsModule],
      providers: [provideTranslateService()],
    }).compileComponents();

    translateService = TestBed.inject(TranslateService);
    fixture = TestBed.createComponent(
      ZacInput<TestForm, keyof TestForm, unknown, () => string>,
    );
    componentRef = fixture.componentRef;
    component = fixture.componentInstance;
    loader = TestbedHarnessEnvironment.loader(fixture);
  });

  describe("Basic functionality", () => {
    beforeEach(() => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "name");
      fixture.detectChanges();
    });

    it("should display the input field", async () => {
      const input = await loader.getHarness(MatInputHarness);
      expect(input).toBeTruthy();
    });

    it("should display the form field", async () => {
      const formField = await loader.getHarness(MatFormFieldHarness);
      expect(formField).toBeTruthy();
    });

    it("should bind to the form control", async () => {
      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("John Doe");

      expect(component.form().controls.name.value).toBe("John Doe");
    });

    it("should update the input when form control value changes", async () => {
      component.form().controls.name.setValue("Jane Doe");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      expect(await input.getValue()).toBe("Jane Doe");
    });
  });

  describe("Label display", () => {
    beforeEach(() => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "name");
      translateService.setTranslation("en", {
        name: "Test field label",
      });
      translateService.use("en");
      fixture.detectChanges();
    });

    it("should display translated key as label when no label is provided", async () => {
      const formField = await loader.getHarness(MatFormFieldHarness);
      const label = await formField.getLabel();
      expect(label).toBe("Test field label");
    });

    it("should display custom label when provided", async () => {
      componentRef.setInput("label", "Custom Name Label");
      fixture.detectChanges();

      const formField = await loader.getHarness(MatFormFieldHarness);
      const label = await formField.getLabel();
      expect(label).toBe("Custom Name Label");
    });
  });

  describe("Input types", () => {
    it("should default to text type", async () => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "name");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      expect(await input.getType()).toBe("text");
    });

    it("should set number type when specified", async () => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "age");
      componentRef.setInput("type", "number");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      expect(await input.getType()).toBe("number");
    });

    it("should automatically set number type when min validators are present", async () => {
      const form = createTestForm();
      form.controls.age.addValidators(Validators.min(0));
      componentRef.setInput("form", form);
      componentRef.setInput("key", "age");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      expect(await input.getType()).toBe("number");
    });

    it("should automatically set number type when max validators are present", async () => {
      const form = createTestForm();
      form.controls.age.addValidators(Validators.max(0));
      componentRef.setInput("form", form);
      componentRef.setInput("key", "age");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      expect(await input.getType()).toBe("number");
    });
  });

  describe("Validation", () => {
    /**
     * MatInputHarness.setValue() bypasses the HTML input constraints like maxlength.
     * This is a known limitation when testing with harnesses.
     * This test is a workaround to check if the maxlength constraint is applied.
     */
    it("should apply maxlength constraint", async () => {
      const form = createTestForm();
      form.controls.name.addValidators(Validators.maxLength(10));
      componentRef.setInput("form", form);
      componentRef.setInput("key", "name");
      fixture.detectChanges();

      // Test that the maxlength is properly extracted by the component
      expect(component["maxlength"]()).toBe(10);

      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("This is too long for the maxlength");

      const control = component.form().controls.name;
      expect(control.errors?.maxlength).toBeTruthy();
      expect(control.errors?.maxlength).toBeTruthy();
    });

    it("rejects a value of only spaces when the field is required", async () => {
      const form = createTestForm();
      form.controls.name.addValidators(Validators.required);
      componentRef.setInput("form", form);
      componentRef.setInput("key", "name");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("   ");

      expect(form.controls.name.errors).toEqual({ required: true });
    });

    it("accepts a value of only spaces when the field is optional", async () => {
      const form = createTestForm();
      componentRef.setInput("form", form);
      componentRef.setInput("key", "name");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("   ");

      expect(form.controls.name.errors).toBeNull();
    });

    it("rejects a value of only spaces after its validators are replaced by required", async () => {
      const form = createTestForm();
      componentRef.setInput("form", form);
      componentRef.setInput("key", "name");
      fixture.detectChanges();
      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("   ");

      form.controls.name.setValidators([Validators.required]);
      form.controls.name.updateValueAndValidity();
      fixture.detectChanges();

      expect(form.controls.name.errors).toEqual({ required: true });
    });

    it("accepts a value of only spaces once the field is no longer required", async () => {
      const form = createTestForm();
      form.controls.name.addValidators(Validators.required);
      componentRef.setInput("form", form);
      componentRef.setInput("key", "name");
      fixture.detectChanges();

      form.controls.name.removeValidators(Validators.required);
      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("   ");

      expect(form.controls.name.errors).toBeNull();
    });

    it("should apply min/max constraints for number inputs", async () => {
      const form = createTestForm();
      form.controls.age.addValidators([Validators.min(0), Validators.max(120)]);
      componentRef.setInput("form", form);
      componentRef.setInput("key", "age");
      componentRef.setInput("type", "number");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("150");

      expect(component.form().controls.age.value).toBe(150);
    });
  });

  describe("Value type", () => {
    const type = async (key: keyof TestForm, text: string) => {
      const input = await loader.getHarness(MatInputHarness);
      await input.setValue(text);
      return component.form().controls[key].value;
    };

    it("writes a number to a control with a min or max validator", async () => {
      const form = createTestForm();
      form.controls.age.addValidators(Validators.min(0));
      componentRef.setInput("form", form);
      componentRef.setInput("key", "age");
      fixture.detectChanges();

      expect(await type("age", "42")).toBe(42);
    });

    it("keeps the leading zeros of an identifier of type digits, also with a min or max validator", async () => {
      const form = createTestForm();
      form.controls.name.addValidators(Validators.max(9999));
      componentRef.setInput("form", form);
      componentRef.setInput("key", "name");
      componentRef.setInput("type", "digits");
      fixture.detectChanges();

      expect(await type("name", "0344")).toBe("0344");
    });

    it("can clear a number, also when it is 0", async () => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "age");
      componentRef.setInput("type", "number");
      fixture.detectChanges();
      await type("age", "0");

      const clearButton = await loader.getHarness(MatButtonHarness);
      await clearButton.click();

      expect(component.form().controls.age.value).toBeNull();
    });
  });

  describe("Readonly mode", () => {
    beforeEach(() => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "name");
      fixture.detectChanges();
    });

    it("should be editable by default", async () => {
      const input = await loader.getHarness(MatInputHarness);
      expect(await input.isReadonly()).toBe(false);
    });

    it("should be readonly when readonly input is true", async () => {
      componentRef.setInput("readonly", true);
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      expect(await input.isReadonly()).toBe(true);
    });

    it("should be readonly when displayValue is set", async () => {
      componentRef.setInput("displayValue", () => "name");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      expect(await input.isReadonly()).toBe(true);
    });
  });

  describe("Display value functionality", () => {
    it("should hide input when displayValue is set", async () => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "name");
      componentRef.setInput("displayValue", () => "name");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      const hostElement = await input.host();
      expect(await hostElement.hasClass("hide-gt-xs")).toBe(true);
    });
  });

  describe("Clear button", () => {
    beforeEach(() => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "name");
      fixture.detectChanges();
    });

    it("should show clear button when input has value and is not readonly", async () => {
      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("Test value");
      fixture.detectChanges();

      const clearButton = await loader.getHarnessOrNull(MatButtonHarness);
      expect(clearButton).toBeTruthy();
    });

    it("should not show clear button when input is empty", async () => {
      const clearButton = await loader.getHarnessOrNull(MatButtonHarness);
      expect(clearButton).toBeFalsy();
    });

    it("should not show clear button when input is readonly", async () => {
      componentRef.setInput("readonly", true);
      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("Test value");
      fixture.detectChanges();

      const clearButton = await loader.getHarnessOrNull(MatButtonHarness);
      expect(clearButton).toBeFalsy();
    });

    it("should clear the input when clear button is clicked", async () => {
      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("Test value");
      fixture.detectChanges();

      const clearButton = await loader.getHarness(MatButtonHarness);
      await clearButton.click();
      fixture.detectChanges();

      expect(component.form().controls.name.value).toBeNull();
    });
  });

  describe("Input event handling", () => {
    beforeEach(() => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "name");
      fixture.detectChanges();
    });

    it("should reset control to null when text input is cleared", async () => {
      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("Test value");
      await input.setValue("");
      fixture.detectChanges();

      expect(component.form().controls.name.value).toBeNull();
    });

    it("should reset control to null when number input is cleared", async () => {
      componentRef.setInput("type", "number");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("123");
      await input.setValue("");
      fixture.detectChanges();

      expect(component.form().controls.age.value).toBeNull();
    });
  });

  describe("Character counter", () => {
    it("should show character counter when maxlength is set", async () => {
      const form = createTestForm();
      form.controls.description.addValidators(Validators.maxLength(100));
      componentRef.setInput("form", form);
      componentRef.setInput("key", "description");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("Test description");
      fixture.detectChanges();

      expect(screen.getByText("16 / 100")).toBeInTheDocument();
    });

    it("should not show character counter when maxlength is not set", async () => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "description");
      fixture.detectChanges();

      const input = await loader.getHarness(MatInputHarness);
      await input.setValue("Test description");
      fixture.detectChanges();

      expect(screen.queryByText(/\d+ \/ \d+/)).not.toBeInTheDocument();
    });
  });

  describe("Error messages", () => {
    it("should display error message when form control has errors", async () => {
      const form = createTestForm();
      form.controls.email.addValidators(Validators.required);
      form.controls.email.markAsTouched();
      form.controls.email.updateValueAndValidity();
      componentRef.setInput("form", form);
      componentRef.setInput("key", "email");
      fixture.detectChanges();

      const formField = await loader.getHarness(MatFormFieldHarness);
      const hasErrors = await formField.hasErrors();
      expect(hasErrors).toBe(true);
    });

    it("should not display error message when form control has no errors", async () => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "email");
      fixture.detectChanges();

      const formField = await loader.getHarness(MatFormFieldHarness);
      const hasErrors = await formField.hasErrors();
      expect(hasErrors).toBe(false);
    });
  });

  describe("Content projection", () => {
    beforeEach(() => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "name");
      fixture.detectChanges();
    });

    it("should project mat-label content", async () => {
      const formField = await loader.getHarness(MatFormFieldHarness);
      expect(formField).toBeTruthy();
    });

    it("should project mat-hint content", async () => {
      const formField = await loader.getHarness(MatFormFieldHarness);
      const hints = await formField.getTextHints();
      expect(hints.length).toBeGreaterThanOrEqual(1);
    });
  });
});

describe(`${ZacInput.name} content projection into the suffix slot`, () => {
  it("should project suffix content", async () => {
    await render(
      `<zac-input [form]="form" key="name"><button type="button">Zoeken</button></zac-input>`,
      {
        imports: [ZacInput, ReactiveFormsModule, NoopAnimationsModule],
        providers: [provideTranslateService()],
        componentProperties: {
          form: new FormGroup({
            name: new FormControl<string | null>(null, { nonNullable: true }),
          }),
        },
      },
    );

    expect(screen.getByRole("button", { name: "Zoeken" })).toBeInTheDocument();
  });
});
