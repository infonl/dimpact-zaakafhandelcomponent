/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MatSidenav } from "@angular/material/sidenav";
import { Router } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import {
  fromPartial,
  injectTestMutation,
  receiveScreenEvent,
} from "src/test-helpers";
import { mockMutationFn, sleep, testQueryClient } from "../../../../setupJest";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { PolicyService } from "../../policy/policy.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { SignaleringenService } from "../../signaleringen.service";
import { ZakenService } from "../../zaken/zaken.service";
import { ZoekenService } from "../../zoeken/zoeken.service";
import { ToolbarComponent } from "./toolbar.component";

describe(ToolbarComponent.name, () => {
  const user = userEvent.setup();

  async function renderToolbar({
    overigeRechten = {},
    werklijstRechten = {},
    configureTestBed,
  }: {
    overigeRechten?: Partial<GeneratedType<"RestOverigeRechten">>;
    werklijstRechten?: Partial<GeneratedType<"RestWerklijstRechten">>;
    configureTestBed?: (testBed: TestBed) => void;
  } = {}) {
    const zoekenSideNav = fromPartial<MatSidenav>({ open: jest.fn() });
    const { fixture } = await render(ToolbarComponent, {
      inputs: { zoekenSideNav },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        const policyService = testBed.inject(PolicyService);
        testQueryClient.setQueryData(
          testBed.inject(IdentityService).readLoggedInUser().queryKey,
          fromPartial<GeneratedType<"RestUser">>({
            username: "user-id",
            naam: "Jan Jansen",
          }),
        );
        testQueryClient.setQueryData(
          policyService.readOverigeRechten().queryKey,
          {
            canStartenZaak: false,
            canBeheren: false,
            canZoeken: false,
            ...overigeRechten,
          },
        );
        testQueryClient.setQueryData(
          policyService.readWerklijstRechten().queryKey,
          fromPartial<GeneratedType<"RestWerklijstRechten">>({
            canZakenTaken: false,
            canInbox: false,
            ...werklijstRechten,
          }),
        );
        configureTestBed?.(testBed);
      },
    });
    return { toolbar: fixture.componentInstance, zoekenSideNav };
  }

  describe("Zaak create button", () => {
    it("is enabled when no mutation is in progress", async () => {
      await renderToolbar({ overigeRechten: { canStartenZaak: true } });

      expect(
        screen.getByRole("button", { name: "Zaak toevoegen" }),
      ).toBeEnabled();
    });

    it("is disabled when createZaak mutation is in progress", async () => {
      await renderToolbar({ overigeRechten: { canStartenZaak: true } });

      injectTestMutation({
        mutationKey: TestBed.inject(ZakenService).createZaak().mutationKey,
        mutationFn: () => mockMutationFn(),
      }).mutate();

      await waitFor(() =>
        expect(
          screen.getByRole("button", { name: "Zaak toevoegen" }),
        ).toBeDisabled(),
      );
    });

    it("is not rendered when overigeRechten.startenZaak is false", async () => {
      await renderToolbar();

      expect(
        screen.queryByRole("button", { name: "Zaak toevoegen" }),
      ).not.toBeInTheDocument();
    });
  });

  describe("Navigation menus", () => {
    it("renders zaken and taken menu buttons when werklijstRechten.zakenTaken is true", async () => {
      await renderToolbar({ werklijstRechten: { canZakenTaken: true } });

      expect(
        screen.getByRole("button", { name: "Menu voor zaken" }),
      ).toBeInTheDocument();
      expect(
        screen.getByRole("button", { name: "Menu voor taken" }),
      ).toBeInTheDocument();
    });

    it("hides zaken and taken menu buttons when werklijstRechten.zakenTaken is false", async () => {
      await renderToolbar();

      expect(
        screen.queryByRole("button", { name: "Menu voor zaken" }),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "Menu voor taken" }),
      ).not.toBeInTheDocument();
    });

    it("renders inbox menu button when werklijstRechten.inbox is true", async () => {
      await renderToolbar({ werklijstRechten: { canInbox: true } });

      expect(
        screen.getByRole("button", { name: "Menu voor inboxen" }),
      ).toBeInTheDocument();
    });

    it("hides inbox menu button when werklijstRechten.inbox is false", async () => {
      await renderToolbar();

      expect(
        screen.queryByRole("button", { name: "Menu voor inboxen" }),
      ).not.toBeInTheDocument();
    });
  });

  describe("Search field", () => {
    it("is rendered when overigeRechten.zoeken is true", async () => {
      await renderToolbar({ overigeRechten: { canZoeken: true } });

      expect(
        screen.getByRole("textbox", { name: "actie.zoeken" }),
      ).toBeInTheDocument();
    });

    it("is not rendered when overigeRechten.zoeken is false", async () => {
      await renderToolbar();

      expect(
        screen.queryByRole("textbox", { name: "actie.zoeken" }),
      ).not.toBeInTheDocument();
    });

    it("shows the clear button when hasSearched is true", async () => {
      await renderToolbar({ overigeRechten: { canZoeken: true } });
      TestBed.inject(ZoekenService).hasSearched.set(true);

      const clearButton = await screen.findByRole("button", {
        name: "actie.zoekopdracht.wissen",
      });
      expect(within(clearButton).getByText("close")).toBeInTheDocument();
      expect(
        screen.getAllByRole("button", { name: "actie.zoeken" }),
      ).toHaveLength(1);
    });

    it("shows the search icon when hasSearched is false", async () => {
      await renderToolbar({ overigeRechten: { canZoeken: true } });

      const searchButtons = screen.getAllByRole("button", {
        name: "actie.zoeken",
      });
      expect(searchButtons).toHaveLength(2);
      expect(within(searchButtons[0]).getByText("search")).toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "actie.zoekopdracht.wissen" }),
      ).not.toBeInTheDocument();
    });

    it("opens the search side nav when enter is pressed in the search field", async () => {
      const { zoekenSideNav } = await renderToolbar({
        overigeRechten: { canZoeken: true },
      });

      await user.type(
        screen.getByRole("textbox", { name: "actie.zoeken" }),
        "fakeTrefwoord{Enter}",
      );

      expect(zoekenSideNav.open).toHaveBeenCalledTimes(1);
    });

    it("opens the search side nav from each search button", async () => {
      const { zoekenSideNav } = await renderToolbar({
        overigeRechten: { canZoeken: true },
      });

      const searchButtons = screen.getAllByRole("button", {
        name: "actie.zoeken",
      });
      for (const searchButton of searchButtons) {
        await user.click(searchButton);
      }

      expect(searchButtons).toHaveLength(2);
      expect(zoekenSideNav.open).toHaveBeenCalledTimes(2);
    });
  });

  describe("Admin button", () => {
    it("is rendered when overigeRechten.beheren is true", async () => {
      await renderToolbar({ overigeRechten: { canBeheren: true } });

      expect(
        screen.getByRole("button", { name: "actie.admin" }),
      ).toBeInTheDocument();
    });

    it("is not rendered when overigeRechten.beheren is false", async () => {
      await renderToolbar();

      expect(
        screen.queryByRole("button", { name: "actie.admin" }),
      ).not.toBeInTheDocument();
    });
  });

  describe("Signaleringen badge", () => {
    const LATEST_SIGNALERING_URL = "/rest/signaleringen/latest";

    afterEach(() => sessionStorage.removeItem("dashboardOpened"));

    async function respondWithLatestSignalering(
      latestSignalering: string | null,
    ) {
      TestBed.inject(HttpTestingController)
        .expectOne(LATEST_SIGNALERING_URL)
        .flush(latestSignalering);
      const { queryKey } =
        TestBed.inject(SignaleringenService).readLatestSignalering();
      await waitFor(() =>
        expect(testQueryClient.isFetching({ queryKey })).toBe(0),
      );
      await sleep();
    }

    function badge() {
      return within(
        screen.getByRole("button", { name: "Dashboard" }),
      ).getByText("!");
    }

    it("is hidden while the latest signalering is still being read", async () => {
      await renderToolbar();

      await waitFor(() => expect(badge()).not.toBeVisible());

      await respondWithLatestSignalering("2026-01-02T00:00:00Z");
    });

    it("is hidden when there is no signalering", async () => {
      await renderToolbar();

      await respondWithLatestSignalering(null);

      await waitFor(() => expect(badge()).not.toBeVisible());
    });

    it("is visible when there is a signalering and the dashboard has not been opened", async () => {
      await renderToolbar();

      await respondWithLatestSignalering("2026-01-02T00:00:00Z");

      await waitFor(() => expect(badge()).toBeVisible());
    });

    it("is visible when the latest signalering is newer than the last time the dashboard was opened", async () => {
      sessionStorage.setItem(
        "dashboardOpened",
        JSON.stringify("2026-01-01T00:00:00Z"),
      );
      await renderToolbar();

      await respondWithLatestSignalering("2026-01-02T00:00:00Z");

      await waitFor(() => expect(badge()).toBeVisible());
    });

    it("is hidden when the dashboard was opened after the latest signalering", async () => {
      sessionStorage.setItem(
        "dashboardOpened",
        JSON.stringify("2026-01-03T00:00:00Z"),
      );
      await renderToolbar();

      await respondWithLatestSignalering("2026-01-02T00:00:00Z");

      await waitFor(() => expect(badge()).not.toBeVisible());
    });

    it("appears when a new signalering arrives", async () => {
      sessionStorage.setItem(
        "dashboardOpened",
        JSON.stringify("2026-01-03T00:00:00Z"),
      );
      await renderToolbar();
      await respondWithLatestSignalering("2026-01-02T00:00:00Z");

      void receiveScreenEvent("SIGNALERINGEN", "user-id");
      await respondWithLatestSignalering("2026-01-04T00:00:00Z");

      await waitFor(() => expect(badge()).toBeVisible());
    });

    it("disappears when the dashboard is opened, even though the latest signalering stays the same", async () => {
      await renderToolbar();
      await respondWithLatestSignalering("2026-01-02T00:00:00Z");

      await waitFor(() => expect(badge()).toBeVisible());

      TestBed.inject(SignaleringenService).markDashboardOpened();

      await waitFor(() => expect(badge()).not.toBeVisible());
      TestBed.inject(HttpTestingController).expectNone(LATEST_SIGNALERING_URL);
    });
  });

  describe("User initials", () => {
    it("computes initials from each word's first letter in the user name", async () => {
      await renderToolbar();

      expect(
        screen.getByRole("button", { name: "Gebruikers profiel" }),
      ).toHaveTextContent("JJ");
    });
  });

  describe("Back button", () => {
    it("is disabled when the browser history holds no ZAC page before this one", async () => {
      await renderToolbar();

      expect(screen.getByRole("button", { name: "Terug" })).toBeDisabled();
    });

    it("is enabled when the browser history holds a ZAC page before this one", async () => {
      Object.assign(window.navigation, { canGoBack: true });
      await renderToolbar();

      expect(screen.getByRole("button", { name: "Terug" })).toBeEnabled();
    });
  });

  describe("Route active detection", () => {
    it("marks the zaken menu as active on a case detail page", async () => {
      await renderToolbar({
        werklijstRechten: { canZakenTaken: true },
        configureTestBed: (testBed) => {
          jest
            .spyOn(testBed.inject(Router), "url", "get")
            .mockReturnValue("/zaken/ZAAK-2024-001");
        },
      });

      expect(
        screen.getByRole("button", { name: "Menu voor zaken" }),
      ).toHaveClass("active");
    });

    it("does not mark the zaken menu as active on the create-zaak route", async () => {
      await renderToolbar({
        werklijstRechten: { canZakenTaken: true },
        configureTestBed: (testBed) => {
          jest
            .spyOn(testBed.inject(Router), "url", "get")
            .mockReturnValue("/zaken/create");
        },
      });

      expect(
        screen.getByRole("button", { name: "Menu voor zaken" }),
      ).not.toHaveClass("active");
    });

    it("marks the taken menu as active on a task detail page", async () => {
      await renderToolbar({
        werklijstRechten: { canZakenTaken: true },
        configureTestBed: (testBed) => {
          jest
            .spyOn(testBed.inject(Router), "url", "get")
            .mockReturnValue("/taken/task-id-123");
        },
      });

      expect(
        screen.getByRole("button", { name: "Menu voor taken" }),
      ).toHaveClass("active");
    });

    it("does not mark the taken menu as active on non-task routes", async () => {
      await renderToolbar({
        werklijstRechten: { canZakenTaken: true },
        configureTestBed: (testBed) => {
          jest
            .spyOn(testBed.inject(Router), "url", "get")
            .mockReturnValue("/zaken/werkvoorraad");
        },
      });

      expect(
        screen.getByRole("button", { name: "Menu voor taken" }),
      ).not.toHaveClass("active");
    });
  });
  describe("Uitloggen", () => {
    it("tells the error handling to leave the page alone, so that a reload does not cancel the logout", async () => {
      await renderToolbar();
      const ignoreLoggedOutErrors = jest.spyOn(
        TestBed.inject(FoutAfhandelingService),
        "ignoreLoggedOutErrors",
      );
      document.addEventListener("click", (event) => event.preventDefault(), {
        once: true,
      });

      await user.click(
        screen.getByRole("button", { name: "Gebruikers profiel" }),
      );
      await user.click(
        await screen.findByRole("menuitem", { name: /actie.uitloggen/ }),
      );

      expect(ignoreLoggedOutErrors).toHaveBeenCalledTimes(1);
    });
  });
});
