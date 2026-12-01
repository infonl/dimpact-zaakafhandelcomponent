/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HarnessLoader } from "@angular/cdk/testing";
import { TestbedHarnessEnvironment } from "@angular/cdk/testing/testbed";
import { provideHttpClient, withXhr } from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { provideZonelessChangeDetection } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { MatButtonHarness } from "@angular/material/button/testing";
import { MatDatepickerInputHarness } from "@angular/material/datepicker/testing";
import { MatFormField } from "@angular/material/form-field";
import { MatSelectHarness } from "@angular/material/select/testing";
import { MatDrawer } from "@angular/material/sidenav";
import { By } from "@angular/platform-browser";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { provideRouter } from "@angular/router";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { notifyManager } from "@tanstack/query-core";
import { screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { ReferentieTabelService } from "src/app/admin/referentie-tabel.service";
import { UtilService } from "src/app/core/service/util.service";
import { provideZacDateAdapter, toPickedDate } from "src/app/date-time";
import { forgetCachedRead, fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { IdentityService } from "../../identity/identity.service";
import { FormHelper } from "../../shared/form/helpers";
import { ZacSelect } from "../../shared/form/select/select";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakDialogService } from "../zaak-dialog.service";
import { ZakenService } from "../zaken.service";
import { CaseDetailsEditComponent } from "./zaak-details-wijzigen.component";

describe(CaseDetailsEditComponent.name, () => {
  let fixture: ComponentFixture<CaseDetailsEditComponent>;
  let loader: HarnessLoader;
  let component: CaseDetailsEditComponent;

  let referentieTabelService: ReferentieTabelService;
  let utilService: UtilService;
  let identityService: IdentityService;
  let zakenService: ZakenService;
  let httpTestingController: HttpTestingController;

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

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [CaseDetailsEditComponent, NoopAnimationsModule],
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr()),
        provideHttpClientTesting(),
        provideRouter([]),
        provideQueryClient(testQueryClient),
        provideZonelessChangeDetection(),
        provideZacDateAdapter(),
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(CaseDetailsEditComponent);
    loader = TestbedHarnessEnvironment.loader(fixture);
    component = fixture.componentInstance;

    referentieTabelService = TestBed.inject(ReferentieTabelService);
    utilService = TestBed.inject(UtilService);
    identityService = TestBed.inject(IdentityService);
    zakenService = TestBed.inject(ZakenService);
    httpTestingController = TestBed.inject(HttpTestingController);

    seedBehandelaarGroups([]);
    for (const groupId of ["g1", "g2", "g-inactive"])
      seedUsersInGroup(groupId, []);
    testQueryClient.setQueryData(
      referentieTabelService.listCommunicatiekanalen().queryKey,
      ["email", "telefoon", "post"],
    );
    jest.spyOn(utilService, "getEnumAsSelectList").mockReturnValue([
      { label: "Openbaar", value: "openbaar" },
      { label: "Beperkt openbaar", value: "beperkt_openbaar" },
    ]);
  });

  function seedBehandelaarGroups(groups: GeneratedType<"RestGroup">[]) {
    testQueryClient.setQueryData(
      identityService.listBehandelaarGroupsForZaaktype("Test zaaktype")
        .queryKey,
      groups,
    );
  }

  function seedUsersInGroup(
    groupId: string,
    users: GeneratedType<"RestUser">[],
  ) {
    testQueryClient.setQueryData(
      identityService.listUsersInGroup(groupId).queryKey,
      users,
    );
  }

  const renderComponent = (
    zaakOverrides: Partial<GeneratedType<"RestZaak">> = {},
  ) => {
    const zaak = fromPartial<GeneratedType<"RestZaak">>({
      ...baseZaak,
      ...zaakOverrides,
    });

    fixture.componentRef.setInput("zaak", zaak);
    fixture.componentRef.setInput("loggedInUser", mockLoggedInUser);
    fixture.componentRef.setInput("sideNav", mockSideNav);

    fixture.detectChanges();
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
        // Arrange
        renderComponent({
          zaaktype: {
            uuid: "zaaktype-123",
            omschrijving: "Test zaaktype",
            hasServicenorm: servicenormValue,
          } as Partial<
            GeneratedType<"RestZaaktype">
          > as unknown as GeneratedType<"RestZaaktype">,
        });

        // Act
        await fixture.whenStable();

        // Assert
        const dateInputs = await loader.getAllHarnesses(
          MatDatepickerInputHarness,
        );
        const einddatumGeplandInput = dateInputs[1]; // einddatumGepland
        expect(await einddatumGeplandInput.isDisabled()).toBe(expectedDisabled);
      },
    );
  });

  describe("communicatiekanaal options", () => {
    const communicationChannelOptions = () =>
      screen.getAllByRole("option").map((option) => option.textContent?.trim());

    const openCommunicationChannelSelect = async () => {
      await userEvent
        .setup()
        .click(screen.getByRole("combobox", { name: /communicatiekanaal/i }));
      fixture.detectChanges();
    };

    it("offers the communicatiekanalen without the e-formulier", async () => {
      const { queryKey } = referentieTabelService.listCommunicatiekanalen();
      forgetCachedRead(queryKey);
      renderComponent({ communicatiekanaal: undefined });

      httpTestingController
        .expectOne("/rest/referentietabellen/communicatiekanaal/false")
        .flush(["email", "telefoon"]);
      await waitFor(() =>
        expect(testQueryClient.getQueryData(queryKey)).toBeDefined(),
      );
      await fixture.whenStable();
      await openCommunicationChannelSelect();

      expect(communicationChannelOptions()).toEqual(["email", "telefoon"]);
    });

    it("adds the communicatiekanaal of the zaak when the reference table no longer has it", async () => {
      renderComponent({ communicatiekanaal: "duif" });
      await fixture.whenStable();
      await openCommunicationChannelSelect();

      expect(communicationChannelOptions()).toEqual([
        "email",
        "telefoon",
        "post",
        "duif",
      ]);
    });

    it("lists the communicatiekanaal of the zaak once when the reference table has it", async () => {
      renderComponent({ communicatiekanaal: "telefoon" });
      await fixture.whenStable();
      await openCommunicationChannelSelect();

      expect(communicationChannelOptions()).toEqual([
        "email",
        "telefoon",
        "post",
      ]);
    });
  });

  describe("form control disabling based on permissions", () => {
    it("should disable specific controls when user lacks wijzigen permission", async () => {
      // Arrange
      renderComponent({
        rechten: {
          canWijzigen: false,
          canWijzigenDoorlooptijd: true,
          canToekennen: true,
        } as Partial<
          GeneratedType<"RestZaakRechten">
        > as unknown as GeneratedType<"RestZaakRechten">,
      });

      // Act
      await fixture.whenStable();

      // Assert
      const selects = await loader.getAllHarnesses(MatSelectHarness);

      expect(await selects[2].isDisabled()).toBe(true); // communicatiekanaal
      expect(await selects[3].isDisabled()).toBe(true); // vertrouwelijkheidaanduiding
    });

    it("should disable controls when user lacks toekennen permission", async () => {
      // Arrange
      renderComponent({
        rechten: {
          canWijzigen: true,
          canWijzigenDoorlooptijd: true,
          canToekennen: false,
        } as Partial<
          GeneratedType<"RestZaakRechten">
        > as unknown as GeneratedType<"RestZaakRechten">,
      });

      // Act
      await fixture.whenStable();

      // Assert
      const selects = await loader.getAllHarnesses(MatSelectHarness);
      expect(await selects[0].isDisabled()).toBe(true); // groep
    });

    it("should disable date controls when date changes are not allowed", async () => {
      // Arrange
      renderComponent({
        rechten: {
          canWijzigen: true,
          canWijzigenDoorlooptijd: false,
          canToekennen: true,
        } as Partial<
          GeneratedType<"RestZaakRechten">
        > as unknown as GeneratedType<"RestZaakRechten">,
      });

      // Act
      await fixture.whenStable();

      // Assert
      const dateInputs = await loader.getAllHarnesses(
        MatDatepickerInputHarness,
      );
      expect(await dateInputs[0].isDisabled()).toBe(true); // startdatum
      expect(await dateInputs[2].isDisabled()).toBe(true); // uiterlijkeEinddatumAfdoening
    });

    it("should not disable date controls when wijzigen and wijzigenDoorlooptijd are allowed, regardless of isProcesGestuurd", async () => {
      // Arrange
      renderComponent({
        rechten: {
          canWijzigen: true,
          canWijzigenDoorlooptijd: true,
          canToekennen: true,
        } as Partial<
          GeneratedType<"RestZaakRechten">
        > as unknown as GeneratedType<"RestZaakRechten">,
        isProcesGestuurd: true,
      });

      // Act
      await fixture.whenStable();

      // Assert
      const dateInputs = await loader.getAllHarnesses(
        MatDatepickerInputHarness,
      );
      expect(await dateInputs[0].isDisabled()).toBe(false); // startdatum
      expect(await dateInputs[2].isDisabled()).toBe(false); // uiterlijkeEinddatumAfdoening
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
      } as Partial<
        GeneratedType<"RestZaaktype">
      > as unknown as GeneratedType<"RestZaaktype">,
    });

    describe("start-na-streef: startdatum after einddatumGepland", () => {
      it("sets error on startdatum when startdatum changes to after einddatumGepland", () => {
        renderComponent(zaakWithAllDates("2024-01-10"));

        component["form"].controls.startdatum.setValue(
          toPickedDate("2024-01-25"),
        );

        expect(component["form"].controls.startdatum.errors).toEqual(
          FormHelper.CustomErrorMessage(
            "msg.error.date.invalid.datum.start-na-streef",
          ),
        );
      });

      it("sets error on einddatumGepland when einddatumGepland changes to before startdatum", () => {
        renderComponent(zaakWithAllDates("2024-01-10"));

        component["form"].controls.einddatumGepland.setValue(
          toPickedDate("2024-01-05"),
        );

        expect(component["form"].controls.einddatumGepland.errors).toEqual(
          FormHelper.CustomErrorMessage(
            "msg.error.date.invalid.datum.start-na-streef",
          ),
        );
      });
    });

    describe("start-na-fatale: startdatum after uiterlijkeEinddatumAfdoening", () => {
      it("sets error on startdatum when startdatum changes to after uiterlijkeEinddatumAfdoening", () => {
        renderComponent(zaakWithAllDates("2024-01-10"));

        component["form"].controls.startdatum.setValue(
          toPickedDate("2024-02-01"),
        );

        expect(component["form"].controls.startdatum.errors).toEqual(
          FormHelper.CustomErrorMessage(
            "msg.error.date.invalid.datum.start-na-fatale",
          ),
        );
      });

      it("sets error on uiterlijkeEinddatumAfdoening when it changes to before startdatum", () => {
        renderComponent({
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

        component["form"].controls.uiterlijkeEinddatumAfdoening.setValue(
          toPickedDate("2024-01-15"),
        );

        expect(
          component["form"].controls.uiterlijkeEinddatumAfdoening.errors,
        ).toEqual(
          FormHelper.CustomErrorMessage(
            "msg.error.date.invalid.datum.start-na-fatale",
          ),
        );
      });
    });

    describe("streef-na-fatale: einddatumGepland after uiterlijkeEinddatumAfdoening", () => {
      it("sets error on einddatumGepland when it changes to after uiterlijkeEinddatumAfdoening", () => {
        renderComponent(zaakWithAllDates("2024-01-01"));

        component["form"].controls.einddatumGepland.setValue(
          toPickedDate("2024-02-01"),
        );

        expect(component["form"].controls.einddatumGepland.errors).toEqual(
          FormHelper.CustomErrorMessage(
            "msg.error.date.invalid.datum.streef-na-fatale",
          ),
        );
      });

      it("sets error on uiterlijkeEinddatumAfdoening when it changes to before einddatumGepland", () => {
        renderComponent(zaakWithAllDates("2024-01-01"));

        component["form"].controls.uiterlijkeEinddatumAfdoening.setValue(
          toPickedDate("2024-01-15"),
        );

        expect(
          component["form"].controls.uiterlijkeEinddatumAfdoening.errors,
        ).toEqual(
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
      seedBehandelaarGroups([group]);

      renderComponent({ groep: undefined });

      expect(component["groups"]()).toEqual([group]);
    });

    it("should prepend the current group when it is not in the list", async () => {
      const activeGroup = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "Active Group",
        isActive: true,
      });
      seedBehandelaarGroups([activeGroup]);

      renderComponent({
        groep: { id: "g-inactive", naam: "Inactive Group", isActive: false },
      });
      await fixture.whenStable();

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
      seedBehandelaarGroups([activeGroup]);

      renderComponent({
        groep: { id: "g1", naam: "Active Group", isActive: true },
      });
      await fixture.whenStable();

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
      seedBehandelaarGroups([activeGroup]);

      renderComponent({ groep: undefined });
      await fixture.whenStable();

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

    async function settle() {
      await sleep();
      await fixture.whenStable();
    }

    async function renderZaakWithGroupAndBehandelaar() {
      seedBehandelaarGroups([group]);
      seedUsersInGroup(group.id, [zaakBehandelaar]);
      renderComponent({ groep: group, behandelaar: zaakBehandelaar });
      await settle();
    }

    it("should pre-select the groep and behandelaar of the zaak", async () => {
      await renderZaakWithGroupAndBehandelaar();

      expect(component["form"].controls.groep.value).toEqual(group);
      expect(component["form"].controls.behandelaar.value).toEqual(
        zaakBehandelaar,
      );
    });

    it("should keep the groep that the user cleared", async () => {
      await renderZaakWithGroupAndBehandelaar();
      component["form"].controls.groep.setValue(null);

      seedBehandelaarGroups([
        group,
        fromPartial<GeneratedType<"RestGroup">>({ id: "g2", naam: "Groep 2" }),
      ]);
      await settle();

      expect(component["form"].controls.groep.value).toBeNull();
    });

    it("should keep the behandelaar that the user cleared", async () => {
      await renderZaakWithGroupAndBehandelaar();
      component["form"].controls.behandelaar.setValue(null);

      seedUsersInGroup(group.id, [zaakBehandelaar, otherUser]);
      await settle();

      expect(component["form"].controls.behandelaar.value).toBeNull();
    });
  });

  describe("groupDisplayValue", () => {
    it("should append (inactief) suffix for an inactive group", () => {
      renderComponent();
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "Test Group",
        isActive: false,
      });
      const result = component["groupDisplayValue"](group);
      expect(result).toContain("Test Group");
      expect(result).toContain("inactief");
    });

    it("should return just the naam for an active group", () => {
      renderComponent();
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "Test Group",
        isActive: true,
      });
      expect(component["groupDisplayValue"](group)).toBe("Test Group");
    });
  });

  describe("submit button validity after date changes", () => {
    it("form is invalid when startdatum is cleared", () => {
      renderComponent();

      component["form"].controls.startdatum.reset();

      expect(component["form"].valid).toBe(false);
    });

    it("form is invalid when a date violation exists", () => {
      renderComponent({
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

      component["form"].controls.startdatum.setValue(
        toPickedDate("2024-01-25"),
      );

      expect(component["form"].valid).toBe(false);
    });
  });

  describe("a zaak that changes elsewhere while the form is open", () => {
    const changeElsewhere = (changes: Partial<GeneratedType<"RestZaak">>) => {
      fixture.componentRef.setInput(
        "zaak",
        fromPartial<GeneratedType<"RestZaak">>({ ...baseZaak, ...changes }),
      );
      fixture.detectChanges();
    };

    beforeEach(() => {
      const translateService = TestBed.inject(TranslateService);
      translateService.setTranslation("nl", {
        "msg.zaak.gewijzigd.elders": "fakeGewijzigd: {{velden}}",
        omschrijving: "fakeOmschrijving",
        toelichting: "fakeToelichting",
      });
      translateService.use("nl");
    });

    it("names the fields that changed elsewhere", async () => {
      renderComponent();

      changeElsewhere({
        omschrijving: "fakeOmschrijvingElders",
        toelichting: "fakeToelichtingElders",
      });

      expect(await screen.findByRole("status")).toHaveTextContent(
        "fakeGewijzigd: fakeOmschrijving, fakeToelichting",
      );
    });

    it("keeps the user's input in a field that changed elsewhere", () => {
      renderComponent();
      const omschrijving = component["form"].controls.omschrijving;
      omschrijving.setValue("fakeEigenOmschrijving");
      omschrijving.markAsDirty();

      changeElsewhere({ omschrijving: "fakeOmschrijvingElders" });

      expect(omschrijving.value).toBe("fakeEigenOmschrijving");
    });

    it("says nothing when the zaak changed elsewhere in no field of the form", () => {
      renderComponent();

      changeElsewhere({ identificatie: "fakeIdentificatie" });

      expect(screen.queryByRole("status")).not.toBeInTheDocument();
    });
  });

  describe("initialisation", () => {
    it("maps vertrouwelijkheidaanduiding to the matching select option", () => {
      renderComponent({ vertrouwelijkheidaanduiding: "OPENBAAR" });
      expect(
        component["form"].controls.vertrouwelijkheidaanduiding.value?.value,
      ).toBe("OPENBAAR");
    });

    it("patches toelichting from the zaak value", () => {
      renderComponent({ toelichting: "een toelichting" });
      expect(component["form"].controls.toelichting.value).toBe(
        "een toelichting",
      );
    });
  });

  const expectUpdateZaakRequest = () =>
    httpTestingController.expectOne(
      (request) =>
        request.method === "PATCH" &&
        request.url.includes("/rest/zaken/zaak/zaak-123"),
    );

  describe("reden field", () => {
    it("is disabled on initialisation", () => {
      renderComponent();
      expect(component["form"].controls.reden.disabled).toBe(true);
    });

    it("becomes enabled when the form is marked dirty via a value change", () => {
      renderComponent();
      component["form"].controls.omschrijving.markAsDirty();
      component["form"].controls.omschrijving.updateValueAndValidity();
      expect(component["form"].controls.reden.enabled).toBe(true);
    });
  });

  describe("groep valueChanges", () => {
    it("loads users and enables behandelaar when a group is selected (toekennen=true)", async () => {
      renderComponent();
      await fixture.whenStable();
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
      component["form"].controls.groep.setValue(group);
      await fixture.whenStable();
      expect(component["users"]()).toEqual(usersInGroup);
      expect(component["form"].controls.behandelaar.enabled).toBe(true);
    });

    it("resets and disables behandelaar when groep is set to null", () => {
      renderComponent();
      component["form"].controls.groep.setValue(null);
      expect(component["form"].controls.behandelaar.disabled).toBe(true);
      expect(component["form"].controls.behandelaar.value).toBeNull();
    });
  });

  describe("close and cancel buttons", () => {
    it("calls sideNav.close() when the close icon-button is clicked", async () => {
      renderComponent();
      const buttons = await loader.getAllHarnesses(MatButtonHarness);
      await buttons[0].click();
      expect(mockSideNav.close).toHaveBeenCalled();
    });

    it("calls sideNav.close() when the cancel button is clicked", async () => {
      renderComponent();
      const cancelButton = await loader.getHarness(
        MatButtonHarness.with({ text: /actie.annuleren/ }),
      );
      await cancelButton.click();
      expect(mockSideNav.close).toHaveBeenCalled();
    });
  });

  describe("submit button", () => {
    it("is disabled when the form is pristine", async () => {
      renderComponent();
      const submitButton = await loader.getHarness(
        MatButtonHarness.with({ text: /actie.opslaan/ }),
      );
      expect(await submitButton.isDisabled()).toBe(true);
    });

    it("is enabled when form is valid and dirty", async () => {
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "G1",
      });
      seedBehandelaarGroups([group]);
      renderComponent({ groep: group });
      await fixture.whenStable();
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("een reden");
      component["form"].markAsDirty();
      fixture.detectChanges();
      const submitButton = await loader.getHarness(
        MatButtonHarness.with({ text: /actie.opslaan/ }),
      );
      expect(await submitButton.isDisabled()).toBe(false);
    });

    it("becomes enabled while the user types a new omschrijving and a reden", async () => {
      const user = userEvent.setup();
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "G1",
      });
      seedBehandelaarGroups([group]);
      renderComponent({ groep: group });
      await fixture.whenStable();

      await user.type(
        screen.getByRole("textbox", { name: /^omschrijving/i }),
        " gewijzigd",
      );
      await user.type(
        screen.getByRole("textbox", { name: /^reden/i }),
        "een reden",
      );
      await fixture.whenStable();

      expect(
        screen.getByRole("button", { name: /actie.opslaan/ }),
      ).toBeEnabled();
    });

    it("stays disabled and shows that the reden is required when the reden consists of spaces only", async () => {
      const user = userEvent.setup();
      const group = fromPartial<GeneratedType<"RestGroup">>({
        id: "g1",
        naam: "G1",
      });
      seedBehandelaarGroups([group]);
      renderComponent({ groep: group });
      await fixture.whenStable();

      await user.type(
        screen.getByRole("textbox", { name: /^omschrijving/i }),
        " gewijzigd",
      );
      await user.type(screen.getByRole("textbox", { name: /^reden/i }), "   ");
      await user.tab();
      await fixture.whenStable();

      expect(
        screen.getByRole("button", { name: /actie.opslaan/ }),
      ).toBeDisabled();
      expect(screen.getByText(/validators.required/)).toBeInTheDocument();
    });
  });

  describe("onSubmit()", () => {
    // Make mutation state transitions synchronous so isPending() flips
    // immediately after mutate().
    beforeEach(() => notifyManager.setScheduler((fn) => fn()));
    afterEach(() => notifyManager.setScheduler((fn) => setTimeout(fn, 0)));

    it("sends the zaak update and closes sideNav on success", async () => {
      renderComponent();
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("een reden");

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
      renderComponent({
        startdatum: "2024-01-10",
        einddatumGepland: "2024-01-20",
        uiterlijkeEinddatumAfdoening: "2024-01-30",
      });
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("een reden");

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
      renderComponent();
      jest.spyOn(zakenService, "toekennenAanIngelogdeMedewerker");
      component["form"].controls.behandelaar.enable();
      component["form"].controls.behandelaar.setValue(
        fromPartial<GeneratedType<"RestUser">>({
          username: "other-user",
          naam: "Other User",
        }),
      );
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(request.request.body.zaak).toEqual(
        expect.objectContaining({
          behandelaar: expect.objectContaining({ username: "other-user" }),
        }),
      );
      expect(
        zakenService.toekennenAanIngelogdeMedewerker,
      ).not.toHaveBeenCalled();
      request.flush({});
    });

    it("releases a cleared behandelaar explicitly, so the update does not keep the current one", async () => {
      renderComponent({
        behandelaar: fromPartial<GeneratedType<"RestUser">>({
          username: "user-123",
          naam: "testuser",
        }),
      });
      component["form"].controls.behandelaar.enable();
      component["form"].controls.behandelaar.setValue(null);
      component["form"].controls.behandelaar.markAsDirty();
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("reden");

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
      seedBehandelaarGroups([group]);
      renderComponent({
        groep: group,
        behandelaar: fromPartial<GeneratedType<"RestUser">>({
          username: "user-123",
          naam: "testuser",
        }),
      });
      await fixture.whenStable();
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("reden");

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
      seedBehandelaarGroups([currentGroup, otherGroup]);
      renderComponent({
        groep: currentGroup,
        behandelaar: fromPartial<GeneratedType<"RestUser">>({
          username: "user-123",
          naam: "testuser",
        }),
      });
      await fixture.whenStable();
      component["form"].controls.groep.setValue(otherGroup);
      await fixture.whenStable();
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("reden");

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
      renderComponent({
        behandelaar: fromPartial<GeneratedType<"RestUser">>({
          username: "user-123",
          naam: "testuser",
        }),
      });
      component["form"].controls.behandelaar.enable();
      component["form"].controls.behandelaar.setValue(
        fromPartial<GeneratedType<"RestUser">>({
          username: "user-123",
          naam: "testuser",
        }),
      );
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(request.request.body.isBehandelaarVrijgegeven).toBe(false);
      request.flush({});
    });

    it("sends a single request when behandelaar and groep are unchanged", async () => {
      renderComponent();
      jest.spyOn(zakenService, "toekennenAanIngelogdeMedewerker");
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      expect(
        zakenService.toekennenAanIngelogdeMedewerker,
      ).not.toHaveBeenCalled();
      expectUpdateZaakRequest().flush({});
    });

    it("does not submit a second time while a submit is already in progress", async () => {
      renderComponent();
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("reden");

      component["onSubmit"](); // patch resolves → updateZaak PATCH goes in flight
      await new Promise(requestAnimationFrame);
      component["onSubmit"](); // updateZaak pending → must be ignored
      await new Promise(requestAnimationFrame);

      // Leaving the PATCH unflushed keeps updateZaakMutation pending.
      const requests = httpTestingController.match(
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
      seedBehandelaarGroups([group]);
      renderComponent({ groep: group });
      await fixture.whenStable();
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("een reden");
      component["form"].markAsDirty();

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);
      expectUpdateZaakRequest().flush({});
      await new Promise(requestAnimationFrame);
      fixture.detectChanges();

      const submitButton = await loader.getHarness(
        MatButtonHarness.with({ text: /actie.opslaan/ }),
      );
      expect(await submitButton.isDisabled()).toBe(true);
    });

    it("caches the zaak returned by the save so the view updates without a refetch", async () => {
      const updatedZaak = fromPartial<GeneratedType<"RestZaak">>({
        uuid: "zaak-123",
        omschrijving: "fakeUpdatedOmschrijving",
      });
      const cacheZaak = jest.spyOn(zakenService, "cacheZaak");
      renderComponent();
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("fakeReden");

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

    it("is not shown for a zaaktype that is not zaakspecifiek autoriseerbaar", () => {
      renderComponent();

      expect(
        screen.queryByRole("checkbox", {
          name: /is-zaakspecifiek-geautoriseerd/i,
        }),
      ).not.toBeInTheDocument();
    });

    it("is shown and enabled for an eligible zaak that is not yet marked", () => {
      renderComponent({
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
      expect(
        component["form"].controls.isZaakspecifiekGeautoriseerd.value,
      ).toBe(false);
    });

    it("is checked and enabled on a marked zaak, so that the marking can be lifted", () => {
      renderComponent({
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

    it("is disabled on a marked zaak for an employee who may not change it", () => {
      renderComponent({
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
      renderComponent({
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>(
          autoriseerbaarZaaktype,
        ),
        isZaakspecifiekGeautoriseerd: false,
      });
      component["form"].controls.isZaakspecifiekGeautoriseerd.setValue(true);
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("fakeReden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const request = expectUpdateZaakRequest();
      expect(request.request.body.zaak).toEqual(
        expect.objectContaining({ isZaakspecifiekGeautoriseerd: true }),
      );
      request.flush({});
    });

    it("leaves the marking out of the update request when the control is unchecked", async () => {
      renderComponent({
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>(
          autoriseerbaarZaaktype,
        ),
        isZaakspecifiekGeautoriseerd: false,
      });
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("fakeReden");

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

    const render = async (
      zaakOverrides: Partial<GeneratedType<"RestZaak">>,
      membersOfGroep: GeneratedType<"RestUser">[] = [behandelaar],
    ) => {
      seedBehandelaarGroups([groep, andereGroep]);
      seedUsersInGroup(groep.id, membersOfGroep);
      seedUsersInGroup(andereGroep.id, [groepslid]);
      renderComponent({
        groep,
        zaaktype: autoriseerbaarZaaktype,
        ...zaakOverrides,
      });
      await sleep();
      await fixture.whenStable();
      fixture.detectChanges();
    };

    const behandelaarSelect = () =>
      screen.getByRole("combobox", { name: /behandelaar/i });
    const opslaanButton = () =>
      screen.getByRole("button", { name: /actie.opslaan/ });
    const zaakspecifiekCheckbox = () =>
      screen.getByRole("checkbox", { name: /is-zaakspecifiek-geautoriseerd/i });

    const choose = async (
      user: ReturnType<typeof userEvent.setup>,
      select: HTMLElement,
      option: string,
    ) => {
      await user.click(select);
      fixture.detectChanges();
      await user.click(screen.getByRole("option", { name: option }));
      fixture.detectChanges();
    };

    const changeOmschrijvingWithReden = async (
      user: ReturnType<typeof userEvent.setup>,
    ) => {
      const omschrijving = screen.getByRole("textbox", {
        name: /omschrijving/i,
      });
      await user.clear(omschrijving);
      await user.type(omschrijving, "fakeOmschrijving");
      fixture.detectChanges();
      await user.type(
        screen.getByRole("textbox", { name: /reden/i }),
        "fakeReden",
      );
      fixture.detectChanges();
    };

    it("is required and explained on a zaakspecifiek geautoriseerde zaak", async () => {
      await render({ isZaakspecifiekGeautoriseerd: true });

      expect(behandelaarSelect()).toBeRequired();
      expect(screen.getByText(explanation)).toBeInTheDocument();
    });

    it("keeps opslaan disabled while no behandelaar is chosen", async () => {
      const user = userEvent.setup();
      await render({ isZaakspecifiekGeautoriseerd: true });

      await changeOmschrijvingWithReden(user);

      expect(opslaanButton()).toBeDisabled();
    });

    it("enables opslaan once a behandelaar is chosen", async () => {
      const user = userEvent.setup();
      await render({ isZaakspecifiekGeautoriseerd: true });

      await choose(user, behandelaarSelect(), "User 1");
      await changeOmschrijvingWithReden(user);

      expect(opslaanButton()).toBeEnabled();
    });

    it("keeps the explanation visible once the empty behandelaar is flagged", async () => {
      await render({ isZaakspecifiekGeautoriseerd: true });

      // jsdom does not deliver the blur that marks a mat-select as touched
      component["form"].controls.behandelaar.markAsTouched();
      fixture.detectChanges();

      expect(behandelaarSelect()).toBeInvalid();
      expect(screen.getByText(explanation)).toBeInTheDocument();
    });

    it("lets the explanation grow the behandelaar field, so it does not run under the next field", async () => {
      await render({ isZaakspecifiekGeautoriseerd: true });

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
      const user = userEvent.setup();
      await render({ isZaakspecifiekGeautoriseerd: false });

      await user.click(zaakspecifiekCheckbox());
      fixture.detectChanges();
      await changeOmschrijvingWithReden(user);

      expect(behandelaarSelect()).toBeRequired();
      expect(opslaanButton()).toBeDisabled();
    });

    it("keeps opslaan disabled when marking a zaak without behandelaar by an employee who cannot assign one", async () => {
      const user = userEvent.setup();
      await render({
        isZaakspecifiekGeautoriseerd: false,
        rechten: fromPartial<GeneratedType<"RestZaakRechten">>({
          canWijzigen: true,
          canWijzigenDoorlooptijd: true,
          canToekennen: false,
        }),
      });

      await user.click(zaakspecifiekCheckbox());
      fixture.detectChanges();
      await changeOmschrijvingWithReden(user);

      expect(behandelaarSelect()).toHaveAttribute("aria-disabled", "true");
      expect(screen.getByText(explanation)).toBeInTheDocument();
      expect(opslaanButton()).toBeDisabled();
    });

    it("offers no behandelaar again once the zaakspecifieke autorisatie is unticked", async () => {
      const user = userEvent.setup();
      await render({ isZaakspecifiekGeautoriseerd: true });

      await user.click(behandelaarSelect());
      fixture.detectChanges();
      expect(
        screen.queryByRole("option", { name: "geen.generiek" }),
      ).not.toBeInTheDocument();
      await user.keyboard("{Escape}");

      await user.click(zaakspecifiekCheckbox());
      fixture.detectChanges();
      await user.click(behandelaarSelect());
      fixture.detectChanges();

      expect(
        screen.getByRole("option", { name: "geen.generiek" }),
      ).toBeInTheDocument();
    });

    it("is optional when the zaak is not zaakspecifiek geautoriseerd", async () => {
      const user = userEvent.setup();
      await render({ isZaakspecifiekGeautoriseerd: false });

      await changeOmschrijvingWithReden(user);

      expect(behandelaarSelect()).not.toBeRequired();
      expect(screen.queryByText(explanation)).not.toBeInTheDocument();
      expect(opslaanButton()).toBeEnabled();
    });

    describe("whose behandelaar is no longer a member of its group", () => {
      it("keeps that behandelaar, so that other zaakgegevens can still be saved", async () => {
        const user = userEvent.setup();
        await render({ isZaakspecifiekGeautoriseerd: true, behandelaar }, [
          groepslid,
        ]);

        await changeOmschrijvingWithReden(user);

        expect(behandelaarSelect()).toHaveTextContent("User 1");
        expect(opslaanButton()).toBeEnabled();
      });

      it("offers only the members of another group once that group is chosen", async () => {
        const user = userEvent.setup();
        await render({ isZaakspecifiekGeautoriseerd: true, behandelaar }, [
          groepslid,
        ]);

        await choose(
          user,
          screen.getByRole("combobox", { name: /groep/i }),
          "G2",
        );
        await user.click(behandelaarSelect());
        fixture.detectChanges();

        expect(
          screen.queryByRole("option", { name: "User 1" }),
        ).not.toBeInTheDocument();
        expect(
          screen.getByRole("option", { name: "User 2" }),
        ).toBeInTheDocument();
      });

      it("is not offered on a zaak that is not zaakspecifiek geautoriseerd", async () => {
        const user = userEvent.setup();
        await render({ isZaakspecifiekGeautoriseerd: false, behandelaar }, [
          groepslid,
        ]);

        await user.click(behandelaarSelect());
        fixture.detectChanges();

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

    const submitWithReden = async () => {
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("fakeReden");
      component["onSubmit"]();
      await new Promise(requestAnimationFrame);
    };

    it("asks for confirmation and then sends the lifting in the update request", async () => {
      const openOpheffenDialog = mockOpheffenDialog(true);
      renderComponent(markedZaak);
      component["form"].controls.isZaakspecifiekGeautoriseerd.setValue(false);

      await submitWithReden();

      expect(openOpheffenDialog).toHaveBeenCalledTimes(1);
      const request = expectUpdateZaakRequest();
      expect(request.request.body.zaak).toEqual(
        expect.objectContaining({ isZaakspecifiekGeautoriseerd: false }),
      );
      request.flush({});
    });

    it("saves nothing and keeps the form open when the dialog is closed", async () => {
      jest.mocked(mockSideNav.close).mockClear();
      mockOpheffenDialog(false);
      renderComponent(markedZaak);
      component["form"].controls.isZaakspecifiekGeautoriseerd.setValue(false);

      await submitWithReden();

      httpTestingController.expectNone(
        (request) =>
          request.method === "PATCH" &&
          request.url.includes("/rest/zaken/zaak/zaak-123"),
      );
      expect(mockSideNav.close).not.toHaveBeenCalled();
    });

    it("asks for no confirmation when the marking stays", async () => {
      const openOpheffenDialog = mockOpheffenDialog(true);
      renderComponent(markedZaak);

      await submitWithReden();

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
      renderComponent();
      component["form"].controls.behandelaar.enable();
      component["form"].controls.behandelaar.setValue(
        fromPartial<GeneratedType<"RestUser">>({
          username: "other-user",
          naam: "Other User",
        }),
      );
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const { body, options } = refusal(
        "msg.error.zaakspecifiek.geautoriseerde.medewerker.roltype.not.found",
      );
      expectUpdateZaakRequest().flush(body, options);
      await new Promise(requestAnimationFrame);
      fixture.detectChanges();

      expect(
        await screen.findByText(
          "msg.error.zaakspecifiek.geautoriseerde.medewerker.roltype.not.found",
        ),
      ).toBeInTheDocument();
      httpTestingController.verify();
    });

    it("shows the release refusal, and the single request leaves the zaakgegevens unsaved", async () => {
      renderComponent({
        behandelaar: fromPartial<GeneratedType<"RestUser">>({
          username: "user-123",
          naam: "testuser",
        }),
      });
      component["form"].controls.behandelaar.enable();
      component["form"].controls.behandelaar.setValue(null);
      component["form"].controls.behandelaar.markAsDirty();
      component["form"].controls.reden.enable();
      component["form"].controls.reden.setValue("reden");

      component["onSubmit"]();
      await new Promise(requestAnimationFrame);

      const { body, options } = refusal(
        "msg.error.zaakspecifiek.geautoriseerde.zaak.cannot.be.released",
      );
      expectUpdateZaakRequest().flush(body, options);
      await new Promise(requestAnimationFrame);
      fixture.detectChanges();

      expect(
        await screen.findByText(
          "msg.error.zaakspecifiek.geautoriseerde.zaak.cannot.be.released",
        ),
      ).toBeInTheDocument();
      httpTestingController.verify();
    });
  });
});
