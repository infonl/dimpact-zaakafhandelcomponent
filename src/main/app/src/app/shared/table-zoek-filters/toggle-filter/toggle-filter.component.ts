/*
 * SPDX-FileCopyrightText: 2021-2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  computed,
  input,
  linkedSignal,
  output,
} from "@angular/core";
import { MatButtonModule } from "@angular/material/button";
import { MatIconModule } from "@angular/material/icon";
import { TranslatePipe } from "@ngx-translate/core";
import { ToggleSwitchOptions } from "./toggle-switch-options";

@Component({
  selector: "zac-toggle-filter",
  imports: [MatButtonModule, MatIconModule, TranslatePipe],
  standalone: true,
  templateUrl: "./toggle-filter.component.html",
  styleUrl: "./toggle-filter.component.less",
})
export class ToggleFilterComponent {
  readonly label = input.required<string>();
  readonly selected = input<ToggleSwitchOptions>(
    ToggleSwitchOptions.INDETERMINATE,
  );
  protected readonly state = linkedSignal(() => this.selected());
  protected readonly pressed = computed(() => {
    switch (this.state()) {
      case ToggleSwitchOptions.CHECKED:
        return "true";
      case ToggleSwitchOptions.UNCHECKED:
        return "false";
      case ToggleSwitchOptions.INDETERMINATE:
        return "mixed";
    }
  });
  protected readonly checkedIcon = input("check_circle");
  readonly unCheckedIcon = input("cancel");
  protected readonly indeterminateIcon = input("radio_button_unchecked");
  readonly changed = output<ToggleSwitchOptions>();

  protected readonly toggleSwitchOptions = ToggleSwitchOptions;

  protected toggle() {
    switch (this.state()) {
      case ToggleSwitchOptions.CHECKED:
        this.state.set(ToggleSwitchOptions.UNCHECKED);
        break;
      case ToggleSwitchOptions.UNCHECKED:
        this.state.set(ToggleSwitchOptions.INDETERMINATE);
        break;
      case ToggleSwitchOptions.INDETERMINATE:
        this.state.set(ToggleSwitchOptions.CHECKED);
        break;
    }

    this.changed.emit(this.state());
  }
}
