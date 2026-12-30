/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
import {
  AbstractControl,
  FormControl,
  FormGroup,
  Validators,
} from "@angular/forms";
import { MatFormField } from "@angular/material/form-field";
import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { ComponentInput, render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ownerOf } from "src/test-helpers";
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
    it.each([
      { suffix: undefined, unit: "kg", expected: "Test Option" },
      { suffix: "fakeUnknownKey", unit: "kg", expected: "Test Option" },
      { suffix: "unit", unit: "kg", expected: "Test Option kg" },
      { suffix: "unit", unit: "", expected: "Test Option" },
      { suffix: "unit", unit: undefined, expected: "Test Option" },
      { suffix: "id", unit: "kg", expected: "Test Option 1" },
    ])(
      "shows '$expected' for the suffix $suffix and the unit '$unit'",
      async ({ suffix, unit, expected }) => {
        await renderSelect({
          form: new FormGroup<TestForm>({
            option: new FormControl<TestOption | null>(
              null,
              Validators.required,
            ),
          }),
          optionDisplayValue: "name",
          options: [{ id: 1, name: "Test Option", unit }],
          suffix,
        });

        await userEvent.setup().click(screen.getByRole("combobox"));

        expect(screen.getByRole("option")).toHaveAccessibleName(expected);
      },
    );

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
      await renderSelect(inputs);
      return ownerOf(screen.getByRole("combobox"), MatFormField)
        .subscriptSizing;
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
