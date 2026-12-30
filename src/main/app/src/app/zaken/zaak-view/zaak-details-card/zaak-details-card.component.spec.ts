/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { DeferBlockState } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { ZaakDetailsCardComponent } from "./zaak-details-card.component";

describe(ZaakDetailsCardComponent.name, () => {
  const zaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "1234",
    identificatie: "ZAAK-2026-0001",
    zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
      omschrijving: "fakeZaaktypeOmschrijving",
    }),
    indicaties: [],
    rechten: { canBehandelen: true },
    groep: {},
    vertrouwelijkheidaanduiding: "OPENBAAR",
    gerelateerdeZaken: [],
  });

  const renderCard = async (
    inputs: Partial<{
      zaak: GeneratedType<"RestZaak">;
      zaakOpschorting: GeneratedType<"RestZaakOpschorting">;
      bagObjecten: GeneratedType<"RestBagObjectGegevens">[];
      showBetrokkeneKoppelingen: boolean;
    }> = {},
  ) => {
    const on = {
      editCaseDetails: jest.fn(),
      editLocationDetails: jest.fn(),
      zaakOntkoppelen: jest.fn(),
      bagObjectVerwijderen: jest.fn(),
    };
    const { fixture } = await render(ZaakDetailsCardComponent, {
      inputs: {
        zaak,
        bagObjecten: [],
        showBetrokkeneKoppelingen: false,
        ...inputs,
      },
      on,
      providers: [provideTranslateService()],
    });
    return { ...on, fixture, user: userEvent.setup() };
  };

  // each tab label renders its mat-icon ligature before the translation key
  const tabLabels = () =>
    screen
      .getAllByRole("tab")
      .map((tab) => tab.textContent.trim().split(/\s+/).pop());

  const openTab = async (label: RegExp) => {
    await userEvent.setup().click(screen.getByRole("tab", { name: label }));
  };

  let originalResizeObserver: typeof global.ResizeObserver;

  beforeEach(() => {
    // the locatie tab renders an OpenLayers map, which observes its container
    originalResizeObserver = global.ResizeObserver;
    global.ResizeObserver = class {
      observe() {}
      unobserve() {}
      disconnect() {}
    };
  });

  afterEach(() => {
    global.ResizeObserver = originalResizeObserver;
  });

  describe("card header", () => {
    it("is a region named zaak, so that a screen reader user can tell its tabs from the tabs of a besluit", async () => {
      await renderCard();

      expect(screen.getByRole("region", { name: "zaak" })).toBeInTheDocument();
    });

    it("names the zaak by its identificatie and zaaktype", async () => {
      await renderCard();

      expect(screen.getByText("ZAAK-2026-0001")).toBeInTheDocument();
      expect(screen.getByText("fakeZaaktypeOmschrijving")).toBeInTheDocument();
    });

    it("shows the lock icon when the zaak is zaakspecifiek geautoriseerd", async () => {
      await renderCard({
        zaak: { ...zaak, isZaakspecifiekGeautoriseerd: true },
      });

      expect(screen.getByText("lock")).toBeInTheDocument();
    });

    it("labels the lock icon with the zaakspecifiek geautoriseerd translation", async () => {
      await renderCard({
        zaak: { ...zaak, isZaakspecifiekGeautoriseerd: true },
      });

      expect(
        screen.getByRole("img", {
          name: "zaak.is-zaakspecifiek-geautoriseerd",
        }),
      ).toBeInTheDocument();
    });

    it("does not show the lock icon when the zaak is not zaakspecifiek geautoriseerd", async () => {
      await renderCard({
        zaak: { ...zaak, isZaakspecifiekGeautoriseerd: false },
      });

      expect(screen.queryByText("lock")).not.toBeInTheDocument();
    });
  });

  describe("conditional tabs", () => {
    it("shows only the always-present tabs for a bare zaak", async () => {
      await renderCard();

      expect(tabLabels()).toEqual(["gegevens.algemeen", "historie"]);
    });

    it("adds the locatie tab when the zaak has a zaakgeometrie", async () => {
      await renderCard({
        zaak: {
          ...zaak,
          zaakgeometrie: fromPartial<GeneratedType<"RestGeometry">>({
            type: "POINT",
          }),
        },
      });

      expect(tabLabels()).toContain("locatie");
    });

    it("adds the gerelateerdeZaken tab when the zaak has related zaken", async () => {
      await renderCard({
        zaak: {
          ...zaak,
          gerelateerdeZaken: [
            fromPartial<GeneratedType<"RestGerelateerdeZaak">>({
              identificatie: "ZAAK-2026-0002",
              rechten: { canLezen: true },
            }),
          ],
        },
      });

      expect(tabLabels()).toContain("gerelateerde-zaken");
    });

    it("adds the medewerkers tab when the zaak is zaakspecifiek geautoriseerd", async () => {
      await renderCard({
        zaak: { ...zaak, isZaakspecifiekGeautoriseerd: true },
      });

      expect(tabLabels()).toContain("medewerkers");
    });

    it("does not add the medewerkers tab when the zaak is not zaakspecifiek geautoriseerd", async () => {
      await renderCard({
        zaak: { ...zaak, isZaakspecifiekGeautoriseerd: false },
      });

      expect(tabLabels()).not.toContain("medewerkers");
    });

    it("adds the betrokkenen tab when betrokkene koppelingen are configured", async () => {
      await renderCard({ showBetrokkeneKoppelingen: true });

      expect(tabLabels()).toContain("betrokkenen");
    });

    it("adds the bagObjecten tab when bag objecten are linked", async () => {
      await renderCard({
        bagObjecten: [
          fromPartial<GeneratedType<"RestBagObjectGegevens">>({
            bagObject: fromPartial<GeneratedType<"RestBagObject">>({
              identificatie: "fakeBagIdentificatie",
              bagObjectType: "ADRES",
              omschrijving: "fakeBagOmschrijving",
            }),
          }),
        ],
      });

      expect(tabLabels()).toContain("bag-objecten");
    });
  });
  describe("locatie tab", () => {
    const zaakOpLocatie = (wijzigenLocatie: boolean) => ({
      ...zaak,
      zaakgeometrie: fromPartial<GeneratedType<"RestGeometry">>({
        type: "POINT",
        point: { latitude: 52.1, longitude: 5.2 },
      }),
      rechten: { ...zaak.rechten, canWijzigenLocatie: wijzigenLocatie },
    });

    it("shows the coordinates of the zaakgeometrie", async () => {
      await renderCard({ zaak: zaakOpLocatie(false) });
      await openTab(/locatie/);

      expect(screen.getByText("52.1, 5.2")).toBeInTheDocument();
    });

    it("emits editLocationDetails when the user may edit the locatie", async () => {
      const { user, editLocationDetails } = await renderCard({
        zaak: zaakOpLocatie(true),
      });
      await openTab(/locatie/);
      await user.click(
        screen.getByRole("button", { name: "actie.zaak.locatie.wijzigen" }),
      );

      expect(editLocationDetails).toHaveBeenCalled();
    });

    it("offers no edit button when the user may not edit the locatie", async () => {
      await renderCard({ zaak: zaakOpLocatie(false) });
      await openTab(/locatie/);

      expect(
        screen.queryByRole("button", { name: "actie.zaak.locatie.wijzigen" }),
      ).not.toBeInTheDocument();
    });

    it("renders the map once the deferred block on the locatie tab completes", async () => {
      const { fixture } = await renderCard({ zaak: zaakOpLocatie(false) });
      await openTab(/locatie/);

      const [mapBlock] = await fixture.getDeferBlocks();
      await mapBlock.render(DeferBlockState.Complete);

      expect(screen.getByText("zaak.locatie.adres")).toBeInTheDocument();
    });
  });

  describe("wiring to the tab components", () => {
    it("passes the zaakOpschorting through to the algemeen tab", async () => {
      await renderCard({
        zaakOpschorting: fromPartial<GeneratedType<"RestZaakOpschorting">>({
          duurDagen: 5,
        }),
      });

      expect(
        screen.queryAllByText((content) =>
          content.trim().endsWith("duur-dagen-opschorting"),
        ).length,
      ).toBeGreaterThan(0);
    });

    it("re-emits editCaseDetails from the algemeen tab", async () => {
      const { user, editCaseDetails } = await renderCard({
        zaak: { ...zaak, rechten: { ...zaak.rechten, canWijzigen: true } },
      });
      await user.click(
        screen.getByRole("button", { name: "actie.zaak.wijzigen" }),
      );

      expect(editCaseDetails).toHaveBeenCalled();
    });

    it("re-emits zaakOntkoppelen from the gerelateerde zaken tab", async () => {
      const gerelateerdeZaak = fromPartial<
        GeneratedType<"RestGerelateerdeZaak">
      >({
        identificatie: "ZAAK-2026-0002",
        rechten: { canLezen: true },
        canOntkoppelen: true,
      });
      const { user, zaakOntkoppelen } = await renderCard({
        zaak: { ...zaak, gerelateerdeZaken: [gerelateerdeZaak] },
      });
      await openTab(/gerelateerde-zaken/);
      await user.click(
        screen.getByRole("button", { name: "actie.zaak.ontkoppelen" }),
      );

      expect(zaakOntkoppelen).toHaveBeenCalledWith(gerelateerdeZaak);
    });

    it("re-emits bagObjectVerwijderen from the bag objecten tab", async () => {
      const gekoppeldBagObject = fromPartial<
        GeneratedType<"RestBagObjectGegevens">
      >({
        bagObject: fromPartial<GeneratedType<"RestBagObject">>({
          identificatie: "fakeBagIdentificatie",
          bagObjectType: "ADRES",
          omschrijving: "fakeBagOmschrijving",
        }),
      });
      const { user, bagObjectVerwijderen } = await renderCard({
        bagObjecten: [gekoppeldBagObject],
      });
      await openTab(/bag-objecten/);
      await user.click(
        screen.getByRole("button", { name: "actie.bag-object.ontkoppelen" }),
      );

      expect(bagObjectVerwijderen).toHaveBeenCalledWith(gekoppeldBagObject);
    });

    it("offers no bag object ontkoppelen button when the user may not behandelen", async () => {
      await renderCard({
        zaak: { ...zaak, rechten: { ...zaak.rechten, canBehandelen: false } },
        bagObjecten: [
          fromPartial<GeneratedType<"RestBagObjectGegevens">>({
            bagObject: fromPartial<GeneratedType<"RestBagObject">>({
              identificatie: "fakeBagIdentificatie",
              bagObjectType: "ADRES",
              omschrijving: "fakeBagOmschrijving",
            }),
          }),
        ],
      });
      await openTab(/bag-objecten/);

      expect(
        screen.queryByRole("button", {
          name: "actie.bag-object.ontkoppelen",
        }),
      ).toBeNull();
    });
  });
});
