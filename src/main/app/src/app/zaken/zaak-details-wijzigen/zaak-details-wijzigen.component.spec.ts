/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  HttpTestingController,
  TestRequest,
} from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MatFormField } from "@angular/material/form-field";
import { MatDrawer } from "@angular/material/sidenav";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { ReferentieTabelService } from "src/app/admin/referentie-tabel.service";
import { fromPartial, ownerOf } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { IdentityService } from "../../identity/identity.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakDialogService } from "../zaak-dialog.service";
import { ZakenService } from "../zaken.service";
import { CaseDetailsEditComponent } from "./zaak-details-wijzigen.component";

describe(CaseDetailsEditComponent.name, () => {
  const mockSideNav = fromPartial<MatDrawer>({
    close: jest.fn(),
  });

  const mockLoggedInUser = fromPartial<GeneratedType<"RestLoggedInUser">>({
    username: "user-123",
    naam: "testuser",
  });

  const zaakGroup = fromPartial<GeneratedType<"RestGroup">>({
    id: "g1",
    naam: "Groep 1",
  });
  const otherGroup = fromPartial<GeneratedType<"RestGroup">>({
    id: "g2",
    naam: "Groep 2",
  });
  const zaakBehandelaar = fromPartial<GeneratedType<"RestUser">>({
    username: "user-123",
    naam: "testuser",
  });
  const otherUser = fromPartial<GeneratedType<"RestUser">>({
    username: "other-user",
    naam: "Other user",
  });

  const baseZaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "zaak-123",
    omschrijving: "Test zaak",
    groep: zaakGroup,
    startdatum: "2024-01-01",
    communicatiekanaal: "email",
    vertrouwelijkheidaanduiding: "OPENBAAR",
    rechten: {
      canWijzigen: true,
      canWijzigenDoorlooptijd: true,
      canToekennen: true,
    },
    zaaktype: {
      uuid: "zaaktype-123",
      omschrijving: "Test zaaktype",
    },
  });

  function seedBehandelaarGroups(groups: GeneratedType<"RestGroup">[]) {
    testQueryClient.setQueryData(
      TestBed.inject(IdentityService).listBehandelaarGroupsForZaaktype(
        "Test zaaktype",
      ).queryKey,
      groups,
    );
  }

  function seedUsersInGroup(
    groupId: string,
    users: GeneratedType<"RestUser">[],
  ) {
    testQueryClient.setQueryData(
      TestBed.inject(IdentityService).listUsersInGroup(groupId).queryKey,
      users,
    );
  }

  const communicationChannelsQueryKey = () =>
    TestBed.inject(ReferentieTabelService).listCommunicatiekanalen().queryKey;

  const renderComponent = async (
    zaakOverrides: Partial<GeneratedType<"RestZaak">> = {},
    {
      groups = [zaakGroup],
      usersInGroup = {},
      communicationChannels = ["email", "telefoon", "post"],
    }: {
      groups?: GeneratedType<"RestGroup">[];
      usersInGroup?: Record<string, GeneratedType<"RestUser">[]>;
      communicationChannels?: string[] | null;
    } = {},
  ) => {
    const zaak = fromPartial<GeneratedType<"RestZaak">>({
      ...baseZaak,
      ...zaakOverrides,
    });

    const { rerender } = await render(CaseDetailsEditComponent, {
      inputs: { zaak, loggedInUser: mockLoggedInUser, sideNav: mockSideNav },
      providers: [provideTranslateService()],
      configureTestBed: () => {
        seedBehandelaarGroups(groups);
        for (const groupId of ["g1", "g2", "g-inactive"])
          seedUsersInGroup(groupId, usersInGroup[groupId] ?? []);
        if (communicationChannels)
          testQueryClient.setQueryData(
            communicationChannelsQueryKey(),
            communicationChannels,
          );
      },
    });

    return { rerender, user: userEvent.setup() };
  };

  const httpTestingController = () => TestBed.inject(HttpTestingController);

  const dateInput = (name: RegExp) =>
    screen.getByLabelText<HTMLInputElement>(name);

  const select = (name: RegExp) => screen.getByRole("combobox", { name });

  const groepSelect = () => select(/^groep/i);
  const behandelaarSelect = () => select(/^behandelaar/i);

  const textField = (name: RegExp) => screen.getByRole("textbox", { name });

  const zaakspecifiekCheckbox = () =>
    screen.getByRole("checkbox", { name: /is-zaakspecifiek-geautoriseerd/i });

  const submitButton = () =>
    screen.getByRole("button", { name: "actie.opslaan" });

  const optionNames = () =>
    screen.getAllByRole("option").map((option) => option.textContent.trim());

  type User = ReturnType<typeof userEvent.setup>;

  const choose = async (user: User, field: HTMLElement, option: string) => {
    await user.click(field);
    await user.click(screen.getByRole("option", { name: option }));
  };

  const changeDate = async (user: User, name: RegExp, date: string) => {
    await user.clear(dateInput(name));
    await user.type(dateInput(name), date);
    await user.tab();
  };

  const changeOmschrijvingWithReden = async (user: User) => {
    await user.clear(textField(/^omschrijving/i));
    await user.type(textField(/^omschrijving/i), "fakeOmschrijving");
    await user.type(textField(/^reden/i), "fakeReden");
  };

  const submitWithReden = async (user: User) => {
    await user.type(textField(/^reden/i), "fakeReden");
    await user.click(submitButton());
  };

  describe("einddatumGepland control disabling", () => {
    it.each`
      servicenormValue | expectedDisabled | description
      ${undefined}     | ${true}          | ${"servicenorm is undefined"}
      ${null}          | ${true}          | ${"servicenorm is null"}
      ${false}         | ${true}          | ${"servicenorm is false"}
      ${true}          | ${false}         | ${"servicenorm is true"}
    `(
      "should disable einddatumGepland ($expectedDisabled) control when $description",
      async ({
        servicenormValue,
        expectedDisabled,
      }: {
        servicenormValue: boolean | null | undefined;
        expectedDisabled: boolean;
      }) => {
        await renderComponent({
          zaaktype: {
            uuid: "zaaktype-123",
            omschrijving: "Test zaaktype",
            hasServicenorm: servicenormValue,
          } as Partial<
            GeneratedType<"RestZaaktype">
          > as unknown as GeneratedType<"RestZaaktype">,
        });

        expect(dateInput(/^einddatum-gepland/i).disabled).toBe(
          expectedDisabled,
        );
      },
    );
  });

  describe("communicatiekanaal options", () => {
    const communicationChannelSelect = () =>
      screen.getByRole("combobox", { name: /communicatiekanaal/i });

    it("offers the communicatiekanalen without the e-formulier", async () => {
      const { user } = await renderComponent(
        { communicatiekanaal: undefined },
        { communicationChannels: null },
      );

      httpTestingController()
        .expectOne("/rest/referentietabellen/communicatiekanaal/false")
        .flush(["email", "telefoon"]);
      await waitFor(() =>
        expect(
          testQueryClient.getQueryData(communicationChannelsQueryKey()),
        ).toBeDefined(),
      );
      await user.click(communicationChannelSelect());

      expect(optionNames()).toEqual(["email", "telefoon"]);
    });

    it("adds the communicatiekanaal of the zaak when the reference table no longer has it", async () => {
      const { user } = await renderComponent({ communicatiekanaal: "duif" });
      await user.click(communicationChannelSelect());

      expect(optionNames()).toEqual(["email", "telefoon", "post", "duif"]);
    });

    it("lists the communicatiekanaal of the zaak once when the reference table has it", async () => {
      const { user } = await renderComponent({
        communicatiekanaal: "telefoon",
      });
      await user.click(communicationChannelSelect());

      expect(optionNames()).toEqual(["email", "telefoon", "post"]);
    });
  });

  describe("form control disabling based on permissions", () => {
    it("should disable specific controls when user lacks wijzigen permission", async () => {
      await renderComponent({
        rechten: {
          canWijzigen: false,
          canWijzigenDoorlooptijd: true,
          canToekennen: true,
        } as Partial<
          GeneratedType<"RestZaakRechten">
        > as unknown as GeneratedType<"RestZaakRechten">,
      });

      expect(select(/^communicatiekanaal/i)).toHaveAttribute(
        "aria-disabled",
        "true",
      );
      expect(select(/^vertrouwelijkheidaanduiding/i)).toHaveAttribute(
        "aria-disabled",
        "true",
      );
    });

    it("should disable controls when user lacks toekennen permission", async () => {
      await renderComponent({
        rechten: {
          canWijzigen: true,
          canWijzigenDoorlooptijd: true,
          canToekennen: false,
        } as Partial<
          GeneratedType<"RestZaakRechten">
        > as unknown as GeneratedType<"RestZaakRechten">,
      });

      expect(select(/^groep/i)).toHaveAttribute("aria-disabled", "true");
    });

    it("should disable date controls when date changes are not allowed", async () => {
      await renderComponent({
        rechten: {
          canWijzigen: true,
          canWijzigenDoorlooptijd: false,
          canToekennen: true,
        } as Partial<
          GeneratedType<"RestZaakRechten">
        > as unknown as GeneratedType<"RestZaakRechten">,
      });

      expect(dateInput(/^startdatum/i)).toBeDisabled();
      expect(dateInput(/^uiterlijke-einddatum-afdoening/i)).toBeDisabled();
    });

    it("should not disable date controls when wijzigen and wijzigenDoorlooptijd are allowed, regardless of isProcesGestuurd", async () => {
      await renderComponent({
        rechten: {
          canWijzigen: true,
          canWijzigenDoorlooptijd: true,
          canToekennen: true,
        } as Partial<
          GeneratedType<"RestZaakRechten">
        > as unknown as GeneratedType<"RestZaakRechten">,
        isProcesGestuurd: true,
      });

      expect(dateInput(/^startdatum/i)).toBeEnabled();
      expect(dateInput(/^uiterlijke-einddatum-afdoening/i)).toBeEnabled();
    });
  });

  describe("date validation", () => {
    const zaakWithAllDates = (
      startdatum: string,
    ): Partial<GeneratedType<"RestZaak">> => ({
      startdatum,
      einddatumGepland: "2024-01-20",
      uiterlijkeEinddatumAfdoening: "2024-01-30",
      zaaktype: {
        uuid: "zaaktype-123",
        omschrijving: "Test zaaktype",
        hasServicenorm: true,
      },
    });

    describe("start-na-streef: startdatum after einddatumGepland", () => {
      it("sets error on startdatum when startdatum changes to after einddatumGepland", async () => {
        const { user } = await renderComponent(zaakWithAllDates("2024-01-10"));

        await changeDate(user, /^startdatum/i, "2024-01-25");

        expect(dateInput(/^startdatum/i)).toBeInvalid();
        expect(dateInput(/^startdatum/i)).toHaveAccessibleDescription(
          "msg.error.date.invalid.datum.start-na-streef",
        );
      });

      it("sets error on einddatumGepland when einddatumGepland changes to before startdatum", async () => {
        const { user } = await renderComponent(zaakWithAllDates("2024-01-10"));

        await changeDate(user, /^einddatum-gepland/i, "2024-01-05");

        expect(dateInput(/^einddatum-gepland/i)).toBeInvalid();
        expect(dateInput(/^einddatum-gepland/i)).toHaveAccessibleDescription(
          "msg.error.date.invalid.datum.start-na-streef",
        );
      });
    });

    describe("start-na-fatale: startdatum after uiterlijkeEinddatumAfdoening", () => {
      it("sets error on startdatum when startdatum changes to after uiterlijkeEinddatumAfdoening", async () => {
        const { user } = await renderComponent(zaakWithAllDates("2024-01-10"));

        await changeDate(user, /^startdatum/i, "2024-02-01");

        expect(dateInput(/^startdatum/i)).toBeInvalid();
        expect(dateInput(/^startdatum/i)).toHaveAccessibleDescription(
          "msg.error.date.invalid.datum.start-na-fatale",
        );
      });

      it("sets error on uiterlijkeEinddatumAfdoening when it changes to before startdatum", async () => {
        const { user } = await renderComponent({
          startdatum: "2024-01-20",
          uiterlijkeEinddatumAfdoening: "2024-02-01",
          zaaktype: {
            uuid: "zaaktype-123",
            omschrijving: "Test zaaktype",
            hasServicenorm: true,
          } as Partial<
            GeneratedType<"RestZaaktype">
          > as unknown as GeneratedType<"RestZaaktype">,
        });

        await changeDate(
          user,
          /^uiterlijke-einddatum-afdoening/i,
          "2024-01-15",
        );

        expect(dateInput(/^uiterlijke-einddatum-afdoening/i)).toBeInvalid();
        expect(
          dateInput(/^uiterlijke-einddatum-afdoening/i),
        ).toHaveAccessibleDescription(
          "msg.error.date.invalid.datum.start-na-fatale",
        );
      });
    });

    describe("streef-na-fatale: einddatumGepland after uiterlijkeEinddatumAfdoening", () => {
      it("sets error on einddatumGepland when it changes to after uiterlijkeEinddatumAfdoening", async () => {
        const { user } = await renderComponent(zaakWithAllDates("2024-01-01"));

        await changeDate(user, /^einddatum-gepland/i, "2024-02-01");

        expect(dateInput(/^einddatum-gepland/i)).toBeInvalid();
        expect(dateInput(/^einddatum-gepland/i)).toHaveAccessibleDescription(
          "msg.error.date.invalid.datum.streef-na-fatale",
        );
      });

      it("sets error on uiterlijkeEinddatumAfdoening when it changes to before einddatumGepland", async () => {
        const { user } = await renderComponent(zaakWithAllDates("2024-01-01"));

        await changeDate(
          user,
          /^uiterlijke-einddatum-afdoening/i,
          "2024-01-15",
        );

        expect(dateInput(/^uiterlijke-einddatum-afdoening/i)).toBeInvalid();
        expect(
          dateInput(/^uiterlijke-einddatum-afdoening/i),
        ).toHaveAccessibleDescription(
          "msg.error.date.invalid.datum.streef-na-fatale",
        );
      });
    });
  });

  describe("current group in groep dropdown", () => {
    const activeGroup = fromPartial<GeneratedType<"RestGroup">>({
      id: "g1",
      naam: "Active Group",
      isActive: true,
    });

    it("should offer the behandelaar groups of the zaaktype of a zaak without a groep", async () => {
      const { user } = await renderComponent(
        { groep: undefined },
        { groups: [activeGroup, otherGroup] },
      );

      await user.click(groepSelect());

      expect(optionNames()).toEqual(["Active Group", "Groep 2"]);
    });

    it("should offer the current group first, marked as inactive, when it is not in the list", async () => {
      const { user } = await renderComponent(
        {
          groep: { id: "g-inactive", naam: "Inactive Group", isActive: false },
        },
        { groups: [activeGroup] },
      );

      await user.click(groepSelect());

      expect(optionNames()).toEqual([
        "Inactive Group (inactief)",
        "Active Group",
      ]);
    });

    it("should offer the current group once when it is already in the list", async () => {
      const { user } = await renderComponent(
        { groep: activeGroup },
        { groups: [activeGroup] },
      );

      await user.click(groepSelect());

      expect(optionNames()).toEqual(["Active Group"]);
    });
  });

  describe("reading the groups and users again", () => {
    const renderZaakWithGroupAndBehandelaar = () =>
      renderComponent(
        { behandelaar: zaakBehandelaar },
        {
          groups: [zaakGroup, otherGroup],
          usersInGroup: { [zaakGroup.id]: [zaakBehandelaar] },
        },
      );

    it("should pre-select the groep and behandelaar of the zaak", async () => {
      await renderZaakWithGroupAndBehandelaar();

      await waitFor(() => expect(groepSelect()).toHaveTextContent("Groep 1"));
      await waitFor(() =>
        expect(behandelaarSelect()).toHaveTextContent("testuser"),
      );
    });

    it("should keep the groep that the user chose", async () => {
      const { user } = await renderZaakWithGroupAndBehandelaar();
      await choose(user, groepSelect(), "Groep 2");

      seedBehandelaarGroups([
        zaakGroup,
        otherGroup,
        fromPartial<GeneratedType<"RestGroup">>({ id: "g3", naam: "Groep 3" }),
      ]);
      await user.click(groepSelect());
      expect(
        await screen.findByRole("option", { name: "Groep 3" }),
      ).toBeInTheDocument();

      expect(groepSelect()).toHaveTextContent("Groep 2");
    });

    it("should keep the behandelaar that the user cleared", async () => {
      const { user } = await renderZaakWithGroupAndBehandelaar();
      await choose(user, behandelaarSelect(), "geen.generiek");

      seedUsersInGroup(zaakGroup.id, [zaakBehandelaar, otherUser]);
      await user.click(behandelaarSelect());
      expect(
        await screen.findByRole("option", { name: "Other user" }),
      ).toBeInTheDocument();

      expect(behandelaarSelect()).not.toHaveTextContent("testuser");
    });
  });

  describe("submit button validity after date changes", () => {
    it("is disabled when startdatum is cleared", async () => {
      const { user } = await renderComponent();
      await changeOmschrijvingWithReden(user);
      expect(submitButton()).toBeEnabled();

      await user.clear(dateInput(/^startdatum/i));

      expect(submitButton()).toBeDisabled();
    });

    it("is disabled when a date violation exists", async () => {
      const { user } = await renderComponent({
        startdatum: "2024-01-10",
        uiterlijkeEinddatumAfdoening: "2024-01-30",
      });
      await changeOmschrijvingWithReden(user);
      expect(submitButton()).toBeEnabled();

      await changeDate(user, /^startdatum/i, "2024-02-01");

      expect(submitButton()).toBeDisabled();
    });
  });

  describe("a zaak that changes elsewhere while the form is open", () => {
    const renderTranslated = async () => {
      const view = await renderComponent();
      const translateService = TestBed.inject(TranslateService);
      translateService.setTranslation("nl", {
        "msg.zaak.gewijzigd.elders": "fakeGewijzigd: {{velden}}",
        omschrijving: "fakeOmschrijving",
        toelichting: "fakeToelichting",
      });
      translateService.use("nl");

      const changeElsewhere = (changes: Partial<GeneratedType<"RestZaak">>) =>
        view.rerender({
          inputs: {
            zaak: fromPartial<GeneratedType<"RestZaak">>({
              ...baseZaak,
              ...changes,
            }),
          },
          partialUpdate: true,
        });
      return { ...view, changeElsewhere };
    };

    it("names the fields that changed elsewhere", async () => {
      const { changeElsewhere } = await renderTranslated();

      await changeElsewhere({
        omschrijving: "fakeOmschrijvingElders",
        toelichting: "fakeToelichtingElders",
      });

      expect(await screen.findByRole("status")).toHaveTextContent(
        "fakeGewijzigd: fakeOmschrijving, fakeToelichting",
      );
    });

    it("keeps the user's input in a field that changed elsewhere", async () => {
      const { user, changeElsewhere } = await renderTranslated();
      const omschrijving = await screen.findByRole("textbox", {
        name: /^fakeOmschrijving/i,
      });
      await user.clear(omschrijving);
      await user.type(omschrijving, "fakeEigenOmschrijving");

      await changeElsewhere({ omschrijving: "fakeOmschrijvingElders" });

      expect(await screen.findByRole("status")).toBeInTheDocument();
      expect(omschrijving).toHaveValue("fakeEigenOmschrijving");
    });

    it("says nothing when the zaak changed elsewhere in no field of the form", async () => {
      const { changeElsewhere } = await renderTranslated();

      await changeElsewhere({ identificatie: "fakeIdentificatie" });

      expect(screen.queryByRole("status")).not.toBeInTheDocument();
    });
  });

  describe("initialisation", () => {
    it("shows the vertrouwelijkheidaanduiding of the zaak", async () => {
      await renderComponent({ vertrouwelijkheidaanduiding: "OPENBAAR" });

      await waitFor(() =>
        expect(select(/^vertrouwelijkheidaanduiding/i)).toHaveTextContent(
          "vertrouwelijkheidaanduiding.openbaar",
        ),
      );
    });

    it("shows the toelichting of the zaak", async () => {
      await renderComponent({ toelichting: "een toelichting" });

      expect(textField(/^toelichting/i)).toHaveValue("een toelichting");
    });
  });

  const sentZaak = ({ request }: TestRequest) =>
    request.body as GeneratedType<"RestZaakEditMetRedenGegevens">;

  const expectUpdateZaakRequest = () =>
    httpTestingController().expectOne(
      (request) =>
        request.method === "PATCH" &&
        request.url.includes("/rest/zaken/zaak/zaak-123"),
    );

  describe("reden field", () => {
    it("is disabled on initialisation", async () => {
      await renderComponent();

      expect(textField(/^reden/i)).toBeDisabled();
    });

    it("becomes enabled once the user changes a field", async () => {
      const { user } = await renderComponent();

      await user.type(textField(/^omschrijving/i), " gewijzigd");

      expect(textField(/^reden/i)).toBeEnabled();
    });
  });

  describe("behandelaar of the chosen groep", () => {
    it("can be chosen from the members of the groep once a groep is chosen", async () => {
      const { user } = await renderComponent(
        { groep: undefined },
        {
          groups: [otherGroup],
          usersInGroup: { [otherGroup.id]: [otherUser] },
        },
      );

      await choose(user, groepSelect(), "Groep 2");
      await user.click(behandelaarSelect());

      expect(optionNames()).toEqual(["geen.generiek", "Other user"]);
    });

    it("is empty and disabled while the zaak has no groep", async () => {
      await renderComponent({ groep: undefined, behandelaar: zaakBehandelaar });
      await waitFor(() =>
        expect(select(/^communicatiekanaal/i)).toHaveTextContent("email"),
      );

      expect(behandelaarSelect()).toHaveAttribute("aria-disabled", "true");
      expect(behandelaarSelect()).not.toHaveTextContent("testuser");
    });
  });

  describe("close and cancel buttons", () => {
    it("calls sideNav.close() when the close icon-button is clicked", async () => {
      const { user } = await renderComponent();
      await user.click(
        screen.getByRole("button", { name: "actie.paneel.sluiten" }),
      );
      expect(mockSideNav.close).toHaveBeenCalled();
    });

    it("calls sideNav.close() when the cancel button is clicked", async () => {
      const { user } = await renderComponent();
      await user.click(screen.getByRole("button", { name: "actie.annuleren" }));
      expect(mockSideNav.close).toHaveBeenCalled();
    });
  });

  describe("submit button", () => {
    it("is disabled when the form is pristine", async () => {
      await renderComponent();
      expect(submitButton()).toBeDisabled();
    });

    it("becomes enabled while the user types a new omschrijving and a reden", async () => {
      const { user } = await renderComponent();

      await user.type(
        screen.getByRole("textbox", { name: /^omschrijving/i }),
        " gewijzigd",
      );
      await user.type(
        screen.getByRole("textbox", { name: /^reden/i }),
        "een reden",
      );

      expect(submitButton()).toBeEnabled();
    });

    it("stays disabled and shows that the reden is required when the reden consists of spaces only", async () => {
      const { user } = await renderComponent();

      await user.type(
        screen.getByRole("textbox", { name: /^omschrijving/i }),
        " gewijzigd",
      );
      await user.type(screen.getByRole("textbox", { name: /^reden/i }), "   ");
      await user.tab();

      expect(submitButton()).toBeDisabled();
      expect(screen.getByText(/validators.required/)).toBeInTheDocument();
    });
  });

  describe("saving", () => {
    it("sends the zaak update and closes sideNav on success", async () => {
      const { user } = await renderComponent();
      await changeOmschrijvingWithReden(user);

      await user.click(submitButton());

      const request = expectUpdateZaakRequest();
      expect(request.request.body).toEqual(
        expect.objectContaining({ reden: "fakeReden" }),
      );
      expect(mockSideNav.close).not.toHaveBeenCalled();

      request.flush({});

      await waitFor(() => expect(mockSideNav.close).toHaveBeenCalled());
    });

    it("sends the startdatum, einddatum gepland and uiterlijke einddatum afdoening as dates without a time", async () => {
      const { user } = await renderComponent({
        startdatum: "2024-01-10",
        einddatumGepland: "2024-01-20",
        uiterlijkeEinddatumAfdoening: "2024-01-30",
      });
      await changeOmschrijvingWithReden(user);

      await user.click(submitButton());

      const request = expectUpdateZaakRequest();
      expect(sentZaak(request).zaak).toEqual(
        expect.objectContaining({
          startdatum: "2024-01-10",
          einddatumGepland: "2024-01-20",
          uiterlijkeEinddatumAfdoening: "2024-01-30",
        }),
      );
      request.flush({});
    });

    it("sends a changed behandelaar in the same request as the rest of the zaakgegevens", async () => {
      const { user } = await renderComponent(
        {},
        { usersInGroup: { [zaakGroup.id]: [otherUser] } },
      );
      jest.spyOn(
        TestBed.inject(ZakenService),
        "toekennenAanIngelogdeMedewerker",
      );
      await choose(user, behandelaarSelect(), "Other user");

      await submitWithReden(user);

      const request = expectUpdateZaakRequest();
      expect(sentZaak(request).zaak).toEqual(
        expect.objectContaining({
          behandelaar: expect.objectContaining({ username: "other-user" }),
        }),
      );
      expect(
        TestBed.inject(ZakenService).toekennenAanIngelogdeMedewerker,
      ).not.toHaveBeenCalled();
      request.flush({});
    });

    it("releases a cleared behandelaar explicitly, so the update does not keep the current one", async () => {
      const { user } = await renderComponent(
        { behandelaar: zaakBehandelaar },
        { usersInGroup: { [zaakGroup.id]: [zaakBehandelaar] } },
      );
      await choose(user, behandelaarSelect(), "geen.generiek");

      await submitWithReden(user);

      const request = expectUpdateZaakRequest();
      expect(sentZaak(request).isBehandelaarVrijgegeven).toBe(true);
      expect(sentZaak(request).zaak.behandelaar).toBeUndefined();
      request.flush({});
    });

    it("keeps a behandelaar that the form left empty because they are no longer in the group of the zaak", async () => {
      const { user } = await renderComponent({ behandelaar: zaakBehandelaar });
      await changeOmschrijvingWithReden(user);
      expect(behandelaarSelect()).not.toHaveTextContent("testuser");

      await user.click(submitButton());

      const request = expectUpdateZaakRequest();
      expect(sentZaak(request).isBehandelaarVrijgegeven).toBe(false);
      request.flush({});
    });

    it("releases the behandelaar when the groep changes to one they are not a member of", async () => {
      const { user } = await renderComponent(
        { behandelaar: zaakBehandelaar },
        {
          groups: [zaakGroup, otherGroup],
          usersInGroup: { [zaakGroup.id]: [zaakBehandelaar] },
        },
      );
      await choose(user, groepSelect(), "Groep 2");

      await submitWithReden(user);

      const request = expectUpdateZaakRequest();
      expect(sentZaak(request).isBehandelaarVrijgegeven).toBe(true);
      expect(sentZaak(request).zaak.groep).toEqual(
        expect.objectContaining({ id: "g2" }),
      );
      request.flush({});
    });

    it("does not release a behandelaar that is still selected", async () => {
      const { user } = await renderComponent(
        { behandelaar: zaakBehandelaar },
        { usersInGroup: { [zaakGroup.id]: [zaakBehandelaar] } },
      );
      await changeOmschrijvingWithReden(user);

      await user.click(submitButton());

      const request = expectUpdateZaakRequest();
      expect(sentZaak(request).isBehandelaarVrijgegeven).toBe(false);
      expect(sentZaak(request).zaak.behandelaar).toEqual(zaakBehandelaar);
      request.flush({});
    });

    it("sends a single request when behandelaar and groep are unchanged", async () => {
      const { user } = await renderComponent();
      jest.spyOn(
        TestBed.inject(ZakenService),
        "toekennenAanIngelogdeMedewerker",
      );
      await changeOmschrijvingWithReden(user);

      await user.click(submitButton());

      expect(
        TestBed.inject(ZakenService).toekennenAanIngelogdeMedewerker,
      ).not.toHaveBeenCalled();
      expectUpdateZaakRequest().flush({});
    });

    it("does not submit a second time while a submit is already in progress", async () => {
      const { user } = await renderComponent();
      await changeOmschrijvingWithReden(user);

      await user.dblClick(submitButton());

      expect(submitButton()).toBeDisabled();
      expectUpdateZaakRequest().flush({});
      await waitFor(() => expect(mockSideNav.close).toHaveBeenCalled());
    });

    it("keeps the submit button disabled after a successful submit", async () => {
      const { user } = await renderComponent();
      await changeOmschrijvingWithReden(user);
      expect(submitButton()).toBeEnabled();

      await user.click(submitButton());
      expectUpdateZaakRequest().flush({});
      await waitFor(() => expect(mockSideNav.close).toHaveBeenCalled());

      await waitFor(() => expect(submitButton()).toBeDisabled());
    });

    it("caches the zaak returned by the save so the view updates without a refetch", async () => {
      const updatedZaak = fromPartial<GeneratedType<"RestZaak">>({
        uuid: "zaak-123",
        omschrijving: "fakeUpdatedOmschrijving",
      });
      const { user } = await renderComponent();
      const cacheZaak = jest.spyOn(TestBed.inject(ZakenService), "cacheZaak");
      await changeOmschrijvingWithReden(user);

      await user.click(submitButton());
      expectUpdateZaakRequest().flush(updatedZaak);

      await waitFor(() => expect(cacheZaak).toHaveBeenCalledWith(updatedZaak));
    });
  });

  describe("zaakspecifieke autorisatie control", () => {
    const autoriseerbaarZaaktype = {
      uuid: "zaaktype-123",
      omschrijving: "Test zaaktype",
      zaakafhandelparameters: { isZaakspecifiekAutoriseerbaar: true },
    };

    it("is not shown for a zaaktype that is not zaakspecifiek autoriseerbaar", async () => {
      await renderComponent();

      expect(
        screen.queryByRole("checkbox", {
          name: /is-zaakspecifiek-geautoriseerd/i,
        }),
      ).not.toBeInTheDocument();
    });

    it("is shown and enabled for an eligible zaak that is not yet marked", async () => {
      await renderComponent({
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>(
          autoriseerbaarZaaktype,
        ),
        isZaakspecifiekGeautoriseerd: false,
      });

      expect(zaakspecifiekCheckbox()).toBeEnabled();
      expect(zaakspecifiekCheckbox()).not.toBeChecked();
    });

    it("is checked and enabled on a marked zaak, so that the marking can be lifted", async () => {
      await renderComponent({
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>(
          autoriseerbaarZaaktype,
        ),
        isZaakspecifiekGeautoriseerd: true,
      });

      const checkbox = screen.getByRole("checkbox", {
        name: /is-zaakspecifiek-geautoriseerd/i,
      });
      expect(checkbox).toBeEnabled();
      expect(checkbox).toBeChecked();
    });

    it("is disabled on a marked zaak for an employee who may not change it", async () => {
      await renderComponent({
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>(
          autoriseerbaarZaaktype,
        ),
        isZaakspecifiekGeautoriseerd: true,
        rechten: fromPartial<GeneratedType<"RestZaakRechten">>({
          canWijzigen: false,
        }),
      });

      expect(
        screen.getByRole("checkbox", {
          name: /is-zaakspecifiek-geautoriseerd/i,
        }),
      ).toBeDisabled();
    });

    it("sends the marking in the update request when the control is checked", async () => {
      const { user } = await renderComponent(
        {
          zaaktype: fromPartial<GeneratedType<"RestZaaktype">>(
            autoriseerbaarZaaktype,
          ),
          isZaakspecifiekGeautoriseerd: false,
          behandelaar: zaakBehandelaar,
        },
        { usersInGroup: { [zaakGroup.id]: [zaakBehandelaar] } },
      );
      await user.click(zaakspecifiekCheckbox());

      await submitWithReden(user);

      const request = expectUpdateZaakRequest();
      expect(sentZaak(request).zaak).toEqual(
        expect.objectContaining({ isZaakspecifiekGeautoriseerd: true }),
      );
      request.flush({});
    });

    it("leaves the marking out of the update request when the control is unchecked", async () => {
      const { user } = await renderComponent({
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>(
          autoriseerbaarZaaktype,
        ),
        isZaakspecifiekGeautoriseerd: false,
      });
      await changeOmschrijvingWithReden(user);

      await user.click(submitButton());

      const request = expectUpdateZaakRequest();
      expect(
        sentZaak(request).zaak.isZaakspecifiekGeautoriseerd,
      ).toBeUndefined();
      request.flush({});
    });
  });

  describe("behandelaar of a zaakspecifiek geautoriseerde zaak", () => {
    const groep = fromPartial<GeneratedType<"RestGroup">>({
      id: "g1",
      naam: "G1",
    });
    const andereGroep = fromPartial<GeneratedType<"RestGroup">>({
      id: "g2",
      naam: "G2",
    });
    const behandelaar = fromPartial<GeneratedType<"RestUser">>({
      username: "u1",
      naam: "User 1",
    });
    const groepslid = fromPartial<GeneratedType<"RestUser">>({
      username: "u2",
      naam: "User 2",
    });
    const autoriseerbaarZaaktype = fromPartial<GeneratedType<"RestZaaktype">>({
      uuid: "zaaktype-123",
      omschrijving: "Test zaaktype",
      zaakafhandelparameters: { isZaakspecifiekAutoriseerbaar: true },
    });
    const explanation =
      "zaak.zaakspecifiek-geautoriseerd.behandelaar-verplicht";

    const renderZaak = (
      zaakOverrides: Partial<GeneratedType<"RestZaak">>,
      membersOfGroep: GeneratedType<"RestUser">[] = [behandelaar],
    ) =>
      renderComponent(
        { groep, zaaktype: autoriseerbaarZaaktype, ...zaakOverrides },
        {
          groups: [groep, andereGroep],
          usersInGroup: {
            [groep.id]: membersOfGroep,
            [andereGroep.id]: [groepslid],
          },
        },
      );

    it("is required and explained on a zaakspecifiek geautoriseerde zaak", async () => {
      await renderZaak({ isZaakspecifiekGeautoriseerd: true });

      expect(behandelaarSelect()).toBeRequired();
      expect(screen.getByText(explanation)).toBeInTheDocument();
    });

    it("keeps opslaan disabled while no behandelaar is chosen", async () => {
      const { user } = await renderZaak({ isZaakspecifiekGeautoriseerd: true });

      await changeOmschrijvingWithReden(user);

      expect(submitButton()).toBeDisabled();
    });

    it("enables opslaan once a behandelaar is chosen", async () => {
      const { user } = await renderZaak({ isZaakspecifiekGeautoriseerd: true });

      await choose(user, behandelaarSelect(), "User 1");
      await changeOmschrijvingWithReden(user);

      expect(submitButton()).toBeEnabled();
    });

    it("keeps the explanation visible once the empty behandelaar is flagged", async () => {
      const { user } = await renderZaak({ isZaakspecifiekGeautoriseerd: true });

      await user.tab();
      await user.tab();
      await user.tab();
      expect(behandelaarSelect()).toHaveFocus();
      await user.tab();

      await waitFor(() => expect(behandelaarSelect()).toBeInvalid());
      expect(screen.getByText(explanation)).toBeInTheDocument();
    });

    it("lets the explanation grow the behandelaar field, so it does not run under the next field", async () => {
      await renderZaak({ isZaakspecifiekGeautoriseerd: true });

      expect(ownerOf(behandelaarSelect(), MatFormField).subscriptSizing).toBe(
        "dynamic",
      );
      expect(ownerOf(groepSelect(), MatFormField).subscriptSizing).toBe(
        "fixed",
      );
    });

    it("becomes required when the zaak is marked zaakspecifiek geautoriseerd in the form", async () => {
      const { user } = await renderZaak({
        isZaakspecifiekGeautoriseerd: false,
      });

      await user.click(zaakspecifiekCheckbox());
      await changeOmschrijvingWithReden(user);

      expect(behandelaarSelect()).toBeRequired();
      expect(submitButton()).toBeDisabled();
    });

    it("keeps opslaan disabled when marking a zaak without behandelaar by an employee who cannot assign one", async () => {
      const { user } = await renderZaak({
        isZaakspecifiekGeautoriseerd: false,
        rechten: fromPartial<GeneratedType<"RestZaakRechten">>({
          canWijzigen: true,
          canWijzigenDoorlooptijd: true,
          canToekennen: false,
        }),
      });

      await user.click(zaakspecifiekCheckbox());
      await changeOmschrijvingWithReden(user);

      expect(behandelaarSelect()).toHaveAttribute("aria-disabled", "true");
      expect(screen.getByText(explanation)).toBeInTheDocument();
      expect(submitButton()).toBeDisabled();
    });

    it("offers no behandelaar again once the zaakspecifieke autorisatie is unticked", async () => {
      const { user } = await renderZaak({ isZaakspecifiekGeautoriseerd: true });

      await user.click(behandelaarSelect());
      expect(
        await screen.findByRole("option", { name: "User 1" }),
      ).toBeInTheDocument();
      expect(
        screen.queryByRole("option", { name: "geen.generiek" }),
      ).not.toBeInTheDocument();
      await user.keyboard("{Escape}");

      await user.click(zaakspecifiekCheckbox());
      await user.click(behandelaarSelect());

      expect(
        screen.getByRole("option", { name: "geen.generiek" }),
      ).toBeInTheDocument();
    });

    it("is optional when the zaak is not zaakspecifiek geautoriseerd", async () => {
      const { user } = await renderZaak({
        isZaakspecifiekGeautoriseerd: false,
      });

      await changeOmschrijvingWithReden(user);

      expect(behandelaarSelect()).not.toBeRequired();
      expect(screen.queryByText(explanation)).not.toBeInTheDocument();
      expect(submitButton()).toBeEnabled();
    });

    describe("whose behandelaar is no longer a member of its group", () => {
      it("keeps that behandelaar, so that other zaakgegevens can still be saved", async () => {
        const { user } = await renderZaak(
          { isZaakspecifiekGeautoriseerd: true, behandelaar },
          [groepslid],
        );

        await changeOmschrijvingWithReden(user);

        expect(behandelaarSelect()).toHaveTextContent("User 1");
        expect(submitButton()).toBeEnabled();
      });

      it("offers only the members of another group once that group is chosen", async () => {
        const { user } = await renderZaak(
          { isZaakspecifiekGeautoriseerd: true, behandelaar },
          [groepslid],
        );

        await choose(
          user,
          screen.getByRole("combobox", { name: /groep/i }),
          "G2",
        );
        await user.click(behandelaarSelect());

        expect(
          screen.queryByRole("option", { name: "User 1" }),
        ).not.toBeInTheDocument();
        expect(
          screen.getByRole("option", { name: "User 2" }),
        ).toBeInTheDocument();
      });

      it("is not offered on a zaak that is not zaakspecifiek geautoriseerd", async () => {
        const { user } = await renderZaak(
          { isZaakspecifiekGeautoriseerd: false, behandelaar },
          [groepslid],
        );

        await user.click(behandelaarSelect());

        expect(
          await screen.findByRole("option", { name: "User 2" }),
        ).toBeInTheDocument();
        expect(
          screen.queryByRole("option", { name: "User 1" }),
        ).not.toBeInTheDocument();
      });
    });
  });
  describe("lifting the zaakspecifieke autorisatie", () => {
    const markedZaak = {
      zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
        uuid: "zaaktype-123",
        omschrijving: "Test zaaktype",
        zaakafhandelparameters: { isZaakspecifiekAutoriseerbaar: true },
      }),
      isZaakspecifiekGeautoriseerd: true,
      behandelaar: zaakBehandelaar,
    };

    const mockOpheffenDialog = (isConfirmed: boolean) =>
      jest
        .spyOn(
          TestBed.inject(ZaakDialogService),
          "openZaakspecifiekeAutorisatieOpheffen",
        )
        .mockReturnValue(fromPartial({ afterClosed: () => of(isConfirmed) }));

    it("asks for confirmation and then sends the lifting in the update request", async () => {
      const { user } = await renderComponent(markedZaak);
      const openOpheffenDialog = mockOpheffenDialog(true);
      await user.click(zaakspecifiekCheckbox());

      await submitWithReden(user);

      expect(openOpheffenDialog).toHaveBeenCalledTimes(1);
      const request = expectUpdateZaakRequest();
      expect(sentZaak(request).zaak).toEqual(
        expect.objectContaining({ isZaakspecifiekGeautoriseerd: false }),
      );
      request.flush({});
    });

    it("saves nothing and keeps the form open when the dialog is closed", async () => {
      const { user } = await renderComponent(markedZaak);
      const openOpheffenDialog = mockOpheffenDialog(false);
      await user.click(zaakspecifiekCheckbox());

      await submitWithReden(user);

      expect(openOpheffenDialog).toHaveBeenCalledTimes(1);
      httpTestingController().expectNone(
        (request) =>
          request.method === "PATCH" &&
          request.url.includes("/rest/zaken/zaak/zaak-123"),
      );
      expect(mockSideNav.close).not.toHaveBeenCalled();
      expect(submitButton()).toBeEnabled();
    });

    it("asks for no confirmation when the marking stays", async () => {
      const { user } = await renderComponent(markedZaak);
      const openOpheffenDialog = mockOpheffenDialog(true);
      await changeOmschrijvingWithReden(user);

      await user.click(submitButton());

      expect(openOpheffenDialog).not.toHaveBeenCalled();
      const request = expectUpdateZaakRequest();
      expect(sentZaak(request).zaak.isZaakspecifiekGeautoriseerd).toBe(true);
      request.flush({});
    });
  });
  describe("refusal of a zaakspecifiek geautoriseerde zaak", () => {
    const refusal = (message: string) => ({
      body: { message },
      options: { status: 400, statusText: "Bad Request" },
    });

    it("shows the missing roltype refusal on a handover, and the single request leaves the zaakgegevens unsaved", async () => {
      const { user } = await renderComponent(
        {},
        { usersInGroup: { [zaakGroup.id]: [otherUser] } },
      );
      await choose(user, behandelaarSelect(), "Other user");

      await submitWithReden(user);

      const { body, options } = refusal(
        "msg.error.zaakspecifiek.geautoriseerde.medewerker.roltype.not.found",
      );
      expectUpdateZaakRequest().flush(body, options);

      expect(
        await screen.findByText(
          "msg.error.zaakspecifiek.geautoriseerde.medewerker.roltype.not.found",
        ),
      ).toBeInTheDocument();
      httpTestingController().verify();
    });

    it("shows the release refusal, and the single request leaves the zaakgegevens unsaved", async () => {
      const { user } = await renderComponent(
        { behandelaar: zaakBehandelaar },
        { usersInGroup: { [zaakGroup.id]: [zaakBehandelaar] } },
      );
      await choose(user, behandelaarSelect(), "geen.generiek");

      await submitWithReden(user);

      const { body, options } = refusal(
        "msg.error.zaakspecifiek.geautoriseerde.zaak.cannot.be.released",
      );
      expectUpdateZaakRequest().flush(body, options);

      expect(
        await screen.findByText(
          "msg.error.zaakspecifiek.geautoriseerde.zaak.cannot.be.released",
        ),
      ).toBeInTheDocument();
      httpTestingController().verify();
    });
  });
});
