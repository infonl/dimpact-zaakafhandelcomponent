/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { TranslatePipe } from "@ngx-translate/core";
import { I18nKeyPipe } from "../../shared/pipes/i18n-key.pipe";
import { StaticTextComponent } from "../../shared/static-text/static-text.component";
import { GeneratedType } from "../../shared/utils/generated-types";

@Component({
  selector: "zac-bag-nummeraanduiding-gegevens",
  templateUrl: "./bag-nummeraanduiding-gegevens.component.html",
  styleUrl: "./bag-nummeraanduiding-gegevens.component.less",
  standalone: true,
  imports: [I18nKeyPipe, StaticTextComponent, TranslatePipe],
})
export class BagNummeraanduidingGegevensComponent {
  readonly nummeraanduiding =
    input.required<GeneratedType<"RestNummeraanduiding">>();
}
