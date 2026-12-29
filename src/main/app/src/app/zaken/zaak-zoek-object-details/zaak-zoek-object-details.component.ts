/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input } from "@angular/core";
import { TranslatePipe } from "@ngx-translate/core";
import { ZoekenColumn } from "../../shared/dynamic-table/model/zoeken-column";
import { TextIcon } from "../../shared/edit/text-icon";
import { IndicatiesLayout } from "../../shared/indicaties/indicaties.component";
import { ZaakIndicatiesComponent } from "../../shared/indicaties/zaak-indicaties/zaak-indicaties.component";
import { DagenPipe } from "../../shared/pipes/dagen.pipe";
import { DatumPipe } from "../../shared/pipes/datum.pipe";
import { I18nKeyPipe } from "../../shared/pipes/i18n-key.pipe";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "../../shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { StaticTextComponent } from "../../shared/static-text/static-text.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakIdentificatieComponent } from "../../shared/zaak-identificatie/zaak-identificatie.component";

const TEXT_VALUES: Partial<
  Record<
    ZoekenColumn,
    (
      zaak: GeneratedType<"RestZaakZoekObject">,
    ) => string | number | null | undefined
  >
> = {
  [ZoekenColumn.BEHANDELAAR]: (zaak) => zaak.behandelaarNaam,
  [ZoekenColumn.COMMUNICATIEKANAAL]: (zaak) => zaak.communicatiekanaal,
  [ZoekenColumn.GROEP]: (zaak) => zaak.groepNaam,
  [ZoekenColumn.OMSCHRIJVING]: (zaak) => zaak.omschrijving,
  [ZoekenColumn.OPENSTAANDE_TAKEN]: (zaak) => zaak.aantalOpenstaandeTaken,
  [ZoekenColumn.RESULTAAT]: (zaak) => zaak.resultaattypeOmschrijving,
  [ZoekenColumn.STATUS]: (zaak) => zaak.statustypeOmschrijving,
  [ZoekenColumn.TOELICHTING]: (zaak) => zaak.toelichting,
  [ZoekenColumn.ZAAKTYPE]: (zaak) => zaak.zaaktypeOmschrijving,
};

@Component({
  selector: "zac-zaak-zoek-object-details",
  imports: [
    DagenPipe,
    DatumPipe,
    I18nKeyPipe,
    StaticTextComponent,
    TranslatePipe,
    VertrouwelijkaanduidingToTranslationKeyPipe,
    ZaakIdentificatieComponent,
    ZaakIndicatiesComponent,
  ],
  templateUrl: "./zaak-zoek-object-details.component.html",
  styleUrl: "./zaak-zoek-object-details.component.less",
})
export class ZaakZoekObjectDetailsComponent {
  readonly zaak = input.required<GeneratedType<"RestZaakZoekObject">>();
  readonly columns = input.required<ZoekenColumn[]>();
  readonly einddatumGeplandIcon = input<TextIcon>();
  readonly dagenTotStreefdatumIcon = input<TextIcon>();
  readonly uiterlijkeEinddatumAfdoeningIcon = input<TextIcon>();
  readonly indicatiesClass = input("");

  protected readonly zoekenColumn = ZoekenColumn;
  protected readonly indicatiesLayout = IndicatiesLayout;
  protected readonly textValues = TEXT_VALUES;
}
