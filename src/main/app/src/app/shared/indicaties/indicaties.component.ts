/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, computed, input, Signal } from "@angular/core";
import { IndicatieItem } from "../model/indicatie-item";

export enum IndicatiesLayout {
  SEARCH = "SEARCH",
  COMPACT = "COMPACT",
  EXTENDED = "EXTENDED",
}

@Component({
  standalone: true,
  template: "",
})
export abstract class IndicatiesComponent {
  protected Layout = IndicatiesLayout;
  readonly layout = input.required<IndicatiesLayout>();
  protected readonly layoutClass = computed(() => this.layout().toLowerCase());
  protected abstract readonly indicaties: Signal<IndicatieItem[]>;
}
