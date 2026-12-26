/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { KeyValuePipe } from "@angular/common";
import { Component, computed, inject, input, output } from "@angular/core";
import { MatIconButton } from "@angular/material/button";
import { MatIcon } from "@angular/material/icon";
import {
  MatListOption,
  MatSelectionList,
  MatSelectionListChange,
} from "@angular/material/list";
import { MatMenu, MatMenuTrigger } from "@angular/material/menu";
import { TranslatePipe, TranslateService } from "@ngx-translate/core";
import { toI18nKey } from "../../utils/i18n-key";
import { ZoekenColumn } from "../model/zoeken-column";
import { SortPipe } from "../pipes/sort.pipe";
import { ColumnPickerValue } from "./column-picker-value";

@Component({
  selector: "zac-column-picker",
  imports: [
    KeyValuePipe,
    MatIconButton,
    MatMenuTrigger,
    MatMenu,
    MatIcon,
    MatSelectionList,
    MatListOption,
    TranslatePipe,
    SortPipe,
  ],
  standalone: true,
  templateUrl: "./column-picker.component.html",
  styleUrl: "./column-picker.component.less",
})
export class ColumnPickerComponent {
  private readonly translate = inject(TranslateService);

  readonly columnSrc = input(new Map<ZoekenColumn, ColumnPickerValue>());

  readonly columnsChanged = output<Map<ZoekenColumn, ColumnPickerValue>>();

  protected readonly columns = computed(() => {
    const columns = this.columnSrc();
    return new Map(
      [...columns.keys()]
        .filter((key) => columns.get(key) !== ColumnPickerValue.STICKY)
        .map((key): [ZoekenColumn, string] => [
          key,
          this.translate.instant(toI18nKey(key)),
        ]),
    );
  });
  private readonly selection = computed(() => {
    const columns = this.columnSrc();
    return [...columns.keys()].filter(
      (key) => columns.get(key) === ColumnPickerValue.VISIBLE,
    );
  });
  private changed = false;

  protected menuOpened() {
    this.changed = false;
  }

  protected selectionChanged($event: MatSelectionListChange) {
    this.changed = true;
    const columnSrc = this.columnSrc();
    $event.options.forEach((option) => {
      const column = option.value as ZoekenColumn;
      columnSrc.set(
        column,
        columnSrc.get(column) === ColumnPickerValue.VISIBLE
          ? ColumnPickerValue.HIDDEN
          : ColumnPickerValue.VISIBLE,
      );
    });
  }

  protected updateColumns() {
    if (this.changed) {
      this.columnsChanged.emit(this.columnSrc());
    }
  }

  protected isSelected(column: ZoekenColumn) {
    return this.selection().includes(column);
  }
}
