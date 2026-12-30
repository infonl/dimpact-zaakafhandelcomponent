/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { Router } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { QueryClient } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { createQueryOptions, fromPartial, required } from "src/test-helpers";
import { IdentityService } from "../../identity/identity.service";
import { KlantenService } from "../../klanten/klanten.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZakenService } from "../zaken.service";
import { ZaakCreateKoppeling } from "./zaak-create-koppeling";
import { ZaakCreateComponent } from "./zaak-create.component";

type ZaaktypeSettings = GeneratedType<"RestZaaktypeAanmaakInstellingen">;

const cmmnZaaktype = fromPartial<ZaaktypeSettings>({
  uuid: "test-cmmn-zaaktype-1",
  omschrijving: "test-cmmn-description-1",
  vertrouwelijkheidaanduiding: "OPENBAAR",
  defaultGroepId: "test-cmmn-group-id",
  defaultBehandelaarId: "test-user-id",
});
const otherCmmnZaaktype = fromPartial<ZaaktypeSettings>({
  uuid: "test-cmmn-zaaktype-2",
  omschrijving: "test-cmmn-description-2",
  vertrouwelijkheidaanduiding: "OPENBAAR",
});
const bpmnZaaktype = fromPartial<ZaaktypeSettings>({
  uuid: "test-bpmn-zaaktype-1",
  omschrijving: "test-bpmn-description-1",
  vertrouwelijkheidaanduiding: "OPENBAAR",
  defaultGroepId: "test-bpmn-group-id",
});

const groups: GeneratedType<"RestGroup">[] = [
  { id: "test-cmmn-group-id", naam: "test group CMMN" },
  { id: "test-bpmn-group-id", naam: "test group BPMN" },
];
const testUser: GeneratedType<"RestUser"> = {
  username: "test-user-id",
  naam: "test user",
};

const fakePersoon = fromPartial<GeneratedType<"RestPersoon">>({
  identificatieType: "BSN",
  bsn: "999993896",
  temporaryPersonId: "fake-temporary-person-id",
  naam: "fakePersoonNaam",
});

describe(ZaakCreateComponent.name, () => {
  const user = userEvent.setup({ delay: null });

  const renderZaakCreate = async ({
    koppeling = null,
    zaaktypen = [cmmnZaaktype, otherCmmnZaaktype, bpmnZaaktype],
    areSettingsReadFromServer = false,
    usersByGroupId = {
      "test-cmmn-group-id": [testUser],
      "test-bpmn-group-id": [testUser],
    },
    cachedGroupIds = ["test-cmmn-group-id", "test-bpmn-group-id"],
    communicatiekanalen = ["Boeman", "Rooksignalen", "Telefoon"],
    createZaak = jest.fn().mockResolvedValue(
      fromPartial<GeneratedType<"CreateZaakResponse">>({
        identificatie: "test-zaak-uuid-123",
      }),
    ),
    prepare = () => {},
  }: {
    koppeling?: ZaakCreateKoppeling | null;
    zaaktypen?: ZaaktypeSettings[];
    areSettingsReadFromServer?: boolean;
    usersByGroupId?: Record<string, GeneratedType<"RestUser">[]>;
    cachedGroupIds?: string[];
    communicatiekanalen?: string[];
    createZaak?: jest.Mock;
    prepare?: () => void;
  } = {}) => {
    const zaakCreated = jest.fn();
    const cancelled = jest.fn();
    const { fixture, rerender } = await render(ZaakCreateComponent, {
      inputs: { koppeling },
      on: { zaakCreated, cancelled },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        const queryClient = testBed.inject(QueryClient);
        const identityService = testBed.inject(IdentityService);
        const zakenService = testBed.inject(ZakenService);

        for (const { omschrijving } of zaaktypen) {
          queryClient.setQueryData(
            identityService.listBehandelaarGroupsForZaaktype(omschrijving)
              .queryKey,
            groups,
          );
        }
        const klantenService = testBed.inject(KlantenService);
        queryClient.setQueryData(
          klantenService.getPersonenParameters().queryKey,
          [
            {
              bsn: "REQ",
              geboortedatum: "NON",
              gemeenteVanInschrijving: "NON",
              geslachtsnaam: "NON",
              huisnummer: "NON",
              postcode: "NON",
              straat: "NON",
              voornamen: "NON",
              voorvoegsel: "NON",
            },
          ],
        );
        queryClient.setQueryData(
          klantenService.listAuthorisedBrpGemeenten().queryKey,
          [],
        );
        for (const groupId of cachedGroupIds) {
          queryClient.setQueryData(
            identityService.listUsersInGroup(groupId).queryKey,
            usersByGroupId[groupId],
          );
        }
        const listUsersInGroup =
          identityService.listUsersInGroup.bind(identityService);
        jest
          .spyOn(identityService, "listUsersInGroup")
          .mockImplementation((groupId) => ({
            ...listUsersInGroup(groupId),
            queryFn: () => Promise.resolve(usersByGroupId[groupId]),
          }));

        jest
          .spyOn(zakenService, "listZaaktypesForCreationQuery")
          .mockReturnValue(
            createQueryOptions<GeneratedType<"RestZaaktypeKeuze">[]>(
              zaaktypen.map(({ uuid, omschrijving }) => ({
                uuid,
                omschrijving,
              })),
            ) as never,
          );
        if (!areSettingsReadFromServer) {
          const readZaaktypeForCreationQuery =
            zakenService.readZaaktypeForCreationQuery.bind(zakenService);
          jest
            .spyOn(zakenService, "readZaaktypeForCreationQuery")
            .mockImplementation((zaaktypeUuid) => ({
              ...readZaaktypeForCreationQuery(zaaktypeUuid),
              queryFn: () =>
                Promise.resolve(
                  zaaktypen.find(({ uuid }) => uuid === zaaktypeUuid),
                ) as Promise<ZaaktypeSettings>,
            }));
        }
        jest.spyOn(zakenService, "createZaak").mockReturnValue({
          ...zakenService.createZaak(),
          mutationFn: createZaak,
        });
        jest.spyOn(testBed.inject(Router), "navigate").mockResolvedValue(true);
        prepare();
      },
    });
    (
      await waitFor(() =>
        TestBed.inject(HttpTestingController).expectOne(
          "/rest/referentietabellen/communicatiekanaal/false",
        ),
      )
    ).flush(communicatiekanalen);
    await allReadsAreDone();

    return { fixture, rerender, createZaak, zaakCreated, cancelled };
  };

  const allReadsAreDone = () =>
    waitFor(() => expect(TestBed.inject(QueryClient).isFetching()).toBe(0));

  const zaaktypeField = () =>
    screen.getByRole("combobox", { name: /zaaktype/i });
  const groepField = () =>
    screen.getByRole("combobox", { name: /actie.zaak.toekennen.groep/ });
  const behandelaarField = () =>
    screen.getByRole("combobox", { name: /actie.zaak.toekennen.medewerker/ });
  const vertrouwelijkheidaanduidingField = () =>
    screen.getByRole("combobox", { name: /vertrouwelijkheidaanduiding/i });
  const communicatiekanaalField = () =>
    screen.getByRole("combobox", { name: /communicatiekanaal/i });
  const omschrijvingField = () =>
    screen.getByRole("textbox", { name: /omschrijving/i });
  const initiatorField = () =>
    screen.getByRole("textbox", { name: /initiator/i });
  const linkInitiatorButton = () =>
    screen.getByRole("button", { name: "actie.initiator.koppelen" });
  const unlinkInitiatorButton = () =>
    screen.getByRole("button", { name: "actie.initiator.ontkoppelen" });
  const linkBagObjectButton = () =>
    screen.getByRole("button", { name: "actie.bag-object.koppelen" });
  const sidePanelTitle = (name: string) =>
    screen.queryByRole("heading", { name });
  const submitButton = () =>
    screen.getByRole("button", { name: "actie.aanmaken" });

  const searchOptions = async (field: HTMLElement, query: string) => {
    await user.clear(field);
    await user.type(field, query);
    return screen.findAllByRole("option");
  };

  const chooseOption = async (field: HTMLElement, name: string) => {
    await user.clear(field);
    await user.click(field);
    await user.click(await screen.findByRole("option", { name }));
    await waitFor(() => expect(field).toHaveValue(name));
  };

  const chooseZaaktype = (omschrijving: string) =>
    chooseOption(zaaktypeField(), omschrijving);

  const zaaktypeSettingsAreApplied = () =>
    waitFor(() =>
      expect(vertrouwelijkheidaanduidingField()).toHaveTextContent(
        /^vertrouwelijkheidaanduiding\.openbaar$/,
      ),
    );

  const fillOtherRequiredFields = async () => {
    await user.type(omschrijvingField(), "fakeOmschrijving");
    await user.click(communicatiekanaalField());
    await user.click(
      await screen.findByRole("option", { name: "Rooksignalen" }),
    );
  };

  const answerSearch = async (url: string, resultaten: unknown[]) => {
    const request = await waitFor(() =>
      TestBed.inject(HttpTestingController).expectOne(url),
    );
    request.flush({ resultaten });
  };

  const chooseSearchResult = async (rowName: RegExp, buttonName: string) => {
    const row = await screen.findByRole("row", { name: rowName });
    await user.click(within(row).getByRole("button", { name: buttonName }));
  };

  const linkPersoon = async () => {
    await user.click(linkInitiatorButton());
    await user.type(
      await screen.findByRole("spinbutton", { name: "Bsn" }),
      "999993896",
    );
    await user.click(screen.getByRole("button", { name: "actie.zoeken" }));
    await answerSearch("/rest/klanten/personen", [fakePersoon]);
    await chooseSearchResult(/999993896/, "actie.selecteren");
    await waitFor(() =>
      expect(sidePanelTitle("actie.initiator.koppelen")).toBeNull(),
    );
  };

  const createBagObject = (identificatie: string, omschrijving: string) =>
    fromPartial<GeneratedType<"RestBagObject">>({
      identificatie,
      omschrijving,
      bagObjectType: "WOONPLAATS",
    });

  const linkBagObjecten = async (
    ...bagObjecten: GeneratedType<"RestBagObject">[]
  ) => {
    await user.click(linkBagObjectButton());
    await user.type(
      await screen.findByRole("textbox", { name: "bag-objecten" }),
      "fakeTrefwoord",
    );
    await user.click(screen.getByRole("button", { name: "actie.zoeken" }));
    await answerSearch("/rest/bag/adres", bagObjecten);
    for (const { identificatie } of bagObjecten) {
      await chooseSearchResult(
        new RegExp(required(identificatie, "identificatie")),
        "actie.koppelen",
      );
    }
    await user.click(screen.getByRole("button", { name: "actie.sluiten" }));
    await waitFor(() =>
      expect(sidePanelTitle("actie.bag-object.koppelen")).toBeNull(),
    );
  };

  const sidenavContainer = () =>
    // eslint-disable-next-line testing-library/no-node-access -- mat-sidenav-container has no role or name, so it is only reachable from the form inside it
    omschrijvingField().closest("mat-sidenav-container");

  describe("choosing a zaaktype", () => {
    describe("case type selection", () => {
      it("should handle CMMN case type selection", async () => {
        await renderZaakCreate();

        const zaaktypeOptions = await searchOptions(zaaktypeField(), "cmmn");
        expect(zaaktypeOptions).toHaveLength(2);
        await user.click(zaaktypeOptions[0]);
        expect(zaaktypeField()).toHaveValue("test-cmmn-description-1");
        await waitFor(() =>
          expect(behandelaarField()).toHaveValue("test user"),
        );

        const groepOptions = await searchOptions(groepField(), "cmmn");
        expect(groepOptions).toHaveLength(1);
        await user.click(groepOptions[0]);
        expect(groepField()).toHaveValue("test group CMMN");
        await waitFor(() => expect(behandelaarField()).toBeEnabled());

        const behandelaarOptions = await searchOptions(
          behandelaarField(),
          "test",
        );
        expect(behandelaarOptions).toHaveLength(1);
        await user.click(behandelaarOptions[0]);
        expect(behandelaarField()).toHaveValue("test user");
      });

      it("should pre-select the default groep and behandelaar of the zaaktype", async () => {
        await renderZaakCreate();

        await chooseZaaktype("test-cmmn-description-1");

        await waitFor(() =>
          expect(behandelaarField()).toHaveValue("test user"),
        );
        expect(groepField()).toHaveValue("test group CMMN");
      });

      describe("when the user switches to a zaaktype with another default behandelaar", () => {
        const caseTypeWithDefaults = (
          omschrijving: string,
          defaultGroepId: string,
          defaultBehandelaarId: string,
        ) =>
          fromPartial<ZaaktypeSettings>({
            uuid: `fake-${omschrijving}-uuid`,
            omschrijving,
            vertrouwelijkheidaanduiding: "OPENBAAR",
            defaultGroepId,
            defaultBehandelaarId,
          });

        const usersByGroupId = {
          "test-cmmn-group-id": [
            testUser,
            { username: "test-cmmn-user-id", naam: "test CMMN user" },
          ],
          "test-bpmn-group-id": [
            { username: "test-bpmn-user-id", naam: "test BPMN user" },
          ],
        };

        const switchZaaktype = async (
          newZaaktype: ZaaktypeSettings,
          cachedGroupIds: string[] = [],
        ) => {
          await renderZaakCreate({
            zaaktypen: [
              caseTypeWithDefaults(
                "test-zaaktype-a",
                "test-cmmn-group-id",
                "test-user-id",
              ),
              newZaaktype,
            ],
            usersByGroupId,
            cachedGroupIds,
          });
          await chooseZaaktype("test-zaaktype-a");
          await waitFor(() =>
            expect(behandelaarField()).toHaveValue("test user"),
          );
          await chooseZaaktype(newZaaktype.omschrijving);
        };

        it("pre-selects the default behandelaar of the new zaaktype when both have the same default groep", async () => {
          await switchZaaktype(
            caseTypeWithDefaults(
              "test-zaaktype-b",
              "test-cmmn-group-id",
              "test-cmmn-user-id",
            ),
            ["test-cmmn-group-id"],
          );

          await waitFor(() =>
            expect(behandelaarField()).toHaveValue("test CMMN user"),
          );
        });

        it("pre-selects the default behandelaar of the new zaaktype from the members of its own default groep", async () => {
          await switchZaaktype(
            caseTypeWithDefaults(
              "test-zaaktype-b",
              "test-bpmn-group-id",
              "test-bpmn-user-id",
            ),
          );

          await waitFor(() =>
            expect(behandelaarField()).toHaveValue("test BPMN user"),
          );
        });

        it("leaves the behandelaar empty when the default behandelaar of the new zaaktype is only a member of the previous groep", async () => {
          await switchZaaktype(
            caseTypeWithDefaults(
              "test-zaaktype-b",
              "test-bpmn-group-id",
              "test-cmmn-user-id",
            ),
          );

          await waitFor(() => expect(behandelaarField()).toHaveValue(""));
          expect(groepField()).toHaveValue("test group BPMN");
          await user.click(behandelaarField());
          expect(
            await screen.findByRole("option", { name: "test BPMN user" }),
          ).toBeInTheDocument();
          expect(behandelaarField()).toHaveValue("");
        });
      });

      it("should keep the groep and behandelaar that the user picked when they are read again", async () => {
        await renderZaakCreate();
        await chooseZaaktype("test-cmmn-description-1");
        await waitFor(() =>
          expect(behandelaarField()).toHaveValue("test user"),
        );
        await chooseOption(groepField(), "test group BPMN");
        await waitFor(() =>
          expect(behandelaarField()).toHaveValue("test user"),
        );
        await user.clear(behandelaarField());

        const queryClient = TestBed.inject(QueryClient);
        const identityService = TestBed.inject(IdentityService);
        queryClient.setQueryData(
          identityService.listBehandelaarGroupsForZaaktype(
            "test-cmmn-description-1",
          ).queryKey,
          [...groups, { id: "test-new-group-id", naam: "test new group" }],
        );
        queryClient.setQueryData(
          identityService.listUsersInGroup("test-bpmn-group-id").queryKey,
          [testUser, { username: "test-new-user-id", naam: "test new user" }],
        );

        await user.click(groepField());
        expect(
          await screen.findByRole("option", { name: "test new group" }),
        ).toBeInTheDocument();
        await user.click(behandelaarField());
        expect(
          await screen.findByRole("option", { name: "test new user" }),
        ).toBeInTheDocument();
        expect(groepField()).toHaveValue("test group BPMN");
        expect(behandelaarField()).toHaveValue("");
      });

      it("keeps the vertrouwelijkheidaanduiding of the picked zaaktype while the user types in the zaaktype field", async () => {
        await renderZaakCreate();
        await chooseZaaktype("test-cmmn-description-1");
        await zaaktypeSettingsAreApplied();

        await searchOptions(zaaktypeField(), "bpmn");

        expect(zaaktypeField()).toHaveValue("bpmn");
        expect(vertrouwelijkheidaanduidingField()).toHaveTextContent(
          /^vertrouwelijkheidaanduiding\.openbaar$/,
        );
      });

      it("keeps offering the users of the picked groep while the user types in the groep field", async () => {
        await renderZaakCreate();
        await chooseZaaktype("test-cmmn-description-1");
        await waitFor(() =>
          expect(behandelaarField()).toHaveValue("test user"),
        );

        await user.type(groepField(), "{Backspace}");
        expect(groepField()).toHaveValue("test group CMM");
        await user.click(behandelaarField());

        expect(
          await screen.findByRole("option", { name: "test user" }),
        ).toBeInTheDocument();
      });

      it("should handle BPMN case type selection", async () => {
        await renderZaakCreate();

        const zaaktypeOptions = await searchOptions(zaaktypeField(), "bpmn");
        expect(zaaktypeOptions).toHaveLength(1);
        await user.click(zaaktypeOptions[0]);
        expect(zaaktypeField()).toHaveValue("test-bpmn-description-1");
        await waitFor(() =>
          expect(groepField()).toHaveValue("test group BPMN"),
        );

        const groepOptions = await searchOptions(groepField(), "bpmn");
        expect(groepOptions).toHaveLength(1);
        await user.click(groepOptions[0]);
        expect(groepField()).toHaveValue("test group BPMN");

        await waitFor(() => expect(behandelaarField()).toBeEnabled());
      });

      it("should set the confidentiality notice", async () => {
        await renderZaakCreate();
        expect(vertrouwelijkheidaanduidingField()).not.toHaveTextContent(
          "openbaar",
        );

        await chooseZaaktype("test-cmmn-description-1");

        await waitFor(() =>
          expect(vertrouwelijkheidaanduidingField()).toHaveTextContent(
            /^vertrouwelijkheidaanduiding\.openbaar$/,
          ),
        );
      });

      it("should fill all fields and submit", async () => {
        const { createZaak } = await renderZaakCreate();
        expect(submitButton()).toBeDisabled();

        await chooseZaaktype("test-cmmn-description-1");
        await waitFor(() =>
          expect(behandelaarField()).toHaveValue("test user"),
        );
        await fillOtherRequiredFields();
        expect(omschrijvingField()).toHaveValue("fakeOmschrijving");
        expect(communicatiekanaalField()).toHaveTextContent(/^Rooksignalen$/);
        expect(submitButton()).toBeEnabled();
        await user.click(submitButton());

        await waitFor(() =>
          expect(TestBed.inject(Router).navigate).toHaveBeenCalledWith([
            "/zaken/",
            "test-zaak-uuid-123",
          ]),
        );
        expect(createZaak).toHaveBeenCalledWith(
          expect.objectContaining({
            zaak: expect.objectContaining({
              zaaktype: { uuid: "test-cmmn-zaaktype-1" },
              omschrijving: "fakeOmschrijving",
              communicatiekanaal: "Rooksignalen",
            }),
          }),
          expect.anything(),
        );
      });
    });
  });

  it("insets the form as a page", async () => {
    await renderZaakCreate();

    expect(sidenavContainer()).toHaveClass("p-2");
  });

  it("does not repeat the page title, because the page header above the breadcrumbs shows it", async () => {
    await renderZaakCreate();

    expect(
      screen.queryByRole("heading", { name: "actie.zaak.aanmaken" }),
    ).not.toBeInTheDocument();
  });

  describe("communication channel", () => {
    it("pre-selects the default channel when it is present in the list", async () => {
      await renderZaakCreate({
        communicatiekanalen: ["Telefoon", ZaakCreateComponent.DEFAULT_CHANNEL],
      });

      await waitFor(() =>
        expect(communicatiekanaalField()).toHaveTextContent(
          ZaakCreateComponent.DEFAULT_CHANNEL,
        ),
      );
    });

    it("leaves the channel empty when the default channel is not in the list, so that the user has to pick one before submitting", async () => {
      await renderZaakCreate({ communicatiekanalen: ["Telefoon"] });
      await chooseZaaktype("test-cmmn-description-1");
      await waitFor(() => expect(groepField()).toHaveValue("test group CMMN"));
      await user.type(omschrijvingField(), "fakeOmschrijving");

      await user.click(communicatiekanaalField());
      const telefoonOption = await screen.findByRole("option", {
        name: "Telefoon",
      });
      expect(telefoonOption).toHaveAttribute("aria-selected", "false");
      expect(submitButton()).toBeDisabled();

      await user.click(telefoonOption);
      expect(submitButton()).toBeEnabled();
    });
  });

  describe("cancel button", () => {
    it("goes back to the previous page when cancel button is clicked", async () => {
      Object.assign(window.navigation, { canGoBack: true });
      jest.spyOn(history, "back").mockImplementation(() => {});
      await renderZaakCreate();

      await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

      expect(history.back).toHaveBeenCalled();
    });
  });

  describe("initiator button", () => {
    const renderWithInitiatorAllowed = async () => {
      const view = await renderZaakCreate({
        zaaktypen: [
          {
            ...cmmnZaaktype,
            isBrpKoppelenEnabled: true,
            isKvkKoppelenEnabled: true,
          },
        ],
      });
      await chooseZaaktype("test-cmmn-description-1");
      await zaaktypeSettingsAreApplied();
      return view;
    };

    it("is named after linking an initiator while no initiator is set, so that a screen reader user can find it", async () => {
      await renderWithInitiatorAllowed();

      expect(linkInitiatorButton()).toBeEnabled();
    });

    it("is named after unlinking the initiator once an initiator is set", async () => {
      await renderWithInitiatorAllowed();

      await linkPersoon();

      expect(unlinkInitiatorButton()).toBeEnabled();
    });

    it("clears the initiator when the user unlinks it", async () => {
      await renderWithInitiatorAllowed();
      await linkPersoon();
      expect(screen.getByText("fakePersoonNaam")).toBeInTheDocument();

      await user.click(unlinkInitiatorButton());

      expect(linkInitiatorButton()).toBeEnabled();
      expect(screen.queryByText("fakePersoonNaam")).not.toBeInTheDocument();
    });

    it("opens the side panel to choose an initiator", async () => {
      await renderWithInitiatorAllowed();
      expect(sidePanelTitle("actie.initiator.koppelen")).toBeNull();

      await user.click(linkInitiatorButton());

      await waitFor(() =>
        expect(sidePanelTitle("actie.initiator.koppelen")).toBeVisible(),
      );
    });

    it("closes the side panel once a person is chosen, and creates the zaak with that person as initiator", async () => {
      const { createZaak } = await renderWithInitiatorAllowed();

      await linkPersoon();
      expect(screen.getByText("fakePersoonNaam")).toBeInTheDocument();
      await fillOtherRequiredFields();
      await user.click(submitButton());

      await waitFor(() =>
        expect(createZaak).toHaveBeenCalledWith(
          expect.objectContaining({
            zaak: expect.objectContaining({
              initiatorIdentificatie: expect.objectContaining({
                type: "BSN",
                bsn: "999993896",
                temporaryPersonId: "fake-temporary-person-id",
              }),
            }),
          }),
          expect.anything(),
        ),
      );
    });

    it("says why a company without any identification cannot be chosen, and keeps the side panel open to choose another", async () => {
      await renderWithInitiatorAllowed();
      await user.click(linkInitiatorButton());
      await user.click(
        await screen.findByRole("tab", { name: /betrokkene\.bedrijf/ }),
      );
      await user.type(
        await screen.findByRole("spinbutton", { name: "Kvknummer" }),
        "12345678",
      );
      await user.click(screen.getByRole("button", { name: "actie.zoeken" }));
      await answerSearch("/rest/klanten/bedrijven", [
        fromPartial<GeneratedType<"RestBedrijf">>({
          naam: "fakeBedrijfNaam",
          kvkNummer: "12345678",
        }),
      ]);

      await chooseSearchResult(/fakeBedrijfNaam/, "actie.selecteren");

      expect(
        await screen.findByText("msg.error.bedrijf.geen.identificatie"),
      ).toBeInTheDocument();
      expect(linkInitiatorButton()).toBeEnabled();
      expect(sidePanelTitle("actie.initiator.koppelen")).toBeVisible();
    });
  });

  describe("BAG object button", () => {
    it("opens the side panel to choose BAG objects", async () => {
      await renderZaakCreate();
      expect(sidePanelTitle("actie.bag-object.koppelen")).toBeNull();

      await user.click(linkBagObjectButton());

      await waitFor(() =>
        expect(sidePanelTitle("actie.bag-object.koppelen")).toBeVisible(),
      );
    });

    it("creates the zaak with the linked BAG objects", async () => {
      const bagObject = createBagObject("fakeBagId1", "Teststraat 1");
      const { createZaak } = await renderZaakCreate();
      await chooseZaaktype("test-cmmn-description-1");
      await waitFor(() => expect(groepField()).toHaveValue("test group CMMN"));
      await fillOtherRequiredFields();
      await linkBagObjecten(bagObject);

      await user.click(submitButton());

      await waitFor(() =>
        expect(createZaak).toHaveBeenCalledWith(
          expect.objectContaining({ bagObjecten: [bagObject] }),
          expect.anything(),
        ),
      );
    });

    it("clears the BAG objects when the user removes them, and creates the zaak without them", async () => {
      const { createZaak } = await renderZaakCreate();
      await chooseZaaktype("test-cmmn-description-1");
      await waitFor(() => expect(groepField()).toHaveValue("test group CMMN"));
      await fillOtherRequiredFields();
      await linkBagObjecten(createBagObject("fakeBagId1", "Teststraat 1"));
      expect(screen.getByText("Teststraat 1")).toBeInTheDocument();

      await user.click(screen.getByRole("button", { name: "actie.wissen" }));

      expect(linkBagObjectButton()).toBeEnabled();
      expect(screen.queryByText("Teststraat 1")).not.toBeInTheDocument();
      await user.click(submitButton());
      await waitFor(() =>
        expect(createZaak).toHaveBeenCalledWith(
          expect.objectContaining({ bagObjecten: [] }),
          expect.anything(),
        ),
      );
    });

    it("shows the omschrijving of every linked BAG object when they fit in 100 characters", async () => {
      await renderZaakCreate();

      await linkBagObjecten(
        createBagObject("fakeBagId1", "Straat 1"),
        createBagObject("fakeBagId2", "Straat 2"),
      );

      expect(screen.getByText("Straat 1 | Straat 2")).toBeInTheDocument();
    });

    it("shows how many BAG objects are linked when their omschrijvingen do not fit in 100 characters", async () => {
      await renderZaakCreate();

      await linkBagObjecten(
        createBagObject("fakeBagId1", "A".repeat(60)),
        createBagObject("fakeBagId2", "A".repeat(60)),
      );

      expect(
        screen.getByText("msg.aantal.bag-objecten.geselecteerd"),
      ).toBeInTheDocument();
    });
  });

  describe("letting the user add an initiator", () => {
    const chooseZaaktypeWithKoppelingen = async (
      koppelingen: Pick<
        ZaaktypeSettings,
        "isBrpKoppelenEnabled" | "isKvkKoppelenEnabled"
      >,
    ) => {
      await renderZaakCreate({
        zaaktypen: [{ ...cmmnZaaktype, ...koppelingen }],
      });
      await chooseZaaktype("test-cmmn-description-1");
      await zaaktypeSettingsAreApplied();
    };

    it("is not possible when both brpKoppelen and kvkKoppelen are false", async () => {
      await chooseZaaktypeWithKoppelingen({
        isBrpKoppelenEnabled: false,
        isKvkKoppelenEnabled: false,
      });

      expect(linkInitiatorButton()).toBeDisabled();
    });

    it("is not possible when no zaaktype is chosen", async () => {
      await renderZaakCreate();

      expect(linkInitiatorButton()).toBeDisabled();
    });

    it("is possible when brpKoppelen is enabled", async () => {
      await chooseZaaktypeWithKoppelingen({
        isBrpKoppelenEnabled: true,
        isKvkKoppelenEnabled: false,
      });

      expect(linkInitiatorButton()).toBeEnabled();
    });

    it("is possible when kvkKoppelen is enabled", async () => {
      await chooseZaaktypeWithKoppelingen({
        isBrpKoppelenEnabled: false,
        isKvkKoppelenEnabled: true,
      });

      expect(linkInitiatorButton()).toBeEnabled();
    });
  });

  describe("when the settings of the chosen zaaktype arrive from the server", () => {
    const cmmnSettings = fromPartial<ZaaktypeSettings>({
      uuid: "test-cmmn-zaaktype-1",
      omschrijving: "test-cmmn-description-1",
      vertrouwelijkheidaanduiding: "OPENBAAR",
      defaultGroepId: "test-cmmn-group-id",
      defaultBehandelaarId: "test-user-id",
      isBrpKoppelenEnabled: true,
      isKvkKoppelenEnabled: false,
    });
    const bpmnSettings = fromPartial<ZaaktypeSettings>({
      uuid: "test-bpmn-zaaktype-1",
      omschrijving: "test-bpmn-description-1",
      vertrouwelijkheidaanduiding: "VERTROUWELIJK",
      defaultGroepId: "test-bpmn-group-id",
      isBrpKoppelenEnabled: false,
      isKvkKoppelenEnabled: false,
    });

    const settingsRequest = (zaaktypeUuid: string) =>
      waitFor(() =>
        TestBed.inject(HttpTestingController).expectOne(
          `/rest/zaaktypen/${zaaktypeUuid}`,
        ),
      );

    const answer = async (zaaktypeUuid: string, settings: ZaaktypeSettings) => {
      (await settingsRequest(zaaktypeUuid)).flush(settings);
    };

    const renderWithSettingsFromServer = () =>
      renderZaakCreate({ areSettingsReadFromServer: true });

    it("shows the vertrouwelijkheidaanduiding, the default groep and the default behandelaar of the zaaktype", async () => {
      await renderWithSettingsFromServer();
      await chooseZaaktype("test-cmmn-description-1");
      await answer("test-cmmn-zaaktype-1", cmmnSettings);

      await waitFor(() => expect(behandelaarField()).toHaveValue("test user"));
      expect(groepField()).toHaveValue("test group CMMN");
      expect(vertrouwelijkheidaanduidingField()).toHaveTextContent(
        "vertrouwelijkheidaanduiding.openbaar",
      );
    });

    it("cannot be submitted while the settings of the chosen zaaktype have not arrived", async () => {
      await renderWithSettingsFromServer();
      await chooseZaaktype("test-cmmn-description-1");
      await answer("test-cmmn-zaaktype-1", cmmnSettings);
      await fillOtherRequiredFields();
      await waitFor(() => expect(submitButton()).toBeEnabled());

      await chooseZaaktype("test-bpmn-description-1");
      const request = await settingsRequest("test-bpmn-zaaktype-1");

      expect(submitButton()).toBeDisabled();

      request.flush(bpmnSettings);

      await waitFor(() => expect(submitButton()).toBeEnabled());
    });

    it("applies only the settings of the zaaktype that is still chosen when the user switches before the first settings arrive", async () => {
      await renderWithSettingsFromServer();
      await chooseZaaktype("test-cmmn-description-1");
      const cmmnRequest = await settingsRequest("test-cmmn-zaaktype-1");
      await chooseZaaktype("test-bpmn-description-1");
      await answer("test-bpmn-zaaktype-1", bpmnSettings);
      await waitFor(() => expect(groepField()).toHaveValue("test group BPMN"));

      cmmnRequest.flush(cmmnSettings);
      await allReadsAreDone();

      expect(zaaktypeField()).toHaveValue("test-bpmn-description-1");
      expect(groepField()).toHaveValue("test group BPMN");
      expect(vertrouwelijkheidaanduidingField()).toHaveTextContent(
        "vertrouwelijkheidaanduiding.vertrouwelijk",
      );
    });

    it("applies the settings of the new zaaktype when the user changes the zaaktype", async () => {
      await renderWithSettingsFromServer();
      await chooseZaaktype("test-cmmn-description-1");
      await answer("test-cmmn-zaaktype-1", cmmnSettings);
      await waitFor(() => expect(groepField()).toHaveValue("test group CMMN"));

      await chooseZaaktype("test-bpmn-description-1");
      await answer("test-bpmn-zaaktype-1", bpmnSettings);

      await waitFor(() => expect(groepField()).toHaveValue("test group BPMN"));
      expect(vertrouwelijkheidaanduidingField()).toHaveTextContent(
        "vertrouwelijkheidaanduiding.vertrouwelijk",
      );
    });

    it("removes the initiator and does not let the user add one when the new zaaktype has neither the KVK nor the BRP koppeling", async () => {
      const settingsWithoutKoppelingen: ZaaktypeSettings = {
        ...bpmnSettings,
        omschrijving: "test-cmmn-description-1 without koppelingen",
      };
      await renderZaakCreate({
        zaaktypen: [cmmnSettings, settingsWithoutKoppelingen],
        areSettingsReadFromServer: true,
      });
      await chooseZaaktype("test-cmmn-description-1");
      await answer("test-cmmn-zaaktype-1", cmmnSettings);
      await zaaktypeSettingsAreApplied();
      await linkPersoon();
      expect(screen.getByText("fakePersoonNaam")).toBeInTheDocument();
      expect(initiatorField()).toBeEnabled();

      await user.click(zaaktypeField());
      await user.click(
        await screen.findByRole("option", {
          name: "test-cmmn-description-1 without koppelingen",
        }),
      );
      const request = await settingsRequest("test-bpmn-zaaktype-1");
      expect(screen.getByText("fakePersoonNaam")).toBeInTheDocument();
      request.flush(settingsWithoutKoppelingen);

      await waitFor(() =>
        expect(screen.queryByText("fakePersoonNaam")).not.toBeInTheDocument(),
      );
      expect(initiatorField()).toBeDisabled();
      expect(linkInitiatorButton()).toBeDisabled();
    });

    it("creates the zaak with only the uuid of the chosen zaaktype", async () => {
      const { createZaak } = await renderWithSettingsFromServer();
      await chooseZaaktype("test-cmmn-description-1");
      await answer("test-cmmn-zaaktype-1", cmmnSettings);
      await fillOtherRequiredFields();
      await waitFor(() => expect(submitButton()).toBeEnabled());

      await user.click(submitButton());

      await waitFor(() =>
        expect(createZaak).toHaveBeenCalledWith(
          expect.objectContaining({
            zaak: expect.objectContaining({
              zaaktype: { uuid: "test-cmmn-zaaktype-1" },
            }),
          }),
          expect.anything(),
        ),
      );
    });
  });

  describe("creating a zaak that is linked to the current zaak", () => {
    const deelzaaktype = fromPartial<ZaaktypeSettings>({
      uuid: "fake-deelzaaktype-uuid",
      omschrijving: "fakeDeelzaaktype",
      vertrouwelijkheidaanduiding: "OPENBAAR",
      defaultGroepId: "test-cmmn-group-id",
      isBrpKoppelenEnabled: true,
      isKvkKoppelenEnabled: false,
    });
    const otherZaaktype: ZaaktypeSettings = {
      ...deelzaaktype,
      uuid: "fake-other-zaaktype-uuid",
      omschrijving: "fakeOtherZaaktype",
    };

    const createCurrentZaak = (
      fields: Partial<GeneratedType<"RestZaak">> = {},
    ) =>
      fromPartial<GeneratedType<"RestZaak">>({
        uuid: "fake-current-zaak-uuid",
        identificatie: "ZAAK-2026-001",
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
          uuid: "fake-current-zaaktype-uuid",
          zaaktypeRelaties: [
            { zaaktypeUuid: "fake-deelzaaktype-uuid", relatieType: "DEELZAAK" },
            {
              zaaktypeUuid: "fake-not-startable-zaaktype-uuid",
              relatieType: "DEELZAAK",
            },
          ],
        }),
        ...fields,
      });

    const personInitiator = fromPartial<
      GeneratedType<"BetrokkeneIdentificatie">
    >({
      type: "BSN",
      bsn: "999993896",
      temporaryPersonId: "fake-temporary-person-id",
    });

    const klantQueryOptions = (klant: unknown) =>
      ({
        ...createQueryOptions(klant),
        queryKey: ["fake-klant"],
      }) as never;

    const mockPersoonNaam = (naam: string) =>
      jest
        .spyOn(TestBed.inject(KlantenService), "readPersoon")
        .mockReturnValue(
          klantQueryOptions(
            fromPartial<GeneratedType<"RestPersoon">>({ naam }),
          ),
        );

    const renderLinked = (
      koppeling: ZaakCreateKoppeling,
      options: Pick<
        NonNullable<Parameters<typeof renderZaakCreate>[0]>,
        "createZaak" | "prepare" | "zaaktypen"
      > = {},
    ) =>
      renderZaakCreate({
        koppeling,
        zaaktypen: [deelzaaktype, otherZaaktype],
        ...options,
      });

    const offeredZaaktypen = async () => {
      await user.click(zaaktypeField());
      return screen
        .queryAllByRole("option")
        .map((option) => option.textContent.trim());
    };

    const chooseZaaktypeAndSubmit = async (omschrijving: string) => {
      await chooseZaaktype(omschrijving);
      await waitFor(() => expect(groepField()).toHaveValue("test group CMMN"));
      await fillOtherRequiredFields();
      await user.click(submitButton());
    };

    it("shows the form as a section without the page title", async () => {
      await renderLinked({
        zaak: createCurrentZaak(),
        relatieType: "GERELATEERD",
      });

      expect(
        screen.getByRole("heading", { level: 2, name: "actie.zaak.aanmaken" }),
      ).toBeInTheDocument();
      expect(
        screen.queryByRole("heading", { level: 1 }),
      ).not.toBeInTheDocument();
    });

    it("does not inset the form, so that it lines up with the fields above it in the sidebar", async () => {
      await renderLinked({
        zaak: createCurrentZaak(),
        relatieType: "GERELATEERD",
      });

      expect(sidenavContainer()).not.toHaveClass("p-2");
    });

    it("offers every zaaktype the employee may start for a gerelateerde zaak", async () => {
      await renderLinked({
        zaak: createCurrentZaak(),
        relatieType: "GERELATEERD",
      });

      expect(await offeredZaaktypen()).toEqual([
        "fakeDeelzaaktype",
        "fakeOtherZaaktype",
      ]);
    });

    it("offers only the deelzaaktypen of the current zaaktype that the employee may start for a deelzaak", async () => {
      await renderLinked({
        zaak: createCurrentZaak(),
        relatieType: "DEELZAAK",
      });

      expect(await offeredZaaktypen()).toEqual(["fakeDeelzaaktype"]);
    });

    it("offers no zaaktypen for a deelzaak when the current zaaktype has no deelzaaktype the employee may start", async () => {
      await renderLinked({
        zaak: createCurrentZaak({
          zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
            uuid: "fake-current-zaaktype-uuid",
            zaaktypeRelaties: [
              {
                zaaktypeUuid: "fake-not-startable-zaaktype-uuid",
                relatieType: "DEELZAAK",
              },
            ],
          }),
        }),
        relatieType: "DEELZAAK",
      });

      expect(await offeredZaaktypen()).toEqual([]);
    });

    it("applies the settings of the deelzaaktype that is chosen for a deelzaak", async () => {
      await renderLinked({
        zaak: createCurrentZaak(),
        relatieType: "DEELZAAK",
      });

      await chooseZaaktype("fakeDeelzaaktype");

      await waitFor(() => expect(groepField()).toHaveValue("test group CMMN"));
      expect(
        TestBed.inject(ZakenService).readZaaktypeForCreationQuery,
      ).toHaveBeenCalledWith("fake-deelzaaktype-uuid");
    });

    it("clears the chosen zaaktype when the relation changes to one that does not offer it", async () => {
      const zaak = createCurrentZaak();
      const { rerender } = await renderLinked({
        zaak,
        relatieType: "GERELATEERD",
      });
      await chooseZaaktype("fakeOtherZaaktype");

      await rerender({
        inputs: { koppeling: { zaak, relatieType: "DEELZAAK" } },
        partialUpdate: true,
      });

      await waitFor(() => expect(zaaktypeField()).toHaveValue(""));
    });

    it("keeps the chosen zaaktype when the relation changes to one that still offers it", async () => {
      const zaak = createCurrentZaak({
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
          uuid: "fake-current-zaaktype-uuid",
          zaaktypeRelaties: [
            { zaaktypeUuid: "fake-deelzaaktype-uuid", relatieType: "DEELZAAK" },
            {
              zaaktypeUuid: "fake-second-deelzaaktype-uuid",
              relatieType: "DEELZAAK",
            },
          ],
        }),
      });
      const { rerender } = await renderLinked(
        { zaak, relatieType: "GERELATEERD" },
        {
          zaaktypen: [
            deelzaaktype,
            {
              ...deelzaaktype,
              uuid: "fake-second-deelzaaktype-uuid",
              omschrijving: "fakeSecondDeelzaaktype",
            },
            otherZaaktype,
          ],
        },
      );
      await chooseZaaktype("fakeDeelzaaktype");
      await zaaktypeSettingsAreApplied();

      await rerender({
        inputs: { koppeling: { zaak, relatieType: "DEELZAAK" } },
        partialUpdate: true,
      });

      expect(await offeredZaaktypen()).toEqual([
        "fakeDeelzaaktype",
        "fakeSecondDeelzaaktype",
      ]);
      expect(zaaktypeField()).toHaveValue("fakeDeelzaaktype");
    });

    it("shows the initiator of the current zaak, which cannot be changed", async () => {
      await renderLinked(
        {
          zaak: createCurrentZaak({ initiatorIdentificatie: personInitiator }),
          relatieType: "GERELATEERD",
        },
        { prepare: () => mockPersoonNaam("fakeInitiatorNaam") },
      );

      expect(await screen.findByText("fakeInitiatorNaam")).toBeInTheDocument();
      expect(initiatorField()).toBeDisabled();
      expect(TestBed.inject(KlantenService).readPersoon).toHaveBeenCalledWith(
        "fake-temporary-person-id",
        "fake-current-zaaktype-uuid",
      );
    });

    it("says that the initiator is copied from the current zaak on the initiator button, which cannot be clicked", async () => {
      await renderLinked(
        {
          zaak: createCurrentZaak({ initiatorIdentificatie: personInitiator }),
          relatieType: "GERELATEERD",
        },
        { prepare: () => mockPersoonNaam("fakeInitiatorNaam") },
      );

      expect(
        screen.getByRole("button", {
          name: "zaak.aanmaken.initiator.overgenomen",
        }),
      ).toBeDisabled();
    });

    it("shows an empty initiator when the current zaak has no initiator", async () => {
      await renderLinked({
        zaak: createCurrentZaak({ initiatorIdentificatie: null }),
        relatieType: "GERELATEERD",
      });

      expect(initiatorField()).toHaveValue("");
      expect(
        screen.queryByText("zaak.aanmaken.initiator.niet-overgenomen"),
      ).not.toBeInTheDocument();
    });

    it("says that the current zaak has no initiator on the initiator button, which cannot be clicked", async () => {
      await renderLinked({
        zaak: createCurrentZaak({ initiatorIdentificatie: null }),
        relatieType: "GERELATEERD",
      });

      expect(
        screen.getByRole("button", { name: "zaak.aanmaken.initiator.geen" }),
      ).toBeDisabled();
    });

    it("creates the zaak with the initiator of the current zaak and the relation, and reports it instead of opening it", async () => {
      const { createZaak, zaakCreated } = await renderLinked(
        {
          zaak: createCurrentZaak({ initiatorIdentificatie: personInitiator }),
          relatieType: "DEELZAAK",
        },
        { prepare: () => mockPersoonNaam("fakeInitiatorNaam") },
      );

      await chooseZaaktypeAndSubmit("fakeDeelzaaktype");

      await waitFor(() =>
        expect(zaakCreated).toHaveBeenCalledWith("test-zaak-uuid-123"),
      );
      expect(createZaak).toHaveBeenCalledWith(
        expect.objectContaining({
          zaak: expect.objectContaining({
            zaaktype: { uuid: "fake-deelzaaktype-uuid" },
            initiatorIdentificatie: expect.objectContaining({
              type: "BSN",
              temporaryPersonId: "fake-temporary-person-id",
            }),
          }),
          koppeling: {
            zaakUuid: "fake-current-zaak-uuid",
            relatieType: "DEELZAAK",
          },
        }),
        expect.anything(),
      );
      expect(TestBed.inject(Router).navigate).not.toHaveBeenCalled();
    });

    it("creates the zaak with the startdatum as a date without a time", async () => {
      const { createZaak } = await renderLinked({
        zaak: createCurrentZaak(),
        relatieType: "GERELATEERD",
      });

      await user.clear(screen.getByLabelText(/startdatum/i));
      await user.type(screen.getByLabelText(/startdatum/i), "2026-01-30");
      await chooseZaaktypeAndSubmit("fakeDeelzaaktype");

      await waitFor(() =>
        expect(createZaak).toHaveBeenCalledWith(
          expect.objectContaining({
            zaak: expect.objectContaining({ startdatum: "2026-01-30" }),
          }),
          expect.anything(),
        ),
      );
    });

    it("creates the zaak without the initiator and says so when the zaaktype does not allow that kind of initiator", async () => {
      const { createZaak } = await renderLinked(
        {
          zaak: createCurrentZaak({
            initiatorIdentificatie: fromPartial<
              GeneratedType<"BetrokkeneIdentificatie">
            >({
              type: "VN",
              kvkNummer: "12345678",
              vestigingsnummer: "000012345678",
            }),
          }),
          relatieType: "GERELATEERD",
        },
        {
          prepare: () =>
            jest
              .spyOn(TestBed.inject(KlantenService), "readBedrijf")
              .mockReturnValue(
                klantQueryOptions(
                  fromPartial<GeneratedType<"RestBedrijf">>({
                    naam: "fakeBedrijfNaam",
                  }),
                ),
              ),
        },
      );
      expect(await screen.findByText("fakeBedrijfNaam")).toBeInTheDocument();

      await chooseZaaktypeAndSubmit("fakeOtherZaaktype");

      expect(
        screen.getByText("zaak.aanmaken.initiator.niet-overgenomen"),
      ).toBeInTheDocument();
      expect(screen.queryByText("fakeBedrijfNaam")).not.toBeInTheDocument();
      await waitFor(() =>
        expect(createZaak).toHaveBeenCalledWith(
          expect.objectContaining({
            zaak: expect.objectContaining({ initiatorIdentificatie: null }),
            koppeling: {
              zaakUuid: "fake-current-zaak-uuid",
              relatieType: "GERELATEERD",
            },
          }),
          expect.anything(),
        ),
      );
    });

    it("keeps the entered data and reports nothing when the server refuses the zaak", async () => {
      const { createZaak, zaakCreated } = await renderLinked(
        { zaak: createCurrentZaak(), relatieType: "GERELATEERD" },
        { createZaak: jest.fn().mockRejectedValue(new Error("fakeError")) },
      );

      await chooseZaaktypeAndSubmit("fakeOtherZaaktype");

      await waitFor(() => expect(createZaak).toHaveBeenCalled());
      await waitFor(() => expect(submitButton()).toBeEnabled());
      expect(zaakCreated).not.toHaveBeenCalled();
      expect(omschrijvingField()).toHaveValue("fakeOmschrijving");
    });

    it("reports a cancel instead of going back", async () => {
      jest.spyOn(history, "back").mockImplementation(() => {});
      const { cancelled } = await renderLinked({
        zaak: createCurrentZaak(),
        relatieType: "GERELATEERD",
      });

      await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

      expect(cancelled).toHaveBeenCalled();
      expect(history.back).not.toHaveBeenCalled();
    });
  });
});
