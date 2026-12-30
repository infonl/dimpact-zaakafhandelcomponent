/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FormControl, FormGroup, Validators } from "@angular/forms";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ZacToggle } from "./toggle";

type SimpleForm = { enabled: FormControl<boolean | null> };

const setup = async (
  control: FormControl<boolean | null> = new FormControl(false),
) => {
  await render(`<zac-toggle [form]="form" key="enabled" />`, {
    imports: [ZacToggle],
    componentProperties: {
      form: new FormGroup<SimpleForm>({ enabled: control }),
    },
    providers: [provideTranslateService()],
  });
  return { control, user: userEvent.setup() };
};

const toggle = () => screen.getByRole("switch", { name: "Enabled" });

describe(ZacToggle.name, () => {
  it("reflects form control value — off when false", async () => {
    await setup(new FormControl(false));

    expect(toggle()).not.toBeChecked();
  });

  it("reflects form control value — on when true", async () => {
    await setup(new FormControl(true));

    expect(toggle()).toBeChecked();
  });

  it("follows a value that is set on the form control later", async () => {
    const { control } = await setup();

    control.setValue(true);

    await waitFor(() => expect(toggle()).toBeChecked());
  });

  it("updates the form control when the user toggles", async () => {
    const { control, user } = await setup();

    await user.click(toggle());

    expect(control.value).toBe(true);
  });

  it("is disabled when the form control is disabled", async () => {
    const { control } = await setup();

    control.disable();

    await waitFor(() => expect(toggle()).toBeDisabled());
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

  it("is required when the control has the required validator", async () => {
    await setup(new FormControl<boolean | null>(null, Validators.required));

    expect(toggle()).toHaveAttribute("aria-required", "true");
  });
});
