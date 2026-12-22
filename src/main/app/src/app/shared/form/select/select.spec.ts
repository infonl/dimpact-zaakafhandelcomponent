/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
import { ComponentRef } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
} from "@angular/forms";
import { MatFormField } from "@angular/material/form-field";
import { By } from "@angular/platform-browser";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { screen } from "@testing-library/angular";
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
  let component: ZacSelect<
    TestForm,
    keyof TestForm,
    TestOption,
    keyof TestOption | ((option: TestOption) => string)
  >;
  let componentRef: ComponentRef<typeof component>;
  let fixture: ComponentFixture<typeof component>;

  const createTestForm = () => {
    return new FormGroup<TestForm>({
      option: new FormControl<TestOption | null>(null, { nonNullable: true }),
    });
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ZacSelect, ReactiveFormsModule, NoopAnimationsModule],
      providers: [provideTranslateService()],
    }).compileComponents();

    fixture = TestBed.createComponent(
      ZacSelect<
        TestForm,
        keyof TestForm,
        TestOption,
        keyof TestOption | ((option: TestOption) => string)
      >,
    );
    componentRef = fixture.componentRef;
    component = fixture.componentInstance;
  });

  describe("displaySuffix", () => {
    const testOption: TestOption = {
      id: 1,
      name: "Test Option",
      unit: "kg",
    };

    beforeEach(() => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "option");
      componentRef.setInput("options", [testOption]);
      fixture.detectChanges();
    });

    it("should return null when no suffix is provided", () => {
      const result = component["displaySuffix"](testOption);
      expect(result).toBeNull();
    });

    it("should return the value of the key when suffix is a key of the option", () => {
      componentRef.setInput("suffix", "unit");
      fixture.detectChanges();

      const result = component["displaySuffix"](testOption);
      expect(result).toBe("kg");
    });

    it("should return the value of the 'id' key when suffix is 'id'", () => {
      componentRef.setInput("suffix", "id");
      fixture.detectChanges();

      const result = component["displaySuffix"](testOption);
      expect(result).toBe(1);
    });

    it("should return the value of the 'name' key when suffix is 'name'", () => {
      componentRef.setInput("suffix", "name");
      fixture.detectChanges();

      const result = component["displaySuffix"](testOption);
      expect(result).toBe("Test Option");
    });

    it("should return undefined when suffix key exists but value is explicitly undefined", () => {
      const optionWithUndefinedUnit: TestOption = {
        id: 3,
        name: "Option with undefined unit",
        unit: undefined,
      };
      componentRef.setInput("suffix", "unit");
      fixture.detectChanges();

      const result = component["displaySuffix"](optionWithUndefinedUnit);
      expect(result).toBeUndefined();
    });

    it("should return empty string when suffix key exists but value is empty string", () => {
      const optionWithEmptyUnit: TestOption = {
        id: 4,
        name: "Option with empty unit",
        unit: "",
      };
      componentRef.setInput("suffix", "unit");
      fixture.detectChanges();

      const result = component["displaySuffix"](optionWithEmptyUnit);
      expect(result).toBe("");
    });

    it("should handle numeric values correctly", () => {
      componentRef.setInput("suffix", "id");
      fixture.detectChanges();

      const result = component["displaySuffix"](testOption);
      expect(result).toBe(1);
      expect(typeof result).toBe("number");
    });
  });

  it("gives null when the user chooses the none option", async () => {
    const user = userEvent.setup();
    const option: TestOption = { id: 1, name: "Test Option" };
    const form = createTestForm();
    form.controls.option.setValue(option);
    componentRef.setInput("form", form);
    componentRef.setInput("key", "option");
    componentRef.setInput("optionDisplayValue", "name");
    componentRef.setInput("options", [option]);
    fixture.detectChanges();

    await user.click(screen.getByRole("combobox"));
    await user.click(screen.getByRole("option", { name: "geen.generiek" }));

    expect(form.controls.option.value).toBeNull();
  });

  describe("the suffix of an option", () => {
    it("should translate a suffix that the backend sends as a key with a SNAKE_CASE constant", async () => {
      const user = userEvent.setup();
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "option");
      componentRef.setInput("optionDisplayValue", "name");
      componentRef.setInput("suffix", "suffix");
      componentRef.setInput("options", [
        {
          id: 1,
          name: "gemeente@example.com",
          suffix: "gegevens.mail.afzender.GEMEENTE",
        },
      ]);
      const translateService = TestBed.inject(TranslateService);
      translateService.setTranslation("nl", {
        "gegevens.mail.afzender.gemeente": "E-mailadres van de gemeente",
      });
      translateService.use("nl");
      fixture.detectChanges();
      await fixture.whenStable();

      await user.click(screen.getByRole("combobox"));

      expect(
        screen.getByRole("option", { name: /gemeente@example.com/ }),
      ).toHaveTextContent("E-mailadres van de gemeente");
    });
  });

  describe("subscript sizing", () => {
    const renderSelect = (inputs: Record<string, unknown> = {}) => {
      componentRef.setInput("form", createTestForm());
      componentRef.setInput("key", "option");
      componentRef.setInput("options", []);
      for (const [name, value] of Object.entries(inputs))
        componentRef.setInput(name, value);
      fixture.detectChanges();

      return fixture.debugElement.query(By.directive(MatFormField))
        .componentInstance.subscriptSizing;
    };

    it("should keep a fixed hint height by default, so the fields of a form stay aligned", () => {
      expect(renderSelect()).toBe("fixed");
    });

    it("should let a long hint grow the field when asked, so the hint does not run under the next field", () => {
      expect(renderSelect({ subscriptSizing: "dynamic" })).toBe("dynamic");
    });
  });

  describe("a disabled option", () => {
    it("should be shown, but cannot be selected", async () => {
      const user = userEvent.setup();
      const form = createTestForm();
      componentRef.setInput("form", form);
      componentRef.setInput("key", "option");
      componentRef.setInput("optionDisplayValue", "name");
      componentRef.setInput("options", [
        { id: 1, name: "fakeEnabledOption" },
        { id: 2, name: "fakeDisabledOption" },
      ]);
      componentRef.setInput(
        "optionDisabled",
        (option: TestOption) => option.id === 2,
      );
      fixture.detectChanges();
      await fixture.whenStable();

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
