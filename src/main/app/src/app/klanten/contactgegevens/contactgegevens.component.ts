/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input, output } from "@angular/core";
import { MatButtonModule } from "@angular/material/button";
import { MatExpansionModule } from "@angular/material/expansion";
import { MatIconModule } from "@angular/material/icon";
import { TranslatePipe } from "@ngx-translate/core";
import { StaticTextComponent } from "../../shared/static-text/static-text.component";
import { GeneratedType } from "../../shared/utils/generated-types";

@Component({
  selector: "zac-contactgegevens",
  imports: [
    MatExpansionModule,
    MatButtonModule,
    MatIconModule,
    TranslatePipe,
    StaticTextComponent,
  ],
  standalone: true,
  templateUrl: "./contactgegevens.component.html",
  styleUrl: "./contactgegevens.component.less",
})
export class ContactgegevensComponent {
  readonly toevoegenToegestaan = input.required<boolean>();
  readonly contactDetails = input.required<GeneratedType<"ContactDetails">>();

  readonly add = output<void>();
}
