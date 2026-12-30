/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { signal } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { sleep } from "../../../../setupJest";
import { GeneratedType } from "../../shared/utils/generated-types";
import { DashboardCard } from "../model/dashboard-card";
import { DashboardCardId } from "../model/dashboard-card-id";
import { DashboardCardType } from "../model/dashboard-card-type";
import { ZaakWaarschuwingenCardComponent } from "./zaak-waarschuwingen-card.component";

const makeZaak = (
  fields: Partial<GeneratedType<"RestZaakOverzicht">> = {},
): GeneratedType<"RestZaakOverzicht"> =>
  ({
    identificatie: "ZAAK-001",
    uuid: "uuid-1",
    einddatumGepland: null,
    uiterlijkeEinddatumAfdoening: null,
    einddatum: null,
    rechten: { canLezen: true },
    ...fields,
  }) as Partial<
    GeneratedType<"RestZaakOverzicht">
  > as unknown as GeneratedType<"RestZaakOverzicht">;

const makeDashboardCard = (): DashboardCard =>
  new DashboardCard(
    DashboardCardId.MIJN_ZAKEN_WAARSCHUWING,
    DashboardCardType.ZAAK_WAARSCHUWINGEN,
  );

describe(ZaakWaarschuwingenCardComponent.name, () => {
  const user = userEvent.setup();

  const renderCard = () =>
    render(ZaakWaarschuwingenCardComponent, {
      inputs: { data: makeDashboardCard() },
      providers: [provideTranslateService()],
    });

  async function renderDashboard() {
    const visited = signal(true);
    await render(
      `@if (visited()) { <zac-zaak-waarschuwingen-card [data]="data" /> }`,
      {
        imports: [ZaakWaarschuwingenCardComponent],
        providers: [provideTranslateService()],
        componentProperties: { visited, data: makeDashboardCard() },
      },
    );
    return {
      visitAgain: async () => {
        visited.set(false);
        await waitFor(() =>
          expect(screen.queryByRole("table")).not.toBeInTheDocument(),
        );
        visited.set(true);
        expect(await screen.findByRole("table")).toBeInTheDocument();
      },
    };
  }

  function waarschuwingenRequest() {
    return waitFor(() =>
      TestBed.inject(HttpTestingController).expectOne(
        "/rest/zaken/waarschuwing",
      ),
    );
  }

  async function answerWaarschuwingen(
    zaken: GeneratedType<"RestZaakOverzicht">[],
  ) {
    (await waarschuwingenRequest()).flush(zaken);
    expect(
      await screen.findByText(
        zaken[0]?.identificatie ?? "msg.geen.gegevens.gevonden",
      ),
    ).toBeInTheDocument();
  }

  function identificaties() {
    const [, ...zaakRows] = screen.getAllByRole("row");
    return zaakRows.map((row) =>
      within(row).getAllByRole("cell")[0].textContent.trim(),
    );
  }

  it("reads the zaak waarschuwingen again on the next visit, so that a cached list is refreshed", async () => {
    const { visitAgain } = await renderDashboard();
    await answerWaarschuwingen([]);

    await visitAgain();

    expect(await waarschuwingenRequest()).toBeDefined();
  });

  it("does not read the zaak waarschuwingen again within the same visit", async () => {
    const { rerender } = await renderCard();
    await answerWaarschuwingen([]);

    await rerender({ inputs: { data: makeDashboardCard() } });
    await sleep();

    TestBed.inject(HttpTestingController).expectNone(
      "/rest/zaken/waarschuwing",
    );
  });

  it("populates dataSource with zaken returned by the service", async () => {
    const zaken = [
      makeZaak({ identificatie: "ZAAK-A" }),
      makeZaak({ identificatie: "ZAAK-B" }),
    ];
    const { fixture } = await renderCard();

    await answerWaarschuwingen(zaken);

    expect(fixture.componentInstance.dataSource.data).toEqual(zaken);
  });

  it("shows the cached zaken at once on a second mount, so that the dashboard does not wait for the server", async () => {
    const { visitAgain } = await renderDashboard();
    await answerWaarschuwingen([makeZaak({ identificatie: "ZAAK-CACHED" })]);

    await visitAgain();

    await waitFor(() => expect(identificaties()).toEqual(["ZAAK-CACHED"]));
    expect(await waarschuwingenRequest()).toBeDefined();
  });

  it("wires up sort and paginator on the dataSource after view init", async () => {
    const { fixture } = await renderCard();
    const { dataSource, sort, paginator } = fixture.componentInstance;

    expect(dataSource.sort).toBeTruthy();
    expect(dataSource.sort).toBe(sort());
    expect(dataSource.paginator).toBeTruthy();
    expect(dataSource.paginator).toBe(paginator());
  });

  it("reorders rows ascending then descending when the identificatie sort header is clicked", async () => {
    await renderCard();
    await answerWaarschuwingen([
      makeZaak({ identificatie: "ZAAK-C" }),
      makeZaak({ identificatie: "ZAAK-A" }),
      makeZaak({ identificatie: "ZAAK-B" }),
    ]);
    const sortHeader = screen.getByRole("button", {
      name: "zaak.identificatie",
    });

    await user.click(sortHeader);
    expect(identificaties()).toEqual(["ZAAK-A", "ZAAK-B", "ZAAK-C"]);

    await user.click(sortHeader);
    expect(identificaties()).toEqual(["ZAAK-C", "ZAAK-B", "ZAAK-A"]);
  });

  it("exposes the expected column definitions", async () => {
    const { fixture } = await renderCard();

    expect(fixture.componentInstance.columns).toEqual([
      "identificatie",
      "streefdatum",
      "dagenTotStreefdatum",
      "fataledatum",
      "dagenTotFataledatum",
      "url",
    ]);
  });

  it("renders a table row for each zaak in dataSource", async () => {
    await renderCard();
    await answerWaarschuwingen([
      makeZaak({ identificatie: "ZAAK-X" }),
      makeZaak({ identificatie: "ZAAK-Y" }),
    ]);

    expect(identificaties()).toEqual(["ZAAK-X", "ZAAK-Y"]);
  });

  it("renders empty state row when dataSource is empty", async () => {
    await renderCard();
    await answerWaarschuwingen([]);

    expect(identificaties()).toEqual(["msg.geen.gegevens.gevonden"]);
  });

  it("renders a view button when zaak.rechten.lezen is true", async () => {
    await renderCard();
    await answerWaarschuwingen([
      makeZaak({
        rechten: fromPartial<GeneratedType<"RestZaakOverzicht">["rechten"]>({
          canLezen: true,
        }),
      }),
    ]);

    expect(
      screen.getByRole("link", { name: "actie.zaak.bekijken" }),
    ).toBeInTheDocument();
  });

  it("does not render a view button when zaak.rechten.lezen is false", async () => {
    await renderCard();
    await answerWaarschuwingen([
      makeZaak({
        rechten: fromPartial<GeneratedType<"RestZaakOverzicht">["rechten"]>({
          canLezen: false,
        }),
      }),
    ]);

    expect(identificaties()).toEqual(["ZAAK-001"]);
    expect(
      screen.queryByRole("link", { name: "actie.zaak.bekijken" }),
    ).not.toBeInTheDocument();
  });

  describe("isAfterDate", () => {
    it("returns false when datum is null", async () => {
      const { fixture } = await renderCard();

      expect(fixture.componentInstance.isAfterDate(null, null)).toBe(false);
    });

    it("returns true when datum is before the actual date", async () => {
      const { fixture } = await renderCard();

      expect(
        fixture.componentInstance.isAfterDate("2020-01-01", "2024-01-01"),
      ).toBe(true);
    });

    it("returns false when datum is after the actual date", async () => {
      const { fixture } = await renderCard();

      expect(
        fixture.componentInstance.isAfterDate("2030-01-01", "2024-01-01"),
      ).toBe(false);
    });
  });
});
