/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideHttpClient, withXhr } from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { Component, input } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { provideRouter } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { provideTanStackQuery } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial, required } from "src/test-helpers";

import { sleep, testQueryClient } from "../../../setupJest";
import { GeneratedType } from "../shared/utils/generated-types";
import { toI18nKey } from "../shared/utils/i18n-key";
import { DashboardCardContentComponent } from "./dashboard-card-content/dashboard-card-content.component";
import { DashboardComponent } from "./dashboard.component";
import { InformatieobjectenCardComponent } from "./informatieobjecten-card/informatieobjecten-card.component";
import { DashboardCard } from "./model/dashboard-card";
import { DashboardCardId } from "./model/dashboard-card-id";
import { TaakZoekenCardComponent } from "./taak-zoeken-card/taak-zoeken-card.component";
import { TakenCardComponent } from "./taken-card/taken-card.component";
import { ZaakWaarschuwingenCardComponent } from "./zaak-waarschuwingen-card/zaak-waarschuwingen-card.component";
import { ZaakZoekenCardComponent } from "./zaak-zoeken-card/zaak-zoeken-card.component";
import { ZakenCardComponent } from "./zaken-card/zaken-card.component";

type RequestAnimationFrameCallback = (time: number) => void;

const DASHBOARD_CARDS_URL = "/rest/gebruikersvoorkeuren/dasboardcard/actief";
const DASHBOARD_CARD_URL = "/rest/gebruikersvoorkeuren/dasboardcard";
const SIGNALERING_TYPEN_URL = "/rest/signaleringen/typen/dashboard";

const instellingen: GeneratedType<"RestDashboardCardInstelling">[] = [
  { cardId: "MIJN_TAKEN", column: 0, row: 0 },
  { cardId: "MIJN_ZAKEN_NIEUW", column: 0, row: 1 },
  { cardId: "MIJN_ZAKEN", column: 1, row: 0 },
  { cardId: "MIJN_DOCUMENTEN_NIEUW", column: 1, row: 1 },
];

@Component({
  selector:
    "zac-informatieobjecten-card, zac-taken-card, zac-taak-zoeken-card, zac-zaken-card, zac-zaak-waarschuwingen-card, zac-zaak-zoeken-card",
  standalone: true,
  template: "<p>content of {{ data().id }}</p>",
})
class DashboardCardContentStubComponent {
  readonly data = input.required<DashboardCard>();
}

class FakeResizeObserver {
  static instances: FakeResizeObserver[] = [];
  callback: ResizeObserverCallback;
  observed = new Set<Element>();

  constructor(callback: ResizeObserverCallback) {
    this.callback = callback;
    FakeResizeObserver.instances.push(this);
  }

  observe(target: Element) {
    this.observed.add(target);
  }

  disconnect() {
    this.observed.clear();
  }

  unobserve(target: Element) {
    this.observed.delete(target);
  }

  fire() {
    const entries = Array.from(this.observed).map(
      (target) =>
        ({
          target,
          contentRect: target.getBoundingClientRect(),
        }) as ResizeObserverEntry,
    );
    this.callback(entries, this);
  }
}

describe(DashboardComponent.name, () => {
  let fixture: ComponentFixture<DashboardComponent>;
  let httpTestingController: HttpTestingController;
  let originalResizeObserver: typeof ResizeObserver;
  let originalRequestAnimationFrame: typeof requestAnimationFrame;
  let pendingRequestAnimationFrames: RequestAnimationFrameCallback[];
  let stacked: boolean;

  const user = userEvent.setup();

  beforeEach(() => {
    FakeResizeObserver.instances = [];
    originalResizeObserver = globalThis.ResizeObserver;
    (globalThis as { ResizeObserver: unknown }).ResizeObserver =
      FakeResizeObserver;

    originalRequestAnimationFrame = globalThis.requestAnimationFrame;
    pendingRequestAnimationFrames = [];
    globalThis.requestAnimationFrame = (
      callback: RequestAnimationFrameCallback,
    ) => {
      pendingRequestAnimationFrames.push(callback);
      return pendingRequestAnimationFrames.length;
    };

    stacked = false;
    jest.spyOn(window, "matchMedia").mockImplementation((query: string) =>
      fromPartial<MediaQueryList>({
        matches: stacked && query.includes("max-width"),
        media: query,
        addEventListener: jest.fn(),
        removeEventListener: jest.fn(),
        dispatchEvent: jest.fn(),
        onchange: null,
      }),
    );
  });

  afterEach(() => {
    globalThis.ResizeObserver = originalResizeObserver;
    globalThis.requestAnimationFrame = originalRequestAnimationFrame;
    jest.restoreAllMocks();
  });

  async function setup({
    cardInstellingen = instellingen,
    signaleringTypen = ["ZAAK_OP_NAAM", "ZAAK_DOCUMENT_TOEGEVOEGD"],
  }: {
    cardInstellingen?: GeneratedType<"RestDashboardCardInstelling">[];
    signaleringTypen?: GeneratedType<"Type">[];
  } = {}) {
    const view = await render(DashboardComponent, {
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr()),
        provideHttpClientTesting(),
        provideRouter([]),
        provideTanStackQuery(testQueryClient),
      ],
      configureTestBed: (testBed) => {
        testBed.overrideComponent(DashboardCardContentComponent, {
          remove: {
            imports: [
              InformatieobjectenCardComponent,
              TakenCardComponent,
              TaakZoekenCardComponent,
              ZakenCardComponent,
              ZaakWaarschuwingenCardComponent,
              ZaakZoekenCardComponent,
            ],
          },
          add: { imports: [DashboardCardContentStubComponent] },
        });
      },
    });

    fixture = view.fixture;
    httpTestingController = TestBed.inject(HttpTestingController);

    httpTestingController
      .expectOne(DASHBOARD_CARDS_URL)
      .flush(cardInstellingen);
    httpTestingController
      .expectOne(SIGNALERING_TYPEN_URL)
      .flush(signaleringTypen);
    await waitFor(() =>
      expect(screen.getAllByRole("region")).toHaveLength(
        cardInstellingen.length,
      ),
    );
    flushAnimationFrames();

    giveNaturalHeight(DashboardCardId.MIJN_TAKEN, 200);
    giveNaturalHeight(DashboardCardId.MIJN_ZAKEN, 350);
    giveNaturalHeight(DashboardCardId.MIJN_ZAKEN_NIEUW, 400);
    giveNaturalHeight(DashboardCardId.MIJN_DOCUMENTEN_NIEUW, 250);
  }

  function flushAnimationFrames() {
    while (pendingRequestAnimationFrames.length > 0) {
      const callback = required(
        pendingRequestAnimationFrames.shift(),
        "animation frame",
      );
      callback(performance.now());
    }
  }

  function cardOf(cardId: DashboardCardId) {
    return screen.getByRole("region", {
      name: toI18nKey(`dashboard.card.${cardId}`),
    });
  }

  function minHeightOf(cardId: DashboardCardId) {
    return cardOf(cardId).style.minHeight;
  }

  function giveNaturalHeight(cardId: DashboardCardId, naturalHeight: number) {
    const card = cardOf(cardId);
    card.getBoundingClientRect = jest.fn(() => {
      const appliedMinHeight = parseFloat(card.style.minHeight) || 0;
      return { height: Math.max(naturalHeight, appliedMinHeight) } as DOMRect;
    });
  }

  function dashboardObserver() {
    return required(
      FakeResizeObserver.instances.find((observer) =>
        Array.from(observer.observed).some((element) =>
          element.classList.contains("dashboard-card"),
        ),
      ),
      "dashboard resize observer",
    );
  }

  function resizeWindow() {
    window.dispatchEvent(new Event("resize"));
    flushAnimationFrames();
  }

  async function switchToEditMode() {
    await user.click(
      screen.getByRole("switch", { name: "Dashboard aanpassen" }),
    );
    await sleep();
    flushAnimationFrames();
  }

  async function deleteCard(cardId: DashboardCardId) {
    const deletedCard = cardOf(cardId);
    await user.click(
      within(deletedCard).getByRole("button", {
        name: "actie.card.verwijderen",
      }),
    );
    await sleep();
    const request = httpTestingController.expectOne(DASHBOARD_CARD_URL);
    request.flush([]);
    await waitFor(() => expect(deletedCard).not.toBeInTheDocument());
    flushAnimationFrames();
    return request;
  }

  it("shows the content of every card that lists the signaleringen of a type", async () => {
    await setup({
      cardInstellingen: [
        ...instellingen,
        { cardId: "MIJN_TAKEN_NIEUW", column: 0, row: 2 },
      ],
      signaleringTypen: [
        "TAAK_OP_NAAM",
        "ZAAK_OP_NAAM",
        "ZAAK_DOCUMENT_TOEGEVOEGD",
      ],
    });

    for (const cardId of [
      DashboardCardId.MIJN_TAKEN_NIEUW,
      DashboardCardId.MIJN_ZAKEN_NIEUW,
      DashboardCardId.MIJN_DOCUMENTEN_NIEUW,
    ]) {
      expect(
        within(cardOf(cardId)).getByText(`content of ${cardId}`),
      ).toBeInTheDocument();
    }
  });

  it("gives every card in a row the height of the tallest card in that row", async () => {
    await setup();

    resizeWindow();

    expect(minHeightOf(DashboardCardId.MIJN_TAKEN)).toBe("350px");
    expect(minHeightOf(DashboardCardId.MIJN_ZAKEN)).toBe("350px");
    expect(minHeightOf(DashboardCardId.MIJN_ZAKEN_NIEUW)).toBe("400px");
    expect(minHeightOf(DashboardCardId.MIJN_DOCUMENTEN_NIEUW)).toBe("400px");
  });

  it("measures natural heights again instead of reusing the height a card borrowed earlier", async () => {
    await setup();
    resizeWindow();
    expect(minHeightOf(DashboardCardId.MIJN_TAKEN)).toBe("350px");

    await switchToEditMode();
    await deleteCard(DashboardCardId.MIJN_ZAKEN);

    expect(minHeightOf(DashboardCardId.MIJN_TAKEN)).toBe("250px");
  });

  it("leaves the cards their own height when they stack into a single column", async () => {
    stacked = true;
    await setup();

    resizeWindow();

    expect(minHeightOf(DashboardCardId.MIJN_TAKEN)).toBe("");
    expect(minHeightOf(DashboardCardId.MIJN_ZAKEN)).toBe("");
    expect(minHeightOf(DashboardCardId.MIJN_ZAKEN_NIEUW)).toBe("");
    expect(minHeightOf(DashboardCardId.MIJN_DOCUMENTEN_NIEUW)).toBe("");
  });

  it("drops the equalized heights when the window shrinks to a stacked layout", async () => {
    await setup();
    resizeWindow();
    expect(minHeightOf(DashboardCardId.MIJN_TAKEN)).not.toBe("");

    stacked = true;
    resizeWindow();

    expect(minHeightOf(DashboardCardId.MIJN_TAKEN)).toBe("");
    expect(minHeightOf(DashboardCardId.MIJN_ZAKEN)).toBe("");
    expect(minHeightOf(DashboardCardId.MIJN_ZAKEN_NIEUW)).toBe("");
    expect(minHeightOf(DashboardCardId.MIJN_DOCUMENTEN_NIEUW)).toBe("");
  });

  it("ignores card resizes it caused itself while the height transition is still running", async () => {
    await setup();
    jest.spyOn(performance, "now").mockReturnValue(0);
    resizeWindow();

    giveNaturalHeight(DashboardCardId.MIJN_TAKEN, 500);
    dashboardObserver().fire();
    flushAnimationFrames();

    expect(minHeightOf(DashboardCardId.MIJN_TAKEN)).toBe("350px");
  });

  it("catches up with a card that resized during the transition once it has ended", async () => {
    await setup();
    jest.spyOn(performance, "now").mockReturnValue(0);
    resizeWindow();
    const setTimeoutSpy = jest.spyOn(globalThis, "setTimeout");

    giveNaturalHeight(DashboardCardId.MIJN_TAKEN, 500);
    dashboardObserver().fire();
    dashboardObserver().fire();

    expect(setTimeoutSpy).toHaveBeenCalledTimes(1);
    const deferredSync = setTimeoutSpy.mock.calls[0][0] as () => void;
    deferredSync();
    flushAnimationFrames();

    expect(minHeightOf(DashboardCardId.MIJN_TAKEN)).toBe("500px");
    expect(minHeightOf(DashboardCardId.MIJN_ZAKEN)).toBe("500px");
  });

  it("equalizes again once the transition window has elapsed", async () => {
    await setup();
    resizeWindow();

    giveNaturalHeight(DashboardCardId.MIJN_TAKEN, 500);
    jest.spyOn(performance, "now").mockReturnValue(Date.now() + 1000);
    dashboardObserver().fire();
    flushAnimationFrames();

    expect(minHeightOf(DashboardCardId.MIJN_TAKEN)).toBe("500px");
    expect(minHeightOf(DashboardCardId.MIJN_ZAKEN)).toBe("500px");
  });

  it("stops watching a card that the user removed from the dashboard", async () => {
    await setup();
    const removedCard = cardOf(DashboardCardId.MIJN_ZAKEN);
    expect(dashboardObserver().observed).toContain(removedCard);

    await switchToEditMode();
    await deleteCard(DashboardCardId.MIJN_ZAKEN);

    expect(dashboardObserver().observed).not.toContain(removedCard);
    expect(
      screen.queryByText(
        toI18nKey(`dashboard.card.${DashboardCardId.MIJN_ZAKEN}`),
      ),
    ).toBeNull();
  });

  it("stops watching every card when the dashboard is destroyed", async () => {
    await setup();
    const observer = dashboardObserver();
    expect(observer.observed.size).toBeGreaterThan(0);

    fixture.destroy();

    expect(observer.observed.size).toBe(0);
  });

  it("places the cards the server returns, not an outdated cached copy, so the next drag does not save that copy", async () => {
    const outdated = { updatedAt: 0 };
    testQueryClient.setQueryData(
      [DASHBOARD_CARDS_URL],
      [
        { cardId: "MIJN_TAKEN", column: 0, row: 0 },
      ] satisfies GeneratedType<"RestDashboardCardInstelling">[],
      outdated,
    );
    testQueryClient.setQueryData(
      [SIGNALERING_TYPEN_URL],
      ["ZAAK_OP_NAAM", "ZAAK_DOCUMENT_TOEGEVOEGD"],
      outdated,
    );

    await setup();

    expect(cardOf(DashboardCardId.MIJN_ZAKEN)).toBeInTheDocument();
  });

  it("removes the instelling of the card the user deleted", async () => {
    await setup();
    await switchToEditMode();

    const request = await deleteCard(DashboardCardId.MIJN_ZAKEN);

    expect(request.request.method).toBe("DELETE");
    expect(request.request.body).toMatchObject({ cardId: "MIJN_ZAKEN" });
  });

  it("deletes the next card with the instellingen the server returned", async () => {
    await setup();
    await switchToEditMode();

    const deletedCard = cardOf(DashboardCardId.MIJN_ZAKEN);
    await user.click(
      within(deletedCard).getByRole("button", {
        name: "actie.card.verwijderen",
      }),
    );
    await sleep();
    httpTestingController
      .expectOne(DASHBOARD_CARD_URL)
      .flush([
        { cardId: "MIJN_TAKEN", column: 2, row: 7 },
      ] satisfies GeneratedType<"RestDashboardCardInstelling">[]);
    await waitFor(() => expect(deletedCard).not.toBeInTheDocument());
    flushAnimationFrames();

    const request = await deleteCard(DashboardCardId.MIJN_TAKEN);

    expect(request.request.body).toMatchObject({
      cardId: "MIJN_TAKEN",
      column: 2,
      row: 7,
    });
  });
});
