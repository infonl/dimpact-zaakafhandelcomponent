/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FormControl, FormGroup, Validators } from "@angular/forms";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ZacRadio } from "./radio";

type TestOption = {
  id: number;
  label: string;
};

type TestForm = {
  choice: FormControl<TestOption | null>;
};

type DisplayValue = keyof TestOption | ((option: TestOption) => string);

const optionA: TestOption = { id: 1, label: "Option A" };
const optionB: TestOption = { id: 2, label: "Option B" };

const makeForm = (initialValue: TestOption | null = null, required = false) =>
  new FormGroup<TestForm>({
    choice: new FormControl<TestOption | null>(
      initialValue,
      required ? [Validators.required] : [],
    ),
  });

const renderRadio = async (
  inputs: {
    form?: FormGroup<TestForm>;
    options?: TestOption[];
    optionDisplayValue?: DisplayValue;
    compare?: (option: TestOption, otherOption?: TestOption | null) => boolean;
    readonly?: boolean;
  } = {},
) => {
  const form = inputs.form ?? makeForm();
  const { fixture } = await render(
    ZacRadio<TestForm, keyof TestForm, TestOption, DisplayValue>,
    {
      inputs: { key: "choice", options: [optionA, optionB], ...inputs, form },
      providers: [provideTranslateService()],
    },
  );
  return { form, component: fixture.componentInstance };
};

describe(ZacRadio.name, () => {
  describe("radio group rendering", () => {
    it("renders a radio group bound to the form control", async () => {
      const { form } = await renderRadio({ optionDisplayValue: "label" });

      await userEvent.setup().click(
        within(screen.getByRole("radiogroup")).getByRole("radio", {
          name: "Option B",
        }),
      );

      expect(form.controls.choice.value).toBe(optionB);
    });

    it("names the group after its label", async () => {
      await renderRadio();

      expect(screen.getByRole("radiogroup")).toHaveAccessibleName("Choice");
    });

    it("renders one radio button per option", async () => {
      await renderRadio();

      expect(screen.getAllByRole("radio")).toHaveLength(2);
    });

    it("displays option labels via displayWith", async () => {
      await renderRadio({ optionDisplayValue: "label" });

      const [firstRadioButton, secondRadioButton] =
        screen.getAllByRole("radio");
      expect(firstRadioButton).toHaveAccessibleName("Option A");
      expect(secondRadioButton).toHaveAccessibleName("Option B");
    });

    it("renders a label for the group", async () => {
      await renderRadio();

      expect(screen.getByText(/choice/i)).toBeInTheDocument();
    });
  });

  describe("required indicator", () => {
    it("shows asterisk when control has required validator", async () => {
      await renderRadio({ form: makeForm(null, true) });

      expect(screen.getByText(/choice/i)).toHaveTextContent("*");
    });

    it("does not show asterisk when control is not required", async () => {
      await renderRadio({ form: makeForm(null, false) });

      expect(screen.getByText(/choice/i)).not.toHaveTextContent("*");
    });
  });

  describe("form control binding", () => {
    it("marks option as checked when form control has that value", async () => {
      await renderRadio({
        form: makeForm(optionA),
        optionDisplayValue: "label",
      });

      expect(screen.getByRole("radio", { checked: true })).toHaveAccessibleName(
        "Option A",
      );
    });

    it("reflects no checked state when form control value is null", async () => {
      await renderRadio();

      expect(screen.getAllByRole("radio", { checked: false })).toHaveLength(2);
    });
  });

  describe("disabled state", () => {
    it("disables the form control when readonly input is true", async () => {
      const { form } = await renderRadio({ readonly: true });

      expect(form.controls.choice.disabled).toBe(true);
    });
  });

  describe("displayWith", () => {
    it("returns string representation when no optionDisplayValue is given", async () => {
      const { component } = await renderRadio();

      expect(typeof component["displayWith"](optionA)).toBe("string");
    });

    it("returns key property when optionDisplayValue is a key", async () => {
      const { component } = await renderRadio({ optionDisplayValue: "label" });

      expect(component["displayWith"](optionA)).toBe("Option A");
    });

    it("returns empty string for null/undefined option", async () => {
      const { component } = await renderRadio();

      expect(component["displayWith"](null)).toBe("");
      expect(component["displayWith"](undefined)).toBe("");
    });

    it("returns function result when optionDisplayValue is a function", async () => {
      const { component } = await renderRadio({
        optionDisplayValue: (option) => `#${option.id}`,
      });

      expect(component["displayWith"](optionA)).toBe("#1");
    });
  });

  describe("compareWith", () => {
    it("uses reference equality by default", async () => {
      const { component } = await renderRadio();

      expect(component["compareWith"](optionA, optionA)).toBe(true);
      expect(component["compareWith"](optionA, optionB)).toBe(false);
    });

    it("uses displayWith equality when optionDisplayValue is set", async () => {
      const { component } = await renderRadio({ optionDisplayValue: "label" });

      const sameLabel: TestOption = { id: 99, label: "Option A" };
      expect(component["compareWith"](optionA, sameLabel)).toBe(true);
    });

    it("uses custom compare function when provided", async () => {
      const { component } = await renderRadio({
        compare: (option, otherOption) => option.id === otherOption?.id,
      });

      const sameId: TestOption = { id: 1, label: "Different" };
      expect(component["compareWith"](optionA, sameId)).toBe(true);
      expect(component["compareWith"](optionA, optionB)).toBe(false);
    });
  });

  describe("error display", () => {
    it("shows the error when control is invalid and touched", async () => {
      const { form } = await renderRadio({ form: makeForm(null, true) });

      form.controls.choice.markAsTouched();
      form.controls.choice.updateValueAndValidity();

      expect(
        await screen.findByText("validators.required"),
      ).toBeInTheDocument();
    });
  });
});
