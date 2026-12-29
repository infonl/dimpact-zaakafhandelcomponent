/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FormControl, FormGroup, Validators } from "@angular/forms";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ZacCheckbox } from "./checkbox";

type SimpleForm = { active: FormControl<boolean | null> };

const setup = async (
  control: FormControl<boolean | null> = new FormControl(false),
) => {
  await render(`<zac-checkbox [form]="form" key="active" />`, {
    imports: [ZacCheckbox],
    componentProperties: {
      form: new FormGroup<SimpleForm>({ active: control }),
    },
    providers: [provideTranslateService()],
  });
  return { control, user: userEvent.setup() };
};

const checkbox = () => screen.getByRole("checkbox", { name: "Active" });

describe(ZacCheckbox.name, () => {
  it("reflects form control value — unchecked when false", async () => {
    await setup(new FormControl(false));

    expect(checkbox()).not.toBeChecked();
  });

  it("reflects form control value — checked when true", async () => {
    await setup(new FormControl(true));

    expect(checkbox()).toBeChecked();
  });

  it("follows a value that is set on the form control later", async () => {
    const { control } = await setup();

    control.setValue(true);

    await waitFor(() => expect(checkbox()).toBeChecked());
  });

  it("updates the form control when the user toggles the checkbox", async () => {
    const { control, user } = await setup();

    await user.click(checkbox());

    expect(control.value).toBe(true);
  });

  it("is disabled when the form control is disabled", async () => {
    const { control } = await setup();

    control.disable();

    await waitFor(() => expect(checkbox()).toBeDisabled());
  });

  it("shows the error when the control has a validation error", async () => {
    const { control } = await setup(
      new FormControl<boolean | null>(null, Validators.required),
    );

    control.markAsTouched();

    expect(await screen.findByText("validators.required")).toBeInTheDocument();
  });

  it("shows no error when the control has no errors", async () => {
    await setup();

    expect(screen.queryByText("validators.required")).not.toBeInTheDocument();
  });

  it("marks the checkbox as required when the control has the required validator", async () => {
    await setup(new FormControl<boolean | null>(null, Validators.required));

    expect(checkbox()).toBeRequired();
  });
});
