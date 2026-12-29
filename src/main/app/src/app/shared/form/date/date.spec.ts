/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { LOCALE_ID } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import {
  FormControl,
  FormGroup,
  ValidatorFn,
  Validators,
} from "@angular/forms";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import { userEvent } from "@testing-library/user-event";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import {
  addDays,
  isPickedDate,
  now,
  startOfDay,
  today,
} from "../../../date-time";
import { ZacDate } from "./date";

type TestForm = {
  date: FormControl<string | null>;
};

const createTestForm = (validators: ValidatorFn[] = []) =>
  new FormGroup<TestForm>({
    date: new FormControl<string | null>(null, validators),
  });

const renderDate = async (
  inputs: {
    form?: FormGroup<TestForm>;
    label?: string;
    readonly?: boolean;
  } = {},
  configureTestBed?: (testBed: TestBed) => void,
) => {
  const form = inputs.form ?? createTestForm();
  const { fixture } = await render(
    ZacDate<TestForm, keyof TestForm, string | null>,
    {
      inputs: { key: "date", ...inputs, form },
      providers: [
        provideTranslateService(),
        { provide: LOCALE_ID, useValue: "nl-NL" },
      ],
      configureTestBed,
    },
  );
  return { component: fixture.componentInstance, form };
};

const dateInput = () => screen.getByLabelText("Date");

describe(ZacDate.name, () => {
  describe("Basic rendering", () => {
    it("should render an empty field", async () => {
      await renderDate();

      expect(dateInput()).toHaveDisplayValue("");
    });

    it("should render the date input", async () => {
      await renderDate();

      expect(dateInput()).toHaveAttribute("type", "date");
    });
  });

  describe("Label display", () => {
    it("should show custom label when provided", async () => {
      await renderDate({ label: "Mijn datum" });

      expect(screen.getByLabelText("Mijn datum")).toBeInTheDocument();
    });
  });

  describe("min / max from validators", () => {
    it("should compute min from Validators.min", async () => {
      const earliest = startOfDay(addDays(now(), 1)).valueOf();
      const { component } = await renderDate({
        form: createTestForm([Validators.min(earliest)]),
      });

      expect(isPickedDate(component["min"]())).toBe(true);
    });

    it("should return null for min when no Validators.min is set", async () => {
      const { component } = await renderDate();

      expect(component["min"]()).toBeNull();
    });

    it("should compute max from Validators.max", async () => {
      const latest = addDays(today(), 31).valueOf() - 1;
      const { component } = await renderDate({
        form: createTestForm([Validators.max(latest)]),
      });

      expect(isPickedDate(component["max"]())).toBe(true);
    });

    it("should return null for max when no Validators.max is set", async () => {
      const { component } = await renderDate();

      expect(component["max"]()).toBeNull();
    });

    it("should update min when Validators.min changes after render", async () => {
      const { component, form } = await renderDate();
      expect(component["min"]()).toBeNull();

      const earliest = startOfDay(addDays(now(), 5)).valueOf();
      form.controls.date.addValidators(Validators.min(earliest));
      form.controls.date.updateValueAndValidity();

      await waitFor(() => expect(component["min"]()?.valueOf()).toBe(earliest));
    });
  });

  describe("Clear button", () => {
    it("should not show clear button when no value is set", async () => {
      await renderDate();

      expect(screen.getByRole("button")).toHaveAccessibleName("Open calendar");
    });
  });

  describe("showAmountOfDays", () => {
    it("should not show days suffix when showAmountOfDays is false (default)", async () => {
      const form = createTestForm();
      form.controls.date.setValue(today().toISOString());
      await renderDate({ form });

      expect(screen.queryByText("verloopt.vandaag")).not.toBeInTheDocument();
    });
  });

  describe("Disabled state", () => {
    it("should disable the control when readonly is true", async () => {
      const { form } = await renderDate({ readonly: true });

      expect(form.controls.date.disabled).toBe(true);
    });
  });

  describe("Validation errors", () => {
    it("should show error when field is required and touched with no value", async () => {
      const form = createTestForm([Validators.required]);
      form.controls.date.markAsTouched();
      form.controls.date.updateValueAndValidity();
      await renderDate({ form });

      expect(dateInput()).toBeInvalid();
      expect(screen.getByText("validators.required")).toBeInTheDocument();
    });
  });

  describe("a typed date outside the bounds", () => {
    function readDutchTranslations() {
      const file = join(__dirname, "../../../../assets/i18n/nl.json");
      return JSON.parse(readFileSync(file, "utf-8"));
    }

    async function typeDate(date: string) {
      const user = userEvent.setup();
      await user.type(screen.getByLabelText(/date/i), date, {
        initialSelectionStart: 0,
        initialSelectionEnd: Infinity,
      });
      await user.tab();
    }

    const renderBoundedDate = () =>
      renderDate(
        {
          form: createTestForm([
            Validators.min(new Date(2026, 6, 30).valueOf()),
            Validators.max(new Date(2026, 7, 9).valueOf()),
          ]),
        },
        (testBed) => {
          const translateService = testBed.inject(TranslateService);
          translateService.setTranslation("nl", readDutchTranslations());
          translateService.use("nl");
        },
      );

    it("names the earliest date that can be picked when the typed date is earlier", async () => {
      await renderBoundedDate();

      await typeDate("2026-07-29");

      expect(
        screen.getByText("De minimum datum is 30-07-2026"),
      ).toBeInTheDocument();
    });

    it("names the latest date that can be picked when the typed date is later", async () => {
      await renderBoundedDate();

      await typeDate("2026-08-10");

      expect(
        screen.getByText("De maximum datum is 09-08-2026"),
      ).toBeInTheDocument();
    });
  });
});
