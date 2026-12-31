/*
 * SPDX-FileCopyrightText: 2021-2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, computed, inject, input } from "@angular/core";
import { MatChipsModule } from "@angular/material/chips";
import { MatIconModule } from "@angular/material/icon";
import { MatTooltipModule } from "@angular/material/tooltip";
import { TranslatePipe, TranslateService } from "@ngx-translate/core";
import { IndicatieItem } from "../../model/indicatie-item";
import { DatumPipe } from "../../pipes/datum.pipe";
import { I18nKeyPipe } from "../../pipes/i18n-key.pipe";
import { GeneratedType } from "../../utils/generated-types";
import { toI18nKey } from "../../utils/i18n-key";
import { IndicatiesComponent } from "../indicaties.component";

@Component({
  selector: "zac-informatie-object-indicaties",
  imports: [
    I18nKeyPipe,
    MatChipsModule,
    MatIconModule,
    MatTooltipModule,
    TranslatePipe,
  ],
  templateUrl: "../indicaties.component.html",
  styleUrl: "../indicaties.component.less",
})
export class InformatieObjectIndicatiesComponent extends IndicatiesComponent {
  private readonly translateService = inject(TranslateService);

  datumPipe = new DatumPipe();

  readonly document = input<GeneratedType<"RestEnkelvoudigInformatieobject">>();
  readonly documentZoekObject =
    input<GeneratedType<"RestDocumentZoekObject">>();

  protected readonly indicaties = computed(() => this.createIndicaties());

  private createIndicaties(): IndicatieItem[] {
    const indicatieItems: IndicatieItem[] = [];
    const documentZoekObject = this.documentZoekObject();
    const indicaties = documentZoekObject
      ? documentZoekObject.indicaties
      : this.document()?.indicaties;

    indicaties?.forEach((indicatie) => {
      switch (indicatie) {
        case "VERGRENDELD":
          indicatieItems.push(
            new IndicatieItem(
              indicatie,
              "lock",
              this.getVergrendeldToelichting(),
            ).temporary(),
          );
          break;
        case "ONDERTEKEND":
          indicatieItems.push(
            new IndicatieItem(
              indicatie,
              "fact_check",
              this.getOndertekeningToelichting(),
            ),
          );
          break;
        case "BESLUIT":
          indicatieItems.push(
            new IndicatieItem(
              indicatie,
              "gavel",
              this.translateService.instant("msg.document.besluit"),
            ),
          );
          break;
        case "GEBRUIKSRECHT":
          indicatieItems.push(
            new IndicatieItem(indicatie, "privacy_tip", "").temporary(),
          );
          break;
        case "VERZONDEN":
          indicatieItems.push(
            new IndicatieItem(
              indicatie,
              "local_post_office",
              this.getVerzondenToelichting()?.toString() ?? "",
            ),
          );
          break;
        default:
          console.warn(
            "Indicatie " + String(indicatie) + " is niet gedefinieerd.",
          );
      }
    });

    return indicatieItems;
  }

  private getOndertekeningToelichting(): string {
    const documentZoekObject = this.documentZoekObject();
    if (documentZoekObject) {
      return this.joinSoortAndDatum(
        documentZoekObject.ondertekeningSoort,
        documentZoekObject.ondertekeningDatum,
      );
    }

    const ondertekening = this.document()?.ondertekening;
    return this.joinSoortAndDatum(ondertekening?.soort, ondertekening?.datum);
  }

  private joinSoortAndDatum(
    soort?: GeneratedType<"RestOndertekeningSoort"> | null,
    datum?: string | null,
  ) {
    const soortWeergave =
      soort &&
      this.translateService.instant(toI18nKey(`ondertekening.soort.${soort}`));
    return [soortWeergave, this.datumPipe.transform(datum)]
      .filter(Boolean)
      .join("-");
  }

  private getVerzondenToelichting() {
    const documentZoekObject = this.documentZoekObject();
    if (documentZoekObject) {
      return this.datumPipe.transform(documentZoekObject.verzenddatum);
    } else {
      return this.datumPipe.transform(this.document()?.verzenddatum);
    }
  }

  private getVergrendeldToelichting(): string {
    const documentZoekObject = this.documentZoekObject();
    if (documentZoekObject) {
      return this.translateService.instant("msg.document.vergrendeld", {
        gebruiker: documentZoekObject.vergrendeldDoor,
      });
    } else {
      return this.translateService.instant("msg.document.vergrendeld", {
        gebruiker: this.document()?.gelockedDoor?.naam,
      });
    }
  }
}
