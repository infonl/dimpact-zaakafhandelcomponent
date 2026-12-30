/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ZoekenColumn } from "../model/zoeken-column";
import { ColumnPickerValue } from "./column-picker-value";
import { ColumnPickerComponent } from "./column-picker.component";

type Columns = Map<ZoekenColumn, ColumnPickerValue>;

describe(ColumnPickerComponent.name, () => {
  const user = userEvent.setup({ delay: null });

  const setup = async (columnSrc: Columns) => {
    const columnsChanged = jest.fn<void, [Columns]>();
    const { rerender } = await render(ColumnPickerComponent, {
      inputs: { columnSrc },
      on: { columnsChanged },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        const translateService = testBed.inject(TranslateService);
        translateService.setTranslation("nl", {
          [ZoekenColumn.NAAM]: "Zaaknaam",
          [ZoekenColumn.CREATIEDATUM]: "Aangemaakt op",
          [ZoekenColumn.STARTDATUM]: "Startdatum",
        });
        translateService.use("nl");
      },
    });
    const bindColumns = (newColumnSrc: Columns) =>
      rerender({
        inputs: { columnSrc: newColumnSrc },
        on: { columnsChanged },
        partialUpdate: true,
      });
    return { bindColumns, columnsChanged };
  };

  const menuButton = () =>
    screen.getByRole("button", { name: "actie.kolommen.wijzig" });

  const openMenu = async () => {
    await user.click(menuButton());
    return screen.getByRole("listbox");
  };

  const closeMenu = async () => {
    await user.click(menuButton());
  };

  const optionNames = () =>
    screen.getAllByRole("option").map((option) => option.textContent.trim());

  const selectedOptionNames = () =>
    screen
      .getAllByRole("option", { selected: true })
      .map((option) => option.textContent.trim());

  describe("the menu", () => {
    it("lists the translated non-sticky columns, sorted by their translation", async () => {
      await setup(
        new Map([
          [ZoekenColumn.SELECT, ColumnPickerValue.STICKY],
          [ZoekenColumn.NAAM, ColumnPickerValue.VISIBLE],
          [ZoekenColumn.STARTDATUM, ColumnPickerValue.HIDDEN],
          [ZoekenColumn.CREATIEDATUM, ColumnPickerValue.VISIBLE],
        ]),
      );

      await openMenu();

      expect(optionNames()).toEqual([
        "Aangemaakt op",
        "Startdatum",
        "Zaaknaam",
      ]);
    });

    it("selects the visible columns", async () => {
      await setup(
        new Map([
          [ZoekenColumn.NAAM, ColumnPickerValue.VISIBLE],
          [ZoekenColumn.STARTDATUM, ColumnPickerValue.HIDDEN],
          [ZoekenColumn.CREATIEDATUM, ColumnPickerValue.VISIBLE],
        ]),
      );

      await openMenu();

      expect(selectedOptionNames()).toEqual(["Aangemaakt op", "Zaaknaam"]);
    });

    it("shows the columns and visible columns of a different map bound by the parent", async () => {
      const { bindColumns } = await setup(
        new Map([
          [ZoekenColumn.NAAM, ColumnPickerValue.HIDDEN],
          [ZoekenColumn.CREATIEDATUM, ColumnPickerValue.VISIBLE],
        ]),
      );

      await bindColumns(
        new Map([
          [ZoekenColumn.NAAM, ColumnPickerValue.VISIBLE],
          [ZoekenColumn.STARTDATUM, ColumnPickerValue.HIDDEN],
          [ZoekenColumn.CREATIEDATUM, ColumnPickerValue.VISIBLE],
        ]),
      );
      await openMenu();

      expect(optionNames()).toEqual([
        "Aangemaakt op",
        "Startdatum",
        "Zaaknaam",
      ]);
      expect(selectedOptionNames()).toEqual(["Aangemaakt op", "Zaaknaam"]);
    });
  });

  describe("toggling columns", () => {
    it("emits, when the menu closes, the bound map with the toggled columns", async () => {
      const columns = new Map([
        [ZoekenColumn.SELECT, ColumnPickerValue.STICKY],
        [ZoekenColumn.NAAM, ColumnPickerValue.VISIBLE],
        [ZoekenColumn.STARTDATUM, ColumnPickerValue.HIDDEN],
        [ZoekenColumn.CREATIEDATUM, ColumnPickerValue.VISIBLE],
      ]);
      const { columnsChanged } = await setup(columns);

      await openMenu();
      await user.click(screen.getByRole("option", { name: "Zaaknaam" }));
      await user.click(screen.getByRole("option", { name: "Startdatum" }));

      expect(columnsChanged).not.toHaveBeenCalled();

      await closeMenu();

      expect(columnsChanged).toHaveBeenCalledTimes(1);
      expect(columnsChanged.mock.calls[0][0]).toBe(columns);
      expect(columns).toEqual(
        new Map([
          [ZoekenColumn.SELECT, ColumnPickerValue.STICKY],
          [ZoekenColumn.NAAM, ColumnPickerValue.HIDDEN],
          [ZoekenColumn.STARTDATUM, ColumnPickerValue.VISIBLE],
          [ZoekenColumn.CREATIEDATUM, ColumnPickerValue.VISIBLE],
        ]),
      );
    });

    it("writes a toggled column into the bound map before the menu closes", async () => {
      const columns = new Map([[ZoekenColumn.NAAM, ColumnPickerValue.VISIBLE]]);
      await setup(columns);

      await openMenu();
      await user.click(screen.getByRole("option", { name: "Zaaknaam" }));

      expect(columns.get(ZoekenColumn.NAAM)).toBe(ColumnPickerValue.HIDDEN);
    });

    it("writes toggles into, and emits, the map the parent bound most recently", async () => {
      const { bindColumns, columnsChanged } = await setup(
        new Map([[ZoekenColumn.NAAM, ColumnPickerValue.VISIBLE]]),
      );
      const newColumns = new Map([
        [ZoekenColumn.STARTDATUM, ColumnPickerValue.HIDDEN],
      ]);

      await bindColumns(newColumns);
      await openMenu();
      await user.click(screen.getByRole("option", { name: "Startdatum" }));
      await closeMenu();

      expect(columnsChanged).toHaveBeenCalledTimes(1);
      expect(columnsChanged.mock.calls[0][0]).toBe(newColumns);
      expect(newColumns.get(ZoekenColumn.STARTDATUM)).toBe(
        ColumnPickerValue.VISIBLE,
      );
    });

    it("does not emit when the menu closes without a toggled column", async () => {
      const { columnsChanged } = await setup(
        new Map([[ZoekenColumn.NAAM, ColumnPickerValue.VISIBLE]]),
      );

      await openMenu();
      await closeMenu();

      expect(columnsChanged).not.toHaveBeenCalled();
    });

    it("does not emit again when the menu is reopened and closed without a toggled column", async () => {
      const { columnsChanged } = await setup(
        new Map([[ZoekenColumn.NAAM, ColumnPickerValue.VISIBLE]]),
      );

      await openMenu();
      await user.click(screen.getByRole("option", { name: "Zaaknaam" }));
      await closeMenu();
      await openMenu();
      await closeMenu();

      expect(columnsChanged).toHaveBeenCalledTimes(1);
    });
  });
});
