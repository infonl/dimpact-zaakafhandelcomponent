/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { Component, input } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { ActivatedRoute } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { BehaviorSubject, EMPTY } from "rxjs";
import { fromPartial, reconnectWebsocket } from "src/test-helpers";
import { sleep } from "../../../../setupJest";
import { KlantContactmomentenTabelComponent } from "../../contactmomenten/klant-contactmomenten-tabel/klant-contactmomenten-tabel.component";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { KlantZakenTabelComponent } from "../klant-zaken-tabel/klant-zaken-tabel.component";
import { BedrijfViewComponent } from "./bedrijf-view.component";

@Component({
  selector: "zac-klant-zaken-tabel",
  standalone: true,
  template: "<p>zaken of klant {{ klant().naam }}</p>",
})
class KlantZakenTabelStubComponent {
  readonly klant = input.required<GeneratedType<"RestBedrijf">>();
}

@Component({
  selector: "zac-klant-contactmomenten-tabel",
  standalone: true,
  template: "<p>contactmomenten of vestiging {{ vestigingsnummer() }}</p>",
})
class KlantContactmomentenTabelStubComponent {
  readonly vestigingsnummer =
    input.required<GeneratedType<"RestBedrijf">["vestigingsnummer"]>();
}

function makeBedrijf(
  overrides: Partial<GeneratedType<"RestBedrijf">> = {},
): GeneratedType<"RestBedrijf"> {
  return fromPartial<GeneratedType<"RestBedrijf">>({
    naam: "Test Bedrijf BV",
    kvkNummer: "12345678",
    vestigingsnummer: "000011112222",
    rsin: "123456789",
    type: "RECHTSPERSOON",
    adres: {
      type: "BEZOEKADRES",
      isAfgeschermd: false,
      volledigAdres: "Teststraat 1, 1234AB Amsterdam",
    },
    telefoonnummer: "0201234567",
    emailadres: "info@testbedrijf.nl",
    ...overrides,
  });
}

function makeBedrijfsprofiel(
  overrides: Partial<GeneratedType<"RestBedrijfsprofiel">> = {},
): GeneratedType<"RestBedrijfsprofiel"> {
  return fromPartial<GeneratedType<"RestBedrijfsprofiel">>({
    vestigingsnummer: "000011112222",
    totaalWerkzamePersonen: 12,
    sbiHoofdActiviteit: "Software ontwikkeling",
    sbiActiviteiten: ["Software ontwikkeling", "Consultancy"],
    website: "https://testbedrijf.nl",
    adressen: [
      {
        type: "BEZOEKADRES",
        volledigAdres: "Teststraat 1, 1234AB Amsterdam",
      },
    ],
    ...overrides,
  });
}

async function expectStaticText(label: string, value: string) {
  expect(await screen.findByText(label)).toBeInTheDocument();
  expect(await screen.findByText(value)).toBeInTheDocument();
}

function profielOphalenButton() {
  return screen.getByRole("button", { name: "bedrijf.profiel.ophalen" });
}

const vestigingsprofielUrl = "/rest/klanten/vestigingsprofiel/000011112222";
const basisprofielUrl = "/rest/klanten/basisprofiel/12345678";

const notFound = { status: 404, statusText: "fakeNotFound" };

async function renderBedrijf(
  bedrijf: GeneratedType<"RestBedrijf"> | null = makeBedrijf(),
) {
  const routeData = new BehaviorSubject({ bedrijf });
  await render(BedrijfViewComponent, {
    providers: [
      provideTranslateService(),
      { provide: ActivatedRoute, useValue: { data: routeData } },
    ],
    importOverrides: [
      { replace: KlantZakenTabelComponent, with: KlantZakenTabelStubComponent },
      {
        replace: KlantContactmomentenTabelComponent,
        with: KlantContactmomentenTabelStubComponent,
      },
    ],
    configureTestBed: (testBed) => {
      jest
        .spyOn(testBed.inject(FoutAfhandelingService), "foutAfhandelen")
        .mockReturnValue(EMPTY);
    },
  });
  return { routeData, user: userEvent.setup() };
}

function expectRequest(url: string) {
  return waitFor(() => TestBed.inject(HttpTestingController).expectOne(url));
}

function expectNoRequest(url: string) {
  TestBed.inject(HttpTestingController).expectNone(url);
}

async function renderWithProfiel(
  profiel = makeBedrijfsprofiel(),
  bedrijf = makeBedrijf(),
  url = vestigingsprofielUrl,
) {
  const { routeData, user } = await renderBedrijf(bedrijf);
  await user.click(profielOphalenButton());
  (await expectRequest(url)).flush(profiel);
  expect(await screen.findByText("website")).toBeInTheDocument();
  return { routeData, user };
}

describe(BedrijfViewComponent.name, () => {
  describe("bedrijfsgegevens card", () => {
    it.each([
      ["bedrijfsnaam", "Test Bedrijf BV"],
      ["kvknummer", "12345678"],
      ["vestigingsnummer", "000011112222"],
      ["telefoonnummer", "0201234567"],
      ["emailadres", "info@testbedrijf.nl"],
    ])("renders the %s of the bedrijf", async (label, value) => {
      await renderBedrijf();

      await expectStaticText(label, value);
    });

    it("renders the type through its lowercase kebab-case i18n key", async () => {
      await renderBedrijf();

      await expectStaticText("type", "rechtspersoon");
    });

    it("renders the bezoekadres and correspondentieadres from the profiel without clicking the profiel ophalen button", async () => {
      await renderBedrijf();

      (await expectRequest(vestigingsprofielUrl)).flush(
        makeBedrijfsprofiel({
          adressen: [
            {
              type: "CORRESPONDENTIEADRES",
              volledigAdres: "Postbus 12, 1000AA Amsterdam",
            },
            {
              type: "BEZOEKADRES",
              volledigAdres: "Teststraat 1A, 1234AB Amsterdam",
            },
          ],
        }),
      );

      await expectStaticText(
        "correspondentieadres",
        "Postbus 12, 1000AA Amsterdam",
      );
      await expectStaticText("bezoekadres", "Teststraat 1A, 1234AB Amsterdam");
    });

    it("shows that the bedrijf is no longer known at the KvK instead of the adressen when the profiel is not found", async () => {
      await renderBedrijf();

      (await expectRequest(vestigingsprofielUrl)).flush(null, notFound);

      await expectStaticText("adres", "msg.hint.kvk.outdated");
    });

    it("shows a KvK error instead of the adressen when fetching the profiel fails otherwise", async () => {
      await renderBedrijf();

      (await expectRequest(vestigingsprofielUrl)).flush(null, {
        status: 403,
        statusText: "fakeForbidden",
      });

      await expectStaticText("adres", "msg.hint.kvk.other-error");
    });

    it("shows that the adressen are being fetched while fetching the profiel", async () => {
      await renderBedrijf();

      expect(
        await screen.findByRole("progressbar", {
          name: "bedrijf.adressen.laden",
        }),
      ).toBeInTheDocument();
    });

    it("does not show that the adressen are being fetched once the profiel is fetched", async () => {
      await renderBedrijf();

      (await expectRequest(vestigingsprofielUrl)).flush(makeBedrijfsprofiel());

      expect(await screen.findByText("bezoekadres")).toBeInTheDocument();
      expect(screen.queryByRole("progressbar")).not.toBeInTheDocument();
    });

    it("fetches the profiel again when the profiel ophalen button is clicked after fetching the profiel failed", async () => {
      const { user } = await renderBedrijf();
      (await expectRequest(vestigingsprofielUrl)).flush(null, notFound);
      await expectStaticText("adres", "msg.hint.kvk.outdated");

      await user.click(profielOphalenButton());
      (await expectRequest(vestigingsprofielUrl)).flush(makeBedrijfsprofiel());

      await expectStaticText("bezoekadres", "Teststraat 1, 1234AB Amsterdam");
      expect(
        screen.queryByText("msg.hint.kvk.outdated"),
      ).not.toBeInTheDocument();
    });

    it("keeps the profiel ophalen button enabled when fetching the profiel again fails, so that the user can retry", async () => {
      const { user } = await renderBedrijf();
      (await expectRequest(vestigingsprofielUrl)).flush(null, notFound);
      await expectStaticText("adres", "msg.hint.kvk.outdated");

      await user.click(profielOphalenButton());
      const retry = await expectRequest(vestigingsprofielUrl);
      expect(await screen.findByRole("progressbar")).toBeInTheDocument();
      retry.flush(null, notFound);

      await expectStaticText("adres", "msg.hint.kvk.outdated");
      expect(profielOphalenButton()).toBeEnabled();
    });

    it("shows the KvK error instead of the earlier fetched adressen when refetching the profiel fails", async () => {
      await renderBedrijf();
      (await expectRequest(vestigingsprofielUrl)).flush(makeBedrijfsprofiel());
      await expectStaticText("bezoekadres", "Teststraat 1, 1234AB Amsterdam");

      reconnectWebsocket();
      (await expectRequest(vestigingsprofielUrl)).flush(null, notFound);

      await expectStaticText("adres", "msg.hint.kvk.outdated");
      expect(screen.queryByText("bezoekadres")).not.toBeInTheDocument();
      expect(
        screen.queryByText("Teststraat 1, 1234AB Amsterdam"),
      ).not.toBeInTheDocument();
    });

    it("does not open the error dialog when fetching the profiel fails, so that it does not close open dialogs", async () => {
      await renderBedrijf();

      (await expectRequest(vestigingsprofielUrl)).flush(null, notFound);

      await expectStaticText("adres", "msg.hint.kvk.outdated");
      expect(
        TestBed.inject(FoutAfhandelingService).foutAfhandelen,
      ).not.toHaveBeenCalled();
    });

    it("does not render the adres of the bedrijf, because the profiel has the complete adressen", async () => {
      await renderBedrijf();

      await expectStaticText("bedrijfsnaam", "Test Bedrijf BV");
      expect(
        screen.queryByText("Teststraat 1, 1234AB Amsterdam"),
      ).not.toBeInTheDocument();
    });
  });

  describe("kvknummer warning icon", () => {
    it("renders warning icon when kvkNummer is missing", async () => {
      await renderBedrijf(makeBedrijf({ kvkNummer: undefined }));

      await expectStaticText("kvknummer", "msg.error.kvk.unknown");
      expect(screen.getByText("warning")).toBeInTheDocument();
    });

    it("does not render warning icon when kvkNummer is present", async () => {
      await renderBedrijf(makeBedrijf({ kvkNummer: "12345678" }));

      await expectStaticText("kvknummer", "12345678");
      expect(screen.queryByText("warning")).not.toBeInTheDocument();
    });
  });

  describe("profiel ophalen button", () => {
    const vestiging = makeBedrijf({
      type: "RECHTSPERSOON",
      vestigingsnummer: "000011112222",
    });
    const rechtspersoon = makeBedrijf({
      type: "RECHTSPERSOON",
      vestigingsnummer: undefined,
      kvkNummer: "12345678",
    });

    it("is enabled when vestigingsnummer is present", async () => {
      await renderBedrijf(vestiging);

      expect(profielOphalenButton()).toBeEnabled();
    });

    it("is enabled when type is RECHTSPERSOON with kvkNummer", async () => {
      await renderBedrijf(rechtspersoon);

      expect(profielOphalenButton()).toBeEnabled();
    });

    it("is disabled when vestigingsnummer is absent and no kvkNummer", async () => {
      await renderBedrijf(
        makeBedrijf({ vestigingsnummer: undefined, kvkNummer: undefined }),
      );

      expect(profielOphalenButton()).toBeDisabled();
    });

    it("is disabled when there is no bedrijf", async () => {
      await renderBedrijf(null);

      expect(profielOphalenButton()).toBeDisabled();
    });

    it("fetches the vestigingsprofiel and not the basisprofiel without clicking the button when vestigingsnummer is present", async () => {
      await renderBedrijf(vestiging);

      await expectRequest(vestigingsprofielUrl);
      expectNoRequest(basisprofielUrl);
    });

    it("fetches the basisprofiel and not the vestigingsprofiel without clicking the button when type is RECHTSPERSOON without vestigingsnummer", async () => {
      await renderBedrijf(rechtspersoon);

      await expectRequest(basisprofielUrl);
      expectNoRequest(vestigingsprofielUrl);
    });

    it("is disabled after it is clicked", async () => {
      const { user } = await renderBedrijf();
      expect(profielOphalenButton()).toBeEnabled();

      await user.click(profielOphalenButton());

      expect(profielOphalenButton()).toBeDisabled();
    });

    it("does not fetch a profiel when the bedrijf is no vestiging and no rechtspersoon", async () => {
      await renderBedrijf(
        makeBedrijf({
          type: "NEVENVESTIGING",
          vestigingsnummer: undefined,
          kvkNummer: "12345678",
        }),
      );
      await sleep();

      expectNoRequest(vestigingsprofielUrl);
      expectNoRequest(basisprofielUrl);
    });

    describe("after navigating to another bedrijf", () => {
      async function navigateToOtherBedrijf() {
        const { routeData } = await renderWithProfiel();
        routeData.next({
          bedrijf: makeBedrijf({ vestigingsnummer: "999988887777" }),
        });
        (
          await expectRequest("/rest/klanten/vestigingsprofiel/999988887777")
        ).flush(
          makeBedrijfsprofiel({
            vestigingsnummer: "999988887777",
            website: "https://anderbedrijf.nl",
            adressen: [
              {
                type: "BEZOEKADRES",
                volledigAdres: "Anderestraat 2, 1234AB Amsterdam",
              },
            ],
          }),
        );
        await expectStaticText(
          "bezoekadres",
          "Anderestraat 2, 1234AB Amsterdam",
        );
      }

      it("hides the other profiel details of the new bedrijf until it is clicked again", async () => {
        await navigateToOtherBedrijf();

        expect(
          screen.queryByText("https://anderbedrijf.nl"),
        ).not.toBeInTheDocument();
        expect(
          screen.queryByText("https://testbedrijf.nl"),
        ).not.toBeInTheDocument();
      });

      it("is enabled again", async () => {
        await navigateToOtherBedrijf();

        expect(profielOphalenButton()).toBeEnabled();
      });
    });

    it("hides the other profiel details until it is clicked", async () => {
      await renderBedrijf();
      (await expectRequest(vestigingsprofielUrl)).flush(makeBedrijfsprofiel());

      expect(await screen.findByText("bezoekadres")).toBeInTheDocument();
      expect(
        screen.queryByText("https://testbedrijf.nl"),
      ).not.toBeInTheDocument();
      expect(screen.queryByText("rsin")).not.toBeInTheDocument();
    });
  });

  describe("profiel fields", () => {
    it("renders an adres with an unknown type under the general label", async () => {
      await renderBedrijf();
      (await expectRequest(vestigingsprofielUrl)).flush(
        makeBedrijfsprofiel({
          adressen: [
            { type: null, volledigAdres: "Teststraat 1, 1234AB Amsterdam" },
          ],
        }),
      );

      await expectStaticText("adres", "Teststraat 1, 1234AB Amsterdam");
    });

    it("renders each adres once after the profiel ophalen button is clicked", async () => {
      await renderWithProfiel();

      expect(screen.getAllByText("bezoekadres")).toHaveLength(1);
      expect(
        screen.getAllByText("Teststraat 1, 1234AB Amsterdam"),
      ).toHaveLength(1);
    });

    it.each([
      ["totaal-werkzame-personen", "12"],
      ["hoofdactiviteit", "Software ontwikkeling"],
      ["activiteiten", "Software ontwikkeling, Consultancy"],
      ["website", "https://testbedrijf.nl"],
    ])("renders %s when profiel is loaded", async (label, value) => {
      await renderWithProfiel();

      await expectStaticText(label, value);
    });
  });

  describe("rsin from profiel", () => {
    it("does not render rsin before profiel is loaded", async () => {
      await renderBedrijf();

      expect(screen.queryByText("rsin")).not.toBeInTheDocument();
    });

    it("renders rsin when profiel is loaded", async () => {
      await renderWithProfiel(makeBedrijfsprofiel({ rsin: "123456789" }));

      await expectStaticText("rsin", "123456789");
    });
  });

  describe("rechtspersoon profiel fields", () => {
    it.each([
      ["rechtsvorm", "BV"],
      ["uitgebreide-rechtsvorm", "Besloten Vennootschap"],
      ["statutaire-naam", "Test BV Statutair"],
    ])("renders %s when profiel is loaded", async (label, value) => {
      await renderWithProfiel(
        makeBedrijfsprofiel({
          rechtsvorm: "BV",
          uitgebreideRechtsvorm: "Besloten Vennootschap",
          statutaireNaam: "Test BV Statutair",
        }),
        makeBedrijf({
          vestigingsnummer: undefined,
          type: "RECHTSPERSOON",
          kvkNummer: "12345678",
        }),
        basisprofielUrl,
      );

      await expectStaticText(label, value);
    });
  });

  describe("zac-klant-zaken-tabel", () => {
    it("renders the zaken of the bedrijf when bedrijf is available", async () => {
      await renderBedrijf();

      expect(
        screen.getByText("zaken of klant Test Bedrijf BV"),
      ).toBeInTheDocument();
    });

    it("does not render when bedrijf is null", async () => {
      await renderBedrijf(null);

      expect(screen.queryByText(/^zaken of klant/)).not.toBeInTheDocument();
    });
  });

  describe("zac-klant-contactmomenten-tabel", () => {
    it("renders the contactmomenten of the vestiging when bedrijf has vestigingsnummer", async () => {
      await renderBedrijf(makeBedrijf({ vestigingsnummer: "000011112222" }));

      expect(
        screen.getByText("contactmomenten of vestiging 000011112222"),
      ).toBeInTheDocument();
    });

    it("does not render when bedrijf has no vestigingsnummer", async () => {
      await renderBedrijf(makeBedrijf({ vestigingsnummer: undefined }));

      expect(
        screen.queryByText(/^contactmomenten of vestiging/),
      ).not.toBeInTheDocument();
    });

    it("does not render when bedrijf is null", async () => {
      await renderBedrijf(null);

      expect(
        screen.queryByText(/^contactmomenten of vestiging/),
      ).not.toBeInTheDocument();
    });
  });
});
