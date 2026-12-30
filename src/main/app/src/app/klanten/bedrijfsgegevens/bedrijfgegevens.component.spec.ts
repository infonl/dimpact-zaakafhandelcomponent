/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  HttpTestingController,
  TestRequest,
} from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { EMPTY } from "rxjs";
import { fromPartial, reconnectWebsocket } from "src/test-helpers";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { BetrokkeneIdentificatie } from "../../zaken/model/betrokkeneIdentificatie";
import { KlantenService } from "../klanten.service";
import { BedrijfsgegevensComponent } from "./bedrijfsgegevens.component";

function makeBedrijfsprofiel(
  overrides: Partial<GeneratedType<"RestBedrijfsprofiel">> = {},
): GeneratedType<"RestBedrijfsprofiel"> {
  return fromPartial<GeneratedType<"RestBedrijfsprofiel">>({
    totaalWerkzamePersonen: 10,
    sbiHoofdActiviteit: "Software ontwikkeling",
    sbiActiviteiten: ["Consultancy"],
    website: "https://testbedrijf.nl",
    adressen: [
      { type: "BEZOEKADRES", volledigAdres: "Teststraat 1, 1234AB Amsterdam" },
    ],
    ...overrides,
  });
}

describe(BedrijfsgegevensComponent.name, () => {
  const user = userEvent.setup();

  const betrokkeneIdentificatie = fromPartial<BetrokkeneIdentificatie>({
    type: "VN",
    kvkNummer: "12345678",
    vestigingsnummer: "12345678",
  });

  const vestigingUrl = `/rest/klanten/vestiging/${betrokkeneIdentificatie.vestigingsnummer}/${betrokkeneIdentificatie.kvkNummer}`;

  const testZaak = fromPartial<GeneratedType<"RestZaak">>({
    initiatorIdentificatie: betrokkeneIdentificatie,
    rechten: {
      canToevoegenInitiatorBedrijf: false,
      canVerwijderenInitiator: false,
    },
  });

  const testBedrijf = fromPartial<GeneratedType<"RestBedrijf">>({
    naam: "Test BV",
    vestigingsnummer: betrokkeneIdentificatie.vestigingsnummer,
    identificatieType: betrokkeneIdentificatie.type,
  });

  async function renderBedrijfsgegevens(
    zaak: Partial<GeneratedType<"RestZaak">> = {},
  ) {
    const foutAfhandelen = jest.fn().mockReturnValue(EMPTY);
    const { rerender } = await render(BedrijfsgegevensComponent, {
      inputs: { zaak: { ...testZaak, ...zaak } },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        jest
          .spyOn(testBed.inject(FoutAfhandelingService), "foutAfhandelen")
          .mockImplementation(foutAfhandelen);
        const klantenService = testBed.inject(KlantenService);
        jest.spyOn(klantenService, "readBedrijf").mockReturnValue({
          ...klantenService.readBedrijf(betrokkeneIdentificatie),
          retry: false,
        });
      },
    });
    return { rerender, foutAfhandelen };
  }

  function requestTo(url: string): Promise<TestRequest> {
    return waitFor(() => TestBed.inject(HttpTestingController).expectOne(url));
  }

  async function answerBedrijf(
    bedrijf: Partial<GeneratedType<"RestBedrijf">> = {},
  ) {
    (await requestTo(vestigingUrl)).flush({ ...testBedrijf, ...bedrijf });
    expect(
      await screen.findByRole("link", { name: "actie.bedrijf.bekijken" }),
    ).toBeInTheDocument();
  }

  describe("while loading", () => {
    it("should show a spinner", async () => {
      await renderBedrijfsgegevens();

      expect(screen.getByRole("progressbar")).toBeInTheDocument();
    });
  });

  describe("rechten", () => {
    it("should show the edit button when toevoegenInitiatorBedrijf is true", async () => {
      await renderBedrijfsgegevens({
        rechten: fromPartial({
          canToevoegenInitiatorBedrijf: true,
          canVerwijderenInitiator: false,
        }),
      });

      expect(
        screen.getByRole("button", { name: "actie.initiator.wijzigen" }),
      ).toBeInTheDocument();
    });

    it("should not show the edit button when toevoegenInitiatorBedrijf is false", async () => {
      await renderBedrijfsgegevens();

      expect(
        screen.queryByRole("button", { name: "actie.initiator.wijzigen" }),
      ).not.toBeInTheDocument();
    });

    it("should show the delete button when verwijderenInitiator is true", async () => {
      await renderBedrijfsgegevens({
        rechten: fromPartial({
          canToevoegenInitiatorBedrijf: false,
          canVerwijderenInitiator: true,
        }),
      });

      expect(
        screen.getByRole("button", { name: "actie.ontkoppelen" }),
      ).toBeInTheDocument();
    });

    it("should not show the delete button when verwijderenInitiator is false", async () => {
      await renderBedrijfsgegevens();

      expect(
        screen.queryByRole("button", { name: "actie.ontkoppelen" }),
      ).not.toBeInTheDocument();
    });
  });

  describe("on successful load", () => {
    it("should expand the panel", async () => {
      await renderBedrijfsgegevens();
      await answerBedrijf();

      expect(
        screen.getByRole("button", { expanded: true }),
      ).toBeInTheDocument();
    });

    it("should show the visit link", async () => {
      await renderBedrijfsgegevens();
      await answerBedrijf();

      expect(
        screen.getByRole("link", { name: "actie.bedrijf.bekijken" }),
      ).toBeInTheDocument();
    });
  });

  describe("type display", () => {
    it("renders the bedrijf type from bedrijfQuery data, not the identificatieType", async () => {
      await renderBedrijfsgegevens();
      await answerBedrijf({ type: "HOOFDVESTIGING" });

      expect(screen.getByText("hoofdvestiging")).toBeInTheDocument();
    });
  });

  describe("zaakSpecificContactDetails", () => {
    it("renders the zaak-specific telephoneNumber when set, overriding the bedrijf telefoonnummer", async () => {
      await renderBedrijfsgegevens({
        zaakSpecificContactDetails: {
          telephoneNumber: "0612345678",
          emailAddress: null,
        },
      });

      await answerBedrijf({ telefoonnummer: "0299123456" });

      expect(screen.getByText("0612345678")).toBeInTheDocument();
      expect(screen.queryByText("0299123456")).not.toBeInTheDocument();
    });

    it("renders the zaak-specific emailAddress when set, overriding the bedrijf emailadres", async () => {
      await renderBedrijfsgegevens({
        zaakSpecificContactDetails: {
          telephoneNumber: null,
          emailAddress: "zaak@example.com",
        },
      });

      await answerBedrijf({ emailadres: "bedrijf@example.com" });

      expect(screen.getByText("zaak@example.com")).toBeInTheDocument();
      expect(screen.queryByText("bedrijf@example.com")).not.toBeInTheDocument();
    });

    it("falls back to the bedrijf telefoonnummer and emailadres when zaakSpecificContactDetails is absent", async () => {
      await renderBedrijfsgegevens();
      await answerBedrijf({
        telefoonnummer: "0299123456",
        emailadres: "bedrijf@example.com",
      });

      expect(screen.getByText("0299123456")).toBeInTheDocument();
      expect(screen.getByText("bedrijf@example.com")).toBeInTheDocument();
    });

    it("falls back per-field to bedrijf data when only one zaak-specific contact value is set", async () => {
      await renderBedrijfsgegevens({
        zaakSpecificContactDetails: {
          telephoneNumber: "0612345678",
          emailAddress: null,
        },
      });

      await answerBedrijf({
        telefoonnummer: "0299123456",
        emailadres: "bedrijf@example.com",
      });

      expect(screen.getByText("0612345678")).toBeInTheDocument();
      expect(screen.getByText("bedrijf@example.com")).toBeInTheDocument();
    });

    it("shows the aanvraagspecifiek hint when telephoneNumber comes from contact details", async () => {
      await renderBedrijfsgegevens({
        zaakSpecificContactDetails: {
          telephoneNumber: "0612345678",
          emailAddress: null,
        },
      });

      await answerBedrijf({ telefoonnummer: "0299123456" });

      expect(
        screen.getByText("initiator.aanvraagspecifiek-telefoonnummer"),
      ).toBeInTheDocument();
    });

    it("shows the aanvraagspecifiek hint when emailAddress comes from contact details", async () => {
      await renderBedrijfsgegevens({
        zaakSpecificContactDetails: {
          telephoneNumber: null,
          emailAddress: "zaak@example.com",
        },
      });

      await answerBedrijf({ emailadres: "bedrijf@example.com" });

      expect(
        screen.getByText("initiator.aanvraagspecifiek-emailadres"),
      ).toBeInTheDocument();
    });

    it("does not show any aanvraagspecifiek hint when no zaak-specific contact details are set", async () => {
      await renderBedrijfsgegevens();
      await answerBedrijf({
        telefoonnummer: "0299123456",
        emailadres: "bedrijf@example.com",
      });

      expect(
        screen.queryByText("initiator.aanvraagspecifiek-telefoonnummer"),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByText("initiator.aanvraagspecifiek-emailadres"),
      ).not.toBeInTheDocument();
    });
  });

  describe.each([
    {
      status: 404,
      iconName: "warning",
      statusText: "Not finding the vestiging",
    },
    {
      status: 500,
      iconName: "error",
      statusText: "Error fetching the vestiging",
    },
  ])(
    "Error handling fetching vestiging",
    ({ status, iconName, statusText }) => {
      it("should display the icon", async () => {
        await renderBedrijfsgegevens();

        (await requestTo(vestigingUrl)).flush(null, { status, statusText });

        expect(await screen.findByText(iconName)).toBeInTheDocument();
      });
    },
  );

  describe("profiel ophalen", () => {
    const vestigingsprofielUrl = "/rest/klanten/vestigingsprofiel/12345678";
    const basisprofielUrl = "/rest/klanten/basisprofiel/12345678";

    async function clickProfielOphalen() {
      await user.click(
        screen.getByRole("button", { name: "bedrijf.profiel.ophalen" }),
      );
    }

    async function answerProfiel(
      url: string,
      profiel: Partial<GeneratedType<"RestBedrijfsprofiel">> = {},
    ) {
      (await requestTo(url)).flush(makeBedrijfsprofiel(profiel));
    }

    async function failProfiel(
      url: string,
      status: number,
      statusText: string,
    ) {
      (await requestTo(url)).flush(null, { status, statusText });
    }

    describe("for a vestiging", () => {
      async function renderVestiging() {
        const { foutAfhandelen } = await renderBedrijfsgegevens();
        await answerBedrijf({
          vestigingsnummer: "12345678",
          kvkNummer: "12345678",
        });
        return { foutAfhandelen };
      }

      it("fetches the vestigingsprofiel and not the basisprofiel without clicking the button", async () => {
        await renderVestiging();

        expect(await requestTo(vestigingsprofielUrl)).toBeDefined();
        TestBed.inject(HttpTestingController).expectNone(basisprofielUrl);
      });

      it("renders the bezoekadres and correspondentieadres from the vestigingsprofiel without clicking the button", async () => {
        await renderVestiging();

        await answerProfiel(vestigingsprofielUrl, {
          adressen: [
            {
              type: "CORRESPONDENTIEADRES",
              volledigAdres: "Piersonstraat 7, 7103HA Winterswijk",
            },
            {
              type: "BEZOEKADRES",
              volledigAdres: "Jaspersweg 11, 7103AV Winterswijk",
            },
          ],
        });

        expect(
          await screen.findByText("correspondentieadres"),
        ).toBeInTheDocument();
        expect(
          screen.getByText("Piersonstraat 7, 7103HA Winterswijk"),
        ).toBeInTheDocument();
        expect(screen.getByText("bezoekadres")).toBeInTheDocument();
        expect(
          screen.getByText("Jaspersweg 11, 7103AV Winterswijk"),
        ).toBeInTheDocument();
      });

      it("renders an adres with an unknown type under the general label", async () => {
        await renderVestiging();

        await answerProfiel(vestigingsprofielUrl, {
          adressen: [
            {
              type: null,
              volledigAdres: "Piersonstraat 7, 7103HA Winterswijk",
            },
          ],
        });

        expect(
          await screen.findByText("Piersonstraat 7, 7103HA Winterswijk"),
        ).toBeInTheDocument();
        expect(screen.getByText("adres")).toBeInTheDocument();
      });

      it("does not render the other profiel details before the button is clicked", async () => {
        await renderVestiging();

        await answerProfiel(vestigingsprofielUrl, {
          website: "https://test.nl",
          rsin: "123456789",
        });

        expect(await screen.findByText("bezoekadres")).toBeInTheDocument();
        expect(screen.queryByText("https://test.nl")).not.toBeInTheDocument();
        expect(screen.queryByText("123456789")).not.toBeInTheDocument();
      });

      it("shows that the bedrijf is no longer known at the KvK instead of the adressen when the vestigingsprofiel is not found", async () => {
        await renderVestiging();

        await failProfiel(vestigingsprofielUrl, 404, "fakeNotFound");

        expect(
          await screen.findByText("msg.hint.kvk.outdated"),
        ).toBeInTheDocument();
        expect(screen.getByText("adres")).toBeInTheDocument();
      });

      it("shows a KvK error instead of the adressen when fetching the vestigingsprofiel fails otherwise", async () => {
        await renderVestiging();

        await failProfiel(vestigingsprofielUrl, 403, "fakeForbidden");

        expect(
          await screen.findByText("msg.hint.kvk.other-error"),
        ).toBeInTheDocument();
        expect(screen.getByText("adres")).toBeInTheDocument();
      });

      it("shows that the adressen are being fetched while fetching the vestigingsprofiel", async () => {
        await renderVestiging();

        expect(
          await screen.findByRole("progressbar", {
            name: "bedrijf.adressen.laden",
          }),
        ).toBeInTheDocument();
      });

      it("does not show that the adressen are being fetched once the vestigingsprofiel is fetched", async () => {
        await renderVestiging();

        await answerProfiel(vestigingsprofielUrl);

        expect(await screen.findByText("bezoekadres")).toBeInTheDocument();
        expect(screen.queryByRole("progressbar")).not.toBeInTheDocument();
      });

      it("fetches the vestigingsprofiel again when the button is clicked after fetching the vestigingsprofiel failed", async () => {
        await renderVestiging();
        await failProfiel(vestigingsprofielUrl, 404, "fakeNotFound");
        expect(
          await screen.findByText("msg.hint.kvk.outdated"),
        ).toBeInTheDocument();

        await clickProfielOphalen();
        await answerProfiel(vestigingsprofielUrl);

        expect(
          await screen.findByText("Teststraat 1, 1234AB Amsterdam"),
        ).toBeInTheDocument();
        expect(
          screen.queryByText("msg.hint.kvk.outdated"),
        ).not.toBeInTheDocument();
      });

      it("shows the KvK error instead of the earlier fetched adressen when refetching the vestigingsprofiel fails", async () => {
        await renderVestiging();
        await answerProfiel(vestigingsprofielUrl);
        expect(await screen.findByText("bezoekadres")).toBeInTheDocument();

        reconnectWebsocket();
        await failProfiel(vestigingsprofielUrl, 404, "fakeNotFound");

        expect(
          await screen.findByText("msg.hint.kvk.outdated"),
        ).toBeInTheDocument();
        expect(screen.queryByText("bezoekadres")).not.toBeInTheDocument();
        expect(
          screen.queryByText("Teststraat 1, 1234AB Amsterdam"),
        ).not.toBeInTheDocument();
      });

      it("does not open the error dialog when fetching the vestigingsprofiel fails, so that it does not close open dialogs", async () => {
        const { foutAfhandelen } = await renderVestiging();

        await failProfiel(vestigingsprofielUrl, 404, "fakeNotFound");

        expect(
          await screen.findByText("msg.hint.kvk.outdated"),
        ).toBeInTheDocument();
        expect(foutAfhandelen).not.toHaveBeenCalled();
      });

      it("renders the adressen once after the button is clicked", async () => {
        await renderVestiging();
        await answerProfiel(vestigingsprofielUrl);
        expect(await screen.findByText("bezoekadres")).toBeInTheDocument();

        await clickProfielOphalen();

        expect(screen.getByText("website")).toBeInTheDocument();
        expect(
          screen.getAllByText("Teststraat 1, 1234AB Amsterdam"),
        ).toHaveLength(1);
      });

      it("renders totaalWerkzamePersonen after profiel is loaded", async () => {
        await renderVestiging();
        await clickProfielOphalen();

        await answerProfiel(vestigingsprofielUrl, {
          totaalWerkzamePersonen: 25,
        });

        expect(
          await screen.findByText("totaal-werkzame-personen"),
        ).toBeInTheDocument();
        expect(screen.getByText("25")).toBeInTheDocument();
      });

      it("renders hoofdactiviteit after profiel is loaded", async () => {
        await renderVestiging();
        await clickProfielOphalen();

        await answerProfiel(vestigingsprofielUrl, {
          sbiHoofdActiviteit: "Software",
        });

        expect(await screen.findByText("hoofdactiviteit")).toBeInTheDocument();
        expect(screen.getByText("Software")).toBeInTheDocument();
      });

      it("renders website after profiel is loaded", async () => {
        await renderVestiging();
        await clickProfielOphalen();

        await answerProfiel(vestigingsprofielUrl, {
          website: "https://test.nl",
        });

        expect(await screen.findByText("website")).toBeInTheDocument();
        expect(screen.getByText("https://test.nl")).toBeInTheDocument();
      });
    });

    describe("for a rechtspersoon", () => {
      async function renderRechtspersoon() {
        const { foutAfhandelen } = await renderBedrijfsgegevens();
        await answerBedrijf({
          type: "RECHTSPERSOON",
          identificatieType: "RSIN",
          kvkNummer: "12345678",
          vestigingsnummer: null,
          naam: "Test Rechtspersoon BV",
        });
        return { foutAfhandelen };
      }

      it("fetches the basisprofiel and not the vestigingsprofiel without clicking the button", async () => {
        await renderRechtspersoon();

        expect(await requestTo(basisprofielUrl)).toBeDefined();
        TestBed.inject(HttpTestingController).expectNone(vestigingsprofielUrl);
      });

      it("shows that the bedrijf is no longer known at the KvK instead of the adressen when the basisprofiel is not found", async () => {
        await renderRechtspersoon();

        await failProfiel(basisprofielUrl, 404, "fakeNotFound");

        expect(
          await screen.findByText("msg.hint.kvk.outdated"),
        ).toBeInTheDocument();
      });

      it("shows a KvK error instead of the adressen when fetching the basisprofiel fails otherwise", async () => {
        await renderRechtspersoon();

        await failProfiel(basisprofielUrl, 403, "fakeForbidden");

        expect(
          await screen.findByText("msg.hint.kvk.other-error"),
        ).toBeInTheDocument();
      });

      it("does not open the error dialog when fetching the basisprofiel fails, so that it does not close open dialogs", async () => {
        const { foutAfhandelen } = await renderRechtspersoon();

        await failProfiel(basisprofielUrl, 404, "fakeNotFound");

        expect(
          await screen.findByText("msg.hint.kvk.outdated"),
        ).toBeInTheDocument();
        expect(foutAfhandelen).not.toHaveBeenCalled();
      });

      it("renders the adressen from the basisprofiel without clicking the button", async () => {
        await renderRechtspersoon();

        await answerProfiel(basisprofielUrl, {
          adressen: [
            {
              type: "BEZOEKADRES",
              volledigAdres: "Jaspersweg 11, 7103AV Winterswijk",
            },
          ],
        });

        expect(await screen.findByText("bezoekadres")).toBeInTheDocument();
        expect(
          screen.getByText("Jaspersweg 11, 7103AV Winterswijk"),
        ).toBeInTheDocument();
      });

      it("renders rechtsvorm after profiel is loaded", async () => {
        await renderRechtspersoon();
        await clickProfielOphalen();

        await answerProfiel(basisprofielUrl, { rechtsvorm: "BV" });

        expect(await screen.findByText("rechtsvorm")).toBeInTheDocument();
        expect(screen.getByText("BV")).toBeInTheDocument();
      });

      it("renders uitgebreideRechtsvorm after profiel is loaded", async () => {
        await renderRechtspersoon();
        await clickProfielOphalen();

        await answerProfiel(basisprofielUrl, {
          uitgebreideRechtsvorm: "Besloten Vennootschap",
        });

        expect(
          await screen.findByText("uitgebreide-rechtsvorm"),
        ).toBeInTheDocument();
        expect(screen.getByText("Besloten Vennootschap")).toBeInTheDocument();
      });

      it("renders statutaireNaam after profiel is loaded", async () => {
        await renderRechtspersoon();
        await clickProfielOphalen();

        await answerProfiel(basisprofielUrl, {
          statutaireNaam: "Test BV Statutair",
        });

        expect(await screen.findByText("statutaire-naam")).toBeInTheDocument();
        expect(screen.getByText("Test BV Statutair")).toBeInTheDocument();
      });
    });

    describe("when initiatorIdentificatie changes after profiel is loaded", () => {
      it("hides the profiel of the previous initiator", async () => {
        const { rerender } = await renderBedrijfsgegevens();
        await answerBedrijf();
        await clickProfielOphalen();
        await answerProfiel(vestigingsprofielUrl, {
          website: "https://test.nl",
        });
        expect(await screen.findByText("https://test.nl")).toBeInTheDocument();

        await rerender({
          inputs: {
            zaak: fromPartial<GeneratedType<"RestZaak">>({
              ...testZaak,
              initiatorIdentificatie: fromPartial<BetrokkeneIdentificatie>({
                type: "VN",
                kvkNummer: "99999999",
                vestigingsnummer: "99999999",
              }),
            }),
          },
          partialUpdate: true,
        });

        expect(screen.queryByText("https://test.nl")).not.toBeInTheDocument();
      });
    });
  });
});
