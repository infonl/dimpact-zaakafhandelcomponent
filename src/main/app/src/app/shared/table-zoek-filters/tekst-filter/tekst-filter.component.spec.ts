/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent, { UserEvent } from "@testing-library/user-event";
import { TekstFilterComponent } from "./tekst-filter.component";

describe(TekstFilterComponent.name, () => {
  const setup = async (
    inputs: { value?: string | null; label?: string } = {},
  ) => {
    const changed = jest.fn<void, [string]>();
    const { rerender } = await render(TekstFilterComponent, {
      inputs: { label: "titel", ...inputs },
      on: { changed },
      providers: [provideTranslateService()],
    });
    return { rerender, changed, user: userEvent.setup({ delay: null }) };
  };

  const input = () => screen.getByRole("textbox");

  const replaceText = async (user: UserEvent, text: string) => {
    await user.clear(input());
    await user.type(input(), text);
  };

  describe("the text field", () => {
    it("is named after the translated label, so that a screen reader user knows what it filters", async () => {
      await setup({ label: "zaak.identificatie" });

      expect(
        screen.getByRole("textbox", { name: "zaak.identificatie" }),
      ).toBeInTheDocument();
    });

    it("is pre-filled with the bound value", async () => {
      await setup({ value: "fakeValue" });

      expect(input()).toHaveValue("fakeValue");
    });

    it.each([
      ["no value is bound", {}],
      ["the bound value is null", { value: null }],
    ])("is empty when %s", async (_description, inputs) => {
      await setup(inputs);

      expect(input()).toHaveValue("");
    });

    it("shows the value that the parent binds after initialisation, so that the text matches the filter in use", async () => {
      const { rerender } = await setup({ value: "fakeInitialValue" });

      await rerender({
        inputs: { value: "fakeParentValue" },
        partialUpdate: true,
      });

      await waitFor(() => expect(input()).toHaveValue("fakeParentValue"));
    });
  });

  describe("emitting the text", () => {
    it("emits the changed text when the text field loses focus", async () => {
      const { changed, user } = await setup({ value: "fakeOldValue" });

      await replaceText(user, "fakeNewValue");
      await user.tab();

      expect(changed).toHaveBeenCalledTimes(1);
      expect(changed).toHaveBeenCalledWith("fakeNewValue");
    });

    it("emits the changed text when Enter is pressed", async () => {
      const { changed, user } = await setup({ value: "fakeOldValue" });

      await replaceText(user, "fakeNewValue");
      await user.keyboard("{Enter}");

      expect(changed).toHaveBeenCalledTimes(1);
      expect(changed).toHaveBeenCalledWith("fakeNewValue");
    });

    it("emits the changed text when the search icon is clicked", async () => {
      const { changed, user } = await setup({ value: "fakeOldValue" });

      await replaceText(user, "fakeNewValue");
      await user.click(
        screen.getByRole("button", { name: "actie.zoeken: titel" }),
      );

      expect(changed).toHaveBeenCalledTimes(1);
      expect(changed).toHaveBeenCalledWith("fakeNewValue");
    });

    it("emits an empty string when the text is erased", async () => {
      const { changed, user } = await setup({ value: "fakeOldValue" });

      await user.clear(input());
      await user.tab();

      expect(changed).toHaveBeenCalledTimes(1);
      expect(changed).toHaveBeenCalledWith("");
    });

    it("does not emit when the text equals the bound value", async () => {
      const { changed, user } = await setup({ value: "fakeValue" });

      await user.click(input());
      await user.tab();

      expect(changed).not.toHaveBeenCalled();
    });

    it("emits each changed text only once, without the parent binding it back", async () => {
      const { changed, user } = await setup({ value: "fakeOldValue" });

      await replaceText(user, "fakeNewValue");
      await user.keyboard("{Enter}");
      await user.tab();
      await user.click(
        screen.getByRole("button", { name: "actie.zoeken: titel" }),
      );
      await replaceText(user, "fakeNewerValue");
      await user.tab();

      expect(changed.mock.calls).toEqual([
        ["fakeNewValue"],
        ["fakeNewerValue"],
      ]);
    });

    it("emits an empty string once when the empty text field first loses focus while no value is bound", async () => {
      const { changed, user } = await setup();

      await user.click(input());
      await user.tab();
      await user.click(input());
      await user.tab();

      expect(changed.mock.calls).toEqual([[""]]);
    });

    it("emits the text again when the user returns to the bound value after a change", async () => {
      const { changed, user } = await setup({ value: "fakeOldValue" });

      await replaceText(user, "fakeNewValue");
      await user.tab();
      await replaceText(user, "fakeOldValue");
      await user.tab();

      expect(changed.mock.calls).toEqual([["fakeNewValue"], ["fakeOldValue"]]);
    });
  });
});
