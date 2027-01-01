/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  HttpTestingController,
  TestRequest,
} from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MatDialogRef } from "@angular/material/dialog";
import { ActivatedRoute, Data } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import { userEvent } from "@testing-library/user-event";
import { of } from "rxjs";
import {
  expectedSearchFor,
  forgetCachedRead,
  fromPartial,
  searchThroughColumnFilter,
  WerklijstColumnFilter,
} from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { UtilService } from "../../core/service/util.service";
import { IdentityService } from "../../identity/identity.service";
import { ColumnPickerValue } from "../../shared/dynamic-table/column-picker/column-picker-value";
import { TabelGegevens } from "../../shared/dynamic-table/model/tabel-gegevens";
import { ZoekenColumn } from "../../shared/dynamic-table/model/zoeken-column";
import { GeneratedType } from "../../shared/utils/generated-types";
import { TakenWerkvoorraadComponent } from "./taken-werkvoorraad.component";

describe(TakenWerkvoorraadComponent.name, () => {
  const mockTabelGegevens: TabelGegevens = {
    aantalPerPagina: 10,
    pageSizeOptions: [10, 25, 50],
    werklijstRechten: fromPartial<GeneratedType<"RestWerklijstRechten">>({
      canZakenTakenVerdelen: true,
    }),
  };

  const mockRouteData: Data = {
    tabelGegevens: mockTabelGegevens,
  };

  const mockActivatedRoute = fromPartial<ActivatedRoute>({
    snapshot: { data: { werklijst: "WERKVOORRAAD_TAKEN" } },
    data: of(mockRouteData),
  });

  const testUser: GeneratedType<"RestLoggedInUser"> = {
    username: "user1",
    naam: "testuser-1",
    groupIds: ["groupA", "groupB"],
  };

  async function renderWerkvoorraad(
    loggedInUser: GeneratedType<"RestLoggedInUser"> | null = testUser,
  ) {
    const { fixture } = await render(TakenWerkvoorraadComponent, {
      providers: [
        provideTranslateService(),
        { provide: ActivatedRoute, useValue: mockActivatedRoute },
      ],
      configureTestBed: (testBed) => {
        testQueryClient.setQueryData<GeneratedType<"RestLoggedInUser"> | null>(
          testBed.inject(IdentityService).readLoggedInUser().queryKey,
          loggedInUser,
        );
      },
    });
    const openSnackbar = jest
      .spyOn(TestBed.inject(UtilService), "openSnackbar")
      .mockImplementation(() => undefined);
    return { component: fixture.componentInstance, openSnackbar };
  }

  it("names the filter of the zaak of a taak after its column, so that a screen reader user knows what it filters", async () => {
    await renderWerkvoorraad();

    expect(
      screen.getByRole("textbox", { name: "zaak-identificatie" }),
    ).toBeInTheDocument();
  });

  describe("showAssignToMe", () => {
    it.each([
      ["user2", true],
      ["user1", false],
    ])(
      "for user %s it should return %o",
      async (user: string, expectation: boolean) => {
        const { component } = await renderWerkvoorraad();
        const taakZoekObject = fromPartial<GeneratedType<"RestTaakZoekObject">>(
          {
            id: "taak1",
            rechten: { canToekennen: true },
            groepID: "groupA",
            behandelaarGebruikersnaam: user,
          },
        );

        expect(component["showAssignToMe"](taakZoekObject)).toBe(expectation);
      },
    );

    it("returns false when taakZoekObject.rechten.toekennen is false", async () => {
      const { component } = await renderWerkvoorraad();
      const taakZoekObject = fromPartial<GeneratedType<"RestTaakZoekObject">>({
        id: "taak-no-assign",
        rechten: { canToekennen: false },
        groepID: "groupA",
        behandelaarGebruikersnaam: "user2",
      });
      expect(component["showAssignToMe"](taakZoekObject)).toBe(false);
    });

    it("returns false when loggedInUser is null", async () => {
      const { component } = await renderWerkvoorraad(null);
      const taakZoekObject = fromPartial<GeneratedType<"RestTaakZoekObject">>({
        id: "taak-no-user",
        rechten: { canToekennen: true },
        groepID: "groupA",
        behandelaarGebruikersnaam: "user2",
      });
      expect(component["showAssignToMe"](taakZoekObject)).toBe(false);
    });

    it("returns false when loggedInUser is not known yet", async () => {
      const { component } = await renderWerkvoorraad();
      forgetCachedRead(
        TestBed.inject(IdentityService).readLoggedInUser().queryKey,
      );
      const taakZoekObject = fromPartial<GeneratedType<"RestTaakZoekObject">>({
        id: "taak-no-user",
        rechten: { canToekennen: true },
        groepID: "groupA",
        behandelaarGebruikersnaam: "user2",
      });
      expect(component["showAssignToMe"](taakZoekObject)).toBe(false);
    });

    it("returns false when the user is not in the task's group", async () => {
      const { component } = await renderWerkvoorraad();
      const taakZoekObject = fromPartial<GeneratedType<"RestTaakZoekObject">>({
        id: "taak-other-group",
        rechten: { canToekennen: true },
        groepID: "groupC",
        behandelaarGebruikersnaam: "user2",
      });
      expect(component["showAssignToMe"](taakZoekObject)).toBe(false);
    });
  });

  async function showTaken(...taken: GeneratedType<"RestTaakZoekObject">[]) {
    let requests: TestRequest[] = [];
    await waitFor(() => {
      requests = TestBed.inject(HttpTestingController).match(
        "/rest/zoeken/list",
      );
      expect(requests).not.toHaveLength(0);
    });
    requests.forEach((request) =>
      request.flush({
        totaal: taken.length,
        resultaten: taken,
        filters: {},
      }),
    );
    expect(
      await screen.findAllByRole("checkbox", { name: "actie.selecteren" }),
    ).toHaveLength(taken.length);
  }

  it("shows the toelichting of a taak and of its zaak, columns hidden by default, in the expanded row", async () => {
    await renderWerkvoorraad();
    await showTaken(
      fromPartial<GeneratedType<"RestTaakZoekObject">>({
        id: "fakeTaakId",
        naam: "fakeTaakNaam",
        toelichting: "fakeToelichting",
        zaakToelichting: "fakeZaakToelichting",
        rechten: {},
      }),
    );

    await userEvent
      .setup()
      .click(screen.getByRole("row", { name: /fakeTaakNaam/ }));

    expect(screen.getByText("fakeToelichting")).toBeVisible();
    expect(screen.getByText("fakeZaakToelichting")).toBeVisible();
  });

  describe("assigning a taak to yourself", () => {
    const taakZoekObject = () =>
      fromPartial<GeneratedType<"RestTaakZoekObject">>({
        id: "fakeTaakId",
        identificatie: "TAAK-1",
        zaakUuid: "fakeZaakUuid",
        groepID: "groupA",
        behandelaarNaam: "",
        behandelaarGebruikersnaam: "",
        rechten: { canToekennen: true },
      });

    function assignToMeButton() {
      return screen.queryByRole("button", { name: "actie.mij.toekennen" });
    }

    async function clickAssignToMe() {
      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.mij.toekennen" }));
      await sleep();
    }

    it("assigns the taak of the row it was clicked on", async () => {
      await renderWerkvoorraad();
      await showTaken(taakZoekObject());

      await clickAssignToMe();

      const request = TestBed.inject(HttpTestingController).expectOne(
        "/rest/taken/lijst/toekennen/mij",
      );
      expect(request.request.method).toBe("PATCH");
      expect(request.request.body).toEqual({
        taakId: "fakeTaakId",
        zaakUuid: "fakeZaakUuid",
        groepId: "groupA",
      });
    });

    it("shows the assigned behandelaar on the row it was clicked on", async () => {
      const { openSnackbar } = await renderWerkvoorraad();
      await showTaken(taakZoekObject());

      await clickAssignToMe();
      TestBed.inject(HttpTestingController)
        .expectOne("/rest/taken/lijst/toekennen/mij")
        .flush(
          fromPartial<GeneratedType<"RestTask">>({
            behandelaar: { username: "user1", naam: "testuser-1" },
          }),
        );

      expect(await screen.findByText("testuser-1")).toBeVisible();
      expect(openSnackbar).toHaveBeenCalledWith("msg.taak.toegekend", {
        behandelaar: "testuser-1",
      });
      expect(assignToMeButton()).toBeNull();
    });

    it("shows the assigned behandelaar on every row that was assigned before the first response arrived", async () => {
      await renderWerkvoorraad();
      await showTaken(
        { ...taakZoekObject(), id: "taakIdA", identificatie: "TAAK-A" },
        { ...taakZoekObject(), id: "taakIdB", identificatie: "TAAK-B" },
      );

      const user = userEvent.setup();
      for (const button of screen.getAllByRole("button", {
        name: "actie.mij.toekennen",
      })) {
        await user.click(button);
        await sleep();
      }
      TestBed.inject(HttpTestingController)
        .match("/rest/taken/lijst/toekennen/mij")
        .forEach((request) =>
          request.flush(
            fromPartial<GeneratedType<"RestTask">>({
              behandelaar: {
                username:
                  "behandelaarIdVan" +
                  (request.request.body as { taakId: string }).taakId,
                naam:
                  "behandelaarVan" +
                  (request.request.body as { taakId: string }).taakId,
              },
            }),
          ),
        );

      expect(await screen.findByText("behandelaarVantaakIdA")).toBeVisible();
      expect(await screen.findByText("behandelaarVantaakIdB")).toBeVisible();
    });

    it("disables the assign button only on the row whose assignment is still running", async () => {
      await renderWerkvoorraad();
      await showTaken(
        { ...taakZoekObject(), id: "taakIdA", identificatie: "TAAK-A" },
        { ...taakZoekObject(), id: "taakIdB", identificatie: "TAAK-B" },
      );
      const [buttonA, buttonB] = screen.getAllByRole("button", {
        name: "actie.mij.toekennen",
      });

      await userEvent.setup().click(buttonA);

      await waitFor(() => expect(buttonA).toBeDisabled());
      expect(buttonB).toBeEnabled();
    });

    it("enables the assign button again after an earlier, overlapping assignment fails", async () => {
      await renderWerkvoorraad();
      await showTaken(
        { ...taakZoekObject(), id: "taakIdA", identificatie: "TAAK-A" },
        { ...taakZoekObject(), id: "taakIdB", identificatie: "TAAK-B" },
      );
      const [buttonA, buttonB] = screen.getAllByRole("button", {
        name: "actie.mij.toekennen",
      });
      const user = userEvent.setup();
      await user.click(buttonA);
      await user.click(buttonB);
      await waitFor(() => expect(buttonB).toBeDisabled());
      expect(buttonA).toBeDisabled();

      const [requestA, requestB] = TestBed.inject(HttpTestingController).match(
        "/rest/taken/lijst/toekennen/mij",
      );
      requestA.flush(null, { status: 500, statusText: "Server Error" });
      requestB.flush(fromPartial<GeneratedType<"RestTask">>({}));

      await waitFor(() => expect(buttonA).toBeEnabled());
      await waitFor(() => expect(buttonB).toBeEnabled());
    });

    it("leaves the row alone when the response names no behandelaar", async () => {
      await renderWerkvoorraad();
      await showTaken(taakZoekObject());

      await clickAssignToMe();
      await waitFor(() => expect(assignToMeButton()).toBeDisabled());
      TestBed.inject(HttpTestingController)
        .expectOne("/rest/taken/lijst/toekennen/mij")
        .flush(fromPartial<GeneratedType<"RestTask">>({}));

      await waitFor(() => expect(assignToMeButton()).toBeEnabled());
      expect(assignToMeButton()).toBeVisible();
    });
  });

  describe("a row that changes while it is expanded and selected", () => {
    const taakZoekObject = () =>
      fromPartial<GeneratedType<"RestTaakZoekObject">>({
        id: "fakeTaakId",
        naam: "TAAK-1",
        groepID: "groupA",
        groepNaam: "fakeOudeGroep",
        behandelaarNaam: "fakeOudeBehandelaar",
        behandelaarGebruikersnaam: "user2",
        rechten: { canToekennen: true },
      });

    async function showExpandedAndSelectedTaak() {
      const { component } = await renderWerkvoorraad();
      const columns = component["defaultColumns"]();
      columns.set(ZoekenColumn.GROEP, ColumnPickerValue.HIDDEN);
      columns.set(ZoekenColumn.BEHANDELAAR, ColumnPickerValue.HIDDEN);
      component["dataSource"].updateColumns(columns);
      await showTaken(taakZoekObject());
      const user = userEvent.setup();
      await user.click(screen.getByRole("row", { name: /TAAK-1/ }));
      await user.click(
        screen.getByRole("checkbox", { name: "actie.selecteren" }),
      );
      expect(screen.getByText("fakeOudeBehandelaar")).toBeVisible();
      return { component };
    }

    function expectRowStillExpandedAndSelected(
      component: TakenWerkvoorraadComponent,
    ) {
      expect(component["expandedRow"]()).toBe(component["dataSource"].data[0]);
      expect(
        screen.getByRole("checkbox", { name: "actie.deselecteren" }),
      ).toBeChecked();
    }

    it("shows the new groep and behandelaar in the expanded row once the taak is verdeeld", async () => {
      const { component } = await showExpandedAndSelectedTaak();
      const subscribe = jest
        .spyOn(component["batchProcessService"], "subscribe")
        .mockImplementation(() => undefined);
      jest
        .spyOn(component["batchProcessService"], "showProgress")
        .mockImplementation(() => undefined);
      jest.spyOn(component["dialog"], "open").mockReturnValue(
        fromPartial<MatDialogRef<unknown>>({
          beforeClosed: () =>
            of({
              groep: { id: "groupB", naam: "fakeNieuweGroep" },
              medewerker: { username: "user3", naam: "fakeNieuweBehandelaar" },
            }),
        }),
      );
      component["openVerdelenScherm"]();

      subscribe.mock.calls[0][0].progressSubscription.onNotification?.(
        "fakeTaakId",
        fromPartial<GeneratedType<"ScreenEvent">>({ opcode: "UPDATED" }),
      );

      expect(await screen.findByText("fakeNieuweGroep")).toBeVisible();
      expect(screen.getByText("fakeNieuweBehandelaar")).toBeVisible();
      expectRowStillExpandedAndSelected(component);
    });

    it("shows the new behandelaar in the expanded row once the taak is assigned to yourself", async () => {
      const { component } = await showExpandedAndSelectedTaak();

      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.mij.toekennen" }));
      await sleep();
      TestBed.inject(HttpTestingController)
        .expectOne("/rest/taken/lijst/toekennen/mij")
        .flush(
          fromPartial<GeneratedType<"RestTask">>({
            behandelaar: { username: "user1", naam: "testuser-1" },
          }),
        );

      expect(await screen.findByText("testuser-1")).toBeVisible();
      expectRowStillExpandedAndSelected(component);
    });
  });

  describe("selection", () => {
    it("offers to select all, not to deselect all, when there are no taken", async () => {
      await renderWerkvoorraad();

      expect(
        screen.getByRole("checkbox", { name: "actie.alles.selecteren" }),
      ).toBeInTheDocument();
    });

    const mockTaak1 = fromPartial<GeneratedType<"RestTaakZoekObject">>({
      id: "taak1",
      rechten: { canToekennen: true },
      groepNaam: "groupA",
    });

    const mockTaak2 = fromPartial<GeneratedType<"RestTaakZoekObject">>({
      id: "taak2",
      rechten: { canToekennen: true },
      groepNaam: "groupA",
      behandelaarNaam: "Other User",
      behandelaarGebruikersnaam: "user2",
    });

    async function renderWithTwoTaken() {
      const { component } = await renderWerkvoorraad();
      jest
        .spyOn(component["dataSource"], "data", "get")
        .mockReturnValue([mockTaak1, mockTaak2]);
      return { component };
    }

    it("should initialize with empty selection", async () => {
      const { component } = await renderWithTwoTaken();
      expect(component["selection"].isEmpty()).toBe(true);
    });

    it("should return true when all rows are selected", async () => {
      const { component } = await renderWithTwoTaken();
      component["selection"].select(mockTaak1, mockTaak2);
      expect(component["isAllSelected"]()).toBe(true);
    });

    it("should return false when not all rows are selected", async () => {
      const { component } = await renderWithTwoTaken();
      component["selection"].select(mockTaak1);
      expect(component["isAllSelected"]()).toBe(false);
    });

    it("should select all rows when masterToggle is called and not all selected", async () => {
      const { component } = await renderWithTwoTaken();
      component["masterToggle"]();
      expect(component["selection"].selected.length).toBe(2);
    });

    it("should clear selection when masterToggle is called and all selected", async () => {
      const { component } = await renderWithTwoTaken();
      component["selection"].select(mockTaak1, mockTaak2);
      component["masterToggle"]();
      expect(component["selection"].isEmpty()).toBe(true);
    });

    it("should return correct checkbox label for row", async () => {
      const { component } = await renderWithTwoTaken();
      expect(component["checkboxLabel"](mockTaak1)).toBe("actie.selecteren");

      component["selection"].select(mockTaak1);
      expect(component["checkboxLabel"](mockTaak1)).toBe("actie.deselecteren");
    });

    it("should return correct checkbox label for header when none selected", async () => {
      const { component } = await renderWithTwoTaken();
      expect(component["checkboxLabel"]()).toBe("actie.alles.selecteren");
    });

    it("should return correct checkbox label for header when all selected", async () => {
      const { component } = await renderWithTwoTaken();
      component["selection"].select(mockTaak1, mockTaak2);
      expect(component["checkboxLabel"]()).toBe("actie.alles.deselecteren");
    });

    it("should return true for isSelected when items are selected", async () => {
      const { component } = await renderWithTwoTaken();
      component["selection"].select(mockTaak1);
      expect(component["isSelected"]()).toBe(true);
    });

    it("should return false for isSelected when no items are selected", async () => {
      const { component } = await renderWithTwoTaken();
      expect(component["isSelected"]()).toBe(false);
    });

    it("should count selected items correctly", async () => {
      const { component } = await renderWithTwoTaken();
      component["selection"].select(mockTaak1, mockTaak2);
      expect(component["countSelected"]()).toBe(2);
    });

    it("should count only tasks with behandelaar when checkIfTaskHasHandler is true", async () => {
      const { component } = await renderWithTwoTaken();
      component["selection"].select(mockTaak1, mockTaak2);
      expect(component["countSelected"](true)).toBe(1);
    });
  });

  describe("getWerklijst", () => {
    it("should return WERKVOORRAAD_TAKEN", async () => {
      const { component } = await renderWerkvoorraad();
      expect(component.getWerklijst()).toBe("WERKVOORRAAD_TAKEN");
    });
  });

  describe("isAfterDate", () => {
    it("should return true for past dates", async () => {
      const { component } = await renderWerkvoorraad();
      const pastDate = new Date("2020-01-01");
      expect(component["isAfterDate"](pastDate)).toBe(true);
    });

    it("should return false for future dates", async () => {
      const { component } = await renderWerkvoorraad();
      const futureDate = new Date("2030-01-01");
      expect(component["isAfterDate"](futureDate)).toBe(false);
    });
  });

  describe("defaultColumns", () => {
    it("should return default columns map", async () => {
      const { component } = await renderWerkvoorraad();
      const columns = component["defaultColumns"]();
      expect(columns).toBeInstanceOf(Map);
      expect(columns.size).toBeGreaterThan(0);
    });

    it("should include SELECT column when user has zakenTakenVerdelen rights", async () => {
      const { component } = await renderWerkvoorraad();
      const columns = component["defaultColumns"]();
      expect(columns.has(ZoekenColumn.SELECT)).toBe(true);
    });
  });

  describe("verdelen", () => {
    const taak1 = fromPartial<GeneratedType<"RestTaakZoekObject">>({
      id: "taak1",
    });
    const taak2 = fromPartial<GeneratedType<"RestTaakZoekObject">>({
      id: "taak2",
    });
    const taak3 = fromPartial<GeneratedType<"RestTaakZoekObject">>({
      id: "taak3",
    });

    async function finishVerdelen(
      skippedTaken: GeneratedType<"RestTaakZoekObject">[],
    ) {
      const { component, openSnackbar } = await renderWerkvoorraad();
      const subscribe = jest
        .spyOn(component["batchProcessService"], "subscribe")
        .mockImplementation(() => undefined);
      jest
        .spyOn(component["batchProcessService"], "showProgress")
        .mockImplementation(() => undefined);
      jest
        .spyOn(component["batchProcessService"], "stop")
        .mockImplementation(() => undefined);
      jest
        .spyOn(component["dataSource"], "load")
        .mockImplementation(() => undefined);
      jest.spyOn(component["dialog"], "open").mockReturnValue(
        fromPartial<MatDialogRef<unknown>>({
          beforeClosed: () =>
            of({ groep: { id: "groupA" }, medewerker: { id: "user3" } }),
        }),
      );

      component["selection"].select(taak1, taak2, taak3);
      component["openVerdelenScherm"]();
      const [batchProcessOptions] = subscribe.mock.calls[0];
      skippedTaken.forEach(({ id }) =>
        batchProcessOptions.progressSubscription.onNotification?.(
          id,
          fromPartial<GeneratedType<"ScreenEvent">>({ opcode: "SKIPPED" }),
        ),
      );
      batchProcessOptions.finally();
      return { openSnackbar };
    }

    it("shows the singular message when the backend skipped one taak", async () => {
      const { openSnackbar } = await finishVerdelen([taak1]);

      expect(openSnackbar).toHaveBeenCalledWith(
        "msg.taken.verdelen.overgeslagen.enkelvoud",
        { aantal: 1 },
        8,
      );
    });

    it("shows the plural message when the backend skipped more than one taak", async () => {
      const { openSnackbar } = await finishVerdelen([taak1, taak2]);

      expect(openSnackbar).toHaveBeenCalledWith(
        "msg.taken.verdelen.overgeslagen.meervoud",
        { aantal: 2 },
        8,
      );
    });

    it("shows no skipped message when the backend skipped no taak", async () => {
      const { openSnackbar } = await finishVerdelen([]);

      expect(openSnackbar).not.toHaveBeenCalled();
    });
  });
});

describe(`${TakenWerkvoorraadComponent.name} column filters`, () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  it.each<WerklijstColumnFilter>([
    { column: "naam", kind: "facet", veld: "TAAK_NAAM" },
    { column: "zaak-identificatie", kind: "tekst", veld: "TAAK_ZAAK_ID" },
    { column: "zaaktype", kind: "facet", veld: "ZAAKTYPE" },
    { column: "creatiedatum", kind: "datum", veld: "TAAK_CREATIEDATUM" },
    { column: "fataledatum", kind: "datum", veld: "TAAK_FATALEDATUM" },
    { column: "groep", kind: "facet", veld: "GROEP" },
    { column: "behandelaar", kind: "facet", veld: "BEHANDELAAR" },
    { column: "zaak-omschrijving", kind: "tekst", veld: "ZAAK_OMSCHRIJVING" },
    { column: "zaak-toelichting", kind: "tekst", veld: "ZAAK_TOELICHTING" },
    { column: "toelichting", kind: "tekst", veld: "TAAK_TOELICHTING" },
  ])("searches on what was put in the $column filter", async (filter) => {
    expect(
      await searchThroughColumnFilter(TakenWerkvoorraadComponent, filter),
    ).toMatchObject(expectedSearchFor(filter));
  });
});
