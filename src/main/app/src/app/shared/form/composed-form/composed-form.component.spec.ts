/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { DeferBlockBehavior } from "@angular/core/testing";
import {
  AbstractControl,
  FormControl,
  FormGroup,
  Validators,
} from "@angular/forms";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ZacComposedForm } from "./composed-form.component";
import { FormConfig, FormField } from "./form-field.types";

type TestForm = {
  name: FormControl<string | null>;
  description: FormControl<string | null>;
} & Record<string, AbstractControl>;

describe(ZacComposedForm.name, () => {
  const user = userEvent.setup();

  const createTestForm = () =>
    new FormGroup<TestForm>({
      name: new FormControl<string | null>(null),
      description: new FormControl<string | null>(null),
    });

  const renderForm = async (
    form: FormGroup<TestForm>,
    fields: FormField[],
    inputs: { config?: FormConfig } = {},
    on: {
      formSubmitted?: (form: FormGroup<TestForm>) => void;
      formPartiallySubmitted?: (form: FormGroup<TestForm>) => void;
      formCancelled?: () => void;
    } = {},
  ) => {
    const { fixture, rerender } = await render(ZacComposedForm<TestForm>, {
      deferBlockBehavior: DeferBlockBehavior.Playthrough,
      inputs: { form, fields, ...inputs },
      on,
      providers: [provideTranslateService()],
    });
    return { component: fixture.componentInstance, rerender };
  };

  describe("field rendering", () => {
    it("should not render hidden fields", async () => {
      const form = createTestForm();
      const fields: FormField[] = [
        { type: "input", key: "name", hidden: true },
      ];
      await renderForm(form, fields);

      expect(
        screen.getByRole("button", { name: "actie.verstuur" }),
      ).toBeVisible();
      expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    });

    it("should render zac-input for type input", async () => {
      await renderForm(createTestForm(), [{ type: "input", key: "name" }]);

      expect(screen.getByRole("textbox", { name: "Name" })).toBeInstanceOf(
        HTMLInputElement,
      );
    });

    it("should render zac-select for type select", async () => {
      await renderForm(createTestForm(), [
        { type: "select", key: "name", options: [] },
      ]);

      expect(
        screen.getByRole("combobox", { name: "Name" }),
      ).toBeInTheDocument();
    });

    it("should render zac-textarea for type textarea", async () => {
      await renderForm(createTestForm(), [{ type: "textarea", key: "name" }]);

      expect(screen.getByRole("textbox", { name: "Name" })).toBeInstanceOf(
        HTMLTextAreaElement,
      );
    });

    it("should render zac-html-editor for type html-editor", async () => {
      await renderForm(createTestForm(), [
        { type: "html-editor", key: "name" },
      ]);

      expect(
        await screen.findByRole("button", { name: "Bold" }),
      ).toBeInTheDocument();
    });
  });

  describe("readonly effect", () => {
    it("should disable form group when readonly is true", async () => {
      const form = createTestForm();
      const { rerender } = await renderForm(form, [
        { type: "input", key: "name" },
      ]);

      await rerender({ inputs: { readonly: true }, partialUpdate: true });

      await waitFor(() => expect(form.disabled).toBe(true));
    });

    it("should re-enable form group when readonly switches to false", async () => {
      const form = createTestForm();
      const { rerender } = await renderForm(form, [
        { type: "input", key: "name" },
      ]);

      await rerender({ inputs: { readonly: true }, partialUpdate: true });
      await waitFor(() => expect(form.disabled).toBe(true));
      await rerender({ inputs: { readonly: false }, partialUpdate: true });

      await waitFor(() => expect(form.enabled).toBe(true));
    });

    it("should keep field.readonly controls disabled when readonly switches to false", async () => {
      const form = createTestForm();
      const { rerender } = await renderForm(form, [
        { type: "input", key: "name", readonly: true },
        { type: "input", key: "description" },
      ]);

      await rerender({ inputs: { readonly: true }, partialUpdate: true });
      await waitFor(() => expect(form.disabled).toBe(true));
      await rerender({ inputs: { readonly: false }, partialUpdate: true });

      await waitFor(() => expect(form.controls.description.enabled).toBe(true));
      expect(form.controls.name.disabled).toBe(true);
    });

    it("should hide the form buttons when readonly is true", async () => {
      const { rerender } = await renderForm(createTestForm(), [
        { type: "input", key: "name" },
      ]);

      await rerender({ inputs: { readonly: true }, partialUpdate: true });

      expect(screen.queryByRole("button")).toBeNull();
    });
  });

  describe("submit button", () => {
    it("should be disabled when form is invalid", async () => {
      const form = createTestForm();
      form.controls.name.addValidators(Validators.required);
      form.controls.name.updateValueAndValidity();
      await renderForm(form, [{ type: "input", key: "name" }]);

      const submitButton = screen.getByRole("button", {
        name: "actie.verstuur",
      });
      expect(submitButton).toBeDisabled();
    });

    it("should be disabled when loading is true", async () => {
      const form = createTestForm();
      const { rerender } = await renderForm(form, [
        { type: "input", key: "name" },
      ]);

      await rerender({ inputs: { loading: true }, partialUpdate: true });

      const submitButton = screen.getByRole("button", {
        name: "actie.verstuur",
      });
      expect(submitButton).toBeDisabled();
    });

    it("should stay enabled on success by default", async () => {
      const form = createTestForm();
      const { rerender } = await renderForm(form, [
        { type: "input", key: "name" },
      ]);

      await rerender({ inputs: { success: true }, partialUpdate: true });

      const submitButton = screen.getByRole("button", {
        name: "actie.verstuur",
      });
      expect(submitButton).toBeEnabled();
    });

    it("should be disabled on success when disableAfterSuccess is set", async () => {
      const form = createTestForm();
      const { rerender } = await renderForm(form, [
        { type: "input", key: "name" },
      ]);

      await rerender({
        inputs: { disableAfterSuccess: true, success: true },
        partialUpdate: true,
      });

      const submitButton = screen.getByRole("button", {
        name: "actie.verstuur",
      });
      expect(submitButton).toBeDisabled();
    });
  });

  describe("outputs", () => {
    it("should emit formSubmitted with form group when submitted", async () => {
      const form = createTestForm();
      const formSubmitted = jest.fn();
      await renderForm(
        form,
        [{ type: "input", key: "name" }],
        {},
        { formSubmitted },
      );

      await user.click(screen.getByRole("button", { name: "actie.verstuur" }));

      expect(formSubmitted).toHaveBeenCalledWith(form);
    });

    it("should emit formCancelled and reset form when cancel is clicked", async () => {
      const form = createTestForm();
      form.controls.name.setValue("test");
      const formCancelled = jest.fn();
      await renderForm(
        form,
        [{ type: "input", key: "name" }],
        {},
        { formCancelled },
      );

      await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

      expect(formCancelled).toHaveBeenCalledTimes(1);
      expect(form.controls.name.value).toBeNull();
    });

    it("should emit formPartiallySubmitted when partial submit is clicked", async () => {
      const form = createTestForm();
      const formPartiallySubmitted = jest.fn();
      await renderForm(
        form,
        [{ type: "input", key: "name" }],
        {
          config: {
            partialSubmitLabel: "save",
            hideCancelButton: true,
          },
        },
        { formPartiallySubmitted },
      );

      await user.click(screen.getByRole("button", { name: "save" }));

      expect(formPartiallySubmitted).toHaveBeenCalledWith(form);
    });
  });

  describe("config", () => {
    it("should show cancel button by default", async () => {
      await renderForm(createTestForm(), [{ type: "input", key: "name" }]);

      expect(
        screen.getByRole("button", { name: "actie.annuleren" }),
      ).toBeInTheDocument();
    });

    it("should hide cancel button when hideCancelButton is true", async () => {
      await renderForm(createTestForm(), [{ type: "input", key: "name" }], {
        config: {
          partialSubmitLabel: "save",
          hideCancelButton: true,
        },
      });

      expect(
        screen.queryByRole("button", { name: "actie.annuleren" }),
      ).not.toBeInTheDocument();
    });

    it("should show partial submit button when hideCancelButton is true", async () => {
      await renderForm(createTestForm(), [{ type: "input", key: "name" }], {
        config: {
          partialSubmitLabel: "save",
          hideCancelButton: true,
        },
      });

      expect(screen.getByRole("button", { name: "save" })).toBeInTheDocument();
    });
  });
});
