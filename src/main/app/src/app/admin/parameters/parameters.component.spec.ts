/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { NgComponentOutlet } from "@angular/common";
import {
  HttpTestingController,
  TestRequest,
} from "@angular/common/http/testing";
import { Component, input } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { focusManager } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import {
  createQueryOptions,
  fromPartial,
  receiveScreenEvent,
} from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { ConfiguratieService } from "../../configuratie/configuratie.service";
import { UtilService } from "../../core/service/util.service";
import { SessionStorageUtil } from "../../shared/storage/session-storage.util";
import { ToggleSwitchOptions } from "../../shared/table-zoek-filters/toggle-filter/toggle-switch-options";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakafhandelParametersService } from "../zaakafhandel-parameters.service";
import { ParametersComponent } from "./parameters.component";
import {
  ZaakafhandelParametersListParameters,
  toZaaktypeConfigurationListQuery,
} from "./zaakafhandel-parameters-list-parameters";

const fakeZaaktypeConfigurationOverzicht = (
  omschrijving = "Fake zaaktype",
): GeneratedType<"RestZaaktypeConfigurationOverzicht"> =>
  fromPartial<GeneratedType<"RestZaaktypeConfigurationOverzicht">>({
    zaaktype: {
      uuid: `uuid-${omschrijving.replaceAll(" ", "-")}`,
      identificatie: `identificatie-${omschrijving}`,
      omschrijving,
      isNuGeldig: true,
    },
    processDefinition: { key: "fakeKey", naam: "Fake procesmodel" },
    isValide: true,
  });

const fakePage = (
  page: Partial<GeneratedType<"RestZaaktypeConfigurationOverzichtResultaat">>,
) =>
  fromPartial<GeneratedType<"RestZaaktypeConfigurationOverzichtResultaat">>({
    resultaten: [],
    totaal: page.resultaten?.length ?? 0,
    filterZaaktypes: [],
    filterProcessDefinitions: [],
    ...page,
  });

const providers = [
  provideTranslateService(),
  { provide: UtilService, useValue: fromPartial<UtilService>({}) },
  {
    provide: ConfiguratieService,
    useValue: fromPartial<ConfiguratieService>({
      readBpmnModelerEnabled: () => ({
        ...createQueryOptions(false),
        queryKey: ["bpmnModelerEnabled"],
      }),
    }),
  },
];

@Component({
  imports: [NgComponentOutlet],
  template: `<ng-container *ngComponentOutlet="visited() ? list : null" />`,
})
class VisitedListHostComponent {
  readonly visited = input(true);
  protected readonly list = ParametersComponent;
}

const cachedPageKey = (service: ZaakafhandelParametersService, page: number) =>
  service.listZaakafhandelParameters(
    toZaaktypeConfigurationListQuery({
      ...new ZaakafhandelParametersListParameters("geldig", "DESC"),
      page,
    }),
  ).queryKey;

const isPageRequest = ({ url }: { url: string }) =>
  url.split("?")[0] === "/rest/zaakafhandelparameters";

const renderParameters = (configureTestBed?: (testBed: TestBed) => void) =>
  render(ParametersComponent, { providers, configureTestBed });

const expectRow = async (name: RegExp) =>
  expect(await screen.findByRole("row", { name })).toBeInTheDocument();

describe(ParametersComponent.name, () => {
  async function expectPageRequest() {
    const request = await waitFor(() =>
      TestBed.inject(HttpTestingController).expectOne(isPageRequest),
    );
    expect(request.request.method).toBe("GET");
    return request;
  }

  function requestedQuery(request: TestRequest) {
    return Object.fromEntries(
      new URL(request.request.urlWithParams, "https://example.com")
        .searchParams,
    );
  }

  async function renderFirstPage(page: Parameters<typeof fakePage>[0] = {}) {
    await renderParameters();
    (await expectPageRequest()).flush(
      fakePage({
        resultaten: [fakeZaaktypeConfigurationOverzicht()],
        totaal: 30,
        ...page,
      }),
    );
    await expectRow(/Fake procesmodel/);
    return { user: userEvent.setup() };
  }

  function restoreStoredFilters(
    changes: Partial<ZaakafhandelParametersListParameters>,
  ) {
    jest.spyOn(SessionStorageUtil, "getItem").mockReturnValue({
      ...new ZaakafhandelParametersListParameters("geldig", "DESC"),
      ...changes,
    });
  }

  beforeEach(() => sessionStorage.clear());

  afterEach(() => {
    jest.restoreAllMocks();
    focusManager.setFocused(undefined);
  });

  it("shows the loading message while the first page is being read", async () => {
    await renderParameters();

    expect(screen.getByText("msg.loading")).toBeVisible();
  });

  it("shows the no-data message when no zaaktype matches the filters", async () => {
    await renderParameters();

    (await expectPageRequest()).flush(fakePage({}));

    expect(await screen.findByText("msg.geen.gegevens.gevonden")).toBeVisible();
    expect(screen.queryByText("msg.loading")).not.toBeInTheDocument();
  });

  it("reads the first page of 25 valid zaaktypes that are valid today, sorted on geldig descending", async () => {
    await renderParameters();

    const request = await expectPageRequest();

    expect(requestedQuery(request)).toEqual(
      expect.objectContaining({
        page: "0",
        rows: "25",
        sortField: "GELDIG",
        sortOrder: "DESC",
        isValide: "true",
        isNuGeldig: "true",
      }),
    );
  });

  it("links each row of the page to the edit page of the configuration of its zaaktype", async () => {
    await renderFirstPage();

    const row = screen.getByRole("row", { name: /Fake zaaktype/ });
    expect(row).toHaveTextContent("Fake procesmodel");
    expect(
      within(row).getByRole("link", { name: "actie.bewerken" }),
    ).toHaveAttribute("href", "/admin/parameters/uuid-Fake-zaaktype");
  });

  it("shows the cached configurations when the beheerder returns to the list, because ZAAKTYPE_CONFIGURATIES keeps them current", async () => {
    const { rerender } = await render(VisitedListHostComponent, { providers });
    (await expectPageRequest()).flush(
      fakePage({
        resultaten: [fakeZaaktypeConfigurationOverzicht("Nieuwe versie")],
      }),
    );
    await expectRow(/Nieuwe versie/);
    await rerender({ inputs: { visited: false } });
    expect(screen.queryByRole("table")).not.toBeInTheDocument();

    await rerender({ inputs: { visited: true } });

    await expectRow(/Nieuwe versie.*Fake procesmodel/);
    await sleep();
    TestBed.inject(HttpTestingController).expectNone(isPageRequest);
  });

  it("reads the configurations again when ZAC signals ZAAKTYPE_CONFIGURATIES, keeping the shown rows meanwhile, so that a configuration that ZAC created meanwhile shows its procesmodel", async () => {
    const zaaktypeConfigurationWithoutProcessDefinition = {
      ...fakeZaaktypeConfigurationOverzicht("Nieuwe versie"),
      processDefinition: undefined,
    };
    await renderParameters();
    (await expectPageRequest()).flush(
      fakePage({ resultaten: [zaaktypeConfigurationWithoutProcessDefinition] }),
    );
    await expectRow(/Nieuwe versie/);

    void receiveScreenEvent("ZAAKTYPE_CONFIGURATIES", "zaaktype-configuraties");
    const refreshRequest = await expectPageRequest();

    expect(
      screen.getByRole("row", { name: /Nieuwe versie/ }),
    ).not.toHaveTextContent("Fake procesmodel");

    refreshRequest.flush(
      fakePage({
        resultaten: [fakeZaaktypeConfigurationOverzicht("Nieuwe versie")],
      }),
    );

    await expectRow(/Nieuwe versie.*Fake procesmodel/);
  });

  it("does not read the configurations again when the beheerder comes back to the browser tab", async () => {
    await renderFirstPage();

    focusManager.setFocused(false);
    focusManager.setFocused(true);
    await sleep();

    TestBed.inject(HttpTestingController).expectNone(isPageRequest);
  });

  it("reads the next page when the beheerder goes to the next page", async () => {
    const { user } = await renderFirstPage();

    await user.click(screen.getByRole("button", { name: "Next page" }));

    expect(requestedQuery(await expectPageRequest())).toEqual(
      expect.objectContaining({ page: "1", rows: "25" }),
    );
  });

  it("keeps showing the rows of the current page while the next page is being read", async () => {
    const { user } = await renderFirstPage();

    await user.click(screen.getByRole("button", { name: "Next page" }));
    const nextPageRequest = await expectPageRequest();

    await expectRow(/Fake zaaktype/);

    nextPageRequest.flush(
      fakePage({
        resultaten: [fakeZaaktypeConfigurationOverzicht("Volgend zaaktype")],
        totaal: 30,
      }),
    );

    await expectRow(/Volgend zaaktype/);
  });

  it("shows the cached rows of a page while it reads that page again because the cache is stale", async () => {
    const sixMinutesAgo = Date.now() - 6 * 60 * 1000;
    await renderParameters();
    testQueryClient.setQueryData(
      cachedPageKey(TestBed.inject(ZaakafhandelParametersService), 1),
      fakePage({
        resultaten: [fakeZaaktypeConfigurationOverzicht("Bewaard zaaktype")],
        totaal: 30,
      }),
      { updatedAt: sixMinutesAgo },
    );
    (await expectPageRequest()).flush(
      fakePage({
        resultaten: [fakeZaaktypeConfigurationOverzicht()],
        totaal: 30,
      }),
    );
    await expectRow(/Fake zaaktype/);
    const user = userEvent.setup();

    await user.click(screen.getByRole("button", { name: "Next page" }));
    const refreshRequest = await expectPageRequest();

    await expectRow(/Bewaard zaaktype/);

    refreshRequest.flush(
      fakePage({
        resultaten: [fakeZaaktypeConfigurationOverzicht("Nieuw zaaktype")],
        totaal: 30,
      }),
    );

    await expectRow(/Nieuw zaaktype/);
  });

  it("reads the first page again, sorted on omschrijving, when the beheerder sorts on omschrijving", async () => {
    restoreStoredFilters({ page: 1 });
    const { user } = await renderFirstPage();

    await user.click(screen.getByText("zaaktype-omschrijving"));

    expect(requestedQuery(await expectPageRequest())).toEqual(
      expect.objectContaining({
        page: "0",
        sortField: "OMSCHRIJVING",
        sortOrder: "ASC",
      }),
    );
  });

  it("reads the last page that has rows, and remembers it, when the stored page lies past the last page", async () => {
    restoreStoredFilters({ page: 1 });
    const setItem = jest.spyOn(SessionStorageUtil, "setItem");
    await renderParameters();

    (await expectPageRequest()).flush(fakePage({ resultaten: [], totaal: 25 }));

    expect(requestedQuery(await expectPageRequest())).toEqual(
      expect.objectContaining({ page: "0" }),
    );
    expect(setItem).toHaveBeenCalledWith(
      "ZAAKAFHANDELPARAMETERS_LIJSTPARAMETERS",
      expect.objectContaining({ page: 0 }),
    );
  });

  it.each([
    { geldigheid: "beginGeldigheid", position: 0 },
    { geldigheid: "eindeGeldigheid", position: 1 },
  ] as const)(
    "reads the first page of the zaaktypes whose $geldigheid lies in the typed range",
    async ({ geldigheid, position }) => {
      restoreStoredFilters({ page: 1 });
      const { user } = await renderFirstPage();

      await user.type(
        screen.getAllByPlaceholderText("zoeken.filter.van")[position],
        "01-01-2025",
      );
      await user.tab();

      const query = requestedQuery(await expectPageRequest());
      expect(query).toEqual(
        expect.objectContaining({
          page: "0",
          [`${geldigheid}From`]: "2025-01-01",
        }),
      );
      expect(query).not.toHaveProperty(`${geldigheid}Through`);
    },
  );

  it("offers the zaaktypes of the response to filter on, and reads and remembers the first page of the chosen zaaktype", async () => {
    restoreStoredFilters({ page: 1 });
    const setItem = jest.spyOn(SessionStorageUtil, "setItem");
    const { user } = await renderFirstPage({
      filterZaaktypes: [
        { identificatie: "fakeIdentificatie", omschrijving: "Fake zaaktype" },
      ],
    });

    await user.click(screen.getAllByRole("combobox")[0]);
    await user.click(
      await screen.findByRole("option", { name: "Fake zaaktype" }),
    );

    expect(requestedQuery(await expectPageRequest())).toEqual(
      expect.objectContaining({
        page: "0",
        zaaktypeIdentificatie: "fakeIdentificatie",
      }),
    );
    expect(setItem).toHaveBeenCalledWith(
      "ZAAKAFHANDELPARAMETERS_LIJSTPARAMETERS",
      expect.objectContaining({
        page: 0,
        zaaktype: {
          identificatie: "fakeIdentificatie",
          omschrijving: "Fake zaaktype",
        },
      }),
    );
  });

  it("offers the procesmodellen of the response to filter on, and reads the first page of the chosen procesmodel", async () => {
    restoreStoredFilters({ page: 1 });
    const { user } = await renderFirstPage({
      filterProcessDefinitions: [{ key: "fakeKey", naam: "Fake procesmodel" }],
    });

    await user.click(screen.getAllByRole("combobox")[1]);
    await user.click(
      await screen.findByRole("option", { name: "Fake procesmodel" }),
    );

    expect(requestedQuery(await expectPageRequest())).toEqual(
      expect.objectContaining({ page: "0", processDefinitionKey: "fakeKey" }),
    );
  });

  it("shows the stored zaaktype and procesmodel as chosen, and reads the page with them", async () => {
    restoreStoredFilters({
      zaaktype: {
        identificatie: "fakeIdentificatie",
        omschrijving: "Fake zaaktype",
      },
      processDefinition: { key: "fakeKey", naam: "Fake procesmodel" },
    });
    await renderParameters();

    const request = await expectPageRequest();
    expect(requestedQuery(request)).toEqual(
      expect.objectContaining({
        zaaktypeIdentificatie: "fakeIdentificatie",
        processDefinitionKey: "fakeKey",
      }),
    );
    request.flush(
      fakePage({
        filterZaaktypes: [
          { identificatie: "fakeIdentificatie", omschrijving: "Fake zaaktype" },
        ],
        filterProcessDefinitions: [
          { key: "fakeKey", naam: "Fake procesmodel" },
        ],
      }),
    );

    const [zaaktypeFilter, procesmodelFilter] = screen.getAllByRole("combobox");
    await waitFor(() =>
      expect(zaaktypeFilter).toHaveTextContent("Fake zaaktype"),
    );
    expect(procesmodelFilter).toHaveTextContent("Fake procesmodel");
  });

  it("reads the first page sorted on geldig descending, not on the sort that the page stored before it read pages", async () => {
    sessionStorage.setItem(
      "parameterFilters",
      JSON.stringify({
        ...new ZaakafhandelParametersListParameters("valide", "ASC"),
      }),
    );
    await renderParameters();

    expect(requestedQuery(await expectPageRequest())).toEqual(
      expect.objectContaining({ sortField: "GELDIG", sortOrder: "DESC" }),
    );
  });
});

describe(`${ParametersComponent.name} on a second visit`, () => {
  it("shows the cached rows of the page it showed before", async () => {
    sessionStorage.clear();

    await renderParameters((testBed) =>
      testQueryClient.setQueryData(
        cachedPageKey(testBed.inject(ZaakafhandelParametersService), 0),
        fakePage({ resultaten: [fakeZaaktypeConfigurationOverzicht()] }),
      ),
    );

    await expectRow(/Fake zaaktype/);
  });
});

describe(toZaaktypeConfigurationListQuery.name, () => {
  it.each([
    [ToggleSwitchOptions.CHECKED, true],
    [ToggleSwitchOptions.UNCHECKED, false],
    [ToggleSwitchOptions.INDETERMINATE, null],
  ])(
    "filters on valide and geldig %s as %s",
    (toggleSwitchOption, expected) => {
      const query = toZaaktypeConfigurationListQuery({
        ...new ZaakafhandelParametersListParameters("geldig", "DESC"),
        valide: toggleSwitchOption,
        geldig: toggleSwitchOption,
      });

      expect(query.isValide).toBe(expected);
      expect(query.isNuGeldig).toBe(expected);
    },
  );

  it.each([
    ["valide", "VALIDE"],
    ["omschrijving", "OMSCHRIJVING"],
    ["model", "PROCESS_DEFINITION"],
    ["geldig", "GELDIG"],
    ["beginGeldigheid", "BEGIN_GELDIGHEID"],
    ["eindeGeldigheid", "EINDE_GELDIGHEID"],
  ])("sorts the column %s on the field %s", (column, sortField) => {
    expect(
      toZaaktypeConfigurationListQuery(
        new ZaakafhandelParametersListParameters(column, "ASC"),
      ).sortField,
    ).toBe(sortField);
  });

  it("sends the dates of a range as the date filter gives them", () => {
    const query = toZaaktypeConfigurationListQuery({
      ...new ZaakafhandelParametersListParameters("geldig", "DESC"),
      beginGeldigheid: { from: "2025-01-01", through: "2025-01-31" },
    });

    expect(query.beginGeldigheidFrom).toBe("2025-01-01");
    expect(query.beginGeldigheidThrough).toBe("2025-01-31");
  });

  it("sends no date filter for a range stored before the date range used from and through", () => {
    const query = toZaaktypeConfigurationListQuery(
      JSON.parse(
        JSON.stringify({
          ...new ZaakafhandelParametersListParameters("geldig", "DESC"),
          beginGeldigheid: { van: "2024-12-31T23:00:00.000Z", tot: null },
        }),
      ),
    );

    expect(query.beginGeldigheidFrom).toBeNull();
    expect(query.beginGeldigheidThrough).toBeNull();
  });

  it("keeps the order of the catalogus when the sort is cleared", () => {
    expect(
      toZaaktypeConfigurationListQuery(
        new ZaakafhandelParametersListParameters("omschrijving", null),
      ).sortField,
    ).toBeNull();
  });
});
