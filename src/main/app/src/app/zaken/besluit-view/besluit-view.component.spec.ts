/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideHttpClient, withXhr } from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MatDialog, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { fromPartial, receiveScreenEvent } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { provideZacDateAdapter } from "../../date-time";
import { GeneratedType } from "../../shared/utils/generated-types";
import { BesluitIntrekkenDialogComponent } from "./besluit-intrekken-dialog/besluit-intrekken-dialog.component";
import { BesluitViewComponent } from "./besluit-view.component";

const makeBesluit = (fields: Partial<GeneratedType<"RestBesluit">> = {}) =>
  fromPartial<GeneratedType<"RestBesluit">>({
    uuid: "besluit-uuid-1",
    identificatie: "BESLUIT-001",
    besluittype: fromPartial<GeneratedType<"RestBesluitType">>({
      naam: "Besluittype 1",
      publication: { isEnabled: false },
    }),
    ingangsdatum: "2026-01-01",
    vervaldatum: "2026-12-31",
    toelichting: "Een toelichting",
    isIngetrokken: false,
    informatieobjecten: [],
    ...fields,
  });

const historieUrl = (besluitUuid: string) =>
  `/rest/zaken/besluit/${besluitUuid}/historie`;

const historieRegel = fromPartial<GeneratedType<"HistoryLine">>({
  attribuutLabel: "fakeAttribuutLabel",
  door: "fakeGebruiker",
});

describe(BesluitViewComponent.name, () => {
  const user = userEvent.setup();

  let dialogOpen: jest.SpyInstance;
  let httpTestingController: HttpTestingController;

  const setup = async (
    besluiten: GeneratedType<"RestBesluit">[] = [makeBesluit()],
    readonly = false,
  ) => {
    dialogOpen = jest.spyOn(MatDialog.prototype, "open").mockReturnValue(
      fromPartial<MatDialogRef<unknown>>({
        afterClosed: () => of(undefined),
      }),
    );
    const besluitWijzigen = jest.fn();

    const { rerender } = await render(BesluitViewComponent, {
      inputs: { besluiten, readonly },
      on: { besluitWijzigen },
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
        provideZacDateAdapter(),
      ],
    });

    httpTestingController = TestBed.inject(HttpTestingController);
    await respondWithHistorie(besluiten[0].uuid, []);

    return { rerender, besluitWijzigen };
  };

  const respondWithHistorie = async (
    besluitUuid: string,
    historie: GeneratedType<"HistoryLine">[],
  ) => {
    await sleep();
    httpTestingController
      .expectOne({ method: "GET", url: historieUrl(besluitUuid) })
      .flush(historie);
    await sleep();
  };

  const showHistorieTab = () =>
    user.click(screen.getByRole("tab", { name: /historie/ }));

  const panelHeader = (identificatie: string) =>
    screen.getByRole("button", { name: new RegExp(identificatie) });

  it("shows the besluit fields as read-only text", async () => {
    await setup();

    expect(screen.getByText("Besluittype 1")).toBeVisible();
    expect(screen.getByText("Een toelichting")).toBeVisible();
  });

  it("lists the linked documents without offering to change the selection", async () => {
    await setup([
      makeBesluit({
        informatieobjecten: [
          fromPartial<GeneratedType<"RestEnkelvoudigInformatieobject">>({
            uuid: "doc-1",
            titel: "Document 1",
            bestandsnaam: "document-1.pdf",
          }),
        ],
      }),
    ]);

    expect(
      await screen.findByRole("row", { name: /Document 1/ }),
    ).toBeVisible();
    expect(screen.queryByRole("checkbox")).toBeNull();
  });

  it("offers to edit and to withdraw an open besluit", async () => {
    await setup();

    expect(
      screen.getByRole("button", { name: "actie.besluit.wijzigen" }),
    ).toBeVisible();
    expect(
      screen.getByRole("button", { name: "actie.besluit.intrekken" }),
    ).toBeVisible();
  });

  it("hides the edit and withdraw actions when the view is read-only", async () => {
    await setup([makeBesluit()], true);

    expect(
      screen.queryByRole("button", { name: "actie.besluit.wijzigen" }),
    ).toBeNull();
    expect(
      screen.queryByRole("button", { name: "actie.besluit.intrekken" }),
    ).toBeNull();
  });

  it("hides the edit and withdraw actions for a besluit that is already withdrawn", async () => {
    await setup([makeBesluit({ isIngetrokken: true })]);

    expect(
      screen.queryByRole("button", { name: "actie.besluit.wijzigen" }),
    ).toBeNull();
    expect(
      screen.queryByRole("button", { name: "actie.besluit.intrekken" }),
    ).toBeNull();
  });

  it("opens the intrekken dialog for the besluit of the panel it was clicked on", async () => {
    const besluit = makeBesluit();
    await setup([besluit]);

    await user.click(
      screen.getByRole("button", { name: "actie.besluit.intrekken" }),
    );

    expect(dialogOpen).toHaveBeenCalledWith(BesluitIntrekkenDialogComponent, {
      data: besluit,
    });
  });

  it("shows a panel for every besluit with only the first one opened", async () => {
    await setup([
      makeBesluit({ uuid: "besluit-uuid-1", identificatie: "BESLUIT-001" }),
      makeBesluit({ uuid: "besluit-uuid-2", identificatie: "BESLUIT-002" }),
    ]);

    expect(panelHeader("BESLUIT-001")).toHaveAttribute("aria-expanded", "true");
    expect(panelHeader("BESLUIT-002")).toHaveAttribute(
      "aria-expanded",
      "false",
    );
  });

  it("shows the besluiten of a changed list", async () => {
    const { rerender } = await setup([
      makeBesluit({ uuid: "besluit-uuid-1", identificatie: "BESLUIT-001" }),
    ]);

    await rerender({
      inputs: {
        besluiten: [
          makeBesluit({ uuid: "besluit-uuid-1", identificatie: "BESLUIT-001" }),
          makeBesluit({ uuid: "besluit-uuid-2", identificatie: "BESLUIT-002" }),
        ],
      },
      partialUpdate: true,
    });

    expect(panelHeader("BESLUIT-002")).toBeVisible();
  });

  it("reads the history of the first besluit once and of no other besluit, because only its panel is open", async () => {
    await setup([
      makeBesluit({ uuid: "besluit-uuid-1" }),
      makeBesluit({ uuid: "besluit-uuid-2", identificatie: "BESLUIT-002" }),
    ]);

    httpTestingController.expectNone(historieUrl("besluit-uuid-1"));
    httpTestingController.expectNone(historieUrl("besluit-uuid-2"));
  });

  it("reads the history of a besluit once its panel is opened", async () => {
    await setup([
      makeBesluit({ uuid: "besluit-uuid-1" }),
      makeBesluit({ uuid: "besluit-uuid-2", identificatie: "BESLUIT-002" }),
    ]);

    await user.click(panelHeader("BESLUIT-002"));

    await respondWithHistorie("besluit-uuid-2", []);
  });

  it("reads the history of an opened besluit again when the besluit changes elsewhere", async () => {
    await setup();

    void receiveScreenEvent("BESLUIT", "besluit-uuid-1");
    await sleep();
    await respondWithHistorie("besluit-uuid-1", [historieRegel]);
    await showHistorieTab();

    expect(
      await screen.findByRole("row", { name: /fakeAttribuutLabel/ }),
    ).toBeVisible();
  });

  it("reads no history again when the list of besluiten is refreshed, because a changed besluit sends a screen event of its own", async () => {
    const besluitA = () =>
      makeBesluit({ uuid: "besluit-uuid-a", identificatie: "BESLUIT-A" });
    const besluitB = () =>
      makeBesluit({ uuid: "besluit-uuid-b", identificatie: "BESLUIT-B" });
    const { rerender } = await setup([besluitA(), besluitB()]);
    await user.click(panelHeader("BESLUIT-B"));
    await respondWithHistorie("besluit-uuid-b", [historieRegel]);

    await rerender({
      inputs: { besluiten: [besluitA(), besluitB()] },
      partialUpdate: true,
    });
    await sleep();

    httpTestingController.expectNone(historieUrl("besluit-uuid-a"));
    httpTestingController.expectNone(historieUrl("besluit-uuid-b"));
  });

  it("says there is no history for a besluit without history lines", async () => {
    await setup();

    await showHistorieTab();

    expect(await screen.findByText("msg.geen.gegevens.gevonden")).toBeVisible();
  });

  it("hides the edit and withdraw actions once the view becomes read-only", async () => {
    const { rerender } = await setup([makeBesluit()], false);

    await rerender({ inputs: { readonly: true }, partialUpdate: true });

    expect(
      screen.queryByRole("button", { name: "actie.besluit.wijzigen" }),
    ).toBeNull();
    expect(
      screen.queryByRole("button", { name: "actie.besluit.intrekken" }),
    ).toBeNull();
  });

  it("offers the edit and withdraw actions once the view is no longer read-only", async () => {
    const { rerender } = await setup([makeBesluit()], true);

    await rerender({ inputs: { readonly: false }, partialUpdate: true });

    expect(
      screen.getByRole("button", { name: "actie.besluit.wijzigen" }),
    ).toBeVisible();
    expect(
      screen.getByRole("button", { name: "actie.besluit.intrekken" }),
    ).toBeVisible();
  });

  it("asks to edit the besluit of the panel it was clicked on", async () => {
    const besluit = makeBesluit();
    const { besluitWijzigen } = await setup([besluit]);

    await user.click(
      screen.getByRole("button", { name: "actie.besluit.wijzigen" }),
    );

    expect(besluitWijzigen).toHaveBeenCalledWith(besluit);
  });
});
