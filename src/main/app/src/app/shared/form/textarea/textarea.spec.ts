/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FormControl, FormGroup, Validators } from "@angular/forms";
import { MatFormField } from "@angular/material/form-field";
import { By } from "@angular/platform-browser";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ZacTextarea } from "./textarea";

type SimpleForm = { notes: FormControl<string | null> };

const renderTextarea = async (
  control: FormControl<string | null> = new FormControl(""),
  inputs: { readonly?: boolean; appearance?: "fill" | "outline" } = {},
) => {
  const { fixture } = await render(
    ZacTextarea<SimpleForm, "notes", string | null>,
    {
      inputs: {
        form: new FormGroup<SimpleForm>({ notes: control }),
        key: "notes",
        ...inputs,
      },
      providers: [provideTranslateService()],
    },
  );
  const formField = fixture.debugElement.query(By.directive(MatFormField))
    .componentInstance as MatFormField;
  return { control, formField, user: userEvent.setup() };
};

const textarea = () => screen.getByRole("textbox", { name: "Notes" });

describe(ZacTextarea.name, () => {
  it("reflects form control value in the textarea", async () => {
    await renderTextarea(new FormControl("hello world"));

    expect(textarea()).toHaveValue("hello world");
  });

  it("updates the form control when the user types", async () => {
    const { control, user } = await renderTextarea();

    await user.type(textarea(), "new text");

    expect(control.value).toBe("new text");
  });

  it("uses the fill appearance by default", async () => {
    const { formField } = await renderTextarea();

    expect(formField.appearance).toBe("fill");
  });

  it("uses the outline appearance when the appearance input asks for it", async () => {
    const { formField } = await renderTextarea(undefined, {
      appearance: "outline",
    });

    expect(formField.appearance).toBe("outline");
  });

  it("is readonly when the readonly input is set", async () => {
    await renderTextarea(undefined, { readonly: true });

    expect(textarea()).toHaveAttribute("readonly");
  });

  it("is disabled when the form control is disabled", async () => {
    const { control } = await renderTextarea();

    control.disable();

    await waitFor(() => expect(textarea()).toBeDisabled());
  });

  it("shows the error when the control has a validation error", async () => {
    const { control } = await renderTextarea(
      new FormControl("", Validators.required),
    );

    control.markAsTouched();

    expect(await screen.findByText("validators.required")).toBeInTheDocument();
  });

  it("rejects a value of only spaces when the field is required", async () => {
    const { control, user } = await renderTextarea(
      new FormControl("", Validators.required),
    );

    await user.type(textarea(), "   ");

    expect(control.errors).toEqual({ required: true });
  });

  it("accepts a value of only spaces when the field is optional", async () => {
    const { control, user } = await renderTextarea();

    await user.type(textarea(), "   ");

    expect(control.value).toBe("   ");
    expect(control.errors).toBeNull();
  });

  it("rejects a value of only spaces once the field becomes required", async () => {
    const { control, user } = await renderTextarea();

    control.addValidators(Validators.required);
    await user.type(textarea(), "   ");

    expect(control.errors).toEqual({ required: true });
  });

  it("accepts a value of only spaces once the field is no longer required", async () => {
    const { control, user } = await renderTextarea(
      new FormControl("", Validators.required),
    );

    control.removeValidators(Validators.required);
    await user.type(textarea(), "   ");

    expect(control.errors).toBeNull();
  });

  it("rejects a value of only spaces after its validators are replaced by required", async () => {
    const { control, user } = await renderTextarea();
    await user.type(textarea(), "   ");

    control.setValidators([Validators.required]);
    control.updateValueAndValidity();

    await waitFor(() => expect(control.errors).toEqual({ required: true }));
  });

  it("shows no error when the control has no errors", async () => {
    await renderTextarea();

    expect(screen.queryByText(/^validators\./)).not.toBeInTheDocument();
  });

  it("shows character counter hint when maxlength validator is present", async () => {
    await renderTextarea(new FormControl("abc", Validators.maxLength(100)));

    expect(screen.getByText("3 / 100")).toBeInTheDocument();
  });

  it("hides character counter when no maxlength validator is present", async () => {
    await renderTextarea(new FormControl("abc"));

    expect(screen.queryByText(/\d+ \/ \d+/)).not.toBeInTheDocument();
  });

  it("shows clear button when the control has a non-empty value", async () => {
    await renderTextarea(new FormControl("some text"));

    expect(screen.getByRole("button")).toHaveTextContent("clear");
  });

  it("hides clear button when the control is empty", async () => {
    await renderTextarea();

    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});
