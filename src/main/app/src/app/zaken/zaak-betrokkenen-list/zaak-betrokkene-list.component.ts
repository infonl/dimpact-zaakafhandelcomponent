/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, computed, inject, input, signal } from "@angular/core";
import { MatButtonModule } from "@angular/material/button";
import { MatIconModule } from "@angular/material/icon";
import { MatTableModule } from "@angular/material/table";
import { MatTooltipModule } from "@angular/material/tooltip";
import { TranslatePipe, TranslateService } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import { KlantenService } from "../../klanten/klanten.service";
import { dialogWrite } from "../../shared/dialog/dialog-write";
import { TypedMatCellDefDirective } from "../../shared/directives/typed-mat-cell-def.directive";
import { DatumPipe } from "../../shared/pipes/datum.pipe";
import { ReadMoreComponent } from "../../shared/read-more/read-more.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { toI18nKey } from "../../shared/utils/i18n-key";
import { BetrokkeneIdentificatie } from "../model/betrokkeneIdentificatie";
import { BetrokkeneLinkComponent } from "../zaak-betrokkenen/betrokkene-link.component";
import { ZaakDialogService } from "../zaak-dialog.service";
import { ZakenService } from "../zaken.service";

@Component({
  selector: "zac-zaak-betrokkene-list",
  imports: [
    MatButtonModule,
    MatIconModule,
    MatTableModule,
    TypedMatCellDefDirective,
    MatTooltipModule,
    TranslatePipe,
    ReadMoreComponent,
    BetrokkeneLinkComponent,
  ],
  standalone: true,
  templateUrl: "./zaak-betrokkene-list.component.html",
  styleUrl: "./zaak-betrokkene-list.component.less",
})
export class ZaakBetrokkeneListComponent {
  private readonly zakenService = inject(ZakenService);
  private readonly klantenService = inject(KlantenService);
  private readonly zaakDialogService = inject(ZaakDialogService);
  private readonly queryClient = inject(QueryClient);
  private readonly translateService = inject(TranslateService);
  private readonly datumPipe = new DatumPipe();

  readonly zaak = input.required<GeneratedType<"RestZaak">>();

  protected readonly betrokkenenQuery = injectQuery(() =>
    this.zakenService.listBetrokkenenVoorZaakQuery(this.zaak().uuid),
  );

  private readonly deleteBetrokkeneMutation = injectMutation(() =>
    this.zakenService.deleteBetrokkene(),
  );

  protected readonly betrokkenen = computed(
    () => this.betrokkenenQuery.data() ?? [],
  );

  protected readonly betrokkenenColumns = [
    "roltype",
    "betrokkenegegevens",
    "betrokkeneidentificatie",
    "roltoelichting",
    "actions",
  ] as const;

  protected readonly betrokkeneGegevens = signal<
    ReadonlyMap<GeneratedType<"RestZaakBetrokkene">, string>
  >(new Map());

  protected async betrokkeneGegevensOphalen(
    betrokkene: GeneratedType<"RestZaakBetrokkene">,
  ) {
    this.setBetrokkeneGegevens(betrokkene, "LOADING");
    switch (betrokkene.type) {
      case "NATUURLIJK_PERSOON": {
        const persoon = await this.queryClient.query({
          ...this.klantenService.readPersoon(
            betrokkene.temporaryPersonId!,
            this.zaak().zaaktype.uuid,
          ),
          staleTime: "static",
        });
        let gegevens = persoon.naam ?? "";
        if (persoon.geboortedatum) {
          gegevens += `, ${this.datumPipe.transform(persoon.geboortedatum)}`;
        }
        if (persoon.verblijfplaats) gegevens += `,\n${persoon.verblijfplaats}`;
        this.setBetrokkeneGegevens(betrokkene, gegevens);
        break;
      }
      case "NIET_NATUURLIJK_PERSOON":
      case "VESTIGING": {
        const betrokkeneIdentificatie = new BetrokkeneIdentificatie(betrokkene);

        const bedrijf = await this.queryClient.query({
          ...this.klantenService.readBedrijfProfiel(betrokkeneIdentificatie),
          staleTime: "static",
        });

        let gegevens = bedrijf.eersteHandelsnaam ?? bedrijf.naam ?? "";

        if (bedrijf.type) {
          gegevens += `,\n${this.translateService.instant(toI18nKey(bedrijf.type))}`;
        }
        console.log(bedrijf)

        if (bedrijf.adressen) {
          bedrijf.adressen.forEach((adres) => {
            if (adres.type === "bezoekadres") {
              gegevens += `,\n${adres.volledigAdres}`;
            }
          })
        }
        this.setBetrokkeneGegevens(betrokkene, gegevens);
        break;
      }
      case "ORGANISATORISCHE_EENHEID":
      case "MEDEWERKER": {
        this.setBetrokkeneGegevens(betrokkene, "-");
        break;
      }
    }
  }

  private setBetrokkeneGegevens(
    betrokkene: GeneratedType<"RestZaakBetrokkene">,
    gegevens: string,
  ) {
    this.betrokkeneGegevens.update((betrokkeneGegevens) =>
      new Map(betrokkeneGegevens).set(betrokkene, gegevens),
    );
  }

  protected deleteBetrokkene(betrokkene: GeneratedType<"RestZaakBetrokkene">) {
    const betrokkeneIdentificatie: string =
      betrokkene.roltype +
      " " +
      (betrokkene.vestigingsnummer ??
        betrokkene.kvkNummer ??
        betrokkene.bsn ??
        betrokkene.naam ??
        "");
    this.zaakDialogService.openOntkoppelBetrokkene(
      betrokkeneIdentificatie,
      dialogWrite(this.deleteBetrokkeneMutation, (reden: string) => ({
        rolUuid: betrokkene.rolid,
        reden,
        betrokkeneOmschrijving: betrokkeneIdentificatie,
      })),
    );
  }
}
