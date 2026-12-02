/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Injectable } from "@angular/core";
import { MatDialog } from "@angular/material/dialog";
import { TranslateService } from "@ngx-translate/core";
import { Observable } from "rxjs";
import { DialogWrite } from "../shared/dialog/dialog-write";
import {
  RedenDialogData,
  RedenDialogFormComponent,
} from "../shared/dialog/reden-dialog-form/reden-dialog-form.component";
import { GeneratedType } from "../shared/utils/generated-types";
import {
  ZaakAfbrekenDialogData,
  ZaakAfbrekenDialogFormComponent,
} from "./zaak-afbreken-dialog-form/zaak-afbreken-dialog-form.component";
import { ZaakspecifiekeAutorisatieOpheffenDialogComponent } from "./zaakspecifieke-autorisatie-opheffen-dialog/zaakspecifieke-autorisatie-opheffen-dialog.component";

type RedenWrite = DialogWrite<string>;

/**
 * Opens the zaak confirmation dialogs (mostly a reden field + confirm/cancel).
 * The presentation config (title, icon, message keys) lives here; callers pass
 * only the dynamic values and the write, and handle `afterClosed()`.
 */
@Injectable({ providedIn: "root" })
export class ZaakDialogService {
  private readonly dialog = inject(MatDialog);
  private readonly translateService = inject(TranslateService);

  private openReden(data: RedenDialogData) {
    return this.dialog.open<RedenDialogFormComponent, RedenDialogData>(
      RedenDialogFormComponent,
      { data },
    );
  }

  openAfbreken(
    options: Observable<GeneratedType<"RestZaakbeeindigReden">[]>,
    write: DialogWrite<GeneratedType<"RestZaakbeeindigReden">>,
  ) {
    return this.dialog.open<
      ZaakAfbrekenDialogFormComponent,
      ZaakAfbrekenDialogData
    >(ZaakAfbrekenDialogFormComponent, { data: { options, write } });
  }

  openHeropenen(write: RedenWrite) {
    return this.openReden({
      titleKey: "actie.zaak.heropenen",
      icon: "restart_alt",
      label: "actie.zaak.heropenen.reden",
      maxlength: 100,
      confirmButtonActionKey: "actie.zaak.heropenen",
      write,
    });
  }

  openHervatten(
    meldingArgs: { duur: number; verwachteDuur?: number | null },
    write: RedenWrite,
  ) {
    return this.openReden({
      titleKey: "actie.zaak.hervatten",
      icon: "play_circle",
      label: "reden",
      maxlength: 200,
      melding: this.translateService.instant("msg.zaak.hervatten", meldingArgs),
      confirmButtonActionKey: "actie.zaak.hervatten",
      write,
    });
  }

  openWijzigInitiator(naam: string | null | undefined, write: RedenWrite) {
    return this.openReden({
      titleKey: "actie.initiator.wijzigen",
      icon: "link",
      label: "reden",
      multiline: true,
      melding: this.translateService.instant("msg.initiator.bevestigen", {
        naam,
      }),
      confirmButtonActionKey: "actie.initiator.wijzigen",
      write,
    });
  }

  openOntkoppelInitiator(write: RedenWrite) {
    return this.openReden({
      titleKey: "actie.initiator.ontkoppelen",
      icon: "link_off",
      label: "reden",
      multiline: true,
      melding: this.translateService.instant(
        "msg.initiator.ontkoppelen.bevestigen",
      ),
      confirmButtonActionKey: "actie.initiator.ontkoppelen",
      write,
    });
  }

  openOntkoppelBetrokkene(betrokkene: string, write: RedenWrite) {
    return this.openReden({
      titleKey: "actie.betrokkene.ontkoppelen",
      icon: "link_off",
      label: "reden",
      multiline: true,
      melding: this.translateService.instant(
        "msg.betrokkene.ontkoppelen.bevestigen",
        { betrokkene },
      ),
      confirmButtonActionKey: "actie.betrokkene.ontkoppelen",
      write,
    });
  }

  openDetachZaakspecifiekGeautoriseerdeMedewerker(
    medewerker: string,
    write: RedenWrite,
  ) {
    return this.openReden({
      titleKey: "actie.zaakspecifiek-geautoriseerde-medewerker.ontkoppelen",
      icon: "link_off",
      label: "reden",
      multiline: true,
      melding: this.translateService.instant(
        "msg.zaakspecifiek-geautoriseerde-medewerker.ontkoppelen.bevestigen",
        { medewerker },
      ),
      confirmButtonActionKey:
        "actie.zaakspecifiek-geautoriseerde-medewerker.ontkoppelen",
      write,
    });
  }

  openVerwijderBagObject(
    omschrijving: string | null | undefined,
    write: RedenWrite,
  ) {
    return this.openReden({
      titleKey: "actie.bag-object.ontkoppelen",
      icon: "link_off",
      label: "reden",
      maxlength: 80,
      uitleg: this.translateService.instant(
        "msg.bag-object.ontkoppelen.bevestigen",
        { omschrijving },
      ),
      confirmButtonActionKey: "actie.bag-object.ontkoppelen",
      write,
    });
  }

  openZaakspecifiekeAutorisatieOpheffen() {
    return this.dialog.open<
      ZaakspecifiekeAutorisatieOpheffenDialogComponent,
      void,
      boolean
    >(ZaakspecifiekeAutorisatieOpheffenDialogComponent);
  }
}
