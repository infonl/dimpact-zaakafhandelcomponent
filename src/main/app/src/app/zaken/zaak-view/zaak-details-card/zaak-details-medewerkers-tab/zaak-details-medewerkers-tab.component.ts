/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, computed, inject, input } from "@angular/core";
import { MatIconButton } from "@angular/material/button";
import { MatIcon } from "@angular/material/icon";
import {
  MatCell,
  MatCellDef,
  MatColumnDef,
  MatHeaderCell,
  MatHeaderCellDef,
  MatHeaderRow,
  MatHeaderRowDef,
  MatNoDataRow,
  MatRow,
  MatRowDef,
  MatTable,
} from "@angular/material/table";
import { TranslatePipe } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
} from "@tanstack/angular-query-experimental";
import { IdentityService } from "../../../../identity/identity.service";
import { dialogWrite } from "../../../../shared/dialog/dialog-write";
import { TypedMatCellDefDirective } from "../../../../shared/directives/typed-mat-cell-def.directive";
import { EmptyPipe } from "../../../../shared/pipes/empty.pipe";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { ZaakDialogService } from "../../../zaak-dialog.service";
import { ZakenService } from "../../../zaken.service";

@Component({
  selector: "zac-zaak-details-medewerkers-tab",
  templateUrl: "./zaak-details-medewerkers-tab.component.html",
  styles: [":host { display: block; }"],
  standalone: true,
  imports: [
    MatTable,
    MatColumnDef,
    MatHeaderCell,
    MatHeaderCellDef,
    MatCell,
    MatCellDef,
    TypedMatCellDefDirective,
    MatHeaderRow,
    MatHeaderRowDef,
    MatNoDataRow,
    MatRow,
    MatRowDef,
    MatIcon,
    MatIconButton,
    EmptyPipe,
    TranslatePipe,
  ],
})
export class ZaakDetailsMedewerkersTabComponent {
  private readonly zakenService = inject(ZakenService);
  private readonly zaakDialogService = inject(ZaakDialogService);
  private readonly identityService = inject(IdentityService);

  readonly zaakUuid = input.required<string>();
  readonly canDetach = input.required<boolean>();

  protected readonly medewerkersQuery = injectQuery(() =>
    this.zakenService.listGeautoriseerdeMedewerkersQuery(this.zaakUuid()),
  );

  private readonly loggedInUserQuery = injectQuery(() =>
    this.identityService.readLoggedInUser(),
  );

  private readonly detachMedewerkerMutation = injectMutation(() =>
    this.zakenService.deleteZaakspecifiekGeautoriseerdeMedewerker(
      this.zaakUuid(),
    ),
  );

  protected readonly medewerkers = computed(
    () => this.medewerkersQuery.data() ?? [],
  );

  protected readonly columns = computed(() =>
    this.canDetach() && this.loggedInUserQuery.isSuccess()
      ? ["naam", "roltype", "actions"]
      : ["naam", "roltype"],
  );

  protected detachMedewerker(
    medewerker: GeneratedType<"RestGeautoriseerdeMedewerker">,
  ) {
    const naam = medewerker.naam ?? medewerker.id;
    this.zaakDialogService.openDetachZaakspecifiekGeautoriseerdeMedewerker(
      naam,
      dialogWrite(this.detachMedewerkerMutation, (reden: string) => ({
        medewerkerId: medewerker.id,
        medewerkerNaam: naam,
        reden,
        isLoggedInUser:
          medewerker.id === this.loggedInUserQuery.data()?.username,
      })),
    );
  }
}
