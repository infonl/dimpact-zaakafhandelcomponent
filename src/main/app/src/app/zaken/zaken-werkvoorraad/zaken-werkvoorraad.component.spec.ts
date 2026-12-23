/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  HttpTestingController,
  TestRequest,
} from "@angular/common/http/testing";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { provideNativeDateAdapter } from "@angular/material/core";
import { MatDialogRef } from "@angular/material/dialog";
import { ActivatedRoute, Data } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { EMPTY, of } from "rxjs";
import {
  expectedSearchFor,
  fromPartial,
  receiveScreenEvent,
  searchThroughColumnFilter,
  WerklijstColumnFilter,
} from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { UtilService } from "../../core/service/util.service";

import { WebsocketService } from "../../core/websocket/websocket.service";
import { IdentityService } from "../../identity/identity.service";
import { ColumnPickerValue } from "../../shared/dynamic-table/column-picker/column-picker-value";
import { TabelGegevens } from "../../shared/dynamic-table/model/tabel-gegevens";
import { ZoekenColumn } from "../../shared/dynamic-table/model/zoeken-column";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZakenWerkvoorraadComponent } from "./zaken-werkvoorraad.component";

describe(ZakenWerkvoorraadComponent.name, () => {
  let component: ZakenWerkvoorraadComponent;
  let fixture: ComponentFixture<ZakenWerkvoorraadComponent>;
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
    snapshot: { data: { werklijst: "WERKVOORRAAD_ZAKEN" } },
    data: of(mockRouteData),
  });

  async function setup() {
    const { fixture: renderedFixture } = await render(
      ZakenWerkvoorraadComponent,
      {
        providers: [
          provideTranslateService(),
          {
            provide: ActivatedRoute,
            useValue: mockActivatedRoute,
          },
          provideNativeDateAdapter(),
        ],
      },
    );

    fixture = renderedFixture;
    component = fixture.componentInstance;

    identityService = TestBed.inject(IdentityService);
    httpTestingController = TestBed.inject(HttpTestingController);

    testQueryClient.setQueryData(identityService.readLoggedInUser().queryKey, {
      username: "user1",
      naam: "testuser-1",
      groupIds: ["groupA", "groupB"],
    });
    fixture.detectChanges();
  }

  async function showZaken(...zaken: GeneratedType<"RestZaakZoekObject">[]) {
    await sleep();
    // the search query starts its request when change detection runs its effects
    fixture.detectChanges();
    await sleep();
    httpTestingController.match("/rest/zoeken/list").forEach((request) =>
      request.flush({
        totaal: zaken.length,
        resultaten: zaken,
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

  describe("the filters of the columns", () => {
    it.each(["zaak.identificatie", "omschrijving"])(
      "name the text filter of the column %s after that column, so that a screen reader user knows what it filters",
      async (column) => {
        await setup();

        expect(
          screen.getByRole("textbox", { name: column }),
        ).toBeInTheDocument();
      },
    );
  });

  describe("showAssignToMe", () => {
    it.each([
      ["user2", true],
      ["user1", false],
    ])(
      "for user %s it should return %o",
      async (user: string, expectation: boolean) => {
        await setup();
        const zaakZoekObject = fromPartial<GeneratedType<"RestZaakZoekObject">>(
          {
            id: "zaak1",
            rechten: { canToekennen: true },
            groepId: "groupA",
            behandelaarGebruikersnaam: user,
          },
        );

        expect(component["showAssignToMe"](zaakZoekObject)).toBe(expectation);
      },
    );

    it("returns false when zaakZoekObject.rechten.toekennen is false", async () => {
      await setup();
      const zaakZoekObject = fromPartial<GeneratedType<"RestZaakZoekObject">>({
        id: "zaak-no-assign",
        rechten: { canToekennen: false },
        groepId: "groupA",
        behandelaarGebruikersnaam: "user2",
      });
      expect(component["showAssignToMe"](zaakZoekObject)).toBe(false);
    });

    it("returns false when loggedInUser is null", async () => {
      await setup();
      testQueryClient.setQueryData(
        identityService.readLoggedInUser().queryKey,
        null as never,
      );
      const zaakZoekObject = fromPartial<GeneratedType<"RestZaakZoekObject">>({
        id: "zaak-no-user",
        rechten: { canToekennen: true },
        groepId: "groupA",
        behandelaarGebruikersnaam: "user2",
      });
      await waitFor(() =>
        expect(component["showAssignToMe"](zaakZoekObject)).toBe(false),
      );
    });

    it("returns false when the user is not in the zaak's group", async () => {
      await setup();
      const zaakZoekObject = fromPartial<GeneratedType<"RestZaakZoekObject">>({
        id: "zaak-other-group",
        rechten: { canToekennen: true },
        groepId: "groupC",
        behandelaarGebruikersnaam: "user2",
      });
      expect(component["showAssignToMe"](zaakZoekObject)).toBe(false);
    });
  });

  describe("assigning a zaak to yourself", () => {
    const zaakZoekObject = () =>
      fromPartial<GeneratedType<"RestZaakZoekObject">>({
        id: "fakeZaakUuid",
        identificatie: "ZAAK-1",
        groepId: "groupA",
        behandelaarNaam: "",
        behandelaarGebruikersnaam: "",
        rechten: { canToekennen: true },
      });

    function assignToMeButton() {
      return screen.queryByRole("button", { name: "actie.mij.toekennen" });
    }

    async function clickAssignToMe() {
      const user = userEvent.setup();
      await user.click(
        screen.getByRole("button", { name: "actie.mij.toekennen" }),
      );
      await sleep();
    }

    it("assigns the zaak of the row it was clicked on", async () => {
      await setup();
      await showZaken(zaakZoekObject());

      await clickAssignToMe();

      const request = httpTestingController.expectOne(
        "/rest/zaken/lijst/toekennen/mij",
      );
      expect(request.request.method).toBe("PUT");
      expect(request.request.body).toEqual({
        zaakUUID: "fakeZaakUuid",
        groepId: "groupA",
      });
    });

    it("shows the assigned behandelaar on the row it was clicked on", async () => {
      await setup();
      await showZaken(zaakZoekObject());

      await clickAssignToMe();
      httpTestingController.expectOne("/rest/zaken/lijst/toekennen/mij").flush(
        fromPartial<GeneratedType<"RestZaakOverzicht">>({
          behandelaar: { username: "user1", naam: "testuser-1" },
        }),
      );
      await sleep();
      fixture.detectChanges();

      expect(screen.getByText("testuser-1")).toBeVisible();
      expect(assignToMeButton()).toBeNull();
    });

    it("leaves the row alone when the response names no behandelaar", async () => {
      await setup();
      await showZaken(zaakZoekObject());

      await clickAssignToMe();
      httpTestingController
        .expectOne("/rest/zaken/lijst/toekennen/mij")
        .flush(fromPartial<GeneratedType<"RestZaakOverzicht">>({}));
      await sleep();
      fixture.detectChanges();

      expect(screen.queryByText("testuser-1")).toBeNull();
      expect(assignToMeButton()).toBeVisible();
    });

    it("disables the assign button only on the row whose assignment is still running", async () => {
      await setup();
      await showZaken(
        zaakZoekObject(),
        fromPartial<GeneratedType<"RestZaakZoekObject">>({
          ...zaakZoekObject(),
          id: "otherZaakUuid",
          identificatie: "ZAAK-2",
        }),
      );
      const [buttonA, buttonB] = screen.getAllByRole("button", {
        name: "actie.mij.toekennen",
      });

      const user = userEvent.setup();
      await user.click(buttonA);
      await sleep();
      fixture.detectChanges();

      expect(buttonA).toBeDisabled();
      expect(buttonB).toBeEnabled();
    });

    it("settles each of two overlapping assignments on its own row, also when the earlier one fails", async () => {
      await setup();
      await showZaken(
        zaakZoekObject(),
        fromPartial<GeneratedType<"RestZaakZoekObject">>({
          ...zaakZoekObject(),
          id: "otherZaakUuid",
          identificatie: "ZAAK-2",
        }),
      );
      const [buttonA, buttonB] = screen.getAllByRole("button", {
        name: "actie.mij.toekennen",
      });
      const user = userEvent.setup();
      await user.click(buttonA);
      await user.click(buttonB);
      await sleep();

      const [requestA, requestB] = httpTestingController.match(
        "/rest/zaken/lijst/toekennen/mij",
      );
      requestA.flush(null, { status: 500, statusText: "Server Error" });
      requestB.flush(
        fromPartial<GeneratedType<"RestZaakOverzicht">>({
          behandelaar: { username: "user1", naam: "testuser-1" },
        }),
      );
      await sleep();
      await sleep();
      fixture.detectChanges();

      expect(screen.getByText("testuser-1")).toBeInTheDocument();
      // the error dialog of the failed request hides the page behind it
      expect(
        screen.getByRole("button", {
          name: "actie.mij.toekennen",
          hidden: true,
        }),
      ).toBeEnabled();
    });
  });

  describe("a row that changes while it is expanded and selected", () => {
    const zaakZoekObject = () =>
      fromPartial<GeneratedType<"RestZaakZoekObject">>({
        id: "fakeZaakUuid",
        identificatie: "ZAAK-1",
        groepId: "groupA",
        groepNaam: "fakeOudeGroep",
        behandelaarNaam: "fakeOudeBehandelaar",
        behandelaarGebruikersnaam: "user2",
        rechten: { canToekennen: true },
      });

    async function showExpandedAndSelectedZaak() {
      await setup();
      const columns = component["defaultColumns"]();
      columns.set(ZoekenColumn.GROEP, ColumnPickerValue.HIDDEN);
      columns.set(ZoekenColumn.BEHANDELAAR, ColumnPickerValue.HIDDEN);
      component["dataSource"].updateColumns(columns);
      await showZaken(zaakZoekObject());
      const user = userEvent.setup();
      await user.click(screen.getByRole("row", { name: /ZAAK-1/ }));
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

    it("shows the new groep and behandelaar in the expanded row once the zaak is verdeeld", async () => {
      await showExpandedAndSelectedZaak();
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
        "fakeZaakUuid",
        fromPartial<GeneratedType<"ScreenEvent">>({ opcode: "UPDATED" }),
      );
      fixture.detectChanges();
      fixture.detectChanges();

      expect(screen.getByText("fakeNieuweGroep")).toBeVisible();
      expect(screen.getByText("fakeNieuweBehandelaar")).toBeVisible();
      expectRowStillExpandedAndSelected();
    });

    it("shows the new behandelaar in the expanded row once the zaak is assigned to yourself", async () => {
      await showExpandedAndSelectedZaak();

      await userEvent
        .setup()
        .click(screen.getByRole("button", { name: "actie.mij.toekennen" }));
      await sleep();
      httpTestingController.expectOne("/rest/zaken/lijst/toekennen/mij").flush(
        fromPartial<GeneratedType<"RestZaakOverzicht">>({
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
    const mockZaak1 = fromPartial<GeneratedType<"RestZaakZoekObject">>({
      id: "zaak1",
      rechten: { canToekennen: true },
      groepId: "groupA",
    });

    const mockZaak2 = fromPartial<GeneratedType<"RestZaakZoekObject">>({
      id: "zaak2",
      rechten: { canToekennen: true },
      groepId: "groupA",
      behandelaarNaam: "Other User",
      behandelaarGebruikersnaam: "user2",
    });

    async function setupWithTwoZaken() {
      await setup();
      jest
        .spyOn(component["dataSource"], "data", "get")
        .mockReturnValue([mockZaak1, mockZaak2]);
    }

    it("should initialize with empty selection", async () => {
      await setupWithTwoZaken();
      expect(component["selection"].isEmpty()).toBe(true);
    });

    it("should return true when all rows are selected", async () => {
      await setupWithTwoZaken();
      component["selection"].select(mockZaak1, mockZaak2);
      expect(component["isAllSelected"]()).toBe(true);
    });

    it("should return false when not all rows are selected", async () => {
      await setupWithTwoZaken();
      component["selection"].select(mockZaak1);
      expect(component["isAllSelected"]()).toBe(false);
    });

    it("should select all rows when masterToggle is called and not all selected", async () => {
      await setupWithTwoZaken();
      component["masterToggle"]();
      expect(component["selection"].selected.length).toBe(2);
    });

    it("should clear selection when masterToggle is called and all selected", async () => {
      await setupWithTwoZaken();
      component["selection"].select(mockZaak1, mockZaak2);
      component["masterToggle"]();
      expect(component["selection"].isEmpty()).toBe(true);
    });

    it("should return correct checkbox label for row", async () => {
      await setupWithTwoZaken();
      expect(component["checkboxLabel"](mockZaak1)).toBe("actie.selecteren");

      component["selection"].select(mockZaak1);
      expect(component["checkboxLabel"](mockZaak1)).toBe("actie.deselecteren");
    });

    it("should return correct checkbox label for header when none selected", async () => {
      await setupWithTwoZaken();
      expect(component["checkboxLabel"]()).toBe("actie.alles.selecteren");
    });

    it("should return correct checkbox label for header when all selected", async () => {
      await setupWithTwoZaken();
      component["selection"].select(mockZaak1, mockZaak2);
      expect(component["checkboxLabel"]()).toBe("actie.alles.deselecteren");
    });

    it("should return true for isSelected when items are selected", async () => {
      await setupWithTwoZaken();
      component["selection"].select(mockZaak1);
      expect(component["isSelected"]()).toBe(true);
    });

    it("should return false for isSelected when no items are selected", async () => {
      await setupWithTwoZaken();
      expect(component["isSelected"]()).toBe(false);
    });

    it("should count selected items correctly", async () => {
      await setupWithTwoZaken();
      component["selection"].select(mockZaak1, mockZaak2);
      expect(component["countSelected"]()).toBe(2);
    });

    it("should count only zaken with behandelaar when checkIfZaakHasHandler is true", async () => {
      await setupWithTwoZaken();
      component["selection"].select(mockZaak1, mockZaak2);
      expect(component["countSelected"](true)).toBe(1);
    });
  });

  describe("getWerklijst", () => {
    it("should return WERKVOORRAAD_ZAKEN", async () => {
      await setup();
      expect(component.getWerklijst()).toBe("WERKVOORRAAD_ZAKEN");
    });
  });

  describe("isAfterDate", () => {
    it("should return true for past dates", async () => {
      await setup();
      const pastDate = new Date("2020-01-01");
      expect(component["isAfterDate"](pastDate)).toBe(true);
    });

    it("should return false for future dates", async () => {
      await setup();
      const futureDate = new Date("2030-01-01");
      expect(component["isAfterDate"](futureDate)).toBe(false);
    });
  });

  describe("defaultColumns", () => {
    it("should return default columns map", async () => {
      await setup();
      const columns = component["defaultColumns"]();
      expect(columns).toBeInstanceOf(Map);
      expect(columns.size).toBeGreaterThan(0);
    });

    it("should include SELECT column when user has zakenTakenVerdelen rights", async () => {
      await setup();
      const columns = component["defaultColumns"]();
      expect(columns.has(ZoekenColumn.SELECT)).toBe(true);
    });
  });
  describe("skipped zaken in a batch verdelen or vrijgeven", () => {
    const geautoriseerdeZaak = fromPartial<GeneratedType<"RestZaakZoekObject">>(
      {
        id: "zaak-geautoriseerd",
        rechten: { canToekennen: true },
        groepId: "groupA",
        behandelaarGebruikersnaam: "user2",
        isZaakspecifiekGeautoriseerd: true,
      },
    );
    const tweedeGeautoriseerdeZaak = fromPartial<
      GeneratedType<"RestZaakZoekObject">
    >({
      id: "zaak-geautoriseerd-2",
      rechten: { canToekennen: true },
      groepId: "groupA",
      behandelaarGebruikersnaam: "user2",
      isZaakspecifiekGeautoriseerd: true,
    });
    const gewoneZaak = fromPartial<GeneratedType<"RestZaakZoekObject">>({
      id: "zaak-gewoon",
      rechten: { canToekennen: true },
      groepId: "groupA",
      behandelaarGebruikersnaam: "user2",
    });

    const groepZonderBehandelaar = { groep: { id: "groupA" } };
    const groepMetBehandelaar = {
      groep: { id: "groupA" },
      medewerker: { username: "user3", naam: "Derde Gebruiker" },
    };

    let openSnackbar: jest.SpyInstance;
    let showProgress: jest.SpyInstance;
    let dialogData: GeneratedType<"RestZaakZoekObject">[] | undefined;

    async function setupWithMockedBatchProcess(
      dialogResult: unknown = groepZonderBehandelaar,
    ) {
      await setup();
      openSnackbar = jest
        .spyOn(TestBed.inject(UtilService), "openSnackbar")
        .mockImplementation(() => undefined);
      jest
        .spyOn(component["batchProcessService"], "subscribe")
        .mockImplementation(() => undefined);
      jest
        .spyOn(component["batchProcessService"], "update")
        .mockImplementation(() => undefined);
      showProgress = jest
        .spyOn(component["batchProcessService"], "showProgress")
        .mockImplementation(() => undefined);
      jest
        .spyOn(component["dialog"], "open")
        .mockImplementation((_component, config) => {
          dialogData = (
            config?.data as { zaken: GeneratedType<"RestZaakZoekObject">[] }
          ).zaken;
          return fromPartial<MatDialogRef<unknown>>({
            beforeClosed: () => of(dialogResult),
          });
        });
    }

    it("hands a zaakspecifiek geautoriseerde zaak over when the dialog returns a behandelaar", async () => {
      await setupWithMockedBatchProcess(groepMetBehandelaar);
      component["selection"].select(geautoriseerdeZaak, gewoneZaak);

      component["openVerdelenScherm"]();

      expect(dialogData).toEqual([geautoriseerdeZaak, gewoneZaak]);
      expect(openSnackbar).not.toHaveBeenCalled();
    });

    it("counts a handed-over zaakspecifiek geautoriseerde zaak in the progress message", async () => {
      await setupWithMockedBatchProcess(groepMetBehandelaar);
      component["selection"].select(geautoriseerdeZaak, gewoneZaak);

      component["openVerdelenScherm"]();

      expect(showProgress).toHaveBeenCalledWith(
        "msg.verdeeld.zaken",
        expect.anything(),
      );
    });

    it("uses the vrijgeven wording when a geautoriseerde zaak is skipped on release", async () => {
      await setupWithMockedBatchProcess();
      component["selection"].select(geautoriseerdeZaak, gewoneZaak);

      component["openVrijgevenScherm"]();

      expect(dialogData).toEqual([gewoneZaak]);
      expect(openSnackbar).toHaveBeenCalledWith(
        "msg.zaken.vrijgeven.overgeslagen.zaakspecifiek-geautoriseerd.enkelvoud",
        { aantal: 1 },
        8,
      );
    });

    it("uses the plural message when more than one geautoriseerde zaak is skipped on release", async () => {
      await setupWithMockedBatchProcess();
      component["selection"].select(
        geautoriseerdeZaak,
        tweedeGeautoriseerdeZaak,
        gewoneZaak,
      );

      component["openVrijgevenScherm"]();

      expect(openSnackbar).toHaveBeenCalledWith(
        "msg.zaken.vrijgeven.overgeslagen.zaakspecifiek-geautoriseerd.meervoud",
        { aantal: 2 },
        8,
      );
    });

    it("shows no reason message when every selected zaak can be processed", async () => {
      await setupWithMockedBatchProcess();
      component["selection"].select(gewoneZaak);

      component["openVerdelenScherm"]();

      expect(dialogData).toEqual([gewoneZaak]);
      expect(openSnackbar).not.toHaveBeenCalled();
    });

    describe("when the batch has finished", () => {
      async function finishBatch() {
        await setupWithMockedBatchProcess();
        const stop = jest
          .spyOn(component["batchProcessService"], "stop")
          .mockImplementation(() => undefined);
        const load = jest
          .spyOn(component["dataSource"], "load")
          .mockImplementation(() => undefined);
        component["selection"].select(gewoneZaak);
        component["openVerdelenScherm"]();

        const [{ finally: onBatchFinished }] = jest.mocked(
          component["batchProcessService"].subscribe,
        ).mock.calls[0];
        const finished = Promise.resolve(onBatchFinished());
        await sleep();

        return { stop, load, finished };
      }

      it("ends the batch without reading the list itself, as the list reads again on the ZOEKINDEX event", async () => {
        const { stop, load, finished } = await finishBatch();
        await finished;

        expect(load).not.toHaveBeenCalled();
        expect(stop).toHaveBeenCalled();
        expect(component["selection"].isEmpty()).toBe(true);
        expect(component["zakenLoading"]()).toBe(false);
      });
    });
  });

  describe("following ZAC's own events in a batch verdelen or vrijgeven", () => {
    const eersteZaak = fromPartial<GeneratedType<"RestZaakZoekObject">>({
      id: "zaak-1",
      groepId: "groupA",
      groepNaam: "Groep A",
      behandelaarGebruikersnaam: "user2",
      behandelaarNaam: "Tweede Gebruiker",
    });
    const tweedeZaak = fromPartial<GeneratedType<"RestZaakZoekObject">>({
      id: "zaak-2",
      groepId: "groupA",
      groepNaam: "Groep A",
      behandelaarGebruikersnaam: "user2",
      behandelaarNaam: "Tweede Gebruiker",
    });
    const toekenning = {
      groep: { id: "groupB", naam: "Groep B" },
      medewerker: { username: "user3", naam: "Derde Gebruiker" },
    };

    let openSnackbar: jest.SpyInstance;
    let screenEventResourceId: string;

    async function startBatch(release = false) {
      await setup();
      const utilService = TestBed.inject(UtilService);
      jest.spyOn(utilService, "openProgressDialog").mockReturnValue(EMPTY);
      jest.spyOn(utilService, "closeProgressDialog").mockReturnValue();
      openSnackbar = jest
        .spyOn(utilService, "openSnackbar")
        .mockImplementation(() => undefined);
      jest
        .spyOn(component["dataSource"], "load")
        .mockImplementation(() => undefined);
      component["dataSource"]["showRows"]([eersteZaak, tweedeZaak]);
      jest
        .spyOn(component["dialog"], "open")
        .mockImplementation((_component, config) => {
          screenEventResourceId = (
            config?.data as { screenEventResourceId: string }
          ).screenEventResourceId;
          return fromPartial<MatDialogRef<unknown>>({
            beforeClosed: () => of(release ? true : toekenning),
          });
        });
      component["selection"].select(eersteZaak, tweedeZaak);
      if (release) {
        component["openVrijgevenScherm"]();
      } else {
        component["openVerdelenScherm"]();
      }
    }

    function emit(
      opcode: GeneratedType<"Opcode">,
      objectType: GeneratedType<"ScreenEventType">,
      resource: string,
      detail: string | null = null,
    ) {
      TestBed.inject(WebsocketService).messages$.next({
        opcode,
        objectType,
        objectId: { resource, detail },
        timestamp: 0,
      });
    }

    async function finishWithFailedCount(
      objectType: GeneratedType<"ScreenEventType">,
      failedCount: string,
    ) {
      emit("UPDATED", objectType, screenEventResourceId, failedCount);
      await sleep();
    }

    it("shows the new groep and behandelaar on the row of a zaak as soon as ZAC reports it", async () => {
      await startBatch();

      emit("UPDATED", "ZAKEN_VERDELEN", "zaak-1");

      const [eersteRij, tweedeRij] = component["dataSource"].data;
      expect(eersteRij).toMatchObject({
        groepId: "groupB",
        behandelaarGebruikersnaam: "user3",
      });
      expect(tweedeRij.behandelaarGebruikersnaam).toBe("user2");
    });

    it("leaves the row of a skipped zaak as it is", async () => {
      await startBatch();

      emit("SKIPPED", "ZAKEN_VERDELEN", "zaak-1");

      expect(component["dataSource"].data[0].behandelaarGebruikersnaam).toBe(
        "user2",
      );
    });

    it("does not update a row from a ZAAK_ROLLEN event of a rol notification", async () => {
      await startBatch();

      emit("UPDATED", "ZAAK_ROLLEN", "zaak-1");

      expect(component["dataSource"].data[0].behandelaarGebruikersnaam).toBe(
        "user2",
      );
    });

    it("does not end the batch when every zaak is reported but the final event has not arrived", async () => {
      await startBatch();

      emit("UPDATED", "ZAKEN_VERDELEN", "zaak-1");
      emit("UPDATED", "ZAKEN_VERDELEN", "zaak-2");
      await sleep();

      expect(component["zakenLoading"]()).toBe(true);
    });

    it("ends the batch without extra wait on the final event", async () => {
      await startBatch();
      emit("UPDATED", "ZAKEN_VERDELEN", "zaak-1");
      emit("UPDATED", "ZAKEN_VERDELEN", "zaak-2");

      await finishWithFailedCount("ZAKEN_VERDELEN", "0");

      expect(component["zakenLoading"]()).toBe(false);
      expect(openSnackbar).not.toHaveBeenCalled();
    });

    it("shows no error message when the final event arrives before the last per-zaak event", async () => {
      await startBatch();
      emit("UPDATED", "ZAKEN_VERDELEN", "zaak-1");

      await finishWithFailedCount("ZAKEN_VERDELEN", "0");

      expect(component["zakenLoading"]()).toBe(false);
      expect(openSnackbar).not.toHaveBeenCalled();
    });

    it("shows the singular message when one zaak could not be distributed", async () => {
      await startBatch();
      emit("UPDATED", "ZAKEN_VERDELEN", "zaak-1");

      await finishWithFailedCount("ZAKEN_VERDELEN", "1");

      expect(openSnackbar).toHaveBeenCalledWith(
        "msg.zaken.verdelen.mislukt.enkelvoud",
        { aantal: 1 },
        8,
      );
    });

    it("shows the plural message with the count when more zaken could not be distributed", async () => {
      await startBatch();

      await finishWithFailedCount("ZAKEN_VERDELEN", "2");

      expect(openSnackbar).toHaveBeenCalledWith(
        "msg.zaken.verdelen.mislukt.meervoud",
        { aantal: 2 },
        8,
      );
    });

    it("shows the vrijgeven messages when zaken could not be released", async () => {
      await startBatch(true);

      await finishWithFailedCount("ZAKEN_VRIJGEVEN", "1");

      expect(openSnackbar).toHaveBeenCalledWith(
        "msg.zaken.vrijgeven.mislukt.enkelvoud",
        { aantal: 1 },
        8,
      );
    });

    it("shows only the timeout message when the final event never arrives", async () => {
      jest.useFakeTimers({ doNotFake: ["queueMicrotask", "nextTick"] });
      try {
        await startBatch();

        jest.advanceTimersByTime(5 * 60 * 1000);

        expect(openSnackbar).toHaveBeenCalledTimes(1);
        expect(openSnackbar).toHaveBeenCalledWith("msg.error.timeout");
      } finally {
        jest.useRealTimers();
      }
    });
  });

  describe("when the search index shows a change to zaken", () => {
    async function answerSearches() {
      await sleep();
      fixture.detectChanges();
      await sleep();
      const requests = httpTestingController.match("/rest/zoeken/list");
      requests.forEach((request) =>
        request.flush({ totaal: 0, resultaten: [], filters: {} }),
      );
      await sleep();
      fixture.detectChanges();
      return requests;
    }

    it("reads the list again", async () => {
      await setup();
      await answerSearches();

      const received = receiveScreenEvent("ZOEKINDEX", "ZAAK");
      const requests = await answerSearches();
      await received;

      expect(requests.map((request) => request.request.body)).toEqual([
        expect.objectContaining({ type: "ZAAK" }),
      ]);
    });
  });

  describe("a text filter when a search fails", () => {
    async function answerSearches(answer: (request: TestRequest) => void) {
      await sleep();
      fixture.detectChanges();
      await sleep();
      httpTestingController.match("/rest/zoeken/list").forEach(answer);
      await sleep();
      fixture.detectChanges();
      await sleep();
      fixture.detectChanges();
    }

    const succeed = (request: TestRequest) =>
      request.flush({ totaal: 0, resultaten: [], filters: {} });

    const fail = (request: TestRequest) =>
      request.flush(
        { message: "fakeMessage", exception: "fakeException" },
        { status: 400, statusText: "Bad Request" },
      );

    it("puts back the text of the last successful search, so that the text matches the rows shown", async () => {
      sessionStorage.clear();
      await setup();
      const user = userEvent.setup();
      await answerSearches(succeed);
      const [textFilter] = screen.getAllByPlaceholderText("...");

      await user.type(textFilter, "fakeFoundText");
      await user.tab();
      await answerSearches(succeed);

      await user.clear(textFilter);
      await user.type(textFilter, "fakeFailingText");
      await user.tab();
      await answerSearches(fail);

      expect(textFilter).toHaveValue("fakeFoundText");
    });
  });
});

describe(`${ZakenWerkvoorraadComponent.name} column filters`, () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  it.each<WerklijstColumnFilter>([
    { column: "zaak.identificatie", kind: "tekst", veld: "ZAAK_IDENTIFICATIE" },
    { column: "status", kind: "facet", veld: "ZAAK_STATUS" },
    { column: "zaaktype", kind: "facet", veld: "ZAAKTYPE" },
    { column: "omschrijving", kind: "tekst", veld: "ZAAK_OMSCHRIJVING" },
    { column: "groep", kind: "facet", veld: "GROEP" },
    {
      column: "vertrouwelijkheidaanduiding",
      kind: "facet",
      veld: "ZAAK_VERTROUWELIJKHEIDAANDUIDING",
    },
    {
      column: "communicatiekanaal",
      kind: "facet",
      veld: "ZAAK_COMMUNICATIEKANAAL",
    },
    {
      column: "registratiedatum",
      kind: "datum",
      veld: "ZAAK_REGISTRATIEDATUM",
    },
    { column: "startdatum", kind: "datum", veld: "ZAAK_STARTDATUM" },
    { column: "einddatum-gepland", kind: "datum", veld: "ZAAK_STREEFDATUM" },
    { column: "behandelaar", kind: "facet", veld: "BEHANDELAAR" },
    {
      column: "uiterlijke-einddatum-afdoening",
      kind: "datum",
      veld: "ZAAK_FATALE_DATUM",
    },
    { column: "toelichting", kind: "tekst", veld: "ZAAK_TOELICHTING" },
    { column: "indicaties", kind: "facet", veld: "ZAAK_INDICATIES" },
  ])("searches on what was put in the $column filter", async (filter) => {
    expect(
      await searchThroughColumnFilter(ZakenWerkvoorraadComponent, filter),
    ).toMatchObject(expectedSearchFor(filter));
  });
});
