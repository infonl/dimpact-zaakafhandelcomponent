/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  HttpErrorResponse,
  provideHttpClient,
  withXhr,
} from "@angular/common/http";
import { TestBed } from "@angular/core/testing";
import { MatDialog } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial, required } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ContactmomentenService } from "../contactmomenten.service";
import { KlantContactmomentenTabelComponent } from "./klant-contactmomenten-tabel.component";

describe(KlantContactmomentenTabelComponent.name, () => {
  const user = userEvent.setup();

  let pendingSearches: {
    resolve: (
      resultaat: GeneratedType<"RestResultaatRestContactmoment">,
    ) => void;
    reject: (error: HttpErrorResponse) => void;
  }[] = [];
  let changeInputs: (inputs: {
    bsn?: string;
    vestigingsnummer?: string;
  }) => Promise<void>;

  let searchCount = 0;
  const listContactmomenten = jest.fn(
    (
      _parameters: Parameters<ContactmomentenService["listContactmomenten"]>[0],
    ) => ({
      queryKey: ["contactmomenten", ++searchCount],
      queryFn: () =>
        new Promise<GeneratedType<"RestResultaatRestContactmoment">>(
          (resolve, reject) => pendingSearches.push({ resolve, reject }),
        ),
    }),
  );

  function lastSearch() {
    return required(listContactmomenten.mock.lastCall, "last call")[0];
  }

  async function setup(inputs: { bsn?: string; vestigingsnummer?: string }) {
    const view = await render(KlantContactmomentenTabelComponent, {
      inputs,
      providers: [
        provideTranslateService(),
        provideQueryClient(testQueryClient),
        provideHttpClient(withXhr()),
        {
          provide: ContactmomentenService,
          useValue: fromPartial<ContactmomentenService>({
            listContactmomenten: listContactmomenten as never,
          }),
        },
      ],
    });

    changeInputs = (inputs) => view.rerender({ inputs, partialUpdate: true });
    await sleep();
  }

  function resolveContactmomenten(
    resultaat: GeneratedType<"RestResultaatRestContactmoment">,
  ) {
    pendingSearches.forEach(({ resolve }) => resolve(resultaat));
    pendingSearches = [];
  }

  async function settle() {
    await sleep();
    await sleep();
  }

  async function failSearch() {
    await waitFor(() => expect(pendingSearches).not.toHaveLength(0));
    pendingSearches.forEach(({ reject }) =>
      reject(new HttpErrorResponse({ status: 400 })),
    );
    pendingSearches = [];
    expect(await screen.findByRole("dialog")).toBeInTheDocument();
    TestBed.inject(MatDialog).closeAll();
    await waitFor(() =>
      expect(screen.queryByRole("dialog")).not.toBeInTheDocument(),
    );
  }

  async function receive(
    resultaten: GeneratedType<"RestContactmoment">[],
    totaal = resultaten.length,
  ) {
    await waitFor(() => expect(pendingSearches).not.toHaveLength(0));
    resolveContactmomenten(
      fromPartial<GeneratedType<"RestResultaatRestContactmoment">>({
        resultaten,
        totaal,
      }),
    );
    await settle();
  }

  afterEach(async () => {
    // a search still in flight is cancelled when the query cache is cleared, which rejects into the next test
    resolveContactmomenten(
      fromPartial<GeneratedType<"RestResultaatRestContactmoment">>({}),
    );
    await sleep();
  });

  it("searches the contactmomenten of a persoon", async () => {
    await setup({ bsn: "999993896" });

    expect(lastSearch()).toEqual(
      expect.objectContaining({ bsn: "999993896", page: 0 }),
    );
  });

  it("searches once when it is first rendered", async () => {
    await setup({ bsn: "999993896", vestigingsnummer: "000099998888" });

    expect(listContactmomenten).toHaveBeenCalledTimes(1);
  });

  it("searches the contactmomenten of a vestiging", async () => {
    await setup({ vestigingsnummer: "000099998888" });

    expect(lastSearch()).toEqual(
      expect.objectContaining({ vestigingsnummer: "000099998888", page: 0 }),
    );
  });

  it("searches without a klant when neither a bsn nor a vestigingsnummer is given", async () => {
    await setup({});

    expect(lastSearch().bsn).toBeUndefined();
    expect(lastSearch().vestigingsnummer).toBeUndefined();
  });

  it("announces that it is loading until the contactmomenten arrive", async () => {
    await setup({ bsn: "999993896" });

    expect(screen.getByText("msg.loading")).toBeVisible();

    await receive([]);

    await waitFor(() => expect(screen.queryByText("msg.loading")).toBeNull());
  });

  it("lists the contactmomenten it found", async () => {
    await setup({ bsn: "999993896" });

    await receive([
      fromPartial<GeneratedType<"RestContactmoment">>({
        kanaal: "telefoon",
        initiatiefnemer: "burger",
        medewerker: "jan.de.vries",
        tekst: "Vraag over aanvraag",
      }),
      fromPartial<GeneratedType<"RestContactmoment">>({
        kanaal: "email",
        initiatiefnemer: "gemeente",
        medewerker: "piet.pietersen",
        tekst: "Bevestiging ontvangen",
      }),
    ]);

    expect(
      await screen.findByRole("row", {
        name: /telefoon burger jan\.de\.vries Vraag over aanvraag/,
      }),
    ).toBeVisible();
    expect(
      screen.getByRole("row", {
        name: /email gemeente piet\.pietersen Bevestiging ontvangen/,
      }),
    ).toBeVisible();
    expect(screen.getByText("1 – 2 of 2")).toBeVisible();
  });

  it("shows a column for each field of a contactmoment", async () => {
    await setup({ bsn: "999993896" });

    for (const column of [
      "contactmoment.registratiedatum",
      "contactmoment.kanaal",
      "contactmoment.initiatiefnemer",
      "contactmoment.medewerker",
      "contactmoment.tekst",
    ]) {
      expect(screen.getByRole("columnheader", { name: column })).toBeVisible();
    }
  });

  it("shows the total number of contactmomenten in the paginator", async () => {
    await setup({ bsn: "999993896" });

    await receive([fromPartial<GeneratedType<"RestContactmoment">>({})], 12);

    expect(await screen.findByText("1 – 5 of 12")).toBeVisible();
  });

  it("shows an empty message when there are no contactmomenten", async () => {
    await setup({ bsn: "999993896" });

    await receive([]);

    expect(await screen.findByText("msg.geen.gegevens.gevonden")).toBeVisible();
    expect(screen.getByText("0 of 0")).toBeVisible();
  });

  it("shows an empty message when a resultaat has no resultaten and no totaal", async () => {
    await setup({ bsn: "999993896" });

    resolveContactmomenten(
      fromPartial<GeneratedType<"RestResultaatRestContactmoment">>({}),
    );
    await sleep();

    expect(await screen.findByText("msg.geen.gegevens.gevonden")).toBeVisible();
    expect(screen.getByText("0 of 0")).toBeVisible();
  });

  it("searches the next page of contactmomenten", async () => {
    await setup({ bsn: "999993896" });
    await receive([fromPartial<GeneratedType<"RestContactmoment">>({})], 10);

    await user.click(await screen.findByRole("button", { name: "Next page" }));
    await sleep();

    expect(lastSearch().page).toBe(1);
  });

  describe("when a search fails", () => {
    it("stops announcing that it is loading", async () => {
      await setup({ bsn: "999993896" });

      await failSearch();

      expect(
        await screen.findByText("msg.geen.gegevens.gevonden"),
      ).toBeVisible();
      expect(screen.queryByText("msg.loading")).toBeNull();
    });

    it("goes back to the page it showed and searches again when another page is chosen", async () => {
      await setup({ bsn: "999993896" });
      await receive([fromPartial<GeneratedType<"RestContactmoment">>({})], 15);
      await user.click(
        await screen.findByRole("button", { name: "Next page" }),
      );
      await sleep();
      await failSearch();

      expect(await screen.findByText("1 – 5 of 15")).toBeVisible();

      await user.click(screen.getByRole("button", { name: "Next page" }));
      await sleep();

      expect(lastSearch().page).toBe(1);
    });
  });

  it("returns to the first page when it is pointed at another klant", async () => {
    await setup({ bsn: "999993896" });
    await receive([fromPartial<GeneratedType<"RestContactmoment">>({})], 10);
    await user.click(await screen.findByRole("button", { name: "Next page" }));
    await sleep();

    await changeInputs({ bsn: "111111111" });

    await waitFor(() => expect(lastSearch().page).toBe(0));
  });

  it("shows no contactmomenten of the previous klant when the search for another klant fails", async () => {
    await setup({ bsn: "999993896" });
    await receive(
      [
        fromPartial<GeneratedType<"RestContactmoment">>({
          tekst: "Vraag van de vorige klant",
        }),
      ],
      15,
    );

    expect(await screen.findByText("Vraag van de vorige klant")).toBeVisible();

    await changeInputs({ bsn: "999990408" });
    await failSearch();

    expect(await screen.findByText("msg.geen.gegevens.gevonden")).toBeVisible();
    expect(screen.queryByText("Vraag van de vorige klant")).toBeNull();
    expect(lastSearch().bsn).toBe("999990408");
  });

  it("searches for the new bsn when the bsn changes", async () => {
    await setup({ bsn: "999993896", vestigingsnummer: "000099998888" });
    await receive([]);

    await changeInputs({ bsn: "999990408", vestigingsnummer: "000099998888" });
    await receive([]);

    expect(listContactmomenten).toHaveBeenCalledTimes(2);
    expect(lastSearch()).toEqual(
      expect.objectContaining({
        bsn: "999990408",
        vestigingsnummer: "000099998888",
      }),
    );
  });

  it("searches for the new vestigingsnummer when the vestigingsnummer changes", async () => {
    await setup({ bsn: "999993896", vestigingsnummer: "000099998888" });
    await receive([]);

    await changeInputs({ bsn: "999993896", vestigingsnummer: "000011112222" });
    await receive([]);

    expect(listContactmomenten).toHaveBeenCalledTimes(2);
    expect(lastSearch()).toEqual(
      expect.objectContaining({
        bsn: "999993896",
        vestigingsnummer: "000011112222",
      }),
    );
  });
});
