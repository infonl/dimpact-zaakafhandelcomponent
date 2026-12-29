/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { FormControl, FormGroup, Validators } from "@angular/forms";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import { Toolbar } from "ngx-editor";
import { CustomValidators } from "../../validators/customValidators";
import { ZacHtmlEditor } from "./html-editor";

type TestForm = {
  content: FormControl<string | null>;
};

const renderHtmlEditor = async (
  control: FormControl<string | null> = new FormControl<string | null>(null),
  inputs: { toolbar?: Toolbar; isPlainText?: boolean } = {},
) => {
  const { fixture } = await render(ZacHtmlEditor<TestForm, keyof TestForm>, {
    inputs: {
      form: new FormGroup<TestForm>({ content: control }),
      key: "content",
      ...inputs,
    },
    providers: [provideTranslateService()],
  });
  return { component: fixture.componentInstance, control };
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
      const { component, control } = await renderHtmlEditor();

      component["editor"]().commands.insertText("Typed content").exec();

      expect(control.value).toBe("<p>Typed content</p>");
    });
  });

  describe("Toolbar configuration", () => {
    it("should use custom toolbar when provided", async () => {
      const customToolbar: Toolbar = [["bold", "italic"]];
      const { component } = await renderHtmlEditor(undefined, {
        toolbar: customToolbar,
      });

      expect(component["computedToolbar"]()).toEqual(customToolbar);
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
    it("should use plain text schema when isPlainText is true", async () => {
      const { component } = await renderHtmlEditor(undefined, {
        isPlainText: true,
      });

      expect(component["computedToolbar"]()).toEqual([]);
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
        const { component, control } = await renderHtmlEditor(
          new FormControl(initialValue),
          { isPlainText: true },
        );

        component["editor"]().commands.insertText("Typed subject").exec();

        expect(control.value).toBe("Typed subject");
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
