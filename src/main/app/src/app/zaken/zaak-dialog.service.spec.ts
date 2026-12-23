/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { signal } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MatDialog } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { of } from "rxjs";
import { fromPartial } from "src/test-helpers";
import { DialogWrite } from "../shared/dialog/dialog-write";
import {
  RedenDialogData,
  RedenDialogFormComponent,
} from "../shared/dialog/reden-dialog-form/reden-dialog-form.component";
import { GeneratedType } from "../shared/utils/generated-types";
import { required } from "../shared/utils/required";
import { ZaakAfbrekenDialogFormComponent } from "./zaak-afbreken-dialog-form/zaak-afbreken-dialog-form.component";
import { ZaakDialogService } from "./zaak-dialog.service";
import { ZaakspecifiekeAutorisatieOpheffenDialogComponent } from "./zaakspecifieke-autorisatie-opheffen-dialog/zaakspecifieke-autorisatie-opheffen-dialog.component";

// A write is opaque to this service: it only hands it to the dialog.
const write = <TInput,>(): DialogWrite<TInput> =>
  fromPartial<DialogWrite<TInput>>({ isPending: signal(false) });

const setup = () => {
  const open = jest.fn().mockReturnValue({ afterClosed: () => of(true) });

  TestBed.configureTestingModule({
    providers: [
      provideTranslateService(),
      ZaakDialogService,
      { provide: MatDialog, useValue: { open } },
    ],
  });

  return { service: TestBed.inject(ZaakDialogService), open };
};

// Reads the RedenDialogData passed to the most recent MatDialog.open call.
const openedRedenData = (open: jest.Mock): RedenDialogData =>
  required(open.mock.calls.at(-1), "dialog call")[1].data;

describe(ZaakDialogService.name, () => {
  it("heropenen opens a reden dialog with title, maxlength and write", () => {
    const { service, open } = setup();
    const dialogWriteStub = write();

    service.openHeropenen(dialogWriteStub);

    expect(open).toHaveBeenCalledWith(
      RedenDialogFormComponent,
      expect.anything(),
    );
    const data = openedRedenData(open);
    expect(data.titleKey).toBe("actie.zaak.heropenen");
    expect(data.maxlength).toBe(100);
    expect(data.write).toBe(dialogWriteStub);
  });

  it("hervatten opens a textarea-less reden dialog with a translated melding", () => {
    const { service, open } = setup();

    service.openHervatten({ duur: 3, verwachteDuur: 5 }, write());

    const data = openedRedenData(open);
    expect(data.titleKey).toBe("actie.zaak.hervatten");
    expect(data.maxlength).toBe(200);
    expect(data.melding).toBe("msg.zaak.hervatten");
  });

  it("wijzigInitiator opens a multiline reden dialog", () => {
    const { service, open } = setup();

    service.openWijzigInitiator("Jan Jansen", write());

    const data = openedRedenData(open);
    expect(data.titleKey).toBe("actie.initiator.wijzigen");
    expect(data.multiline).toBe(true);
  });

  it("ontkoppelInitiator opens a multiline reden dialog", () => {
    const { service, open } = setup();

    service.openOntkoppelInitiator(write());

    const data = openedRedenData(open);
    expect(data.titleKey).toBe("actie.initiator.ontkoppelen");
    expect(data.multiline).toBe(true);
  });

  it("ontkoppelBetrokkene opens a multiline reden dialog", () => {
    const { service, open } = setup();

    service.openOntkoppelBetrokkene("Initiator Jan", write());

    const data = openedRedenData(open);
    expect(data.titleKey).toBe("actie.betrokkene.ontkoppelen");
    expect(data.multiline).toBe(true);
  });

  it("detachZaakspecifiekGeautoriseerdeMedewerker opens a multiline reden dialog naming the medewerker", () => {
    const { service, open } = setup();

    service.openDetachZaakspecifiekGeautoriseerdeMedewerker(
      "Emma Jansen",
      write(),
    );

    const data = openedRedenData(open);
    expect(data.titleKey).toBe(
      "actie.zaakspecifiek-geautoriseerde-medewerker.ontkoppelen",
    );
    expect(data.multiline).toBe(true);
    expect(data.melding).toBe(
      "msg.zaakspecifiek-geautoriseerde-medewerker.ontkoppelen.bevestigen",
    );
  });

  it("verwijderBagObject opens a reden dialog with uitleg and maxlength 80", () => {
    const { service, open } = setup();

    service.openVerwijderBagObject("Straat 1", write());

    const data = openedRedenData(open);
    expect(data.titleKey).toBe("actie.bag-object.ontkoppelen");
    expect(data.maxlength).toBe(80);
    expect(data.uitleg).toBe("msg.bag-object.ontkoppelen.bevestigen");
  });

  it("afbreken opens the dedicated afbreken dialog with options and write", () => {
    const { service, open } = setup();
    const options = of([
      fromPartial<GeneratedType<"RestZaakbeeindigReden">>({ id: "1" }),
    ]);
    const dialogWriteStub = write();

    service.openAfbreken(options, dialogWriteStub);

    expect(open).toHaveBeenCalledWith(
      ZaakAfbrekenDialogFormComponent,
      expect.anything(),
    );
    const data = required(open.mock.calls.at(-1), "dialog call")[1].data;
    expect(data.options).toBe(options);
    expect(data.write).toBe(dialogWriteStub);
  });

  it("zaakspecifiekeAutorisatieOpheffen opens the dedicated confirmation dialog without a reden", () => {
    const { service, open } = setup();

    service.openZaakspecifiekeAutorisatieOpheffen();

    expect(open).toHaveBeenCalledWith(
      ZaakspecifiekeAutorisatieOpheffenDialogComponent,
    );
  });
});
