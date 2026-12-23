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
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { provideNativeDateAdapter } from "@angular/material/core";
import { MatDialogRef } from "@angular/material/dialog";
import { ActivatedRoute, Data, provideRouter } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { screen } from "@testing-library/angular";
import { userEvent } from "@testing-library/user-event";
import { of } from "rxjs";
import {
  expectedSearchFor,
  fromPartial,
  searchThroughColumnFilter,
  WerklijstColumnFilter,
} from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { UtilService } from "../../core/service/util.service";
import { IdentityService } from "../../identity/identity.service";
import { BatchProcessService } from "../../shared/batch-progress/batch-process.service";
import { ColumnPickerValue } from "../../shared/dynamic-table/column-picker/column-picker-value";
import { TabelGegevens } from "../../shared/dynamic-table/model/tabel-gegevens";
import { ZoekenColumn } from "../../shared/dynamic-table/model/zoeken-column";
import { GeneratedType } from "../../shared/utils/generated-types";
import { TakenWerkvoorraadComponent } from "./taken-werkvoorraad.component";

describe(TakenWerkvoorraadComponent.name, () => {
  let component: TakenWerkvoorraadComponent;
  let fixture: ComponentFixture<TakenWerkvoorraadComponent>;
  let identityService: IdentityService;
  let httpTestingController: HttpTestingController;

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

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [TakenWerkvoorraadComponent],
      providers: [
        provideTranslateService(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: mockActivatedRoute,
        },
        provideHttpClient(withXhr(), withInterceptorsFromDi()),
        provideHttpClientTesting(),
        provideNativeDateAdapter(),
        provideQueryClient(testQueryClient),
      ],
    });

    fixture = TestBed.createComponent(TakenWerkvoorraadComponent);
    component = fixture.componentInstance;

    identityService = TestBed.inject(IdentityService);
    httpTestingController = TestBed.inject(HttpTestingController);

    testQueryClient.setQueryData(identityService.readLoggedInUser().queryKey, {
      username: "user1",
      naam: "testuser-1",
      groupIds: ["groupA", "groupB"],
    });
    fixture.detectChanges();
  });

  it("names the filter of the zaak of a taak after its column, so that a screen reader user knows what it filters", () => {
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
      (user: string, expectation: boolean) => {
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

    it("returns false when taakZoekObject.rechten.toekennen is false", () => {
      const taakZoekObject = fromPartial<GeneratedType<"RestTaakZoekObject">>({
        id: "taak-no-assign",
        rechten: { canToekennen: false },
        groepNaam: "groupA",
        behandelaarGebruikersnaam: "user2",
      });
      expect(component["showAssignToMe"](taakZoekObject)).toBe(false);
    });

    it.each([null, undefined])(
      "returns false when loggedInUser is %s",
      (loggedInUser: null | undefined) => {
        testQueryClient.setQueryData(
          identityService.readLoggedInUser().queryKey,
          loggedInUser as undefined,
        );
        const taakZoekObject = fromPartial<GeneratedType<"RestTaakZoekObject">>(
          {
            id: "taak-no-user",
            rechten: { canToekennen: true },
            groepNaam: "groupA",
            behandelaarGebruikersnaam: "user2",
          },
        );
        expect(component["showAssignToMe"](taakZoekObject)).toBe(false);
      },
    );

    it("returns false when the user is not in the task's group", () => {
      const taakZoekObject = fromPartial<GeneratedType<"RestTaakZoekObject">>({
        id: "taak-other-group",
        rechten: { canToekennen: true },
        groepNaam: "groupC",
        behandelaarGebruikersnaam: "user2",
      });
      expect(component["showAssignToMe"](taakZoekObject)).toBe(false);
    });
  });

  async function showTaken(...taken: GeneratedType<"RestTaakZoekObject">[]) {
    await sleep();
    // the search query starts its request when change detection runs its effects
    fixture.detectChanges();
    await sleep();
    httpTestingController.match("/rest/zoeken/list").forEach((request) =>
      request.flush({
        totaal: taken.length,
        resultaten: taken,
        filters: {},
      }),
    );
    await sleep();
    // an effect hands the response to the table
    fixture.detectChanges();
    await sleep();
    // the table creates the row views in one pass and binds their cells in the next
    fixture.detectChanges();
    fixture.detectChanges();
  }

  it("shows the toelichting of a taak and of its zaak, columns hidden by default, in the expanded row", async () => {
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
    let openSnackbar: jest.SpyInstance;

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

    beforeEach(() => {
      openSnackbar = jest
        .spyOn(TestBed.inject(UtilService), "openSnackbar")
        .mockImplementation();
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
      await showTaken(taakZoekObject());

      await clickAssignToMe();

      const request = httpTestingController.expectOne(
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
      await showTaken(taakZoekObject());

      await clickAssignToMe();
      httpTestingController.expectOne("/rest/taken/lijst/toekennen/mij").flush(
        fromPartial<GeneratedType<"RestTask">>({
          behandelaar: { username: "user1", naam: "testuser-1" },
        }),
      );
      await sleep();
      fixture.detectChanges();

      expect(screen.getByText("testuser-1")).toBeVisible();
      expect(openSnackbar).toHaveBeenCalledWith("msg.taak.toegekend", {
        behandelaar: "testuser-1",
      });
      expect(assignToMeButton()).toBeNull();
    });

    it("shows the assigned behandelaar on every row that was assigned before the first response arrived", async () => {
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
      httpTestingController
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
      await sleep();
      fixture.detectChanges();

      expect(screen.getByText("behandelaarVantaakIdA")).toBeVisible();
      expect(screen.getByText("behandelaarVantaakIdB")).toBeVisible();
    });

    it("disables the assign button only on the row whose assignment is still running", async () => {
      await showTaken(
        { ...taakZoekObject(), id: "taakIdA", identificatie: "TAAK-A" },
        { ...taakZoekObject(), id: "taakIdB", identificatie: "TAAK-B" },
      );
      fixture.autoDetectChanges();
      const [buttonA, buttonB] = screen.getAllByRole("button", {
        name: "actie.mij.toekennen",
      });

      await userEvent.setup().click(buttonA);
      await sleep();

      expect(buttonA).toBeDisabled();
      expect(buttonB).toBeEnabled();
    });

    it("enables the assign button again after an earlier, overlapping assignment fails", async () => {
      await showTaken(
        { ...taakZoekObject(), id: "taakIdA", identificatie: "TAAK-A" },
        { ...taakZoekObject(), id: "taakIdB", identificatie: "TAAK-B" },
      );
      fixture.autoDetectChanges();
      const [buttonA, buttonB] = screen.getAllByRole("button", {
        name: "actie.mij.toekennen",
      });
      const user = userEvent.setup();
      await user.click(buttonA);
      await user.click(buttonB);
      await sleep();

      const [requestA, requestB] = httpTestingController.match(
        "/rest/taken/lijst/toekennen/mij",
      );
      requestA.flush(null, { status: 500, statusText: "Server Error" });
      requestB.flush(fromPartial<GeneratedType<"RestTask">>({}));
      await sleep();
      await sleep();

      expect(buttonA).toBeEnabled();
      expect(buttonB).toBeEnabled();
    });

    it("leaves the row alone when the response names no behandelaar", async () => {
      await showTaken(taakZoekObject());

      await clickAssignToMe();
      httpTestingController
        .expectOne("/rest/taken/lijst/toekennen/mij")
        .flush(fromPartial<GeneratedType<"RestTask">>({}));
      await sleep();
      fixture.detectChanges();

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
      fixture.detectChanges();
      expect(screen.getByText("fakeOudeBehandelaar")).toBeVisible();
    }

    function expectRowStillExpandedAndSelected() {
      expect(component["expandedRow"]()).toBe(component["dataSource"].data[0]);
      expect(
        screen.getByRole("checkbox", { name: "actie.deselecteren" }),
      ).toBeChecked();
    }

    it("shows the new groep and behandelaar in the expanded row once the taak is verdeeld", async () => {
      await showExpandedAndSelectedTaak();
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
      fixture.detectChanges();
      fixture.detectChanges();

      expect(screen.getByText("fakeNieuweGroep")).toBeVisible();
      expect(screen.getByText("fakeNieuweBehandelaar")).toBeVisible();
      expectRowStillExpandedAndSelected();
    });

    it("shows the new behandelaar in the expanded row once the taak is assigned to yourself", async () => {
      await showExpandedAndSelectedTaak();

      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.mij.toekennen" }));
      await sleep();
      httpTestingController.expectOne("/rest/taken/lijst/toekennen/mij").flush(
        fromPartial<GeneratedType<"RestTask">>({
          behandelaar: { username: "user1", naam: "testuser-1" },
        }),
      );
      await sleep();
      fixture.detectChanges();
      fixture.detectChanges();

      expect(screen.getByText("testuser-1")).toBeVisible();
      expectRowStillExpandedAndSelected();
    });
  });

  describe("selection", () => {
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

    beforeEach(() => {
      jest
        .spyOn(component["dataSource"], "data", "get")
        .mockReturnValue([mockTaak1, mockTaak2]);
    });

    it("should initialize with empty selection", () => {
      expect(component["selection"].isEmpty()).toBe(true);
    });

    it("should return true when all rows are selected", () => {
      component["selection"].select(mockTaak1, mockTaak2);
      expect(component["isAllSelected"]()).toBe(true);
    });

    it("should return false when not all rows are selected", () => {
      component["selection"].select(mockTaak1);
      expect(component["isAllSelected"]()).toBe(false);
    });

    it("should select all rows when masterToggle is called and not all selected", () => {
      component["masterToggle"]();
      expect(component["selection"].selected.length).toBe(2);
    });

    it("should clear selection when masterToggle is called and all selected", () => {
      component["selection"].select(mockTaak1, mockTaak2);
      component["masterToggle"]();
      expect(component["selection"].isEmpty()).toBe(true);
    });

    it("should return correct checkbox label for row", () => {
      expect(component["checkboxLabel"](mockTaak1)).toBe("actie.selecteren");

      component["selection"].select(mockTaak1);
      expect(component["checkboxLabel"](mockTaak1)).toBe("actie.deselecteren");
    });

    it("should return correct checkbox label for header when none selected", () => {
      expect(component["checkboxLabel"]()).toBe("actie.alles.selecteren");
    });

    it("should return correct checkbox label for header when all selected", () => {
      component["selection"].select(mockTaak1, mockTaak2);
      expect(component["checkboxLabel"]()).toBe("actie.alles.deselecteren");
    });

    it("should return true for isSelected when items are selected", () => {
      component["selection"].select(mockTaak1);
      expect(component["isSelected"]()).toBe(true);
    });

    it("should return false for isSelected when no items are selected", () => {
      expect(component["isSelected"]()).toBe(false);
    });

    it("should count selected items correctly", () => {
      component["selection"].select(mockTaak1, mockTaak2);
      expect(component["countSelected"]()).toBe(2);
    });

    it("should count only tasks with behandelaar when checkIfTaskHasHandler is true", () => {
      component["selection"].select(mockTaak1, mockTaak2);
      expect(component["countSelected"](true)).toBe(1);
    });
  });

  describe("getWerklijst", () => {
    it("should return WERKVOORRAAD_TAKEN", () => {
      expect(component.getWerklijst()).toBe("WERKVOORRAAD_TAKEN");
    });
  });

  describe("isAfterDate", () => {
    it("should return true for past dates", () => {
      const pastDate = new Date("2020-01-01");
      expect(component["isAfterDate"](pastDate)).toBe(true);
    });

    it("should return false for future dates", () => {
      const futureDate = new Date("2030-01-01");
      expect(component["isAfterDate"](futureDate)).toBe(false);
    });
  });

  describe("defaultColumns", () => {
    it("should return default columns map", () => {
      const columns = component["defaultColumns"]();
      expect(columns).toBeInstanceOf(Map);
      expect(columns.size).toBeGreaterThan(0);
    });

    it("should include SELECT column when user has zakenTakenVerdelen rights", () => {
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

    let openSnackbar: jest.SpyInstance;
    let batchProcessOptions: Parameters<BatchProcessService["subscribe"]>[0];

    beforeEach(() => {
      openSnackbar = jest
        .spyOn(TestBed.inject(UtilService), "openSnackbar")
        .mockImplementation(() => undefined);
      jest
        .spyOn(component["batchProcessService"], "subscribe")
        .mockImplementation((options) => {
          batchProcessOptions = options;
        });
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
    });

    function finishVerdelen(
      skippedTaken: GeneratedType<"RestTaakZoekObject">[],
    ) {
      component["selection"].select(taak1, taak2, taak3);
      component["openVerdelenScherm"]();
      skippedTaken.forEach(({ id }) =>
        batchProcessOptions.progressSubscription.onNotification?.(
          id,
          fromPartial<GeneratedType<"ScreenEvent">>({ opcode: "SKIPPED" }),
        ),
      );
      batchProcessOptions.finally();
    }

    it("shows the singular message when the backend skipped one taak", () => {
      finishVerdelen([taak1]);

      expect(openSnackbar).toHaveBeenCalledWith(
        "msg.taken.verdelen.overgeslagen.enkelvoud",
        { aantal: 1 },
        8,
      );
    });

    it("shows the plural message when the backend skipped more than one taak", () => {
      finishVerdelen([taak1, taak2]);

      expect(openSnackbar).toHaveBeenCalledWith(
        "msg.taken.verdelen.overgeslagen.meervoud",
        { aantal: 2 },
        8,
      );
    });

    it("shows no skipped message when the backend skipped no taak", () => {
      finishVerdelen([]);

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
