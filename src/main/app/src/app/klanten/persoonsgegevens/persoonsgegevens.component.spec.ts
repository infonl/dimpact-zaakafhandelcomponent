/*
 * SPDX-FileCopyrightText:  2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inputBinding, outputBinding } from "@angular/core";
import { provideTranslateService } from "@ngx-translate/core";
import { queryOptions } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { randomUUID } from "crypto";
import { fromPartial } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { PolicyService } from "../../policy/policy.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { KlantenService } from "../klanten.service";
import { PersoonsgegevensComponent } from "./persoonsgegevens.component";

const testPerson: GeneratedType<"RestPersoon"> = {
  bsn: "123456789",
  temporaryPersonId: randomUUID(),
  indicaties: [],
};

const testZaak = fromPartial<GeneratedType<"RestZaak">>({
  zaaktype: { uuid: "test-zaaktype-uuid" },
  initiatorIdentificatie: {
    temporaryPersonId: "f31b38f2-d336-431f-a045-2ce4240c6c7e",
  },
  rechten: {
    canToevoegenInitiatorPersoon: false,
    canVerwijderenInitiator: false,
  },
});

describe(PersoonsgegevensComponent.name, () => {
  const user = userEvent.setup();

  const panelHeader = () =>
    screen.getByRole("button", { name: /initiator\.panel-title/ });

  async function renderPersoonsgegevens({
    zaak = testZaak,
    fetchPersoon = () => Promise.resolve(testPerson),
    canZoeken = false,
  }: {
    zaak?: GeneratedType<"RestZaak">;
    fetchPersoon?: () => Promise<GeneratedType<"RestPersoon">>;
    canZoeken?: boolean;
  } = {}) {
    const onDelete = jest.fn();
    const readPersoon = jest.fn(() =>
      queryOptions({ queryKey: ["fakePersoon"], queryFn: fetchPersoon }),
    );
    await render(PersoonsgegevensComponent, {
      bindings: [
        inputBinding("zaak", () => zaak),
        outputBinding("delete", onDelete),
      ],
      providers: [
        provideTranslateService(),
        { provide: KlantenService, useValue: { readPersoon } },
      ],
      configureTestBed: (testBed) =>
        testQueryClient.setQueryData(
          testBed.inject(PolicyService).readBrpRechten().queryKey,
          fromPartial<GeneratedType<"RestBrpRechten">>({ canZoeken }),
        ),
    });
    await waitFor(() =>
      expect(screen.queryByRole("progressbar")).not.toBeInTheDocument(),
    );
    return { readPersoon, onDelete };
  }

  it("should call service method just once", async () => {
    const { readPersoon } = await renderPersoonsgegevens();

    expect(readPersoon).toHaveBeenCalledTimes(1);
  });

  describe("when the persoon cannot be read", () => {
    const fetchPersoon = () => Promise.reject(new Error("Person not found"));

    it("should disable expansion panel on error", async () => {
      await renderPersoonsgegevens({ fetchPersoon });

      await waitFor(() =>
        expect(panelHeader()).toHaveAttribute("aria-disabled", "true"),
      );
    });

    it("should show warning icon on error", async () => {
      await renderPersoonsgegevens({ fetchPersoon });

      expect(await screen.findByText("warning")).toBeInTheDocument();
    });
  });

  describe("zaakSpecificContactDetails prevails over persoon contact info", () => {
    async function renderExpanded(
      zaakSpecificContactDetails: GeneratedType<"ContactDetails">,
    ) {
      await renderPersoonsgegevens({
        zaak: fromPartial<GeneratedType<"RestZaak">>({
          ...testZaak,
          zaakSpecificContactDetails,
        }),
        fetchPersoon: () =>
          Promise.resolve({
            ...testPerson,
            telefoonnummer: "0201234567",
            emailadres: "persoon@example.com",
          }),
      });
      await waitFor(() =>
        expect(panelHeader()).toHaveAttribute("aria-disabled", "false"),
      );
      await user.click(panelHeader());
      expect(panelHeader()).toHaveAttribute("aria-expanded", "true");
    }

    it("should show telephoneNumber from contact details instead of persoon telefoonnummer", async () => {
      await renderExpanded({
        telephoneNumber: "0612345678",
        emailAddress: null,
      });

      expect(screen.getByText("0612345678")).toBeInTheDocument();
      expect(screen.queryByText("0201234567")).not.toBeInTheDocument();
      expect(screen.getByText("persoon@example.com")).toBeInTheDocument();
    });

    it("should show hint when telephoneNumber comes from contact details", async () => {
      await renderExpanded({
        telephoneNumber: "0612345678",
        emailAddress: null,
      });

      expect(
        screen.getByText("initiator.aanvraagspecifiek-telefoonnummer"),
      ).toBeInTheDocument();
    });

    it("should show emailAddress from contact details instead of persoon emailadres", async () => {
      await renderExpanded({
        telephoneNumber: null,
        emailAddress: "contact@example.com",
      });

      expect(screen.getByText("contact@example.com")).toBeInTheDocument();
      expect(screen.queryByText("persoon@example.com")).not.toBeInTheDocument();
      expect(screen.getByText("0201234567")).toBeInTheDocument();
    });

    it("should show hint when emailAddress comes from contact details", async () => {
      await renderExpanded({
        telephoneNumber: null,
        emailAddress: "contact@example.com",
      });

      expect(
        screen.getByText("initiator.aanvraagspecifiek-emailadres"),
      ).toBeInTheDocument();
    });
  });

  describe("the actions on the initiator", () => {
    function renderActions({
      rechten = {},
      koppelingen = { isBrpKoppelenEnabled: true },
      canZoeken = true,
    }: {
      rechten?: Partial<GeneratedType<"RestZaak">["rechten"]>;
      koppelingen?: Partial<GeneratedType<"RestBetrokkeneKoppelingen">>;
      canZoeken?: boolean;
    }) {
      return renderPersoonsgegevens({
        zaak: fromPartial<GeneratedType<"RestZaak">>({
          initiatorIdentificatie: testZaak.initiatorIdentificatie,
          zaaktype: {
            uuid: "test-zaaktype-uuid",
            zaakafhandelparameters: fromPartial<
              GeneratedType<"RestZaaktypeConfiguration">
            >({ betrokkeneKoppelingen: fromPartial(koppelingen) }),
          },
          rechten,
        }),
        canZoeken,
      });
    }

    it("offers to change the initiator to a user who may add and search a persoon", async () => {
      await renderActions({ rechten: { canToevoegenInitiatorPersoon: true } });

      expect(
        screen.getByRole("button", { name: "actie.initiator.wijzigen" }),
      ).toBeInTheDocument();
    });

    it("offers to change the initiator to a user who may add a bedrijf but not search the BRP", async () => {
      await renderActions({
        rechten: { canToevoegenInitiatorBedrijf: true },
        koppelingen: { isKvkKoppelenEnabled: true },
        canZoeken: false,
      });

      expect(
        screen.getByRole("button", { name: "actie.initiator.wijzigen" }),
      ).toBeInTheDocument();
    });

    it.each([
      {
        reason: "may not add a persoon",
        rechten: { canToevoegenInitiatorPersoon: false },
        canZoeken: true,
      },
      {
        reason: "may not search the BRP",
        rechten: { canToevoegenInitiatorPersoon: true },
        canZoeken: false,
      },
    ])(
      "does not offer to change the initiator to a user who $reason",
      async ({ rechten, canZoeken }) => {
        await renderActions({ rechten, canZoeken });

        expect(
          screen.queryByRole("button", { name: "actie.initiator.wijzigen" }),
        ).not.toBeInTheDocument();
      },
    );

    it("emits delete when a user who may remove the initiator unlinks it", async () => {
      const { onDelete } = await renderActions({
        rechten: { canVerwijderenInitiator: true },
      });
      const ontkoppelenButton = screen.getByRole("button", {
        name: "actie.ontkoppelen",
      });
      await waitFor(() => expect(ontkoppelenButton).toBeEnabled());

      await user.click(ontkoppelenButton);

      expect(onDelete).toHaveBeenCalledTimes(1);
    });

    it("does not offer to unlink the initiator to a user who may not remove it", async () => {
      await renderActions({ rechten: { canVerwijderenInitiator: false } });

      expect(
        screen.queryByRole("button", { name: "actie.ontkoppelen" }),
      ).not.toBeInTheDocument();
    });
  });
});
