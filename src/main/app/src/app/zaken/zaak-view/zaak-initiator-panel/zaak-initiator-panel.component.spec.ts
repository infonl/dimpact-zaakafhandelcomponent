/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideTranslateService } from "@ngx-translate/core";
import { queryOptions } from "@tanstack/angular-query-experimental";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial, required } from "src/test-helpers";
import { KlantenService } from "../../../klanten/klanten.service";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { ZaakInitiatorPanelComponent } from "./zaak-initiator-panel.component";

describe(ZaakInitiatorPanelComponent.name, () => {
  const koppelingen = fromPartial<GeneratedType<"RestBetrokkeneKoppelingen">>({
    isBrpKoppelenEnabled: true,
    isKvkKoppelenEnabled: true,
  });

  const zaakWith = (
    overrides: Partial<GeneratedType<"RestZaak">> = {},
    betrokkeneKoppelingen = koppelingen,
  ) =>
    fromPartial<GeneratedType<"RestZaak">>({
      uuid: "1234",
      indicaties: [],
      rechten: { canBehandelen: true },
      groep: {},
      vertrouwelijkheidaanduiding: "OPENBAAR",
      gerelateerdeZaken: [],
      zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
        omschrijving: "fakeZaaktypeOmschrijving",
        zaakafhandelparameters: fromPartial<
          GeneratedType<"RestZaaktypeConfiguration">
        >({ betrokkeneKoppelingen }),
      }),
      ...overrides,
    });

  const renderPanel = async (
    zaak: GeneratedType<"RestZaak">,
    hasBrpSearchRight = true,
  ) => {
    const onAddOrEdit = jest.fn();
    await render(ZaakInitiatorPanelComponent, {
      inputs: { zaak, hasBrpSearchRight },
      on: { addOrEdit: onAddOrEdit },
      providers: [provideTranslateService()],
    });
    return { onAddOrEdit };
  };

  beforeEach(() => {
    jest.spyOn(KlantenService.prototype, "readPersoon").mockReturnValue(
      queryOptions({
        queryKey: ["fakePersoon"],
        queryFn: () =>
          Promise.resolve(
            fromPartial<GeneratedType<"RestPersoon">>({
              naam: "fakePersoonNaam",
              indicaties: [],
            }),
          ),
      }) as ReturnType<KlantenService["readPersoon"]>,
    );
    jest.spyOn(KlantenService.prototype, "readBedrijf").mockReturnValue(
      queryOptions({
        queryKey: ["fakeBedrijf"],
        queryFn: () =>
          Promise.resolve(
            fromPartial<GeneratedType<"RestBedrijf">>({
              naam: "fakeBedrijfNaam",
              identificatieType: "VN",
              vestigingsnummer: "fakeVestigingsnummer",
              kvkNummer: "fakeKvkNummer",
            }),
          ),
      }) as ReturnType<KlantenService["readBedrijf"]>,
    );
  });

  describe("which initiator view is shown", () => {
    it("offers to add an initiator when no type matches and there are no contact details", async () => {
      await renderPanel(
        zaakWith({
          initiatorIdentificatie: null,
          zaakSpecificContactDetails: null,
        }),
      );

      expect(
        screen.getByRole("button", { name: /msg.zaak.geen.initiator/ }),
      ).toBeInTheDocument();
    });

    it("shows the persoonsgegevens when the initiator is identified by BSN", async () => {
      await renderPanel(
        zaakWith({
          initiatorIdentificatie: fromPartial({
            type: "BSN",
            temporaryPersonId: "fakeTemporaryPersonId",
          }),
          zaakSpecificContactDetails: null,
        }),
      );

      expect(
        await screen.findByRole("button", { name: /fakePersoonNaam/ }),
      ).toBeInTheDocument();
    });

    it("shows the bedrijfsgegevens when the initiator is identified by vestigingsnummer", async () => {
      await renderPanel(
        zaakWith({
          initiatorIdentificatie: fromPartial({
            type: "VN",
            vestigingsnummer: "fakeVestigingsnummer",
            kvkNummer: "fakeKvkNummer",
          }),
          zaakSpecificContactDetails: null,
        }),
      );

      expect(
        await screen.findByRole("button", { name: /fakeBedrijfNaam/ }),
      ).toBeInTheDocument();
    });

    it("shows the zaakspecifieke contactgegevens when the zaak has them", async () => {
      await renderPanel(
        zaakWith({
          initiatorIdentificatie: null,
          zaakSpecificContactDetails: fromPartial<
            GeneratedType<"ContactDetails">
          >({
            telephoneNumber: "0612345678",
            emailAddress: "fake@example.com",
          }),
        }),
      );

      expect(
        screen.getByRole("button", {
          name: /initiator.aanvraagspecifieke-contactgegevens/,
        }),
      ).toBeInTheDocument();
    });

    it("falls back to adding an initiator when the contactgegevens are all empty", async () => {
      await renderPanel(
        zaakWith({
          initiatorIdentificatie: null,
          zaakSpecificContactDetails: fromPartial<
            GeneratedType<"ContactDetails">
          >({ telephoneNumber: null, emailAddress: null }),
        }),
      );

      expect(
        screen.queryByRole("button", {
          name: /initiator.aanvraagspecifieke-contactgegevens/,
        }),
      ).not.toBeInTheDocument();
      expect(
        screen.getByRole("button", { name: /msg.zaak.geen.initiator/ }),
      ).toBeInTheDocument();
    });

    it("renders nothing when no koppelingen are configured and the contactgegevens are all empty", async () => {
      await renderPanel(
        zaakWith(
          {
            initiatorIdentificatie: null,
            zaakSpecificContactDetails: fromPartial<
              GeneratedType<"ContactDetails">
            >({ telephoneNumber: null, emailAddress: null }),
          },
          fromPartial<GeneratedType<"RestBetrokkeneKoppelingen">>({
            isBrpKoppelenEnabled: false,
            isKvkKoppelenEnabled: false,
          }),
        ),
      );

      expect(
        screen.queryByRole("button", {
          name: /initiator.aanvraagspecifieke-contactgegevens/,
        }),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: /msg.zaak.geen.initiator/ }),
      ).not.toBeInTheDocument();
    });
  });

  describe("what the panel reports to its parent", () => {
    const zaakWithoutInitiator = () =>
      zaakWith({
        initiatorIdentificatie: null,
        zaakSpecificContactDetails: null,
        rechten: fromPartial<GeneratedType<"RestZaakRechten">>({
          canToevoegenInitiatorPersoon: true,
          canToevoegenInitiatorBedrijf: true,
        }),
      });

    const koppelButton = () =>
      screen.queryByRole("button", { name: "actie.initiator.koppelen" });

    it("asks the parent to add an initiator when the koppel button is pressed", async () => {
      const user = userEvent.setup();
      const { onAddOrEdit } = await renderPanel(zaakWithoutInitiator());

      await user.click(required(koppelButton(), "link button"));

      expect(onAddOrEdit).toHaveBeenCalledTimes(1);
    });

    it("offers no koppel button without the right to search the BRP", async () => {
      await renderPanel(
        zaakWith({
          initiatorIdentificatie: null,
          zaakSpecificContactDetails: null,
          rechten: fromPartial<GeneratedType<"RestZaakRechten">>({
            canToevoegenInitiatorPersoon: true,
            canToevoegenInitiatorBedrijf: false,
          }),
        }),
        false,
      );

      expect(koppelButton()).not.toBeInTheDocument();
    });
  });
});
