/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Injectable } from "@angular/core";
import { injectMutation } from "@tanstack/angular-query-experimental";
import { KlantGegevens } from "../../../klanten/model/klanten/klant-gegevens";
import { dialogWrite } from "../../../shared/dialog/dialog-write";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { BetrokkeneIdentificatie } from "../../model/betrokkeneIdentificatie";
import { ZaakDialogService } from "../../zaak-dialog.service";
import { ZakenService } from "../../zaken.service";
import { ZaakSideActionService } from "./zaak-side-action.service";

type Zaak = GeneratedType<"RestZaak">;

@Injectable()
export class ZaakBetrokkenenService {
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
      this.zaakDialogService.openWijzigInitiator(
        initiator.naam,
        dialogWrite(this.updateInitiatorMutation, (reden: string) => ({
          zaakUUID: zaak.uuid,
          betrokkeneIdentificatie: new BetrokkeneIdentificatie(initiator),
          toelichting: reden,
        })),
      );
      return;
    }

    this.updateInitiatorMutation.mutate({
      zaakUUID: zaak.uuid,
      betrokkeneIdentificatie: new BetrokkeneIdentificatie(initiator),
    });
  }

  deleteInitiator(zaak: Zaak) {
    this.zaakDialogService
      .openOntkoppelInitiator(
        dialogWrite(this.deleteInitiatorMutation, (reden: string) => ({
          zaakUuid: zaak.uuid,
          reden,
        })),
      )
      .afterClosed()
      .subscribe(() => this.sideActions.clear());
  }

  betrokkeneGeselecteerd(zaak: Zaak, klantgegevens: KlantGegevens) {
    this.sideActions.close();
    this.createBetrokkeneMutation.mutate({
      zaakUUID: zaak.uuid,
      roltypeUUID: klantgegevens.betrokkeneRoltype.uuid!,
      roltoelichting: klantgegevens.betrokkeneToelichting,
      roltypeNaam: klantgegevens.betrokkeneRoltype.naam,
      betrokkeneIdentificatie: new BetrokkeneIdentificatie(klantgegevens.klant),
    });
  }
}
