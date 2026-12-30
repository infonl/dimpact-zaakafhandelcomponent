/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ComponentType } from "@angular/cdk/portal";
import { inject, Injectable } from "@angular/core";
import { MatDialog } from "@angular/material/dialog";
import {
  injectMutation,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import { defer, Observable } from "rxjs";
import { ActieOnmogelijkDialogComponent } from "src/app/fout-afhandeling/dialog/actie-onmogelijk-dialog.component";
import { ZaakafhandelParametersService } from "../../../admin/zaakafhandel-parameters.service";
import { daysElapsedSince } from "../../../date-time";
import { dialogWrite } from "../../../shared/dialog/dialog-write";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { IntakeAfrondenDialogComponent } from "../../intake-afronden-dialog/intake-afronden-dialog.component";
import { ZaakAfhandelenDialogComponent } from "../../zaak-afhandelen-dialog/zaak-afhandelen-dialog.component";
import { ZaakBrondatumZettenDialogComponent } from "../../zaak-brondatum-zetten-dialog/zaak-brondatum-zetten-dialog.component";
import { ZaakDialogService } from "../../zaak-dialog.service";
import { ZaakOntkoppelenDialogComponent } from "../../zaak-ontkoppelen/zaak-ontkoppelen-dialog.component";
import { ZaakOpschortenDialogComponent } from "../../zaak-opschorten-dialog/zaak-opschorten-dialog.component";
import { ZaakVerlengenDialogComponent } from "../../zaak-verlengen-dialog/zaak-verlengen-dialog.component";
import { ZakenService } from "../../zaken.service";
import { ZaakSideActionService } from "./zaak-side-action.service";

type Zaak = GeneratedType<"RestZaak">;
type PlanItem = GeneratedType<"RestPlanItem">;

/**
 * Opens the dialogs that act on the zaak as a whole and clears the side
 * action once a dialog closes.
 */
@Injectable()
export class ZaakActionDialogsService {
  private readonly dialog = inject(MatDialog);
  private readonly queryClient = inject(QueryClient);
  private readonly zaakDialogService = inject(ZaakDialogService);
  private readonly zaakafhandelParametersService = inject(
    ZaakafhandelParametersService,
  );
  private readonly zakenService = inject(ZakenService);
  private readonly sideActions = inject(ZaakSideActionService);

  private readonly afbrekenMutation = injectMutation(() =>
    this.zakenService.afbreken(),
  );
  private readonly heropenenMutation = injectMutation(() =>
    this.zakenService.heropenen(),
  );
  private readonly hervattenMutation = injectMutation(() =>
    this.zakenService.resumeZaak(),
  );

  private onClosed<T>(
    closed: Observable<T>,
    handle: (result: T) => void = () => {},
  ) {
    closed.subscribe((result) => {
      this.sideActions.clear();
      handle(result);
    });
  }

  openPlanItemStarten(zaak: Zaak, planItem: PlanItem) {
    this.sideActions.close();
    const { dialogComponent, dialogData } = this.userEventListenerDialog(
      zaak,
      planItem,
    );

    this.onClosed(
      this.dialog.open(dialogComponent, { data: dialogData }).afterClosed(),
      (result) => {
        if (result !== "openBesluitVastleggen") return;
        this.sideActions.open("actie.besluit.vastleggen");
      },
    );
  }

  private userEventListenerDialog(
    zaak: Zaak,
    planItem: PlanItem,
  ): {
    dialogComponent: ComponentType<unknown>;
    dialogData: { zaak: Zaak; planItem: PlanItem };
  } {
    const dialogData = { zaak, planItem };

    switch (planItem.userEventListenerActie) {
      case "INTAKE_AFRONDEN":
        return { dialogComponent: IntakeAfrondenDialogComponent, dialogData };
      case "ZAAK_AFHANDELEN":
        return {
          dialogComponent: zaak.isOpgeschort
            ? ActieOnmogelijkDialogComponent
            : ZaakAfhandelenDialogComponent,
          dialogData,
        };
      default:
        throw new Error(
          `Niet bestaande UserEventListenerActie: ${String(planItem.userEventListenerActie)}`,
        );
    }
  }

  openAfbreken(zaak: Zaak) {
    this.sideActions.close();

    if (zaak.isOpgeschort) {
      this.dialog.open(ActieOnmogelijkDialogComponent);
      return;
    }

    this.onClosed(
      this.zaakDialogService
        .openAfbreken(
          defer(() =>
            this.queryClient.query(
              this.zaakafhandelParametersService.listZaakbeeindigRedenenForZaaktype(
                zaak.zaaktype.uuid,
              ),
            ),
          ),
          dialogWrite(this.afbrekenMutation, (reden) => ({
            uuid: zaak.uuid,
            zaakbeeindigRedenId: reden.id,
          })),
        )
        .afterClosed(),
    );
  }

  openHeropenen(zaak: Zaak) {
    this.onClosed(
      this.zaakDialogService
        .openHeropenen(
          dialogWrite(this.heropenenMutation, (reden: string) => ({
            uuid: zaak.uuid,
            reden,
          })),
        )
        .afterClosed(),
    );
  }

  openAfsluiten(zaak: Zaak) {
    this.sideActions.close();

    this.onClosed(
      this.dialog
        .open(ZaakAfhandelenDialogComponent, { data: { zaak } })
        .afterClosed(),
    );
  }

  openBrondatumZetten(zaak: Zaak) {
    this.sideActions.close();

    this.onClosed(
      this.dialog
        .open(ZaakBrondatumZettenDialogComponent, { data: { zaak } })
        .afterClosed(),
    );
  }

  openOpschorten(zaak: Zaak) {
    this.sideActions.close();

    this.onClosed(
      this.dialog
        .open(ZaakOpschortenDialogComponent, { data: { zaak } })
        .afterClosed(),
    );
  }

  openVerlengen(zaak: Zaak) {
    this.sideActions.close();

    this.onClosed(
      this.dialog
        .open(ZaakVerlengenDialogComponent, { data: { zaak } })
        .afterClosed(),
    );
  }

  openHervatten(zaak: Zaak) {
    this.sideActions.close();

    const opschorting = this.queryClient.getQueryData(
      this.zakenService.readOpschortingZaak(zaak.uuid).queryKey,
    );
    const werkelijkeOpschortDuur = daysElapsedSince(
      opschorting?.vanafDatumTijd,
    );

    this.onClosed(
      this.zaakDialogService
        .openHervatten(
          {
            duur: werkelijkeOpschortDuur,
            verwachteDuur: opschorting?.duurDagen,
          },
          dialogWrite(this.hervattenMutation, (reden: string) => ({
            uuid: zaak.uuid,
            reason: reden,
          })),
        )
        .afterClosed(),
    );
  }

  openZaakOntkoppelen(
    zaak: Zaak,
    gerelateerdeZaak: GeneratedType<"RestGerelateerdeZaak">,
  ) {
    this.onClosed(
      this.dialog
        .open(ZaakOntkoppelenDialogComponent, {
          data: {
            zaakUuid: zaak.uuid,
            gekoppeldeZaakIdentificatie: gerelateerdeZaak.identificatie,
            relatieType: gerelateerdeZaak.relatieType,
          },
        })
        .afterClosed(),
    );
  }
}
