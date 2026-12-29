/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  HttpTestingController,
  TestRequest,
} from "@angular/common/http/testing";
import { computed } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MatDialog } from "@angular/material/dialog";
import { MatPaginator } from "@angular/material/paginator";
import { MatSort } from "@angular/material/sort";
import { provideTranslateService } from "@ngx-translate/core";
import {
  fromPartial,
  provideReloadPageStub,
  provideZoekenServiceWithoutRetries,
} from "src/test-helpers";
import { sleep } from "../../../../../setupJest";
import { FoutDetailedDialogComponent } from "../../../fout-afhandeling/dialog/fout-detailed-dialog.component";
import { RELOAD_PAGE } from "../../../fout-afhandeling/fout-afhandeling.service";
import { ZoekParameters } from "../../../zoeken/model/zoek-parameters";
import { ZoekenService } from "../../../zoeken/zoeken.service";
import {
  SessionStorageUtil,
  WerklijstZoekParameter,
} from "../../storage/session-storage.util";
import { GeneratedType } from "../../utils/generated-types";
import { ZoekenDataSource } from "./zoeken-data-source";

const ZOEKEN_URL = "/rest/zoeken/list";
const SESSION_KEY =
  "WERKVOORRAAD_ZAKEN_LIJSTPARAMETERS" satisfies WerklijstZoekParameter;

class TestDataSource extends ZoekenDataSource<
  GeneratedType<"RestZaakZoekObject">
> {
  constructor(zoekenService: ZoekenService) {
    super("WERKVOORRAAD_ZAKEN", zoekenService);
  }

  protected initZoekparameters(zoekParameters: ZoekParameters) {
    return { ...zoekParameters, type: "ZAAK" } satisfies ZoekParameters;
  }
}

describe(ZoekenDataSource.name, () => {
  const dialog = { open: jest.fn(), closeAll: jest.fn() };
  let dataSource: TestDataSource;
  let httpTestingController: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideZoekenServiceWithoutRetries(),
        { provide: MatDialog, useValue: dialog },
        provideReloadPageStub(),
      ],
    });
    httpTestingController = TestBed.inject(HttpTestingController);
  });

  function createDataSource() {
    dataSource = TestBed.runInInjectionContext(
      () => new TestDataSource(TestBed.inject(ZoekenService)),
    );
  }

  async function settle() {
    TestBed.tick();
    await sleep();
    TestBed.tick();
    await sleep();
    TestBed.tick();
  }

  async function nextSearch() {
    await settle();
    return httpTestingController.expectOne(ZOEKEN_URL);
  }

  function searchedFor(request: TestRequest) {
    return request.request.body as ZoekParameters;
  }

  async function respondWith(
    request: TestRequest,
    resultaten: GeneratedType<"RestZaakZoekObject">[] = [],
    totaal = 75,
  ) {
    request.flush({ totaal, resultaten, filters: {} });
    await settle();
  }

  async function fail(request: TestRequest) {
    request.flush(
      { message: "fakeMessage", exception: "fakeException" },
      { status: 400, statusText: "Bad Request" },
    );
    await settle();
  }

  function storedZoekParameters() {
    return SessionStorageUtil.getItem(SESSION_KEY) as ZoekParameters | null;
  }

  const showTable = (
    paginator: MatPaginator,
    active = "",
  ): Promise<TestRequest> => {
    createDataSource();
    dataSource.setViewChilds(
      paginator,
      fromPartial<MatSort>({
        active,
        direction: active ? "asc" : "",
      }),
    );
    return nextSearch();
  };

  describe("given a table without an active sort", () => {
    it("leaves the sort field out of the search, so the backend does not reject an empty sort field", async () => {
      const request = await showTable(
        fromPartial<MatPaginator>({ pageIndex: 0, pageSize: 25 }),
      );

      expect(searchedFor(request).sorteerVeld).toBeUndefined();
      await respondWith(request);
    });
  });

  describe("given a table with an active sort", () => {
    it("searches on that sort field", async () => {
      const request = await showTable(
        fromPartial<MatPaginator>({ pageIndex: 0, pageSize: 25 }),
        "ZAAK_IDENTIFICATIE",
      );

      expect(searchedFor(request).sorteerVeld).toBe(
        "ZAAK_IDENTIFICATIE" satisfies GeneratedType<"SorteerVeld">,
      );
      await respondWith(request);
    });
  });

  describe("given a sorted table on a later page with filters and a larger page size", () => {
    let paginator: MatPaginator;

    beforeEach(async () => {
      SessionStorageUtil.setItem(SESSION_KEY, {
        filters: { ZAAK_STATUS: { values: ["Open"], inverse: false } },
      });
      paginator = fromPartial<MatPaginator>({ pageIndex: 2, pageSize: 50 });
      await respondWith(await showTable(paginator, "ZAAK_IDENTIFICATIE"));
    });

    describe("when the active search is cleared", () => {
      let request: TestRequest;

      beforeEach(async () => {
        dataSource.zoekopdrachtChanged(null);
        request = await nextSearch();
      });

      afterEach(() => respondWith(request));

      it("keeps the page size of the employee", () => {
        expect(paginator.pageSize).toBe(50);
        expect(searchedFor(request).rows).toBe(50);
      });

      it("removes the filters", () => {
        expect(searchedFor(request).filters).toEqual({});
      });

      it("puts the sort back on the default", () => {
        expect(searchedFor(request).sorteerVeld).toBeUndefined();
        expect(searchedFor(request).sorteerRichting).toBeNull();
      });

      it("goes back to the first page", () => {
        expect(searchedFor(request).page).toBe(0);
      });
    });
  });

  it("starts from the search parameters of the previous visit", async () => {
    SessionStorageUtil.setItem(SESSION_KEY, {
      filters: { ZAAK_STATUS: { values: ["Open"], inverse: false } },
    });

    const request = await showTable(
      fromPartial<MatPaginator>({ pageIndex: 0, pageSize: 25 }),
    );

    expect(searchedFor(request).filters).toEqual({
      ZAAK_STATUS: { values: ["Open"], inverse: false },
    });
    await respondWith(request);
  });

  it("shows the rows of a search once it succeeds", async () => {
    const zaak = fromPartial<GeneratedType<"RestZaakZoekObject">>({
      identificatie: "ZAAK-001",
    });

    await respondWith(
      await showTable(
        fromPartial<MatPaginator>({ pageIndex: 0, pageSize: 25 }),
      ),
      [zaak],
      1,
    );

    expect(dataSource.data).toEqual([zaak]);
    expect(dataSource.totalItems).toBe(1);
  });

  it("lets an OnPush view follow the total, rows and filters of each search, also one without results", async () => {
    const zaak = fromPartial<GeneratedType<"RestZaakZoekObject">>({
      identificatie: "ZAAK-001",
    });
    const paginator = fromPartial<MatPaginator>({ pageIndex: 0, pageSize: 25 });
    const firstSearch = await showTable(paginator);
    const shown = computed(() => ({
      totalItems: dataSource.totalItems,
      rows: dataSource.data.length,
      filters: Object.keys(dataSource.beschikbareFilters).length,
    }));
    expect(shown()).toEqual({ totalItems: 0, rows: 0, filters: 0 });

    firstSearch.flush({
      totaal: 1,
      resultaten: [zaak],
      filters: { ZAAKTYPE: [] },
    });
    await settle();
    expect(shown()).toEqual({ totalItems: 1, rows: 1, filters: 1 });

    dataSource.zoekParameters.filters = {
      ZAAK_STATUS: { values: ["Open"], inverse: false },
    };
    dataSource.filtersChanged();
    (await nextSearch()).flush({ totaal: 0, resultaten: [], filters: {} });
    await settle();
    expect(shown()).toEqual({ totalItems: 0, rows: 0, filters: 0 });
  });

  it("keeps the cached rows when the search parameters did not change, because the ZOEKINDEX event reads them again", async () => {
    await respondWith(
      await showTable(
        fromPartial<MatPaginator>({ pageIndex: 0, pageSize: 25 }),
      ),
    );

    dataSource.load();
    await settle();

    httpTestingController.expectNone(ZOEKEN_URL);
  });

  describe("given a search for another page that fails", () => {
    const zaak = fromPartial<GeneratedType<"RestZaakZoekObject">>({
      identificatie: "ZAAK-001",
    });
    let paginator: MatPaginator;

    beforeEach(async () => {
      paginator = fromPartial<MatPaginator>({ pageIndex: 1, pageSize: 25 });
      await respondWith(await showTable(paginator), [zaak]);

      paginator.pageIndex = 0;
      dataSource.zoekParameters.filters = {
        ZAAK_STATUS: { values: ["Open"], inverse: false },
      };
      dataSource.load();
      await fail(await nextSearch());
    });

    it("keeps the rows it is showing", () => {
      expect(dataSource.data).toEqual([zaak]);
    });

    it("puts the paginator back on the page of those rows", () => {
      expect(paginator.pageIndex).toBe(1);
    });

    it("remembers the page of those rows for the next visit", () => {
      expect(storedZoekParameters()?.page).toBe(1);
    });

    it("puts the filters back on those of the rows", () => {
      expect(dataSource.zoekParameters.filters).toEqual({});
    });

    it("remembers the filters of those rows for the next visit", () => {
      expect(storedZoekParameters()?.filters).toEqual({});
    });

    it("opens one dialog that says the previous rows and filters are shown again", () => {
      expect(dialog.open).toHaveBeenCalledTimes(1);
      expect(dialog.open).toHaveBeenCalledWith(FoutDetailedDialogComponent, {
        data: expect.objectContaining({
          waarschuwing: "msg.zoeken.mislukt.vorige.zoekopdracht",
          details: "fakeException",
        }),
      });
    });

    it("searches for that page again when it is asked for once more", async () => {
      paginator.pageIndex = 0;
      dataSource.load();
      const request = await nextSearch();

      expect(searchedFor(request).page).toBe(0);
      await respondWith(request);
    });
  });

  describe("given overlapping searches for different pages", () => {
    it("restores the paginator to the page of the rows when the later search fails", async () => {
      const firstPageZaak = fromPartial<GeneratedType<"RestZaakZoekObject">>({
        identificatie: "ZAAK-001",
      });
      const paginator = fromPartial<MatPaginator>({
        pageIndex: 1,
        pageSize: 25,
      });
      await respondWith(await showTable(paginator), [firstPageZaak]);

      paginator.pageIndex = 2;
      dataSource.load();
      const secondPageSearch = await nextSearch();
      paginator.pageIndex = 3;
      dataSource.load();
      const thirdPageSearch = await nextSearch();

      await respondWith(secondPageSearch, [
        fromPartial<GeneratedType<"RestZaakZoekObject">>({
          identificatie: "ZAAK-051",
        }),
      ]);
      await fail(thirdPageSearch);

      expect(dataSource.data).toEqual([firstPageZaak]);
      expect(paginator.pageIndex).toBe(1);
      expect(storedZoekParameters()?.page).toBe(1);
    });
  });

  it("reloads the page when a search fails because the session has expired, so that ZAC logs the user in again", async () => {
    const paginator = fromPartial<MatPaginator>({ pageIndex: 0, pageSize: 25 });
    await respondWith(await showTable(paginator));

    paginator.pageIndex = 1;
    dataSource.load();
    (await nextSearch()).error(new ProgressEvent("error"), { status: 0 });
    await settle();

    expect(TestBed.inject(RELOAD_PAGE)).toHaveBeenCalled();
    expect(dialog.open).not.toHaveBeenCalled();
  });
});
