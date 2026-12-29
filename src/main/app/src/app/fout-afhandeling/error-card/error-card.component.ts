/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, inject, input, linkedSignal } from "@angular/core";
import { takeUntilDestroyed } from "@angular/core/rxjs-interop";
import { MatCard, MatCardContent } from "@angular/material/card";
import { MatIcon } from "@angular/material/icon";
import { ActivatedRoute } from "@angular/router";
import { TranslatePipe } from "@ngx-translate/core";

@Component({
  selector: "zac-error-card",
  imports: [MatCard, MatCardContent, MatIcon, TranslatePipe],
  templateUrl: "./error-card.component.html",
  styleUrl: "./error-card.component.less",
  host: { class: "error-card-host" },
})
export class ErrorCardComponent {
  readonly title = input<string | undefined>("error-card.title.default");
  readonly text = input<string | undefined>("");
  readonly iconName = input<string | undefined>("indeterminate_question_box");

  protected readonly displayedTitle = linkedSignal(() => this.title());
  protected readonly displayedText = linkedSignal(() => this.text());
  protected readonly displayedIconName = linkedSignal(() => this.iconName());

  constructor() {
    inject(ActivatedRoute)
      .data.pipe(takeUntilDestroyed())
      .subscribe((data) => {
        const { title, text, iconName } = data as {
          title?: string;
          text?: string;
          iconName?: string;
        };
        if (title) this.displayedTitle.set(title);
        if (text) this.displayedText.set(text);
        if (iconName) this.displayedIconName.set(iconName);
      });
  }
}
