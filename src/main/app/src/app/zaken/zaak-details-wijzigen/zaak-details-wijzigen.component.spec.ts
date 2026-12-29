/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MatFormField } from "@angular/material/form-field";
import { MatDrawer } from "@angular/material/sidenav";
import { By } from "@angular/platform-browser";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { ReferentieTabelService } from "src/app/admin/referentie-tabel.service";
import { toPickedDate } from "src/app/date-time";
import { fromPartial } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { IdentityService } from "../../identity/identity.service";
import { FormHelper } from "../../shared/form/helpers";
import { ZacSelect } from "../../shared/form/select/select";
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

  const baseZaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "zaak-123",
    omschrijving: "Test zaak",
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
      groups = [],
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

    const { fixture, rerender } = await render(CaseDetailsEditComponent, {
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
    const component = fixture.componentInstance;
    const form = component["form"];
    if (zaak.groep && groups.some(({ id }) => id === zaak.groep?.id))
      await waitFor(() =>
        expect(form.controls.groep.value?.id).toBe(zaak.groep?.id),
      );

    return { fixture, component, form, rerender, user: userEvent.setup() };
  };

  const httpTestingController = () => TestBed.inject(HttpTestingController);

  const dateInput = (name: RegExp) =>
    screen.getByLabelText<HTMLInputElement>(name);

  const select = (name: RegExp) => screen.getByRole("combobox", { name });

  const submitButton = () =>
    screen.getByRole("button", { name: "actie.opslaan" });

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
    const communicationChannelOptions = () =>
      screen.getAllByRole("option").map((option) => option.textContent.trim());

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

      expect(communicationChannelOptions()).toEqual(["email", "telefoon"]);
    });

    it("adds the communicatiekanaal of the zaak when the reference table no longer has it", async () => {
      const { user } = await renderComponent({ communicatiekanaal: "duif" });
      await user.click(communicationChannelSelect());

      expect(communicationChannelOptions()).toEqual([
        "email",
        "telefoon",
        "post",
        "duif",
      ]);
    });

    it("lists the communicatiekanaal of the zaak once when the reference table has it", async () => {
      const { user } = await renderComponent({
        communicatiekanaal: "telefoon",
      });
      await user.click(communicationChannelSelect());

      expect(communicationChannelOptions()).toEqual([
        "email",
        "telefoon",
        "post",
      ]);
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
        const { form } = await renderComponent(zaakWithAllDates("2024-01-10"));

        form.controls.startdatum.setValue(toPickedDate("2024-01-25"));

        expect(form.controls.startdatum.errors).toEqual(
          FormHelper.CustomErrorMessage(
            "msg.error.date.invalid.datum.start-na-streef",
          ),
        );
      });

      it("sets error on einddatumGepland when einddatumGepland changes to before startdatum", async () => {
        const { form } = await renderComponent(zaakWithAllDates("2024-01-10"));

        form.controls.einddatumGepland.setValue(toPickedDate("2024-01-05"));

        expect(form.controls.einddatumGepland.errors).toEqual(
          FormHelper.CustomErrorMessage(
            "msg.error.date.invalid.datum.start-na-streef",
          ),
        );
      });
    });

    describe("start-na-fatale: startdatum after uiterlijkeEinddatumAfdoening", () => {
      it("sets error on startdatum when startdatum changes to after uiterlijkeEinddatumAfdoening", async () => {
        const { form } = await renderComponent(zaakWithAllDates("2024-01-10"));

        form.controls.startdatum.setValue(toPickedDate("2024-02-01"));

        expect(form.controls.startdatum.errors).toEqual(
          FormHelper.CustomErrorMessage(
            "msg.error.date.invalid.datum.start-na-fatale",
          ),
        );
      });

      it("sets error on uiterlijkeEinddatumAfdoening when it changes to before startdatum", async () => {
        const { form } = await renderComponent({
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

        form.controls.uiterlijkeEinddatumAfdoening.setValue(
          toPickedDate("2024-01-15"),
        );

        expect(form.controls.uiterlijkeEinddatumAfdoening.errors).toEqual(
          FormHelper.CustomErrorMessage(
            "msg.error.date.invalid.datum.start-na-fatale",
          ),
        );
      });
    });

    describe("streef-na-fatale: einddatumGepland after uiterlijkeEinddatumAfdoening", () => {
      it("sets error on einddatumGepland when it changes to after uiterlijkeEinddatumAfdoening", async () => {
        const { form } = await renderComponent(zaakWithAllDates("2024-01-01"));

        form.controls.einddatumGepland.setValue(toPickedDate("2024-02-01"));

        expect(form.controls.einddatumGepland.errors).toEqual(
          FormHelper.CustomErrorMessage(
            "msg.error.date.invalid.datum.streef-na-fatale",
          ),
        );
      });

      it("sets error on uiterlijkeEinddatumAfdoening when it changes to before einddatumGepland", async () => {
        const { form } = await renderComponent(zaakWithAllDates("2024-01-01"));

        form.controls.uiterlijkeEinddatumAfdoening.setValue(
          toPickedDate("2024-01-15"),
        );

        expect(form.controls.uiterlijkeEinddatumAfdoening.errors).toEqual(
          FormHelper.CustomErrorMessage(
            "msg.error.date.invalid.datum.streef-na-fatale",
          ),
        );
      });
    });
  });

  describe("current group in groep dropdown", () => {
    it("should offer the behandelaar groups of the zaaktype of the zaak", async () => {
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "Group",
      });
      const { component } = await renderComponent(
        { groep: undefined },
        { groups: [group] },
      );

      expect(component["groups"]()).toEqual([group]);
    });

    it("should prepend the current group when it is not in the list", async () => {
      const activeGroup = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "Active Group",
        isActive: true,
      });
      const { component } = await renderComponent(
        {
          groep: { id: "g-inactive", naam: "Inactive Group", isActive: false },
        },
        { groups: [activeGroup] },
      );

      const groups = component["groups"]();

      expect(groups).toHaveLength(2);
      expect(groups[0]).toMatchObject({ id: "g-inactive", isActive: false });
      expect(groups[1]).toEqual(activeGroup);
    });

    it("should not prepend the group when it is already in the list", async () => {
      const activeGroup = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "Active Group",
        isActive: true,
      });
      const { component } = await renderComponent(
        {
          groep: { id: "g1", naam: "Active Group", isActive: true },
        },
        { groups: [activeGroup] },
      );

      const groups = component["groups"]();

      expect(groups).toHaveLength(1);
      expect(groups[0]).toEqual(activeGroup);
    });

    it("should not prepend when zaak.groep is undefined", async () => {
      const activeGroup = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "Active Group",
        isActive: true,
      });
      const { component } = await renderComponent(
        { groep: undefined },
        { groups: [activeGroup] },
      );

      const groups = component["groups"]();

      expect(groups).toHaveLength(1);
    });
  });

  describe("reading the groups and users again", () => {
    const group = fromPartial<GeneratedType<"RestGroup">>({
      id: "g1",
      naam: "Groep 1",
    });
    const zaakBehandelaar = fromPartial<GeneratedType<"RestUser">>({
      username: "user-123",
      naam: "testuser",
    });
    const otherUser = fromPartial<GeneratedType<"RestUser">>({
      username: "other-user",
      naam: "Other user",
    });

    const renderZaakWithGroupAndBehandelaar = async () => {
      const view = await renderComponent(
        { groep: group, behandelaar: zaakBehandelaar },
        { groups: [group], usersInGroup: { [group.id]: [zaakBehandelaar] } },
      );
      await waitFor(() =>
        expect(view.form.controls.behandelaar.value).toEqual(zaakBehandelaar),
      );
      return view;
    };

    it("should pre-select the groep and behandelaar of the zaak", async () => {
      const { form } = await renderZaakWithGroupAndBehandelaar();

      expect(form.controls.groep.value).toEqual(group);
      expect(form.controls.behandelaar.value).toEqual(zaakBehandelaar);
    });

    it("should keep the groep that the user cleared", async () => {
      const { component, form } = await renderZaakWithGroupAndBehandelaar();
      form.controls.groep.setValue(null);

      seedBehandelaarGroups([
        group,
        fromPartial<GeneratedType<"RestGroup">>({ id: "g2", naam: "Groep 2" }),
      ]);
      await waitFor(() => expect(component["groups"]()).toHaveLength(2));

      expect(form.controls.groep.value).toBeNull();
    });

    it("should keep the behandelaar that the user cleared", async () => {
      const { component, form } = await renderZaakWithGroupAndBehandelaar();
      form.controls.behandelaar.setValue(null);

      seedUsersInGroup(group.id, [zaakBehandelaar, otherUser]);
      await waitFor(() => expect(component["users"]()).toHaveLength(2));

      expect(form.controls.behandelaar.value).toBeNull();
    });
  });

  describe("groupDisplayValue", () => {
    it("should append (inactief) suffix for an inactive group", async () => {
      const { component } = await renderComponent();
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "Test Group",
        isActive: false,
      });
      const result = component["groupDisplayValue"](group);
      expect(result).toContain("Test Group");
      expect(result).toContain("inactief");
    });

    it("should return just the naam for an active group", async () => {
      const { component } = await renderComponent();
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "Test Group",
        isActive: true,
      });
      expect(component["groupDisplayValue"](group)).toBe("Test Group");
    });
  });

  describe("submit button validity after date changes", () => {
    it("form is invalid when startdatum is cleared", async () => {
      const { form } = await renderComponent();

      form.controls.startdatum.reset();

      expect(form.valid).toBe(false);
    });

    it("form is invalid when a date violation exists", async () => {
      const { form } = await renderComponent({
        startdatum: "2024-01-10",
        einddatumGepland: "2024-01-20",
        uiterlijkeEinddatumAfdoening: "2024-01-30",
        zaaktype: {
          uuid: "zaaktype-123",
          omschrijving: "Test zaaktype",
          hasServicenorm: true,
        } as Partial<
          GeneratedType<"RestZaaktype">
        > as unknown as GeneratedType<"RestZaaktype">,
      });

      form.controls.startdatum.setValue(toPickedDate("2024-01-25"));

      expect(form.valid).toBe(false);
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
      const { form, changeElsewhere } = await renderTranslated();
      const omschrijving = form.controls.omschrijving;
      omschrijving.setValue("fakeEigenOmschrijving");
      omschrijving.markAsDirty();

      await changeElsewhere({ omschrijving: "fakeOmschrijvingElders" });

      expect(omschrijving.value).toBe("fakeEigenOmschrijving");
    });

    it("says nothing when the zaak changed elsewhere in no field of the form", async () => {
      const { changeElsewhere } = await renderTranslated();

      await changeElsewhere({ identificatie: "fakeIdentificatie" });

      expect(screen.queryByRole("status")).not.toBeInTheDocument();
    });
  });

  describe("initialisation", () => {
    it("maps vertrouwelijkheidaanduiding to the matching select option", async () => {
      const { form } = await renderComponent({
        vertrouwelijkheidaanduiding: "OPENBAAR",
      });
      expect(form.controls.vertrouwelijkheidaanduiding.value?.value).toBe(
        "OPENBAAR",
      );
    });

    it("patches toelichting from the zaak value", async () => {
      const { form } = await renderComponent({
        toelichting: "een toelichting",
      });
      expect(form.controls.toelichting.value).toBe("een toelichting");
    });
  });

  const expectUpdateZaakRequest = () =>
    httpTestingController().expectOne(
      (request) =>
        request.method === "PATCH" &&
        request.url.includes("/rest/zaken/zaak/zaak-123"),
    );

  describe("reden field", () => {
    it("is disabled on initialisation", async () => {
      const { form } = await renderComponent();
      expect(form.controls.reden.disabled).toBe(true);
    });

    it("becomes enabled when the form is marked dirty via a value change", async () => {
      const { form } = await renderComponent();
      form.controls.omschrijving.markAsDirty();
      form.controls.omschrijving.updateValueAndValidity();
      expect(form.controls.reden.enabled).toBe(true);
    });
  });

  describe("groep valueChanges", () => {
    it("loads users and enables behandelaar when a group is selected (toekennen=true)", async () => {
      const { component, form } = await renderComponent();
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g2",
        naam: "Groep 2",
      });
      const usersInGroup = [
        fromPartial<GeneratedType<"RestUser">>({
          username: "u1",
          naam: "User 1",
        }),
      ];
      seedUsersInGroup("g2", usersInGroup);
      form.controls.groep.setValue(group);
      expect(component["users"]()).toEqual(usersInGroup);
      expect(form.controls.behandelaar.enabled).toBe(true);
    });

    it("resets and disables behandelaar when groep is set to null", async () => {
      const { form } = await renderComponent();
      form.controls.groep.setValue(null);
      expect(form.controls.behandelaar.disabled).toBe(true);
      expect(form.controls.behandelaar.value).toBeNull();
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

    it("is enabled when form is valid and dirty", async () => {
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "G1",
      });
      const { form } = await renderComponent(
        { groep: group },
        { groups: [group] },
      );
      form.controls.reden.enable();
      form.controls.reden.setValue("een reden");
      form.markAsDirty();

      await waitFor(() => expect(submitButton()).toBeEnabled());
    });

    it("becomes enabled while the user types a new omschrijving and a reden", async () => {
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "G1",
      });
      const { user } = await renderComponent(
        { groep: group },
        { groups: [group] },
      );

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
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "G1",
      });
      const { user } = await renderComponent(
        { groep: group },
        { groups: [group] },
      );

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

  describe("onSubmit()", () => {
    it("sends the zaak update and closes sideNav on success", async () => {
      const { component, form } = await renderComponent();
      form.controls.reden.enable();
      form.controls.reden.setValue("een reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(request.request.body).toEqual(
        expect.objectContaining({ reden: "een reden" }),
      );

      request.flush({});
      await new Promise(requestAnimationFrame);

      expect(mockSideNav.close).toHaveBeenCalled();
    });

    it("sends the startdatum, einddatum gepland and uiterlijke einddatum afdoening as dates without a time", async () => {
      const { component, form } = await renderComponent({
        startdatum: "2024-01-10",
        einddatumGepland: "2024-01-20",
        uiterlijkeEinddatumAfdoening: "2024-01-30",
      });
      form.controls.reden.enable();
      form.controls.reden.setValue("een reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(request.request.body.zaak).toEqual(
        expect.objectContaining({
          startdatum: "2024-01-10",
          einddatumGepland: "2024-01-20",
          uiterlijkeEinddatumAfdoening: "2024-01-30",
        }),
      );
      request.flush({});
    });

    it("sends a changed behandelaar in the same request as the rest of the zaakgegevens", async () => {
      const { component, form } = await renderComponent();
      jest.spyOn(
        TestBed.inject(ZakenService),
        "toekennenAanIngelogdeMedewerker",
      );
      form.controls.behandelaar.enable();
      form.controls.behandelaar.setValue(
        fromPartial<GeneratedType<"RestUser">>({
          username: "other-user",
          naam: "Other User",
        }),
      );
      form.controls.reden.enable();
      form.controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(request.request.body.zaak).toEqual(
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
      const { component, form } = await renderComponent({
        behandelaar: fromPartial<GeneratedType<"RestUser">>({
          username: "user-123",
          naam: "testuser",
        }),
      });
      form.controls.behandelaar.enable();
      form.controls.behandelaar.setValue(null);
      form.controls.behandelaar.markAsDirty();
      form.controls.reden.enable();
      form.controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(request.request.body.isBehandelaarVrijgegeven).toBe(true);
      expect(request.request.body.zaak.behandelaar).toBeUndefined();
      request.flush({});
    });

    it("keeps a behandelaar that the form left empty because they are no longer in the group of the zaak", async () => {
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "Groep 1",
      });
      const { component, form } = await renderComponent(
        {
          groep: group,
          behandelaar: fromPartial<GeneratedType<"RestUser">>({
            username: "user-123",
            naam: "testuser",
          }),
        },
        { groups: [group] },
      );
      form.controls.reden.enable();
      form.controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(request.request.body.isBehandelaarVrijgegeven).toBe(false);
      request.flush({});
    });

    it("releases the behandelaar when the groep changes to one they are not a member of", async () => {
      const currentGroup = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "Groep 1",
      });
      const otherGroup = fromPartial<GeneratedType<"RestGroup">>({
        id: "g2",
        naam: "Groep 2",
      });
      const { component, form } = await renderComponent(
        {
          groep: currentGroup,
          behandelaar: fromPartial<GeneratedType<"RestUser">>({
            username: "user-123",
            naam: "testuser",
          }),
        },
        { groups: [currentGroup, otherGroup] },
      );
      form.controls.groep.setValue(otherGroup);
      form.controls.reden.enable();
      form.controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(request.request.body.isBehandelaarVrijgegeven).toBe(true);
      expect(request.request.body.zaak.groep).toEqual(
        expect.objectContaining({ id: "g2" }),
      );
      request.flush({});
    });

    it("does not release a behandelaar that is still selected", async () => {
      const { component, form } = await renderComponent({
        behandelaar: fromPartial<GeneratedType<"RestUser">>({
          username: "user-123",
          naam: "testuser",
        }),
      });
      form.controls.behandelaar.enable();
      form.controls.behandelaar.setValue(
        fromPartial<GeneratedType<"RestUser">>({
          username: "user-123",
          naam: "testuser",
        }),
      );
      form.controls.reden.enable();
      form.controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(request.request.body.isBehandelaarVrijgegeven).toBe(false);
      request.flush({});
    });

    it("sends a single request when behandelaar and groep are unchanged", async () => {
      const { component, form } = await renderComponent();
      jest.spyOn(
        TestBed.inject(ZakenService),
        "toekennenAanIngelogdeMedewerker",
      );
      form.controls.reden.enable();
      form.controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      expect(
        TestBed.inject(ZakenService).toekennenAanIngelogdeMedewerker,
      ).not.toHaveBeenCalled();
      expectUpdateZaakRequest().flush({});
    });

    it("does not submit a second time while a submit is already in progress", async () => {
      const { component, form } = await renderComponent();
      form.controls.reden.enable();
      form.controls.reden.setValue("reden");

      component["onSubmit"](); // patch resolves → updateZaak PATCH goes in flight
      await new Promise(requestAnimationFrame);
      component["onSubmit"](); // updateZaak pending → must be ignored
      await new Promise(requestAnimationFrame);

      // Leaving the PATCH unflushed keeps updateZaakMutation pending.
      const requests = httpTestingController().match(
        (request) =>
          request.method === "PATCH" &&
          request.url.includes("/rest/zaken/zaak/zaak-123"),
      );
      expect(requests).toHaveLength(1);

      requests[0].flush({});
      await new Promise(requestAnimationFrame);
    });

    it("keeps the submit button disabled after a successful submit", async () => {
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "G1",
      });
      const { component, form } = await renderComponent(
        { groep: group },
        { groups: [group] },
      );
      form.controls.reden.enable();
      form.controls.reden.setValue("een reden");
      form.markAsDirty();
      await waitFor(() => expect(submitButton()).toBeEnabled());

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);
      expectUpdateZaakRequest().flush({});
      await waitFor(() => expect(mockSideNav.close).toHaveBeenCalled());

      await waitFor(() => expect(submitButton()).toBeDisabled());
    });

    it("caches the zaak returned by the save so the view updates without a refetch", async () => {
      const updatedZaak = fromPartial<GeneratedType<"RestZaak">>({
        uuid: "zaak-123",
        omschrijving: "fakeUpdatedOmschrijving",
      });
      const { component, form } = await renderComponent();
      const cacheZaak = jest.spyOn(TestBed.inject(ZakenService), "cacheZaak");
      form.controls.reden.enable();
      form.controls.reden.setValue("fakeReden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      expectUpdateZaakRequest().flush(updatedZaak);
      await new Promise(requestAnimationFrame);

      expect(cacheZaak).toHaveBeenCalledWith(updatedZaak);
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
      const { form } = await renderComponent({
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>(
          autoriseerbaarZaaktype,
        ),
        isZaakspecifiekGeautoriseerd: false,
      });

      expect(
        screen.getByRole("checkbox", {
          name: /is-zaakspecifiek-geautoriseerd/i,
        }),
      ).toBeEnabled();
      expect(form.controls.isZaakspecifiekGeautoriseerd.value).toBe(false);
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
      const { component, form } = await renderComponent({
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>(
          autoriseerbaarZaaktype,
        ),
        isZaakspecifiekGeautoriseerd: false,
      });
      form.controls.isZaakspecifiekGeautoriseerd.setValue(true);
      form.controls.reden.enable();
      form.controls.reden.setValue("fakeReden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(request.request.body.zaak).toEqual(
        expect.objectContaining({ isZaakspecifiekGeautoriseerd: true }),
      );
      request.flush({});
    });

    it("leaves the marking out of the update request when the control is unchecked", async () => {
      const { component, form } = await renderComponent({
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>(
          autoriseerbaarZaaktype,
        ),
        isZaakspecifiekGeautoriseerd: false,
      });
      form.controls.reden.enable();
      form.controls.reden.setValue("fakeReden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(
        request.request.body.zaak?.isZaakspecifiekGeautoriseerd,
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

    const behandelaarSelect = () =>
      screen.getByRole("combobox", { name: /behandelaar/i });
    const zaakspecifiekCheckbox = () =>
      screen.getByRole("checkbox", { name: /is-zaakspecifiek-geautoriseerd/i });

    const choose = async (
      user: ReturnType<typeof userEvent.setup>,
      select: HTMLElement,
      option: string,
    ) => {
      await user.click(select);
      await user.click(screen.getByRole("option", { name: option }));
    };

    const changeOmschrijvingWithReden = async (
      user: ReturnType<typeof userEvent.setup>,
    ) => {
      const omschrijving = screen.getByRole("textbox", {
        name: /omschrijving/i,
      });
      await user.clear(omschrijving);
      await user.type(omschrijving, "fakeOmschrijving");
      await user.type(
        screen.getByRole("textbox", { name: /reden/i }),
        "fakeReden",
      );
    };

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
      const { form } = await renderZaak({ isZaakspecifiekGeautoriseerd: true });

      // jsdom does not deliver the blur that marks a mat-select as touched
      form.controls.behandelaar.markAsTouched();

      await waitFor(() => expect(behandelaarSelect()).toBeInvalid());
      expect(screen.getByText(explanation)).toBeInTheDocument();
    });

    it("lets the explanation grow the behandelaar field, so it does not run under the next field", async () => {
      const { fixture } = await renderZaak({
        isZaakspecifiekGeautoriseerd: true,
      });

      const subscriptSizingByKey = Object.fromEntries(
        fixture.debugElement
          .queryAll(By.directive(ZacSelect))
          .map((select) => [
            select.componentInstance.key(),
            select.query(By.directive(MatFormField)).componentInstance
              .subscriptSizing,
          ]),
      );

      expect(subscriptSizingByKey).toEqual(
        expect.objectContaining({ behandelaar: "dynamic", groep: "fixed" }),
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
    };

    const mockOpheffenDialog = (isConfirmed: boolean) =>
      jest
        .spyOn(
          TestBed.inject(ZaakDialogService),
          "openZaakspecifiekeAutorisatieOpheffen",
        )
        .mockReturnValue(fromPartial({ afterClosed: () => of(isConfirmed) }));

    const submitWithReden = async (component: CaseDetailsEditComponent) => {
      const form = component["form"];
      form.controls.reden.enable();
      form.controls.reden.setValue("fakeReden");
      component["onSubmit"]();
      await new Promise(requestAnimationFrame);
    };

    it("asks for confirmation and then sends the lifting in the update request", async () => {
      const { component, form } = await renderComponent(markedZaak);
      const openOpheffenDialog = mockOpheffenDialog(true);
      form.controls.isZaakspecifiekGeautoriseerd.setValue(false);

      await submitWithReden(component);

      expect(openOpheffenDialog).toHaveBeenCalledTimes(1);
      const request = expectUpdateZaakRequest();
      expect(request.request.body.zaak).toEqual(
        expect.objectContaining({ isZaakspecifiekGeautoriseerd: false }),
      );
      request.flush({});
    });

    it("saves nothing and keeps the form open when the dialog is closed", async () => {
      jest.mocked(mockSideNav.close).mockClear();
      const { component, form } = await renderComponent(markedZaak);
      mockOpheffenDialog(false);
      form.controls.isZaakspecifiekGeautoriseerd.setValue(false);

      await submitWithReden(component);

      httpTestingController().expectNone(
        (request) =>
          request.method === "PATCH" &&
          request.url.includes("/rest/zaken/zaak/zaak-123"),
      );
      expect(mockSideNav.close).not.toHaveBeenCalled();
    });

    it("asks for no confirmation when the marking stays", async () => {
      const { component } = await renderComponent(markedZaak);
      const openOpheffenDialog = mockOpheffenDialog(true);

      await submitWithReden(component);

      expect(openOpheffenDialog).not.toHaveBeenCalled();
      const request = expectUpdateZaakRequest();
      expect(request.request.body.zaak?.isZaakspecifiekGeautoriseerd).toBe(
        true,
      );
      request.flush({});
    });
  });
  describe("refusal of a zaakspecifiek geautoriseerde zaak", () => {
    const refusal = (message: string) => ({
      body: { message },
      options: { status: 400, statusText: "Bad Request" },
    });

    it("shows the missing roltype refusal on a handover, and the single request leaves the zaakgegevens unsaved", async () => {
      const { component, form } = await renderComponent();
      form.controls.behandelaar.enable();
      form.controls.behandelaar.setValue(
        fromPartial<GeneratedType<"RestUser">>({
          username: "other-user",
          naam: "Other User",
        }),
      );
      form.controls.reden.enable();
      form.controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const { body, options } = refusal(
        "msg.error.zaakspecifiek.geautoriseerde.medewerker.roltype.not.found",
      );
      expectUpdateZaakRequest().flush(body, options);
      await new Promise(requestAnimationFrame);

      expect(
        await screen.findByText(
          "msg.error.zaakspecifiek.geautoriseerde.medewerker.roltype.not.found",
        ),
      ).toBeInTheDocument();
      httpTestingController().verify();
    });

    it("shows the release refusal, and the single request leaves the zaakgegevens unsaved", async () => {
      const { component, form } = await renderComponent({
        behandelaar: fromPartial<GeneratedType<"RestUser">>({
          username: "user-123",
          naam: "testuser",
        }),
      });
      form.controls.behandelaar.enable();
      form.controls.behandelaar.setValue(null);
      form.controls.behandelaar.markAsDirty();
      form.controls.reden.enable();
      form.controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const { body, options } = refusal(
        "msg.error.zaakspecifiek.geautoriseerde.zaak.cannot.be.released",
      );
      expectUpdateZaakRequest().flush(body, options);
      await new Promise(requestAnimationFrame);

      expect(
        await screen.findByText(
          "msg.error.zaakspecifiek.geautoriseerde.zaak.cannot.be.released",
        ),
      ).toBeInTheDocument();
      httpTestingController().verify();
    });
  });
});
