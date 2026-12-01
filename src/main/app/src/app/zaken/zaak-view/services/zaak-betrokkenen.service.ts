/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Injectable } from "@angular/core";
import { injectMutation } from "@tanstack/angular-query-experimental";
import { UtilService } from "../../../core/service/util.service";
import { KlantGegevens } from "../../../klanten/model/klanten/klant-gegevens";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { BetrokkeneIdentificatie } from "../../model/betrokkeneIdentificatie";
import { ZaakDialogService } from "../../zaak-dialog.service";
import { ZakenService } from "../../zaken.service";
import { ZaakSideActionService } from "./zaak-side-action.service";

type Zaak = GeneratedType<"RestZaak">;

@Injectable()
export class ZaakBetrokkenenService {
  private readonly utilService = inject(UtilService);
  private readonly zaakDialogService = inject(ZaakDialogService);
  private readonly zakenService = inject(ZakenService);
  private readonly sideActions = inject(ZaakSideActionService);
  private readonly updateInitiatorMutation = injectMutation(() =>
    this.zakenService.updateInitiator(),
  );
  private readonly createBetrokkeneMutation = injectMutation(() =>
    this.zakenService.createBetrokkene(),
  );
  private readonly deleteInitiatorMutation = injectMutation(() =>
    this.zakenService.deleteInitiator(),
  );

  initiatorGeselecteerd(
    zaak: Zaak,
    initiator: GeneratedType<"RestPersoon" | "RestBedrijf">,
  ) {
    this.sideActions.close();

    if (zaak.initiatorIdentificatie) {
      this.zaakDialogService
        .openWijzigInitiator(initiator.naam, (reden) =>
          this.updateInitiatorMutation.mutateAsync({
            zaakUUID: zaak.uuid,
            betrokkeneIdentificatie: new BetrokkeneIdentificatie(initiator),
            toelichting: reden,
          }),
        )
        .afterClosed()
        .subscribe((updatedZaak) =>
          this.reportNewInitiator("msg.initiator.gewijzigd", updatedZaak),
        );
      return;
    }

    this.updateInitiatorMutation.mutate(
      {
        zaakUUID: zaak.uuid,
        betrokkeneIdentificatie: new BetrokkeneIdentificatie(initiator),
      },
      {
        onSuccess: (updatedZaak) =>
          this.reportNewInitiator("msg.initiator.gekoppeld", updatedZaak),
      },
    );
  }

  private reportNewInitiator(notification: string, updatedZaak?: Zaak) {
    if (!updatedZaak) return;

    const naam = [
      updatedZaak.initiatorIdentificatie?.kvkNummer,
      updatedZaak.initiatorIdentificatie?.vestigingsnummer,
    ].filter(Boolean);
    this.utilService.openSnackbar(notification, {
      naam: naam.join(" - "),
    });
  }

  deleteInitiator(zaak: Zaak) {
    this.zaakDialogService
      .openOntkoppelInitiator((reden) =>
        this.deleteInitiatorMutation.mutateAsync({
          zaakUuid: zaak.uuid,
          reden,
        }),
      )
      .afterClosed()
      .subscribe((result) => {
        this.sideActions.clear();
        if (!result) return;

        this.utilService.openSnackbar("msg.initiator.ontkoppelen.uitgevoerd");
      });
  }

  betrokkeneGeselecteerd(zaak: Zaak, klantgegevens: KlantGegevens) {
    this.sideActions.close();
    this.createBetrokkeneMutation.mutate(
      {
        zaakUUID: zaak.uuid,
        roltypeUUID: klantgegevens.betrokkeneRoltype.uuid!,
        roltoelichting: klantgegevens.betrokkeneToelichting,
        betrokkeneIdentificatie: new BetrokkeneIdentificatie(
          klantgegevens.klant,
        ),
      },
      {
        onSuccess: () => {
          this.utilService.openSnackbar("msg.betrokkene.gekoppeld", {
            roltype: klantgegevens.betrokkeneRoltype.naam,
          });
        },
      },
    );
  }
}
