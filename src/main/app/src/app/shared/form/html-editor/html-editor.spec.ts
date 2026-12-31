/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { FormControl, FormGroup, Validators } from "@angular/forms";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { Toolbar } from "ngx-editor";
import { CustomValidators } from "../../validators/customValidators";
import { ZacHtmlEditor } from "./html-editor";

type TestForm = {
  content: FormControl<string | null>;
};

const renderHtmlEditor = async (
  control: FormControl<string | null> = new FormControl<string | null>(null),
  inputs: {
    toolbar?: Toolbar;
    isPlainText?: boolean;
    variables?: string[];
  } = {},
) => {
  await render(ZacHtmlEditor<TestForm, keyof TestForm>, {
    inputs: {
      form: new FormGroup<TestForm>({ content: control }),
      key: "content",
      ...inputs,
    },
    providers: [provideTranslateService()],
  });
  return { control };
};

const insertVariable = async (name: string) => {
  const user = userEvent.setup();
  await user.click(screen.getByRole("button", { name: "variabelen" }));
  await user.click(
    await screen.findByRole("menuitem", { name: new RegExp(`^${name}:`) }),
  );
};

describe(ZacHtmlEditor.name, () => {
  describe("Basic functionality", () => {
    it("should display the control value in the editor", async () => {
      const { control } = await renderHtmlEditor();

      control.setValue("Test content");

      expect(await screen.findByText("Test content")).toBeInTheDocument();
    });

    it("should display the editor menu", async () => {
      await renderHtmlEditor();

      expect(screen.getByRole("button", { name: "Bold" })).toBeInTheDocument();
    });

    it("should keep a value set by code as it is, without rewriting it to HTML", async () => {
      const { control } = await renderHtmlEditor();

      control.setValue("Test content");

      expect(await screen.findByText("Test content")).toBeInTheDocument();
      expect(control.value).toBe("Test content");
    });
  });

  describe("outputFormat", () => {
    it("should output an HTML string when the user edits a control that starts as null", async () => {
      const { control } = await renderHtmlEditor(undefined, {
        variables: ["fakeNaam"],
      });

      await insertVariable("fakeNaam");

      expect(control.value).toBe("<p>{fakeNaam}</p>");
    });
  });

  describe("Toolbar configuration", () => {
    it("should use custom toolbar when provided", async () => {
      const customToolbar: Toolbar = [["bold", "italic"]];
      await renderHtmlEditor(undefined, { toolbar: customToolbar });

      expect(screen.getByRole("button", { name: "Bold" })).toBeInTheDocument();
      expect(
        screen.getByRole("button", { name: "Italic" }),
      ).toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "Underline" }),
      ).not.toBeInTheDocument();
    });
  });

  describe("Validation", () => {
    it("should show a character counter for the maxlength validator", async () => {
      await renderHtmlEditor(new FormControl(null, Validators.maxLength(100)));

      expect(screen.getByText("0 / 100")).toBeInTheDocument();
    });

    it("should display required validation error when field is empty and has required validator", async () => {
      const control = new FormControl<string | null>(null, Validators.required);
      control.markAsTouched();
      control.markAsDirty();
      await renderHtmlEditor(control);

      expect(screen.getByText("validators.required")).toBeInTheDocument();
    });

    it("should not display validation error when field is valid", async () => {
      const { control } = await renderHtmlEditor(
        new FormControl<string | null>(null, Validators.required),
      );

      control.setValue("Valid content");

      expect(await screen.findByText("Valid content")).toBeInTheDocument();
      expect(screen.queryByText("validators.required")).not.toBeInTheDocument();
    });

    it("should display maxlength validation error when content exceeds limit", async () => {
      const { control } = await renderHtmlEditor(
        new FormControl<string | null>(null, Validators.maxLength(10)),
      );

      control.setValue(
        "This content is too long and exceeds the maximum length",
      );

      expect(
        await screen.findByText("validators.maxlength"),
      ).toBeInTheDocument();
    });

    it("should add nonEmptyHtmlElement validator when field has required validator", async () => {
      const { control } = await renderHtmlEditor(
        new FormControl<string | null>(null, Validators.required),
      );

      expect(control.hasValidator(CustomValidators.nonEmptyHtmlElement)).toBe(
        true,
      );
    });
  });

  describe("Plain text schema", () => {
    it("should offer no text styles when isPlainText is true", async () => {
      await renderHtmlEditor(undefined, { isPlainText: true });

      expect(
        screen.getByRole("button", { name: "variabelen" }),
      ).toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "Bold" }),
      ).not.toBeInTheDocument();
    });

    it("should strip html tags", async () => {
      const { control } = await renderHtmlEditor(undefined, {
        isPlainText: true,
      });

      control.setValue("<p>Test content</p>");

      await waitFor(() => expect(control.value).toBe("Test content"));
    });

    it.each([null, ""])(
      "should output plain text when the user types into a control that starts as %p",
      async (initialValue) => {
        const { control } = await renderHtmlEditor(
          new FormControl(initialValue),
          { isPlainText: true, variables: ["fakeNaam"] },
        );

        await insertVariable("fakeNaam");

        expect(control.value).toBe("{fakeNaam}");
      },
    );
  });

  it("should strip html tags from a plain text value that is set before the editor renders", async () => {
    const { control } = await renderHtmlEditor(
      new FormControl("<p>Test content</p>"),
      { isPlainText: true },
    );

    expect(control.value).toBe("Test content");
  });
});
