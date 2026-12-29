/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { signal } from "@angular/core";
import { FormControl, FormGroup } from "@angular/forms";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import { ZacFormActions } from "./form-actions.component";

const createForm = () => {
  const form = new FormGroup({ field: new FormControl<string | null>(null) });
  form.markAsDirty();
  return form;
};

const createMutation = ({ isPending = false, isSuccess = false } = {}) => ({
  isPending: signal(isPending),
  isSuccess: signal(isSuccess),
});

const renderFormActions = (
  inputs: {
    form?: FormGroup;
    mutation?: ReturnType<typeof createMutation>;
    loading?: boolean;
    disableAfterSuccess?: boolean;
  } = {},
) =>
  render(ZacFormActions, {
    inputs: { form: createForm(), ...inputs },
    providers: [provideTranslateService()],
  });

const submitButton = () =>
  screen.getByRole("button", { name: "actie.verstuur" });
const cancelButton = () =>
  screen.getByRole("button", { name: "actie.annuleren" });

describe(ZacFormActions.name, () => {
  describe("action buttons", () => {
    it("should have two buttons", async () => {
      await renderFormActions({ mutation: createMutation() });

      expect(screen.getAllByRole("button")).toHaveLength(2);
    });

    it.each(["actie.verstuur", "actie.annuleren"])(
      "should have button the %s button",
      async (label) => {
        await renderFormActions({ mutation: createMutation() });

        expect(screen.getByRole("button", { name: label })).toBeInTheDocument();
      },
    );
  });

  describe("disabling", () => {
    const createInvalidForm = () => {
      const form = createForm();
      form.setErrors({ required: true });
      return form;
    };

    it("should disable only the submit button when the form has errors", async () => {
      await renderFormActions({
        form: createInvalidForm(),
        mutation: createMutation(),
      });

      expect(submitButton()).toBeDisabled();
      expect(cancelButton()).toBeEnabled();
    });

    it("should enable both buttons when the form has no errors", async () => {
      await renderFormActions({ mutation: createMutation() });

      expect(submitButton()).toBeEnabled();
      expect(cancelButton()).toBeEnabled();
    });

    it("should disable the submit button while the form is untouched", async () => {
      const form = createForm();
      form.markAsPristine();
      await renderFormActions({ form, mutation: createMutation() });

      expect(submitButton()).toBeDisabled();
      expect(cancelButton()).toBeEnabled();
    });

    it("should disable the submit button when the form is disabled", async () => {
      const form = createForm();
      form.disable();
      await renderFormActions({ form, mutation: createMutation() });

      expect(submitButton()).toBeDisabled();
    });
  });

  describe("when mutation is pending", () => {
    it("should disable the submit button", async () => {
      await renderFormActions({
        mutation: createMutation({ isPending: true }),
      });

      expect(submitButton()).toBeDisabled();
    });

    it("should disable the cancel button", async () => {
      await renderFormActions({
        mutation: createMutation({ isPending: true }),
      });

      expect(cancelButton()).toBeDisabled();
    });

    describe("after mutation resolves", () => {
      it("should enable the submit button again", async () => {
        const mutation = createMutation({ isPending: true });
        await renderFormActions({ mutation });

        mutation.isPending.set(false);

        await waitFor(() => expect(submitButton()).toBeEnabled());
      });

      it("should enable the cancel button again", async () => {
        const mutation = createMutation({ isPending: true });
        await renderFormActions({ mutation });

        mutation.isPending.set(false);

        await waitFor(() => expect(cancelButton()).toBeEnabled());
      });
    });
  });

  describe("when the mutation has succeeded", () => {
    it("keeps the submit button enabled by default", async () => {
      await renderFormActions({
        mutation: createMutation({ isSuccess: true }),
      });

      expect(submitButton()).toBeEnabled();
    });

    it("disables the submit button when disableAfterSuccess is set", async () => {
      await renderFormActions({
        mutation: createMutation({ isSuccess: true }),
        disableAfterSuccess: true,
      });

      expect(submitButton()).toBeDisabled();
    });

    it("keeps the cancel button enabled even with disableAfterSuccess", async () => {
      await renderFormActions({
        mutation: createMutation({ isSuccess: true }),
        disableAfterSuccess: true,
      });

      expect(cancelButton()).toBeEnabled();
    });
  });

  describe("when the mutation has failed", () => {
    it("re-enables the submit button so the action can be retried", async () => {
      const mutation = createMutation({ isPending: true });
      await renderFormActions({ mutation, disableAfterSuccess: true });
      expect(submitButton()).toBeDisabled();

      mutation.isPending.set(false);

      await waitFor(() => expect(submitButton()).toBeEnabled());
    });
  });

  describe("without a mutation, using the loading input", () => {
    it("enables the submit button when loading is false", async () => {
      await renderFormActions({ loading: false });

      expect(submitButton()).toBeEnabled();
    });

    it("disables the submit and cancel buttons when loading is true", async () => {
      await renderFormActions({ loading: true });

      expect(submitButton()).toBeDisabled();
      expect(cancelButton()).toBeDisabled();
    });
  });
});
