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
import { MatDialog } from "@angular/material/dialog";
import { ActivatedRoute, Router, provideRouter } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { UtilService } from "src/app/core/service/util.service";
import { GeneratedType } from "src/app/shared/utils/generated-types";
import { fromPartial, required } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { provideZacDateAdapter } from "../../date-time";
import { InboxProductaanvragenListComponent } from "./inbox-productaanvragen-list.component";

const SEARCH_PARAMETERS_KEY = "INBOX_PRODUCTAANVRAGEN_ZOEKPARAMETERS";

const UNFILTERED_REQUEST_BODY = {
  sort: "id",
  order: "desc",
  filtersType: "InboxProductaanvraagListParameters",
  page: 0,
  maxResults: 10,
};

const inboxProductaanvraag = fromPartial<
  GeneratedType<"RestInboxProductaanvraag">
>({
  id: 42,
  type: "type-A",
  ontvangstdatum: "2026-01-01",
  initiatorID: "fakeInitiatorId1",
  aantalBijlagen: 2,
  aanvraagdocumentUUID: "fakeDocumentUuid",
});

describe(InboxProductaanvragenListComponent.name, () => {
  let fixture: ComponentFixture<InboxProductaanvragenListComponent>;
  let httpTestingController: HttpTestingController;

  const user = userEvent.setup({ delay: null });

  jest.setTimeout(20_000);

  async function setup(
    werklijstRechten: GeneratedType<"RestWerklijstRechten"> = fromPartial({
      canInboxProductaanvragenVerwijderen: true,
    }),
  ) {
    const { fixture: renderedFixture } = await render(
      InboxProductaanvragenListComponent,
      {
        providers: [
          provideTranslateService(),
          provideRouter([]),
          {
            provide: ActivatedRoute,
            useValue: fromPartial<ActivatedRoute>({
              snapshot: { data: { werklijst: "INBOX_PRODUCTAANVRAGEN" } },
              data: of({
                tabelGegevens: {
                  aantalPerPagina: 10,
                  pageSizeOptions: [10, 25, 50],
                  werklijstRechten,
                },
              }),
            }),
          },
          provideHttpClient(withXhr(), withInterceptorsFromDi()),
          provideHttpClientTesting(),
          provideZacDateAdapter(),
          provideQueryClient(testQueryClient),
        ],
      },
    );

    fixture = renderedFixture;
    httpTestingController = TestBed.inject(HttpTestingController);
    jest
      .spyOn(TestBed.inject(UtilService), "openSnackbar")
      .mockImplementation(() => undefined);
  }

  function listRequests() {
    return httpTestingController.match("/rest/inbox-productaanvragen");
  }

  async function waitUntilLoaded() {
    await settle();
    await waitFor(() =>
      expect(screen.queryByText("msg.loading")).not.toBeInTheDocument(),
    );
  }

  async function showProductaanvragen(
    productaanvragen: GeneratedType<"RestInboxProductaanvraag">[],
    totaal = productaanvragen.length,
    filterType = ["type-A", "type-B"],
  ) {
    await settle();
    listRequests().forEach((request) =>
      request.flush({
        totaal,
        resultaten: productaanvragen,
        filterType,
      }),
    );
    await waitUntilLoaded();
  }

  async function settle() {
    await sleep();
    await sleep();
  }

  async function lastListRequestBody() {
    await settle();
    const requests = await waitFor(() => {
      const pendingRequests = listRequests();
      expect(pendingRequests).not.toHaveLength(0);
      return pendingRequests;
    });
    const body = requests[requests.length - 1].request.body;
    requests.forEach((request) =>
      request.flush({ totaal: 0, resultaten: [], filterType: [] }),
    );
    await waitUntilLoaded();
    return body as GeneratedType<"RestInboxProductaanvraagListParameters">;
  }

  function rememberedParameters() {
    return JSON.parse(
      required(sessionStorage.getItem(SEARCH_PARAMETERS_KEY), "stored search"),
    ) as GeneratedType<"RestInboxProductaanvraagListParameters">;
  }

  function productaanvraagRow() {
    return screen.getByRole("row", { name: /fakeInitiatorId1/ });
  }

  beforeEach(() => {
    sessionStorage.clear();
  });

  afterEach(() => {
    httpTestingController
      .match(() => true)
      .forEach((request) => request.flush([]));
  });

  it("shows a row for every productaanvraag in the list response", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    const row = productaanvraagRow();
    expect(within(row).getByText("type-A")).toBeVisible();
    expect(within(row).getByText("2")).toBeVisible();
  });

  it("reports that nothing was found when the list is empty", async () => {
    await setup();
    await showProductaanvragen([]);

    expect(screen.getByText("msg.geen.gegevens.gevonden")).toBeVisible();
  });

  it("asks for the first page sorted by id and remembers that", async () => {
    await setup();

    expect(await lastListRequestBody()).toEqual(UNFILTERED_REQUEST_BODY);
    expect(rememberedParameters()).toEqual(UNFILTERED_REQUEST_BODY);
  });

  it("reuses the filters remembered from a previous visit", async () => {
    sessionStorage.setItem(
      SEARCH_PARAMETERS_KEY,
      JSON.stringify({ sort: "id", order: "desc", type: "type-B" }),
    );

    await setup();

    expect(await lastListRequestBody()).toMatchObject({ type: "type-B" });
  });

  it("restores the default sort when a saved search omits sort and order", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    fixture.componentInstance["zoekopdrachtChanged"](
      fromPartial<GeneratedType<"RestZoekopdracht">>({
        json: JSON.stringify({ type: "type-B" }),
      }),
    );

    expect(await lastListRequestBody()).toMatchObject({
      sort: "id",
      order: "desc",
      type: "type-B",
    });
  });

  it("restores the default order when a saved search omits only the order", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    fixture.componentInstance["zoekopdrachtChanged"](
      fromPartial<GeneratedType<"RestZoekopdracht">>({
        json: JSON.stringify({ sort: "type", type: "type-B" }),
      }),
    );

    expect(await lastListRequestBody()).toMatchObject({
      sort: "type",
      order: "desc",
      type: "type-B",
    });
    expect(screen.getByRole("columnheader", { name: "type" })).toHaveAttribute(
      "aria-sort",
      "descending",
    );
  });

  it("forgets the remembered filters and asks for the default first page again", async () => {
    sessionStorage.setItem(
      SEARCH_PARAMETERS_KEY,
      JSON.stringify({ sort: "type", order: "asc", type: "type-B" }),
    );
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    expect(screen.getByRole("columnheader", { name: "type" })).toHaveAttribute(
      "aria-sort",
      "ascending",
    );

    fixture.componentInstance["resetSearch"]();

    expect(await lastListRequestBody()).toEqual(UNFILTERED_REQUEST_BODY);
    expect(rememberedParameters()).toEqual(UNFILTERED_REQUEST_BODY);
    expect(screen.getByRole("columnheader", { name: "type" })).toHaveAttribute(
      "aria-sort",
      "none",
    );
  });

  it("filters on the type that was chosen in the type filter", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    await user.click(screen.getByRole("combobox", { name: "type" }));
    await user.click(screen.getByRole("option", { name: "type-B" }));

    expect(await lastListRequestBody()).toEqual({
      ...UNFILTERED_REQUEST_BODY,
      type: "type-B",
    });
  });

  it("filters on the initiator that was typed in the initiator filter", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    await user.type(screen.getByPlaceholderText("..."), "999993653{Enter}");

    expect(await lastListRequestBody()).toEqual({
      ...UNFILTERED_REQUEST_BODY,
      initiatorID: "999993653",
    });
  });

  it("filters on the dates that were typed in the ontvangstdatum filter", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    await user.type(
      screen.getByPlaceholderText("zoeken.filter.van"),
      "01-01-2024",
    );
    await user.type(
      screen.getByPlaceholderText("zoeken.filter.tot-en-met"),
      "31-01-2024",
    );
    await user.tab();

    expect(await lastListRequestBody()).toEqual({
      ...UNFILTERED_REQUEST_BODY,
      ontvangstdatum: {
        from: "2024-01-01",
        through: "2024-01-31",
      },
    });
  });

  it("sorts on the column header that was clicked", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    await user.click(screen.getByRole("columnheader", { name: "type" }));

    expect(await lastListRequestBody()).toMatchObject({
      sort: "type",
      order: "asc",
      page: 0,
    });
  });

  it("sorts on the initiator attribute the backend knows when its header is clicked", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    await user.click(screen.getByRole("columnheader", { name: "initiator" }));

    expect(await lastListRequestBody()).toMatchObject({
      sort: "initiatorID",
      order: "asc",
      page: 0,
    });
  });

  it("falls back to the default sort when a remembered sort field is not sortable", async () => {
    sessionStorage.setItem(
      SEARCH_PARAMETERS_KEY,
      JSON.stringify({ sort: "initiator", order: "asc", type: "type-B" }),
    );

    await setup();

    expect(await lastListRequestBody()).toMatchObject({
      sort: "id",
      order: "desc",
      type: "type-B",
    });
  });

  it("falls back to the default sort, which the rows on screen already have, when a saved search sorts on a field that is not sortable", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    fixture.componentInstance["zoekopdrachtChanged"](
      fromPartial<GeneratedType<"RestZoekopdracht">>({
        json: JSON.stringify({ sort: "initiator", order: "asc" }),
      }),
    );
    await waitFor(() => expect(productaanvraagRow()).toBeVisible());
    await settle();

    expect(listRequests()).toHaveLength(0);
  });

  describe("when a search fails", () => {
    async function failSearch() {
      await settle();
      listRequests().forEach((request) =>
        request.flush(null, { status: 400, statusText: "Bad Request" }),
      );
      expect(await screen.findByRole("dialog")).toBeInTheDocument();
      TestBed.inject(MatDialog).closeAll();
      await waitFor(() =>
        expect(screen.queryByRole("dialog")).not.toBeInTheDocument(),
      );
    }

    it("stops announcing that it is loading", async () => {
      await setup();

      await failSearch();

      expect(
        await screen.findByText("msg.geen.gegevens.gevonden"),
      ).toBeVisible();
      expect(screen.queryByText("msg.loading")).toBeNull();
    });

    it("searches again when the sorting changes", async () => {
      await setup();
      await failSearch();

      await user.click(screen.getByRole("columnheader", { name: "type" }));

      expect(await lastListRequestBody()).toMatchObject({
        sort: "type",
        order: "asc",
      });
    });

    it("goes back to the page it showed and searches again when another page is chosen", async () => {
      await setup();
      await showProductaanvragen([inboxProductaanvraag], 30);
      await user.click(screen.getByRole("button", { name: "Next page" }));
      await failSearch();

      expect(await screen.findByText("1 – 10 of 30")).toBeVisible();

      await user.click(screen.getByRole("button", { name: "Next page" }));

      expect(await lastListRequestBody()).toMatchObject({ page: 1 });
    });

    it("searches again when a filter changes", async () => {
      await setup();
      await failSearch();

      await user.type(screen.getByPlaceholderText("..."), "999993653{Enter}");

      expect(await lastListRequestBody()).toMatchObject({
        initiatorID: "999993653",
      });
    });
  });

  it("remembers the first page for the next visit when it is destroyed", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag], 30);

    await user.click(screen.getByRole("button", { name: "Next page" }));
    await lastListRequestBody();
    fixture.destroy();

    expect(rememberedParameters()).toMatchObject({ page: 0 });
  });

  it("offers the search opdrachten stored for the inbox productaanvragen werklijst", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    expect(
      httpTestingController.expectOne(
        "/rest/gebruikersvoorkeuren/zoekopdracht/INBOX_PRODUCTAANVRAGEN",
      ).request.method,
    ).toBe("GET");
  });

  it("links to the download of the aanvraagdocument on the row", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    expect(
      within(productaanvraagRow()).getByRole("link", {
        name: "actie.aanvraagdocument.downloaden",
      }),
    ).toHaveAttribute(
      "href",
      "/rest/informatieobjecten/informatieobject/fakeDocumentUuid/download",
    );
  });

  it("shows a preview of the aanvraagdocument when the row is expanded", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    await user.click(
      within(productaanvraagRow()).getByRole("button", { name: "expand row" }),
    );

    expect(screen.getByTitle("aanvraagdocument.pdf")).toHaveAttribute(
      "data",
      "/rest/inbox-productaanvragen/fakeDocumentUuid/pdfPreview",
    );
  });

  it("hides the preview again when the expanded row is collapsed", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    const expandButton = within(productaanvraagRow()).getByRole("button", {
      name: "expand row",
    });
    await user.click(expandButton);
    await user.click(expandButton);

    expect(screen.queryByTitle("aanvraagdocument.pdf")).toBeNull();
  });

  it("hands the productaanvraag of the row to the zaak that is created from it", async () => {
    await setup();
    const navigateByUrl = jest
      .spyOn(TestBed.inject(Router), "navigateByUrl")
      .mockResolvedValue(true);
    await showProductaanvragen([inboxProductaanvraag]);

    await user.click(
      within(productaanvraagRow()).getByRole("button", {
        name: "actie.zaak.aanmaken",
      }),
    );

    expect(navigateByUrl).toHaveBeenCalledWith("zaken/create", {
      state: { inboxProductaanvraag },
    });
  });

  it("offers no delete without the right to remove inbox productaanvragen", async () => {
    await setup(fromPartial({ canInboxProductaanvragenVerwijderen: false }));
    await showProductaanvragen([inboxProductaanvraag]);

    expect(
      within(productaanvraagRow()).queryByRole("button", {
        name: "actie.verwijderen",
      }),
    ).toBeNull();
  });

  it("asks for confirmation before deleting the productaanvraag of the row", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    await user.click(
      within(productaanvraagRow()).getByRole("button", {
        name: "actie.verwijderen",
      }),
    );

    expect(
      screen.getByText("msg.inbox-productaanvraag.verwijderen.bevestigen"),
    ).toBeVisible();
    httpTestingController.expectNone("/rest/inbox-productaanvragen/42");
  });

  it("deletes the productaanvraag of the row once confirmed", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    await user.click(
      within(productaanvraagRow()).getByRole("button", {
        name: "actie.verwijderen",
      }),
    );
    await user.click(screen.getByRole("button", { name: "actie.ja" }));
    await sleep();

    expect(
      httpTestingController.expectOne("/rest/inbox-productaanvragen/42").request
        .method,
    ).toBe("DELETE");
  });

  it("searches the list once again after a productaanvraag is deleted", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    await user.click(
      within(productaanvraagRow()).getByRole("button", {
        name: "actie.verwijderen",
      }),
    );
    await user.click(screen.getByRole("button", { name: "actie.ja" }));
    await sleep();
    httpTestingController
      .expectOne("/rest/inbox-productaanvragen/42")
      .flush(null);
    await settle();

    expect(listRequests()).toHaveLength(1);
  });

  it("keeps the productaanvraag when the confirmation is cancelled", async () => {
    await setup();
    await showProductaanvragen([inboxProductaanvraag]);

    await user.click(
      within(productaanvraagRow()).getByRole("button", {
        name: "actie.verwijderen",
      }),
    );
    await user.click(screen.getByRole("button", { name: "actie.nee" }));
    await sleep();

    httpTestingController.expectNone("/rest/inbox-productaanvragen/42");
  });
});
