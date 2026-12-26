/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { ZoekenColumn } from "../../shared/dynamic-table/model/zoeken-column";
import { TextIcon } from "../../shared/edit/text-icon";
import { DagenPipe } from "../../shared/pipes/dagen.pipe";
import { DatumPipe } from "../../shared/pipes/datum.pipe";
import { I18nKeyPipe } from "../../shared/pipes/i18n-key.pipe";
import { StaticTextComponent } from "../../shared/static-text/static-text.component";
import { GeneratedType } from "../../shared/utils/generated-types";

@Component({
  selector: "zac-taak-zoek-object-details",
  imports: [DagenPipe, DatumPipe, I18nKeyPipe, StaticTextComponent],
  templateUrl: "./taak-zoek-object-details.component.html",
  styleUrl: "./taak-zoek-object-details.component.less",
})
export class TaakZoekObjectDetailsComponent {
  readonly taak = input.required<GeneratedType<"RestTaakZoekObject">>();
  readonly columns = input.required<ZoekenColumn[]>();
  readonly fataledatumIcon = input<TextIcon>();

  protected readonly zoekenColumn = ZoekenColumn;
}
