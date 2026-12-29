/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
import { AbstractControl, FormControl, FormGroup } from "@angular/forms";
import { MatFormField } from "@angular/material/form-field";
import { By } from "@angular/platform-browser";
import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { ComponentInput, render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ZacSelect } from "./select";

type TestOption = {
  id: number;
  name: string;
  unit?: string;
  suffix?: string;
};

type TestForm = {
  option: FormControl<TestOption | null>;
} & Record<string, AbstractControl>;

describe(ZacSelect.name, () => {
  const createTestForm = () => {
    return new FormGroup<TestForm>({
      option: new FormControl<TestOption | null>(null, { nonNullable: true }),
    });
  };

  type OptionDisplayValue = keyof TestOption | ((option: TestOption) => string);

  const renderSelect = (
    inputs: Partial<
      ComponentInput<
        ZacSelect<TestForm, keyof TestForm, TestOption, OptionDisplayValue>
      >
    > = {},
    translations: Record<string, string> = {},
  ) =>
    render(
      ZacSelect<TestForm, keyof TestForm, TestOption, OptionDisplayValue>,
      {
        inputs: {
          form: createTestForm(),
          key: "option",
          options: [],
          ...inputs,
        },
        providers: [provideTranslateService()],
        configureTestBed: (testBed) => {
          const translateService = testBed.inject(TranslateService);
          translateService.setTranslation("nl", translations);
          translateService.use("nl");
        },
      },
    );

  describe("displaySuffix", () => {
    const testOption: TestOption = {
      id: 1,
      name: "Test Option",
      unit: "kg",
    };

    const displaySuffix = async (option: TestOption, suffix?: string) => {
      const { fixture } = await renderSelect({ options: [testOption], suffix });
      return fixture.componentInstance["displaySuffix"](option);
    };

    it("should return null when no suffix is provided", async () => {
      const result = await displaySuffix(testOption);
      expect(result).toBeNull();
    });

    it("should return the value of the key when suffix is a key of the option", async () => {
      const result = await displaySuffix(testOption, "unit");
      expect(result).toBe("kg");
    });

    it("should return the value of the 'id' key when suffix is 'id'", async () => {
      const result = await displaySuffix(testOption, "id");
      expect(result).toBe(1);
    });

    it("should return the value of the 'name' key when suffix is 'name'", async () => {
      const result = await displaySuffix(testOption, "name");
      expect(result).toBe("Test Option");
    });

    it("should return undefined when suffix key exists but value is explicitly undefined", async () => {
      const optionWithUndefinedUnit: TestOption = {
        id: 3,
        name: "Option with undefined unit",
        unit: undefined,
      };
      const result = await displaySuffix(optionWithUndefinedUnit, "unit");
      expect(result).toBeUndefined();
    });

    it("should return empty string when suffix key exists but value is empty string", async () => {
      const optionWithEmptyUnit: TestOption = {
        id: 4,
        name: "Option with empty unit",
        unit: "",
      };
      const result = await displaySuffix(optionWithEmptyUnit, "unit");
      expect(result).toBe("");
    });

    it("should handle numeric values correctly", async () => {
      const result = await displaySuffix(testOption, "id");
      expect(result).toBe(1);
      expect(typeof result).toBe("number");
    });
  });

  it("gives null when the user chooses the none option", async () => {
    const user = userEvent.setup();
    const option: TestOption = { id: 1, name: "Test Option" };
    const form = createTestForm();
    form.controls.option.setValue(option);
    await renderSelect({ form, optionDisplayValue: "name", options: [option] });

    await user.click(screen.getByRole("combobox"));
    await user.click(screen.getByRole("option", { name: "geen.generiek" }));

    expect(form.controls.option.value).toBeNull();
  });

  describe("the suffix of an option", () => {
    it("should translate a suffix that the backend sends as a key with a SNAKE_CASE constant", async () => {
      const user = userEvent.setup();
      await renderSelect(
        {
          optionDisplayValue: "name",
          suffix: "suffix",
          options: [
            {
              id: 1,
              name: "gemeente@example.com",
              suffix: "gegevens.mail.afzender.GEMEENTE",
            },
          ],
        },
        { "gegevens.mail.afzender.gemeente": "E-mailadres van de gemeente" },
      );

      await user.click(screen.getByRole("combobox"));

      expect(
        screen.getByRole("option", { name: /gemeente@example.com/ }),
      ).toHaveTextContent("E-mailadres van de gemeente");
    });
  });

  describe("subscript sizing", () => {
    const subscriptSizing = async (
      inputs: Parameters<typeof renderSelect>[0] = {},
    ) => {
      const { fixture } = await renderSelect(inputs);
      const formField: MatFormField = fixture.debugElement.query(
        By.directive(MatFormField),
      ).componentInstance;
      return formField.subscriptSizing;
    };

    it("should keep a fixed hint height by default, so the fields of a form stay aligned", async () => {
      expect(await subscriptSizing()).toBe("fixed");
    });

    it("should let a long hint grow the field when asked, so the hint does not run under the next field", async () => {
      expect(await subscriptSizing({ subscriptSizing: "dynamic" })).toBe(
        "dynamic",
      );
    });
  });

  describe("a disabled option", () => {
    it("should be shown, but cannot be selected", async () => {
      const user = userEvent.setup();
      const form = createTestForm();
      await renderSelect({
        form,
        optionDisplayValue: "name",
        options: [
          { id: 1, name: "fakeEnabledOption" },
          { id: 2, name: "fakeDisabledOption" },
        ],
        optionDisabled: (option: TestOption) => option.id === 2,
      });

      await user.click(screen.getByRole("combobox"));

      expect(
        screen.getByRole("option", { name: "fakeEnabledOption" }),
      ).toHaveAttribute("aria-disabled", "false");
      expect(
        screen.getByRole("option", { name: "fakeDisabledOption" }),
      ).toHaveAttribute("aria-disabled", "true");
    });
  });
});
