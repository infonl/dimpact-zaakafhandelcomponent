/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { EventEmitter } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { MatDialog, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import {
  render,
  RenderResult,
  screen,
  waitFor,
  within,
} from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { fromPartial, reconnectWebsocket } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZoekopdrachtSaveDialogComponent } from "../zoekopdracht-save-dialog/zoekopdracht-save-dialog.component";
import { ZoekFilters } from "./zoekfilters.model";
import { ZoekopdrachtComponent } from "./zoekopdracht.component";

const WERKLIJST = "MIJN_ZAKEN";
const ZOEKOPDRACHTEN_URL = `/rest/gebruikersvoorkeuren/zoekopdracht/${WERKLIJST}`;
const ACTIEF_URL = "/rest/gebruikersvoorkeuren/zoekopdracht/actief";
const REMOVE_ACTIEF_URL = `/rest/gebruikersvoorkeuren/zoekopdracht/${WERKLIJST}/actief`;

const makeZoekopdracht = (
  fields: Partial<GeneratedType<"RestZoekopdracht">> = {},
) =>
  fromPartial<GeneratedType<"RestZoekopdracht">>({
    id: 1,
    naam: "Zoekopdracht A",
    actief: false,
    lijstID: WERKLIJST,
    ...fields,
  });

const makeZoekFilters = (fields: Partial<ZoekFilters> = {}): ZoekFilters => ({
  filtersType: "ZoekParameters",
  zoeken: {},
  filters: {},
  datums: {},
  ...fields,
});

describe(ZoekopdrachtComponent.name, () => {
  let fixture: ComponentFixture<ZoekopdrachtComponent>;
  let rerender: RenderResult<ZoekopdrachtComponent>["rerender"];
  let httpTestingController: HttpTestingController;
  let filtersChanged: EventEmitter<void>;
  let dialogOpen: jest.SpyInstance;
  let zoekopdrachtEmitted: jest.Mock;

  const user = userEvent.setup();

  async function setup(zoekFilters: ZoekFilters = makeZoekFilters()) {
    filtersChanged = new EventEmitter<void>();
    zoekopdrachtEmitted = jest.fn();

    const view = await render(ZoekopdrachtComponent, {
      inputs: {
        werklijst: WERKLIJST,
        zoekFilters,
        filtersChanged,
      },
      on: { zoekopdracht: zoekopdrachtEmitted },
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr(), withInterceptorsFromDi()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
      ],
    });

    ({ fixture, rerender } = view);
    httpTestingController = TestBed.inject(HttpTestingController);
    dialogOpen = jest.spyOn(TestBed.inject(MatDialog), "open").mockReturnValue(
      fromPartial<MatDialogRef<ZoekopdrachtSaveDialogComponent>>({
        afterClosed: () => of(null),
      }),
    );
  }

  async function loadZoekopdrachten(
    zoekopdrachten: GeneratedType<"RestZoekopdracht">[] = [],
  ) {
    httpTestingController.expectOne(ZOEKOPDRACHTEN_URL).flush(zoekopdrachten);
    await sleep();
    await waitFor(() => expect(saveButton()).toBeVisible());
  }

  async function flushRemoveActief() {
    await sleep();
    httpTestingController.expectOne(REMOVE_ACTIEF_URL).flush(null);
    await sleep();
  }

  function clearButton() {
    return screen.getByRole("button", { name: "actie.zoekopdracht.wissen" });
  }

  function selectButton() {
    return screen.getByRole("button", { name: "actie.zoekopdracht.selecteer" });
  }

  function saveButton() {
    return screen.getByRole("button", { name: "actie.zoekopdracht.opslaan" });
  }

  describe("without saved searches", () => {
    it("cannot clear the filters when none are active", async () => {
      await setup();
      await loadZoekopdrachten();

      expect(clearButton()).toBeDisabled();
      expect(
        within(clearButton()).queryByTitle("actie.zoekopdracht.wissen"),
      ).not.toBeInTheDocument();
    });

    it("offers to clear the filters when some are active", async () => {
      await setup(makeZoekFilters({ zoeken: { zaakIdentificatie: "ZAAK-1" } }));
      await loadZoekopdrachten();

      expect(clearButton()).toBeEnabled();
      expect(
        within(clearButton()).getByTitle("actie.zoekopdracht.wissen"),
      ).toBeInTheDocument();
    });

    it("tells the parent to reset its filters when only filters are active", async () => {
      await setup(makeZoekFilters({ zoeken: { zaakIdentificatie: "ZAAK-1" } }));
      await loadZoekopdrachten();

      await user.click(clearButton());
      await flushRemoveActief();

      expect(zoekopdrachtEmitted).toHaveBeenCalledWith(null);
    });

    it("clears the stored active search when the filters are cleared", async () => {
      await setup(makeZoekFilters({ zoeken: { zaakIdentificatie: "ZAAK-1" } }));
      await loadZoekopdrachten();

      await user.click(clearButton());
      await sleep();

      const request = httpTestingController.expectOne(REMOVE_ACTIEF_URL);

      expect(request.request.method).toBe("DELETE");

      request.flush(null);
      await sleep();
    });

    it.each([
      [
        "offers to clear the filters when a search term is set",
        makeZoekFilters({ zoeken: { q: "test" } }),
        true,
      ],
      [
        "cannot clear the filters when nothing is searched for",
        makeZoekFilters({ zoeken: {} }),
        false,
      ],
      [
        "offers to clear the filters when a zaak is set",
        makeZoekFilters({
          filtersType: "DetachedDocumentListParameters",
          zaakID: "ZAAK-001",
        }),
        true,
      ],
      [
        "cannot clear the filters when no detached document filter is set",
        makeZoekFilters({ filtersType: "DetachedDocumentListParameters" }),
        false,
      ],
      [
        "offers to clear the filters when a document identification is set",
        makeZoekFilters({
          filtersType: "InboxDocumentListParameters",
          identificatie: "DOC-001",
        }),
        true,
      ],
      [
        "cannot clear the filters when no inbox document filter is set",
        makeZoekFilters({ filtersType: "InboxDocumentListParameters" }),
        false,
      ],
      [
        "offers to clear the filters when the type of a productaanvraag is set",
        makeZoekFilters({
          filtersType: "InboxProductaanvraagListParameters",
          type: "fakeType",
        }),
        true,
      ],
      [
        "offers to clear the filters when the initiator of a productaanvraag is set",
        makeZoekFilters({
          filtersType: "InboxProductaanvraagListParameters",
          initiatorID: "fakeInitiatorId",
        }),
        true,
      ],
      [
        "offers to clear the filters when productaanvragen are filtered from a date",
        makeZoekFilters({
          filtersType: "InboxProductaanvraagListParameters",
          ontvangstdatum: { from: "2026-01-15" },
        }),
        true,
      ],
      [
        "offers to clear the filters when productaanvragen are filtered up to a date",
        makeZoekFilters({
          filtersType: "InboxProductaanvraagListParameters",
          ontvangstdatum: { through: "2026-03-31" },
        }),
        true,
      ],
      [
        "cannot clear the filters when no productaanvraag filter is set",
        makeZoekFilters({ filtersType: "InboxProductaanvraagListParameters" }),
        false,
      ],
    ])(
      "%s",
      async (
        _description: string,
        zoekFilters: ZoekFilters,
        clearable: boolean,
      ) => {
        await setup(zoekFilters);
        await loadZoekopdrachten();

        expect(clearButton().hasAttribute("disabled")).toBe(!clearable);
      },
    );
  });

  describe("with saved searches", () => {
    it("offers to select a saved search when nothing is filtered", async () => {
      await setup();
      await loadZoekopdrachten([makeZoekopdracht()]);

      expect(selectButton()).toBeVisible();
      expect(
        screen.queryByRole("button", { name: "actie.zoekopdracht.wissen" }),
      ).not.toBeInTheDocument();
    });

    it("offers to clear instead when a saved search is active", async () => {
      await setup();
      await loadZoekopdrachten([makeZoekopdracht({ actief: true })]);

      expect(clearButton()).toBeVisible();
      expect(
        screen.queryByRole("button", { name: "actie.zoekopdracht.selecteer" }),
      ).not.toBeInTheDocument();
    });

    it("offers to clear instead when filters are active", async () => {
      await setup(makeZoekFilters({ zoeken: { zaakIdentificatie: "ZAAK-1" } }));
      await loadZoekopdrachten([makeZoekopdracht()]);

      expect(clearButton()).toBeVisible();
      expect(
        screen.queryByRole("button", { name: "actie.zoekopdracht.selecteer" }),
      ).not.toBeInTheDocument();
    });

    it("lists every saved search in the menu", async () => {
      await setup();
      await loadZoekopdrachten([
        makeZoekopdracht({ id: 1, naam: "Zoek A" }),
        makeZoekopdracht({ id: 2, naam: "Zoek B" }),
      ]);

      await user.click(selectButton());

      expect(screen.getByRole("menuitem", { name: "Zoek A" })).toBeVisible();
      expect(screen.getByRole("menuitem", { name: "Zoek B" })).toBeVisible();
    });

    it("activates and reports the saved search that is chosen", async () => {
      await setup();
      await loadZoekopdrachten([
        makeZoekopdracht({ id: 42, naam: "Klik mij" }),
      ]);

      await user.click(selectButton());
      await user.click(screen.getByRole("menuitem", { name: "Klik mij" }));
      await sleep();

      const request = httpTestingController.expectOne(ACTIEF_URL);

      expect(request.request.method).toBe("PUT");
      expect(request.request.body).toEqual(
        expect.objectContaining({ id: 42, naam: "Klik mij" }),
      );
      expect(zoekopdrachtEmitted).toHaveBeenCalledWith(
        expect.objectContaining({ id: 42 }),
      );

      request.flush(null);
      await sleep();
    });

    it("reports the saved search that is already active on load", async () => {
      await setup();
      await loadZoekopdrachten([makeZoekopdracht({ id: 3, actief: true })]);

      expect(zoekopdrachtEmitted).toHaveBeenCalledWith(
        expect.objectContaining({ id: 3 }),
      );
    });

    it("does not apply the active saved search again when a re-read returns the same one, so the user's sort and filters stay", async () => {
      await setup();
      await loadZoekopdrachten([makeZoekopdracht({ id: 3, actief: true })]);
      zoekopdrachtEmitted.mockClear();

      reconnectWebsocket();
      await sleep();
      await loadZoekopdrachten([makeZoekopdracht({ id: 3, actief: true })]);

      expect(zoekopdrachtEmitted).not.toHaveBeenCalled();
    });

    it("applies a saved search that another tab made active once a re-read returns it", async () => {
      await setup();
      await loadZoekopdrachten([
        makeZoekopdracht({ id: 3, actief: true }),
        makeZoekopdracht({ id: 4 }),
      ]);
      zoekopdrachtEmitted.mockClear();

      reconnectWebsocket();
      await sleep();
      await loadZoekopdrachten([
        makeZoekopdracht({ id: 3 }),
        makeZoekopdracht({ id: 4, actief: true }),
      ]);

      expect(zoekopdrachtEmitted).toHaveBeenCalledWith(
        expect.objectContaining({ id: 4 }),
      );
    });

    it("applies the active saved search of the cached list without reading the list again, because the maps keep it current", async () => {
      testQueryClient.setQueryData(
        [
          "/rest/gebruikersvoorkeuren/zoekopdracht/{lijstID}",
          { path: { lijstID: WERKLIJST } },
        ],
        [makeZoekopdracht({ id: 3, actief: true })],
      );
      await setup();

      await waitFor(() =>
        expect(zoekopdrachtEmitted).toHaveBeenCalledWith(
          expect.objectContaining({ id: 3 }),
        ),
      );
      await sleep();
      httpTestingController.expectNone(ZOEKOPDRACHTEN_URL);
    });

    it("deletes a saved search without activating it", async () => {
      await setup();
      await loadZoekopdrachten([makeZoekopdracht({ id: 7 })]);

      await user.click(selectButton());
      await user.click(
        screen.getByRole("menuitem", {
          name: /^actie.zoekopdracht.verwijderen: /,
        }),
      );
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/gebruikersvoorkeuren/zoekopdracht/7",
      );

      expect(request.request.method).toBe("DELETE");

      request.flush(null);
      await sleep();

      httpTestingController.expectOne(ZOEKOPDRACHTEN_URL).flush([]);
      await waitFor(() => expect(clearButton()).toBeDisabled());
    });

    it("clears the active saved search when the clear button is clicked", async () => {
      await setup();
      await loadZoekopdrachten([makeZoekopdracht({ actief: true })]);

      await user.click(clearButton());
      await flushRemoveActief();

      await waitFor(() => expect(selectButton()).toBeVisible());
    });

    it("offers the saved searches again once the filters are cleared", async () => {
      await setup(makeZoekFilters({ zoeken: { zaakIdentificatie: "ZAAK-1" } }));
      await loadZoekopdrachten([makeZoekopdracht({ actief: true })]);

      await user.click(clearButton());
      await flushRemoveActief();

      await waitFor(() => expect(selectButton()).toBeVisible());
    });

    it("clears the active saved search when the filters change", async () => {
      await setup();
      await loadZoekopdrachten([makeZoekopdracht({ actief: true })]);

      filtersChanged.emit();
      await flushRemoveActief();

      await waitFor(() => expect(selectButton()).toBeVisible());
    });

    it("tells the parent to reset its filters when the active one is cleared", async () => {
      await setup();
      await loadZoekopdrachten([makeZoekopdracht({ actief: true })]);

      await user.click(clearButton());
      await flushRemoveActief();

      expect(zoekopdrachtEmitted).toHaveBeenLastCalledWith(null);
    });
  });

  describe("reacting to the filters of the parent", () => {
    it("offers to clear the filters once the parent sets a filter on its zoekFilters and reports the change", async () => {
      const zoekFilters = makeZoekFilters();
      await setup(zoekFilters);
      await loadZoekopdrachten();

      zoekFilters.zoeken = { zaakIdentificatie: "fakeZaakIdentificatie" };
      filtersChanged.emit();
      await flushRemoveActief();

      await waitFor(() => expect(clearButton()).toBeEnabled());
    });

    it("stops listening to filter changes once it is destroyed", async () => {
      await setup();
      await loadZoekopdrachten([makeZoekopdracht({ actief: true })]);

      fixture.destroy();
      filtersChanged.emit();
      await sleep();

      httpTestingController.expectNone(REMOVE_ACTIEF_URL);
    });
  });

  describe("when the werklijst input changes afterwards", () => {
    const OTHER_WERKLIJST = "WERKVOORRAAD_ZAKEN";

    it("reads the saved searches of the new werklijst", async () => {
      await setup();
      await loadZoekopdrachten();

      await rerender({
        inputs: { werklijst: OTHER_WERKLIJST },
        partialUpdate: true,
      });

      const request = await waitFor(() =>
        httpTestingController.expectOne(
          `/rest/gebruikersvoorkeuren/zoekopdracht/${OTHER_WERKLIJST}`,
        ),
      );
      request.flush([makeZoekopdracht({ naam: "Andere werklijst" })]);
      await waitFor(() => expect(selectButton()).toBeVisible());
      httpTestingController.expectNone(ZOEKOPDRACHTEN_URL);

      await user.click(selectButton());

      expect(
        screen.getByRole("menuitem", { name: "Andere werklijst" }),
      ).toBeVisible();
    });

    it("saves the current filters for the new werklijst", async () => {
      await setup();
      await loadZoekopdrachten();

      await rerender({
        inputs: { werklijst: OTHER_WERKLIJST },
        partialUpdate: true,
      });
      const request = await waitFor(() =>
        httpTestingController.expectOne(
          `/rest/gebruikersvoorkeuren/zoekopdracht/${OTHER_WERKLIJST}`,
        ),
      );
      request.flush([]);
      await sleep();
      await user.click(saveButton());

      expect(dialogOpen).toHaveBeenCalledWith(
        ZoekopdrachtSaveDialogComponent,
        expect.objectContaining({
          data: expect.objectContaining({ lijstID: OTHER_WERKLIJST }),
        }),
      );
    });
  });

  describe("saving the current filters", () => {
    it("can save when no saved search is active", async () => {
      await setup();
      await loadZoekopdrachten([makeZoekopdracht()]);

      expect(saveButton()).toBeEnabled();
    });

    it("cannot save while a saved search is active", async () => {
      await setup();
      await loadZoekopdrachten([makeZoekopdracht({ actief: true })]);

      expect(saveButton()).toBeDisabled();
    });

    it("opens the save dialog with the werklijst, the zoekFilters and the saved searches", async () => {
      const zoekFilters = makeZoekFilters({
        zoeken: { zaakIdentificatie: "fakeZaakIdentificatie" },
      });
      const zoekopdrachten = [makeZoekopdracht()];
      await setup(zoekFilters);
      await loadZoekopdrachten(zoekopdrachten);

      await user.click(saveButton());

      expect(dialogOpen).toHaveBeenCalledWith(ZoekopdrachtSaveDialogComponent, {
        data: {
          lijstID: WERKLIJST,
          zoekopdracht: zoekFilters,
          zoekopdrachten,
        },
      });
    });

    it("does not reload the saved searches when the dialog was cancelled", async () => {
      await setup();
      await loadZoekopdrachten();

      await user.click(saveButton());
      await sleep();

      httpTestingController.expectNone(ZOEKOPDRACHTEN_URL);
    });
  });
});
