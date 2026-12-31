/*
 * SPDX-FileCopyrightText: 2025, 2026 INFO.nl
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
import { MatPaginatorIntl } from "@angular/material/paginator";
import { ActivatedRoute, provideRouter } from "@angular/router";
import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { UtilService } from "src/app/core/service/util.service";
import { GeneratedType } from "src/app/shared/utils/generated-types";
import { fromPartial, required } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { provideZacDateAdapter } from "../../date-time";
import { PaginatorTranslator } from "../../shared/paginator/paginator-translator";
import { InboxDocumentenListComponent } from "./inbox-documenten-list.component";

const SEARCH_PARAMETERS_KEY = "INBOX_DOCUMENTEN_ZOEKPARAMETERS";

const UNFILTERED_REQUEST_BODY = {
  sort: "creatiedatum",
  order: "desc",
  filtersType: "InboxDocumentListParameters",
  page: 0,
  maxResults: 10,
};

const inboxDocument = fromPartial<GeneratedType<"RestInboxDocument">>({
  id: 42,
  titel: "Aanvraag formulier",
  enkelvoudiginformatieobjectUUID: "fakeDocumentUuid",
  enkelvoudiginformatieobjectID: "DOCUMENT-001",
  creatiedatum: "2026-01-01",
});

describe(InboxDocumentenListComponent.name, () => {
  let fixture: ComponentFixture<InboxDocumentenListComponent>;
  let httpTestingController: HttpTestingController;

  const user = userEvent.setup({ delay: null });

  jest.setTimeout(20_000);

  async function setup() {
    const { fixture: renderedFixture } = await render(
      InboxDocumentenListComponent,
      {
        providers: [
          provideTranslateService(),
          provideRouter([]),
          {
            provide: MatPaginatorIntl,
            deps: [TranslateService],
            useFactory: (translateService: TranslateService) =>
              new PaginatorTranslator(
                translateService,
              ).getTranslatedPaginator(),
          },
          {
            provide: ActivatedRoute,
            useValue: fromPartial<ActivatedRoute>({
              snapshot: { data: { werklijst: "INBOX_DOCUMENTEN" } },
              data: of({
                tabelGegevens: {
                  aantalPerPagina: 10,
                  pageSizeOptions: [10, 25, 50],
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
    return httpTestingController.match("/rest/inboxdocumenten");
  }

  async function settle() {
    await sleep();
    await sleep();
  }

  async function waitUntilLoaded() {
    await settle();
    await waitFor(() =>
      expect(screen.queryByText("msg.loading")).not.toBeInTheDocument(),
    );
  }

  async function showDocuments(
    documents: GeneratedType<"RestInboxDocument">[],
    totaal = documents.length,
  ) {
    await settle();
    listRequests().forEach((request) =>
      request.flush({ totaal, resultaten: documents }),
    );
    await waitUntilLoaded();
  }

  async function lastListRequestBody() {
    await settle();
    const requests = await waitFor(() => {
      const pendingRequests = listRequests();
      expect(pendingRequests).not.toHaveLength(0);
      return pendingRequests;
    });
    const body = requests[requests.length - 1].request.body;
    requests.forEach((request) => request.flush({ totaal: 0, resultaten: [] }));
    await waitUntilLoaded();
    return body as GeneratedType<"RestInboxDocumentListParameters">;
  }

  function documentRow() {
    return screen.getByRole("row", { name: /DOCUMENT-001/ });
  }

  beforeEach(() => {
    sessionStorage.clear();
  });

  afterEach(() => {
    httpTestingController
      .match(() => true)
      .forEach((request) => request.flush([]));
  });

  it("shows a row for every document in the list response", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    expect(within(documentRow()).getByText("Aanvraag formulier")).toBeVisible();
  });

  it("reports that nothing was found when the list is empty", async () => {
    await setup();
    await showDocuments([]);

    expect(screen.getByText("msg.geen.gegevens.gevonden")).toBeVisible();
  });

  it("asks for the first page sorted by creation date and remembers that", async () => {
    await setup();

    expect(await lastListRequestBody()).toEqual(UNFILTERED_REQUEST_BODY);
    expect(
      JSON.parse(
        required(
          sessionStorage.getItem(SEARCH_PARAMETERS_KEY),
          "stored search",
        ),
      ),
    ).toEqual(UNFILTERED_REQUEST_BODY);
  });

  it("reuses the filters remembered from a previous visit", async () => {
    sessionStorage.setItem(
      SEARCH_PARAMETERS_KEY,
      JSON.stringify({
        titel: "Aanvraag",
        filtersType: "InboxDocumentListParameters",
      }),
    );

    await setup();

    expect(await lastListRequestBody()).toMatchObject({ titel: "Aanvraag" });
  });

  it("searches on the identificatie that was typed in the identificatie filter", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    const [identificatieFilter] = screen.getAllByPlaceholderText("...");
    await user.type(identificatieFilter, "DOCUMENT-001{Enter}");

    expect(await lastListRequestBody()).toEqual({
      ...UNFILTERED_REQUEST_BODY,
      identificatie: "DOCUMENT-001",
    });
  });

  it("searches on the title that was typed in the title filter", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    const [, titelFilter] = screen.getAllByPlaceholderText("...");
    await user.type(titelFilter, "Aanvraag{Enter}");

    expect(await lastListRequestBody()).toEqual({
      ...UNFILTERED_REQUEST_BODY,
      titel: "Aanvraag",
    });
  });

  it("searches on the creation dates that were typed in the creatiedatum filter", async () => {
    await setup();
    await showDocuments([inboxDocument]);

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
      creatiedatum: {
        from: "2024-01-01",
        through: "2024-01-31",
      },
    });
  });

  it("goes back to the first page when the sorting column changes", async () => {
    await setup();
    await showDocuments([inboxDocument], 30);

    await user.click(
      screen.getByRole("button", { name: "actie.pagina.volgende" }),
    );
    expect(await lastListRequestBody()).toMatchObject({ page: 1 });

    await user.click(screen.getByRole("columnheader", { name: "titel" }));

    expect(await lastListRequestBody()).toMatchObject({
      sort: "titel",
      order: "asc",
      page: 0,
    });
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

      await user.click(screen.getByRole("columnheader", { name: "titel" }));

      expect(await lastListRequestBody()).toMatchObject({
        sort: "titel",
        order: "asc",
      });
    });

    it("goes back to the page it showed and searches again when another page is chosen", async () => {
      await setup();
      await showDocuments([inboxDocument], 30);
      await user.click(
        screen.getByRole("button", { name: "actie.pagina.volgende" }),
      );
      await failSearch();

      expect(await screen.findByText("1 - 10 msg.pagina 30")).toBeVisible();

      await user.click(
        screen.getByRole("button", { name: "actie.pagina.volgende" }),
      );

      expect(await lastListRequestBody()).toMatchObject({ page: 1 });
    });

    it("searches again when a filter changes", async () => {
      await setup();
      await failSearch();

      const [, titelFilter] = screen.getAllByPlaceholderText("...");
      await user.type(titelFilter, "Aanvraag{Enter}");

      expect(await lastListRequestBody()).toMatchObject({ titel: "Aanvraag" });
    });
  });

  it("remembers the first page for the next visit when it is destroyed", async () => {
    await setup();
    await showDocuments([inboxDocument], 30);

    await user.click(
      screen.getByRole("button", { name: "actie.pagina.volgende" }),
    );
    await lastListRequestBody();
    fixture.destroy();

    expect(
      JSON.parse(
        required(
          sessionStorage.getItem(SEARCH_PARAMETERS_KEY),
          "stored search",
        ),
      ),
    ).toMatchObject({ page: 0 });
  });

  it("offers the search opdrachten stored for the inbox documenten werklijst", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    expect(
      httpTestingController.expectOne(
        "/rest/gebruikersvoorkeuren/zoekopdracht/INBOX_DOCUMENTEN",
      ).request.method,
    ).toBe("GET");
  });

  it("keeps 'Filter wissen' disabled while no filter is set", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    expect(
      screen.getByRole("button", { name: "actie.zoekopdracht.wissen" }),
    ).toBeDisabled();
  });

  it("enables 'Filter wissen' once a filter is typed", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    const [, titelFilter] = screen.getAllByPlaceholderText("...");
    await user.type(titelFilter, "Aanvraag{Enter}");
    await lastListRequestBody();

    expect(
      screen.getByRole("button", { name: "actie.zoekopdracht.wissen" }),
    ).toBeEnabled();
  });

  it("searches on the titel filter and sort of a selected saved search", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    fixture.componentInstance.zoekopdrachtChanged(
      fromPartial<GeneratedType<"RestZoekopdracht">>({
        json: JSON.stringify({
          titel: "Aanvraag",
          sort: "titel",
          order: "asc",
          filtersType: "InboxDocumentListParameters",
        }),
      }),
    );

    expect(await lastListRequestBody()).toMatchObject({
      titel: "Aanvraag",
      sort: "titel",
      order: "asc",
    });
  });

  it("links to the download of the document on the row", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    const downloadLink = within(documentRow()).getByRole("link", {
      name: "actie.downloaden",
    });
    expect(downloadLink).toHaveAttribute(
      "href",
      "/rest/informatieobjecten/informatieobject/fakeDocumentUuid/download",
    );
    expect(downloadLink).not.toHaveAttribute("aria-disabled", "true");
  });

  it("offers no download for a document without an informatieobject", async () => {
    await setup();
    await showDocuments([
      fromPartial<GeneratedType<"RestInboxDocument">>({
        ...inboxDocument,
        enkelvoudiginformatieobjectUUID: undefined,
      }),
    ]);

    expect(
      within(documentRow()).queryByRole("link", { name: "actie.downloaden" }),
    ).toBeNull();
  });

  it("asks for confirmation before deleting the document of the row", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    await user.click(
      within(documentRow()).getByRole("button", { name: "actie.verwijderen" }),
    );

    expect(
      screen.getByText("msg.document.verwijderen.bevestigen"),
    ).toBeVisible();
    httpTestingController.expectNone("/rest/inboxdocumenten/42");
  });

  it("deletes the document of the row once confirmed", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    await user.click(
      within(documentRow()).getByRole("button", { name: "actie.verwijderen" }),
    );
    await user.click(screen.getByRole("button", { name: "actie.ja" }));
    await sleep();

    expect(
      httpTestingController.expectOne("/rest/inboxdocumenten/42").request
        .method,
    ).toBe("DELETE");
  });

  it("searches the list once again after a document is deleted", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    await user.click(
      within(documentRow()).getByRole("button", { name: "actie.verwijderen" }),
    );
    await user.click(screen.getByRole("button", { name: "actie.ja" }));
    await sleep();
    httpTestingController.expectOne("/rest/inboxdocumenten/42").flush({});
    await settle();

    expect(listRequests()).toHaveLength(1);
  });

  it("keeps the document when the confirmation is cancelled", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    await user.click(
      within(documentRow()).getByRole("button", { name: "actie.verwijderen" }),
    );
    await user.click(screen.getByRole("button", { name: "actie.nee" }));
    await sleep();

    httpTestingController.expectNone("/rest/inboxdocumenten/42");
  });

  it("opens the koppelen drawer for the document of the row", async () => {
    await setup();
    await showDocuments([inboxDocument]);

    await user.click(
      within(documentRow()).getByRole("button", {
        name: "actie.document.koppelen",
      }),
    );
    await sleep();

    expect(screen.getByText("informatieobject.koppelen.uitleg")).toBeVisible();
  });
});
