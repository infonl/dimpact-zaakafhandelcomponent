/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { MAT_DATE_LOCALE } from "@angular/material/core";
import { provideTranslateService } from "@ngx-translate/core";
import { render, RenderResult, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { provideZacDateAdapter } from "../../../../date-time";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { DateFilterComponent } from "./date-filter.component";

type DateRange = GeneratedType<"RestDateRange">;

const LABEL = "fakeDatumLabel";
const JANUARY_15 = "2026-01-15";
const MARCH_31 = "2026-03-31";
const TYPED_JUNE_1 = "01-06-2026";
const JUNE_1 = "2026-06-01";
const TYPED_DECEMBER_31 = "31-12-2026";
const DECEMBER_31 = "2026-12-31";

describe(DateFilterComponent.name, () => {
  let rerender: RenderResult<DateFilterComponent>["rerender"];
  let changed: jest.Mock<void, [DateRange]>;

  const user = userEvent.setup({ delay: null });

  async function setup(inputs: { range?: DateRange | undefined } = {}) {
    changed = jest.fn();
    ({ rerender } = await render(DateFilterComponent, {
      inputs: { label: LABEL, ...inputs },
      on: { changed },
      providers: [
        provideTranslateService(),
        provideZacDateAdapter(),
        { provide: MAT_DATE_LOCALE, useValue: "nl-NL" },
      ],
    }));
  }

  function panelHeader() {
    return screen.getByRole("button", { name: LABEL });
  }

  function vanField() {
    return screen.getByRole("textbox", { name: "zoeken.filter.van" });
  }

  function totField() {
    return screen.getByRole("textbox", { name: "zoeken.filter.tot-en-met" });
  }

  async function typeDate(field: HTMLElement, typed: string) {
    await user.clear(field);
    await user.type(field, typed);
    await user.tab();
  }

  describe("showing the range", () => {
    it("shows the label as the panel title", async () => {
      await setup();

      expect(panelHeader()).toBeVisible();
    });

    it.each([
      ["no range is given", {}],
      ["the range is undefined", { range: undefined }],
      ["the range has no dates", { range: {} }],
    ])("is collapsed when %s", async (_description, inputs) => {
      await setup(inputs);

      expect(panelHeader()).toHaveAttribute("aria-expanded", "false");
    });

    it.each([
      ["a start date", { from: JANUARY_15 }],
      ["an end date", { through: MARCH_31 }],
    ])("is expanded when the range has %s", async (_description, range) => {
      await setup({ range });

      expect(panelHeader()).toHaveAttribute("aria-expanded", "true");
    });

    it("shows the date of an old saved search that holds a UTC instant on the day the user picked", async () => {
      await setup({ range: { from: "2026-07-29T22:00:00.000Z" } });

      expect(vanField()).toHaveValue("30-07-2026");
    });

    it("fills the start and end date fields from the range", async () => {
      await setup({ range: { from: JANUARY_15, through: MARCH_31 } });

      expect(vanField()).toHaveValue("15-01-2026");
      expect(totField()).toHaveValue("31-03-2026");
    });

    it("offers to clear a filled field and to pick a date for an empty field", async () => {
      await setup({ range: { from: JANUARY_15 } });

      expect(
        screen.getAllByRole("button", { name: "actie.wissen.aria-label" }),
      ).toHaveLength(1);
      expect(
        screen.getAllByRole("button", { name: "Open calendar" }),
      ).toHaveLength(1);
    });

    it("keeps showing the dates it started with when the range input changes afterwards", async () => {
      await setup({ range: { from: JANUARY_15 } });

      await rerender({
        inputs: { range: { from: MARCH_31 } },
        partialUpdate: true,
      });

      expect(vanField()).toHaveValue("15-01-2026");
    });

    it("expands when the range input gets a date afterwards", async () => {
      await setup();

      await rerender({
        inputs: { range: { through: MARCH_31 } },
        partialUpdate: true,
      });

      expect(panelHeader()).toHaveAttribute("aria-expanded", "true");
    });
  });

  describe("changing a date", () => {
    it("emits a range with the picked start date when there was no range", async () => {
      await setup({ range: undefined });
      await user.click(panelHeader());

      await typeDate(vanField(), TYPED_JUNE_1);

      expect(changed).toHaveBeenCalledTimes(1);
      expect(changed).toHaveBeenCalledWith({
        from: JUNE_1,
        through: undefined,
      });
    });

    it("emits the picked date without a time", async () => {
      await setup();
      await user.click(panelHeader());

      await typeDate(vanField(), "30-07-2026");
      await typeDate(totField(), "30-07-2026");

      expect(changed).toHaveBeenLastCalledWith({
        from: "2026-07-30",
        through: "2026-07-30",
      });
    });

    it("keeps the picked start date when an end date is picked afterwards", async () => {
      await setup();
      await user.click(panelHeader());

      await typeDate(vanField(), TYPED_JUNE_1);
      await typeDate(totField(), TYPED_DECEMBER_31);

      expect(changed).toHaveBeenCalledTimes(2);
      expect(changed).toHaveBeenLastCalledWith({
        from: JUNE_1,
        through: DECEMBER_31,
      });
    });

    it("emits the range with the new date and the unchanged other date", async () => {
      await setup({ range: { from: JANUARY_15, through: MARCH_31 } });

      await typeDate(vanField(), TYPED_JUNE_1);

      expect(changed).toHaveBeenCalledWith({ from: JUNE_1, through: MARCH_31 });
    });

    it("writes a changed date into the range object of the parent when that date was already set", async () => {
      const range: DateRange = { from: JANUARY_15, through: MARCH_31 };
      await setup({ range });

      await typeDate(vanField(), TYPED_JUNE_1);

      expect(range).toEqual({ from: JUNE_1, through: MARCH_31 });
      expect(changed).toHaveBeenCalledWith(range);
    });

    it("leaves the range object of the parent untouched when the changed date was not set yet", async () => {
      const range: DateRange = {};
      await setup({ range });
      await user.click(panelHeader());

      await typeDate(vanField(), TYPED_JUNE_1);

      expect(range).toEqual({});
      expect(changed).toHaveBeenCalledWith({
        from: JUNE_1,
        through: undefined,
      });
    });

    it("emits the range without the start date when that date is cleared", async () => {
      await setup({ range: { from: JANUARY_15, through: MARCH_31 } });

      await user.click(
        screen.getAllByRole("button", { name: "actie.wissen.aria-label" })[0],
      );

      expect(changed).toHaveBeenCalledTimes(1);
      expect(changed).toHaveBeenCalledWith({
        from: undefined,
        through: MARCH_31,
      });
      expect(vanField()).toHaveValue("");
    });

    it("collapses when its only date is cleared", async () => {
      await setup({ range: { from: JANUARY_15 } });

      await user.click(
        screen.getByRole("button", { name: "actie.wissen.aria-label" }),
      );

      expect(panelHeader()).toHaveAttribute("aria-expanded", "false");
    });

    it("collapses when a date that was picked without a range is cleared again", async () => {
      await setup();
      await user.click(panelHeader());
      await typeDate(vanField(), TYPED_JUNE_1);

      await user.click(
        screen.getByRole("button", { name: "actie.wissen.aria-label" }),
      );

      expect(changed).toHaveBeenLastCalledWith({
        from: undefined,
        through: undefined,
      });
      expect(panelHeader()).toHaveAttribute("aria-expanded", "false");
    });
  });
});
