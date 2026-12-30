/*
 * SPDX-FileCopyrightText: 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { HarnessLoader } from "@angular/cdk/testing";
import { TestbedHarnessEnvironment } from "@angular/cdk/testing/testbed";
import { HttpTestingController } from "@angular/common/http/testing";
import { provideZonelessChangeDetection } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { MatAutocompleteHarness } from "@angular/material/autocomplete/testing";
import { MatButtonHarness } from "@angular/material/button/testing";
import { MatHint, MatLabel } from "@angular/material/form-field";
import { MatIcon } from "@angular/material/icon";
import { MatInputHarness } from "@angular/material/input/testing";
import { MatSelectHarness } from "@angular/material/select/testing";
import { MatSidenavContainer } from "@angular/material/sidenav";
import { By } from "@angular/platform-browser";
import { Router, RouterModule, Routes } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import {
  provideQueryClient,
  QueryClient,
} from "@tanstack/angular-query-experimental";
import { screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import {
  createQueryOptions,
  forgetCachedRead,
  fromPartial,
} from "src/test-helpers";
import { sleep } from "../../../../setupJest";
import { ReferentieTabelService } from "../../admin/referentie-tabel.service";
import { UtilService } from "../../core/service/util.service";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { IdentityService } from "../../identity/identity.service";
import { KlantenService } from "../../klanten/klanten.service";
import { createZacQueryClient } from "../../shared/http/query-client";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZakenService } from "../zaken.service";
import { ZaakCreateKoppeling } from "./zaak-create-koppeling";
import { ZaakCreateComponent } from "./zaak-create.component";

const routes: Routes = [{ path: "", component: ZaakCreateComponent }];

type AnimationMock = {
  play: () => unknown;
  pause: () => unknown;
  cancel: () => unknown;
  finish: () => unknown;
  addEventListener: (name: string, cb: () => unknown) => unknown;
  removeEventListener: (name: string, cb: () => unknown) => unknown;
  finished: Promise<void>;
};

describe(ZaakCreateComponent.name, () => {
  let identityService: IdentityService;
  let zakenService: ZakenService;
  let referentieTabelService: ReferentieTabelService;
  let fixture: ComponentFixture<ZaakCreateComponent>;
  let loader: HarnessLoader;
  let router: Router;
  let zaaktypeSettings: Record<
    string,
    GeneratedType<"RestZaaktypeAanmaakInstellingen">
  >;
  let createZaakMutationFn: jest.Mock;

  beforeAll(() => {
    // disable animations for the tests
    (
      Element.prototype as unknown as {
        animate: (
          keyframes: Keyframe[] | PropertyIndexedKeyframes,
          options?: number | KeyframeAnimationOptions,
        ) => AnimationMock;
      }
    ).animate = () => {
      const listeners: Partial<Record<string, (() => void)[]>> = {};

      const player: AnimationMock = {
        play: () => {},
        pause: () => {},
        cancel: () => {},
        finish: () => {
          (listeners.finish ?? []).forEach((cb) => cb());
        },
        addEventListener: (name: string, cb: () => void) => {
          (listeners[name] ??= []).push(cb);
        },
        removeEventListener: (name: string, cb: () => void) => {
          listeners[name] = (listeners[name] ?? []).filter((fn) => fn !== cb);
        },
        finished: Promise.resolve(),
      };

      return player;
    };
  });

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        ZakenService,
        KlantenService,
        ReferentieTabelService,
        UtilService,
        IdentityService,
        provideQueryClient(
          createZacQueryClient(() => TestBed.inject(FoutAfhandelingService)),
        ),
        provideZonelessChangeDetection(),
      ],
      imports: [
        ZaakCreateComponent,
        RouterModule.forRoot(routes),
        MatHint,
        MatIcon,
        MatLabel,
      ],
    });

    identityService = TestBed.inject(IdentityService);
    const queryClient = TestBed.inject(QueryClient);
    for (const zaaktypeDescription of [
      "test-cmmn-description-1",
      "test-bpmn-description-1",
    ]) {
      queryClient.setQueryData(
        identityService.listBehandelaarGroupsForZaaktype(zaaktypeDescription)
          .queryKey,
        [
          { id: "test-cmmn-group-id", naam: "test group CMMN" },
          { id: "test-bpmn-group-id", naam: "test group BPMN" },
        ],
      );
    }
    for (const groupId of ["test-cmmn-group-id", "test-bpmn-group-id"]) {
      queryClient.setQueryData(
        identityService.listUsersInGroup(groupId).queryKey,
        [{ username: "test-user-id", naam: "test user" }],
      );
    }

    zakenService = TestBed.inject(ZakenService);
    jest.spyOn(zakenService, "listZaaktypesForCreationQuery").mockReturnValue(
      createQueryOptions<GeneratedType<"RestZaaktypeKeuze">[]>([
        {
          uuid: "test-cmmn-zaaktype-1",
          omschrijving: "test-cmmn-description-1",
        },
        {
          uuid: "test-cmmn-zaaktype-2",
          omschrijving: "test-cmmn-description-2",
        },
        {
          uuid: "test-bpmn-zaaktype-1",
          omschrijving: "test-bpmn-description-1",
        },
      ]) as never,
    );
    zaaktypeSettings = {
      "test-cmmn-zaaktype-1": fromPartial({
        uuid: "test-cmmn-zaaktype-1",
        omschrijving: "test-cmmn-description-1",
        vertrouwelijkheidaanduiding: "OPENBAAR",
        defaultGroepId: "test-cmmn-group-id",
        defaultBehandelaarId: "test-user-id",
      }),
      "test-cmmn-zaaktype-2": fromPartial({
        uuid: "test-cmmn-zaaktype-2",
        omschrijving: "test-cmmn-description-2",
        vertrouwelijkheidaanduiding: "OPENBAAR",
      }),
      "test-bpmn-zaaktype-1": fromPartial({
        uuid: "test-bpmn-zaaktype-1",
        omschrijving: "test-bpmn-description-1",
        vertrouwelijkheidaanduiding: "OPENBAAR",
        defaultGroepId: "test-bpmn-group-id",
      }),
    };
    const readZaaktypeForCreationQuery =
      zakenService.readZaaktypeForCreationQuery.bind(zakenService);
    jest
      .spyOn(zakenService, "readZaaktypeForCreationQuery")
      .mockImplementation((zaaktypeUuid) => ({
        ...readZaaktypeForCreationQuery(zaaktypeUuid),
        queryFn: () => Promise.resolve(zaaktypeSettings[zaaktypeUuid]),
      }));
    createZaakMutationFn = jest.fn().mockResolvedValue(
      fromPartial<GeneratedType<"CreateZaakResponse">>({
        identificatie: "test-zaak-uuid-123",
      }),
    );
    const createZaak = zakenService.createZaak();
    jest
      .spyOn(zakenService, "createZaak")
      .mockReturnValue({ ...createZaak, mutationFn: createZaakMutationFn });

    referentieTabelService = TestBed.inject(ReferentieTabelService);
    queryClient.setQueryData(
      referentieTabelService.listCommunicatiekanalen().queryKey,
      [
        "Boeman",
        "Koebel",
        "Telegram",
        "Tamtam",
        "PostDuif",
        "Rooksignalen",
        "Telefoon",
      ],
    );

    router = TestBed.inject(Router);
    jest
      .spyOn(router, "navigate")
      .mockImplementation(() => Promise.resolve(true));

    fixture = TestBed.createComponent(ZaakCreateComponent);
    loader = TestbedHarnessEnvironment.loader(fixture);

    fixture.detectChanges();
    await waitFor(() =>
      expect(TestBed.inject(QueryClient).isFetching()).toBe(0),
    );
    await sleep(10);
    fixture.detectChanges();
  });

  const waitForZaaktypeSettings = async () => {
    await sleep();
    await fixture.whenStable();
    await sleep();
    await fixture.whenStable();
  };

  describe("choosing a zaaktype", () => {
    const getAutocompleteOptions = async (options: {
      loader: HarnessLoader;
      inputs: MatInputHarness[];
      inputIndex: number;
      query: string;
    }) => {
      const { loader, inputs, inputIndex, query } = options;

      const input = inputs[inputIndex];
      await input.focus();
      await input.setValue(query);

      const autocompletes = await loader.getAllHarnesses(
        MatAutocompleteHarness,
      );
      let autocomplete: MatAutocompleteHarness | undefined;
      for (const candidate of autocompletes) {
        if (await candidate.isOpen()) {
          autocomplete = candidate;
          break;
        }
      }
      if (!autocomplete) {
        throw new Error(
          "No open autocomplete panel found for the focused input",
        );
      }
      const autocompleteOptions = await autocomplete.getOptions();

      return { autocomplete, autocompleteOptions, input };
    };

    describe("case type selection", () => {
      it("should handle CMMN case type selection", async () => {
        const inputs = await loader.getAllHarnesses(MatInputHarness);
        expect(zakenService.listZaaktypesForCreationQuery).toHaveBeenCalled();

        // --- Zaaktype ---
        let { autocompleteOptions, input } = await getAutocompleteOptions({
          loader,
          inputs,
          inputIndex: 0,
          query: "cmmn",
        });
        expect(autocompleteOptions.length).toEqual(2);

        await autocompleteOptions[0].click();
        await waitForZaaktypeSettings();
        expect(await input.getValue()).toBe("test-cmmn-description-1");

        // --- Groep ---
        ({ autocompleteOptions, input } = await getAutocompleteOptions({
          loader,
          inputs,
          inputIndex: 4,
          query: "cmmn",
        }));
        expect(autocompleteOptions.length).toEqual(1);

        await autocompleteOptions[0].click();
        await waitForZaaktypeSettings();
        expect(await input.getValue()).toBe("test group CMMN");

        // --- Behandelaar ---
        ({ autocompleteOptions, input } = await getAutocompleteOptions({
          loader,
          inputs,
          inputIndex: 5,
          query: "test",
        }));
        expect(autocompleteOptions.length).toEqual(1);

        await autocompleteOptions[0].click();
        await waitForZaaktypeSettings();
        expect(await input.getValue()).toBe("test user");
      });

      it("should pre-select the default groep and behandelaar of the zaaktype", async () => {
        const inputs = await loader.getAllHarnesses(MatInputHarness);
        const { autocompleteOptions } = await getAutocompleteOptions({
          loader,
          inputs,
          inputIndex: 0,
          query: "cmmn",
        });

        await autocompleteOptions[0].click();
        await waitForZaaktypeSettings();

        expect(await inputs[4].getValue()).toBe("test group CMMN");
        expect(await inputs[5].getValue()).toBe("test user");
      });

      describe("when the user switches to a zaaktype with another default behandelaar", () => {
        const pickCaseType = async (
          caseType: GeneratedType<"RestZaaktypeKeuze">,
        ) => {
          fixture.componentInstance["form"].controls.zaaktype.setValue(
            caseType,
          );
          await waitForZaaktypeSettings();
        };

        const caseTypeWithDefaults = (
          omschrijving: string,
          defaultGroepId: string,
          defaultBehandelaarId: string,
        ) => {
          TestBed.inject(QueryClient).setQueryData(
            identityService.listBehandelaarGroupsForZaaktype(omschrijving)
              .queryKey,
            [
              { id: "test-cmmn-group-id", naam: "test group CMMN" },
              { id: "test-bpmn-group-id", naam: "test group BPMN" },
            ],
          );
          const uuid = `fake-${omschrijving}-uuid`;
          zaaktypeSettings[uuid] = fromPartial({
            uuid,
            omschrijving,
            vertrouwelijkheidaanduiding: "OPENBAAR",
            defaultGroepId,
            defaultBehandelaarId,
          });
          return { uuid, omschrijving };
        };

        beforeEach(() => {
          const usersByGroupId: Record<string, GeneratedType<"RestUser">[]> = {
            "test-cmmn-group-id": [
              { username: "test-user-id", naam: "test user" },
              { username: "test-cmmn-user-id", naam: "test CMMN user" },
            ],
            "test-bpmn-group-id": [
              { username: "test-bpmn-user-id", naam: "test BPMN user" },
            ],
          };
          for (const groupId of Object.keys(usersByGroupId)) {
            forgetCachedRead(
              identityService.listUsersInGroup(groupId).queryKey,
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
        });

        it("pre-selects the default behandelaar of the new zaaktype when both have the same default groep", async () => {
          TestBed.inject(QueryClient).setQueryData(
            identityService.listUsersInGroup("test-cmmn-group-id").queryKey,
            [
              { username: "test-user-id", naam: "test user" },
              { username: "test-cmmn-user-id", naam: "test CMMN user" },
            ],
          );
          await pickCaseType(
            caseTypeWithDefaults(
              "test-zaaktype-a",
              "test-cmmn-group-id",
              "test-user-id",
            ),
          );

          await pickCaseType(
            caseTypeWithDefaults(
              "test-zaaktype-b",
              "test-cmmn-group-id",
              "test-cmmn-user-id",
            ),
          );
          await sleep();

          expect(
            fixture.componentInstance["form"].controls.behandelaar.value,
          ).toEqual({ username: "test-cmmn-user-id", naam: "test CMMN user" });
        });

        it("pre-selects the default behandelaar of the new zaaktype from the members of its own default groep", async () => {
          await pickCaseType(
            caseTypeWithDefaults(
              "test-zaaktype-a",
              "test-cmmn-group-id",
              "test-user-id",
            ),
          );

          await pickCaseType(
            caseTypeWithDefaults(
              "test-zaaktype-b",
              "test-bpmn-group-id",
              "test-bpmn-user-id",
            ),
          );

          expect(
            fixture.componentInstance["form"].controls.behandelaar.value,
          ).toEqual({ username: "test-bpmn-user-id", naam: "test BPMN user" });
        });

        it("leaves the behandelaar empty when the default behandelaar of the new zaaktype is only a member of the previous groep", async () => {
          await pickCaseType(
            caseTypeWithDefaults(
              "test-zaaktype-a",
              "test-cmmn-group-id",
              "test-user-id",
            ),
          );

          await pickCaseType(
            caseTypeWithDefaults(
              "test-zaaktype-b",
              "test-bpmn-group-id",
              "test-cmmn-user-id",
            ),
          );

          expect(
            fixture.componentInstance["form"].controls.behandelaar.value,
          ).toBeNull();
        });
      });

      it("should keep the groep and behandelaar that the user picked when they are read again", async () => {
        const inputs = await loader.getAllHarnesses(MatInputHarness);
        const { autocompleteOptions } = await getAutocompleteOptions({
          loader,
          inputs,
          inputIndex: 0,
          query: "cmmn",
        });
        await autocompleteOptions[0].click();
        await waitForZaaktypeSettings();
        const form = fixture.componentInstance["form"];
        form.controls.groep.setValue({
          id: "test-bpmn-group-id",
          naam: "test group BPMN",
        });
        await sleep();
        await fixture.whenStable();
        form.controls.behandelaar.setValue(null);

        const queryClient = TestBed.inject(QueryClient);
        queryClient.setQueryData(
          identityService.listBehandelaarGroupsForZaaktype(
            "test-cmmn-description-1",
          ).queryKey,
          [
            { id: "test-cmmn-group-id", naam: "test group CMMN" },
            { id: "test-bpmn-group-id", naam: "test group BPMN" },
            { id: "test-new-group-id", naam: "test new group" },
          ],
        );
        queryClient.setQueryData(
          identityService.listUsersInGroup("test-bpmn-group-id").queryKey,
          [
            { username: "test-user-id", naam: "test user" },
            { username: "test-new-user-id", naam: "test new user" },
          ],
        );
        await sleep();
        await fixture.whenStable();

        expect(form.controls.groep.value?.id).toBe("test-bpmn-group-id");
        expect(form.controls.behandelaar.value).toBeNull();
      });

      it("keeps the vertrouwelijkheidaanduiding of the picked zaaktype while the user types in the zaaktype field", async () => {
        const inputs = await loader.getAllHarnesses(MatInputHarness);
        const { autocompleteOptions } = await getAutocompleteOptions({
          loader,
          inputs,
          inputIndex: 0,
          query: "cmmn",
        });
        await autocompleteOptions[0].click();
        await waitForZaaktypeSettings();
        const form = fixture.componentInstance["form"];
        const vertrouwelijkheidaanduiding =
          form.controls.vertrouwelijkheidaanduiding.value;

        await inputs[0].setValue("bpmn");
        await fixture.whenStable();

        expect(vertrouwelijkheidaanduiding).toBeTruthy();
        expect(form.controls.vertrouwelijkheidaanduiding.value).toEqual(
          vertrouwelijkheidaanduiding,
        );
      });

      it("keeps offering the users of the picked groep while the user types in the groep field", async () => {
        const inputs = await loader.getAllHarnesses(MatInputHarness);
        const { autocompleteOptions } = await getAutocompleteOptions({
          loader,
          inputs,
          inputIndex: 0,
          query: "cmmn",
        });
        await autocompleteOptions[0].click();
        await waitForZaaktypeSettings();

        fixture.componentInstance["form"].controls.groep.setValue(
          "test" as unknown as GeneratedType<"RestGroup">,
        );
        await sleep();
        await fixture.whenStable();

        expect(fixture.componentInstance["users"]()).toEqual([
          { username: "test-user-id", naam: "test user" },
        ]);
      });

      it("should handle BPMN case type selection", async () => {
        const inputs = await loader.getAllHarnesses(MatInputHarness);
        expect(zakenService.listZaaktypesForCreationQuery).toHaveBeenCalled();

        // --- Zaaktype ---
        let { autocompleteOptions, input } = await getAutocompleteOptions({
          loader,
          inputs,
          inputIndex: 0,
          query: "bpmn",
        });
        expect(autocompleteOptions.length).toEqual(1);

        await autocompleteOptions[0].click();
        await waitForZaaktypeSettings();
        expect(await input.getValue()).toBe("test-bpmn-description-1");

        // --- Groep ---
        ({ autocompleteOptions, input } = await getAutocompleteOptions({
          loader,
          inputs,
          inputIndex: 4,
          query: "bpmn",
        }));
        expect(autocompleteOptions.length).toEqual(1);

        await autocompleteOptions[0].click();
        await waitForZaaktypeSettings();
        expect(await input.getValue()).toBe("test group BPMN");

        // --- Behandelaar should be enabled ---
        expect(await inputs[5].isDisabled()).toBe(false);
      });

      it("should set the confidentiality notice", async () => {
        const inputs = await loader.getAllHarnesses(MatInputHarness);

        // --- Zaaktype ---
        const { autocompleteOptions, input } = await getAutocompleteOptions({
          loader,
          inputs,
          inputIndex: 0,
          query: "test",
        });
        expect(autocompleteOptions.length).toBeGreaterThan(0);

        await autocompleteOptions[0].click();
        await waitForZaaktypeSettings();
        expect(await input.getValue()).toBeTruthy();

        const selectFields = await loader.getAllHarnesses(MatSelectHarness);
        expect(selectFields.length).toEqual(2);
        expect(await selectFields[1].getValueText()).toBe(
          "vertrouwelijkheidaanduiding.openbaar",
        );
      });

      it("should fill all fields and submit", async () => {
        const navigateSpy = jest
          .spyOn(router, "navigate")
          .mockResolvedValue(true);

        const inputs = await loader.getAllHarnesses(MatInputHarness);
        const selects = await loader.getAllHarnesses(MatSelectHarness);
        const submitButton = await loader.getHarness(
          MatButtonHarness.with({ text: "actie.aanmaken" }),
        );

        expect(await submitButton.isDisabled()).toBe(true);

        // --- Zaaktype ---
        const { autocompleteOptions, input } = await getAutocompleteOptions({
          loader,
          inputs,
          inputIndex: 0,
          query: "cmmn",
        });
        expect(autocompleteOptions.length).toEqual(2);

        await autocompleteOptions[0].click();
        await waitForZaaktypeSettings();
        expect(await input.getValue()).toBe("test-cmmn-description-1");

        // --- Description ---
        await inputs[6].setValue("Automated test description");
        expect(await inputs[6].getValue()).toBe("Automated test description");

        // --- Select Communication Channel ---
        await selects[0].clickOptions({ text: "Rooksignalen" });
        expect(await selects[0].getValueText()).toBe("Rooksignalen");

        // --- Submit ---
        expect(await submitButton.isDisabled()).toBe(false);
        await submitButton.click();
        await sleep();

        expect(createZaakMutationFn).toHaveBeenCalledWith(
          expect.objectContaining({
            zaak: expect.objectContaining({
              zaaktype: { uuid: "test-cmmn-zaaktype-1" },
            }),
          }),
          expect.anything(),
        );
        expect(navigateSpy).toHaveBeenCalledWith([
          "/zaken/",
          "test-zaak-uuid-123",
        ]);
      });
    });
  });

  const sidenavContainer = (): HTMLElement =>
    fixture.debugElement.query(By.directive(MatSidenavContainer)).nativeElement;

  it("insets the form as a page", () => {
    expect(sidenavContainer()).toHaveClass("p-2");
  });

  it("does not repeat the page title, because the page header above the breadcrumbs shows it", () => {
    expect(
      within(fixture.nativeElement).queryByRole("heading", {
        name: "actie.zaak.aanmaken",
      }),
    ).not.toBeInTheDocument();
  });

  describe("communication channel", () => {
    const renderWithCommunicationChannels = async (channels: string[]) => {
      forgetCachedRead(
        referentieTabelService.listCommunicatiekanalen().queryKey,
      );
      fixture = TestBed.createComponent(ZaakCreateComponent);
      fixture.detectChanges();
      await sleep();
      TestBed.inject(HttpTestingController)
        .expectOne("/rest/referentietabellen/communicatiekanaal/false")
        .flush(channels);
      await sleep(10);
      fixture.detectChanges();
    };

    it("pre-selects the default channel when it is present in the list", async () => {
      await renderWithCommunicationChannels([
        "Telefoon",
        ZaakCreateComponent.DEFAULT_CHANNEL,
      ]);

      expect(
        fixture.componentInstance["form"].controls.communicatiekanaal.value,
      ).toBe(ZaakCreateComponent.DEFAULT_CHANNEL);
    });

    it("leaves the channel empty when the default channel is not in the list", async () => {
      await renderWithCommunicationChannels(["Telefoon"]);

      expect(
        fixture.componentInstance["form"].controls.communicatiekanaal.value,
      ).toBe("");
    });
  });

  describe("cancel button", () => {
    it("goes back to the previous page when cancel button is clicked", async () => {
      Object.assign(window.navigation, { canGoBack: true });
      jest.spyOn(history, "back").mockImplementation(() => {});
      const cancelButton = await loader.getHarness(
        MatButtonHarness.with({ text: "actie.annuleren" }),
      );
      await cancelButton.click();
      expect(history.back).toHaveBeenCalled();
    });
  });

  describe("initiator button", () => {
    const allowInitiator = async () => {
      zaaktypeSettings["fake-initiator-zaaktype-uuid"] = fromPartial({
        uuid: "fake-initiator-zaaktype-uuid",
        omschrijving: "fakeInitiatorZaaktype",
        isBrpKoppelenEnabled: true,
        isKvkKoppelenEnabled: true,
      });
      fixture.componentInstance["form"].controls.zaaktype.setValue({
        uuid: "fake-initiator-zaaktype-uuid",
        omschrijving: "fakeInitiatorZaaktype",
      });
      await waitForZaaktypeSettings();
    };

    it("is named after linking an initiator while no initiator is set, so that a screen reader user can find it", async () => {
      await allowInitiator();

      expect(
        screen.getByRole("button", { name: "actie.initiator.koppelen" }),
      ).toBeEnabled();
    });

    it("is named after unlinking the initiator once an initiator is set", async () => {
      await allowInitiator();
      const initiator =
        fixture.componentInstance["form"].controls.initiatorIdentificatie;
      initiator.enable();
      initiator.setValue(
        fromPartial<GeneratedType<"BetrokkeneIdentificatie">>({
          type: "BSN",
          bsn: "123456789",
        }),
      );
      await fixture.whenStable();

      expect(
        screen.getByRole("button", { name: "actie.initiator.ontkoppelen" }),
      ).toBeEnabled();
    });

    it("hasInitiator() returns false when no initiator is set", () => {
      expect(fixture.componentInstance.hasInitiator()).toBe(false);
    });

    it("hasInitiator() returns true when an initiator is set", () => {
      fixture.componentInstance[
        "form"
      ].controls.initiatorIdentificatie.enable();
      fixture.componentInstance[
        "form"
      ].controls.initiatorIdentificatie.setValue(
        fromPartial<GeneratedType<"BetrokkeneIdentificatie">>({
          type: "BSN",
          bsn: "123456789",
        }),
      );
      expect(fixture.componentInstance.hasInitiator()).toBe(true);
    });

    it("clears the initiator value when clearInitiator() is called", () => {
      fixture.componentInstance[
        "form"
      ].controls.initiatorIdentificatie.enable();
      fixture.componentInstance[
        "form"
      ].controls.initiatorIdentificatie.setValue(
        fromPartial<GeneratedType<"BetrokkeneIdentificatie">>({
          type: "BSN",
          bsn: "123456789",
        }),
      );
      fixture.componentInstance.clearInitiator();
      expect(
        fixture.componentInstance["form"].controls.initiatorIdentificatie.value,
      ).toBeNull();
    });
  });

  describe("BAG object button", () => {
    it("hasBagObject() returns false when no BAG objects are linked", () => {
      expect(fixture.componentInstance.hasBagObject()).toBe(false);
    });

    it("hasBagObject() returns true when BAG objects are linked", () => {
      fixture.componentInstance["form"].controls.bagObjecten.setValue([
        fromPartial<GeneratedType<"RestBagObject">>({
          omschrijving: "Teststraat 1",
        }),
      ]);
      expect(fixture.componentInstance.hasBagObject()).toBe(true);
    });

    it("clears BAG objects when clearBagObjecten() is called", () => {
      fixture.componentInstance["form"].controls.bagObjecten.setValue([
        fromPartial<GeneratedType<"RestBagObject">>({
          omschrijving: "Teststraat 1",
        }),
      ]);
      fixture.componentInstance.clearBagObjecten();
      expect(
        fixture.componentInstance["form"].controls.bagObjecten.value,
      ).toEqual([]);
    });

    it("bagDisplayValue() joins omschrijving values when total length ≤ 100", () => {
      const result = fixture.componentInstance["bagDisplayValue"]([
        fromPartial<GeneratedType<"RestBagObject">>({
          omschrijving: "Straat 1",
        }),
        fromPartial<GeneratedType<"RestBagObject">>({
          omschrijving: "Straat 2",
        }),
      ]);
      expect(result).toBe("Straat 1 | Straat 2");
    });

    it("bagDisplayValue() returns translated count label when total length > 100", () => {
      const longOmschrijving = "A".repeat(60);
      const result = fixture.componentInstance["bagDisplayValue"]([
        fromPartial<GeneratedType<"RestBagObject">>({
          omschrijving: longOmschrijving,
        }),
        fromPartial<GeneratedType<"RestBagObject">>({
          omschrijving: longOmschrijving,
        }),
      ]);
      expect(result).not.toBe(`${longOmschrijving} | ${longOmschrijving}`);
    });
  });

  describe("sidenav", () => {
    it("sets activeSideAction and opens sidenav for initiator action", async () => {
      await fixture.componentInstance["openSideNav"](
        "actie.initiator.koppelen",
      );
      fixture.detectChanges();
      expect(fixture.componentInstance["activeSideAction"]()).toBe(
        "actie.initiator.koppelen",
      );
      expect(fixture.componentInstance["actionsSidenav"]().opened).toBe(true);
    });

    it("sets activeSideAction and opens sidenav for BAG action", async () => {
      await fixture.componentInstance["openSideNav"](
        "actie.bag-object.koppelen",
      );
      fixture.detectChanges();
      expect(fixture.componentInstance["activeSideAction"]()).toBe(
        "actie.bag-object.koppelen",
      );
      expect(fixture.componentInstance["actionsSidenav"]().opened).toBe(true);
    });

    it("renders zac-klant-koppel for initiator action", async () => {
      await fixture.componentInstance["openSideNav"](
        "actie.initiator.koppelen",
      );
      fixture.detectChanges();
      expect(screen.getByText("actie.initiator.koppelen")).toBeInTheDocument();
    });

    it("renders zac-bag-zoek for BAG action", async () => {
      await fixture.componentInstance["openSideNav"](
        "actie.bag-object.koppelen",
      );
      fixture.detectChanges();
      expect(screen.getByText("actie.bag-object.koppelen")).toBeInTheDocument();
    });
  });

  describe("formSubmit()", () => {
    it("includes selected BAG objects in the submit payload", async () => {
      const bagObject = fromPartial<GeneratedType<"RestBagObject">>({
        omschrijving: "Teststraat 1",
      });
      fixture.componentInstance["form"].controls.zaaktype.setValue({
        uuid: "test-cmmn-zaaktype-1",
        omschrijving: "test-cmmn-description-1",
      });
      await waitForZaaktypeSettings();

      fixture.componentInstance["form"].controls.bagObjecten.setValue([
        bagObject,
      ]);
      fixture.componentInstance.formSubmit();
      await sleep();

      const variables = (
        fixture.componentInstance["createZaakMutation"] as unknown as {
          variables: () => unknown;
        }
      ).variables();
      expect(variables).toMatchObject({ bagObjecten: [bagObject] });
    });
  });

  describe("initiatorSelected()", () => {
    it("sets initiatorIdentificatie value and closes the sidenav", async () => {
      await fixture.componentInstance["openSideNav"](
        "actie.initiator.koppelen",
      );
      await fixture.componentInstance.initiatorSelected(
        fromPartial<GeneratedType<"RestPersoon">>({
          identificatieType: "BSN",
          bsn: "123456789",
        }),
      );
      expect(
        fixture.componentInstance["form"].controls.initiatorIdentificatie.value,
      ).toEqual(expect.objectContaining({ type: "BSN" }));
      expect(fixture.componentInstance["actionsSidenav"]().opened).toBe(false);
    });

    it("says why a company without any identification cannot be chosen, and keeps the side panel open to choose another", async () => {
      await fixture.componentInstance["openSideNav"](
        "actie.initiator.koppelen",
      );
      await fixture.componentInstance.initiatorSelected(
        fromPartial<GeneratedType<"RestBedrijf">>({ naam: "fakeBedrijf" }),
      );

      expect(
        await screen.findByText("msg.error.bedrijf.geen.identificatie"),
      ).toBeInTheDocument();
      expect(
        fixture.componentInstance["form"].controls.initiatorIdentificatie.value,
      ).toBeNull();
      expect(fixture.componentInstance["actionsSidenav"]().opened).toBe(true);
    });
  });

  describe("canAddInitiator()", () => {
    const chooseZaaktypeWithKoppelingen = async (
      koppelingen: Pick<
        GeneratedType<"RestZaaktypeAanmaakInstellingen">,
        "isBrpKoppelenEnabled" | "isKvkKoppelenEnabled"
      >,
    ) => {
      zaaktypeSettings["fake-koppelingen-zaaktype-uuid"] = fromPartial({
        uuid: "fake-koppelingen-zaaktype-uuid",
        omschrijving: "fakeKoppelingenZaaktype",
        ...koppelingen,
      });
      fixture.componentInstance["form"].controls.zaaktype.setValue({
        uuid: "fake-koppelingen-zaaktype-uuid",
        omschrijving: "fakeKoppelingenZaaktype",
      });
      await waitForZaaktypeSettings();
    };

    it("returns false when both brpKoppelen and kvkKoppelen are false", async () => {
      await chooseZaaktypeWithKoppelingen({
        isBrpKoppelenEnabled: false,
        isKvkKoppelenEnabled: false,
      });
      expect(fixture.componentInstance["canAddInitiator"]()).toBe(false);
    });

    it("returns false when no zaaktype is chosen", () => {
      expect(fixture.componentInstance["canAddInitiator"]()).toBe(false);
    });

    it("returns true when brpKoppelen is enabled", async () => {
      await chooseZaaktypeWithKoppelingen({
        isBrpKoppelenEnabled: true,
        isKvkKoppelenEnabled: false,
      });
      expect(fixture.componentInstance["canAddInitiator"]()).toBe(true);
    });

    it("returns true when kvkKoppelen is enabled", async () => {
      await chooseZaaktypeWithKoppelingen({
        isBrpKoppelenEnabled: false,
        isKvkKoppelenEnabled: true,
      });
      expect(fixture.componentInstance["canAddInitiator"]()).toBe(true);
    });
  });

  describe("when the settings of the chosen zaaktype arrive from the server", () => {
    const user = userEvent.setup({ delay: null });
    let httpTestingController: HttpTestingController;

    const cmmnSettings = fromPartial<
      GeneratedType<"RestZaaktypeAanmaakInstellingen">
    >({
      uuid: "test-cmmn-zaaktype-1",
      omschrijving: "test-cmmn-description-1",
      vertrouwelijkheidaanduiding: "OPENBAAR",
      defaultGroepId: "test-cmmn-group-id",
      defaultBehandelaarId: "test-user-id",
      isBrpKoppelenEnabled: true,
      isKvkKoppelenEnabled: false,
    });
    const bpmnSettings = fromPartial<
      GeneratedType<"RestZaaktypeAanmaakInstellingen">
    >({
      uuid: "test-bpmn-zaaktype-1",
      omschrijving: "test-bpmn-description-1",
      vertrouwelijkheidaanduiding: "VERTROUWELIJK",
      defaultGroepId: "test-bpmn-group-id",
      isBrpKoppelenEnabled: false,
      isKvkKoppelenEnabled: false,
    });

    const zaaktypeField = () =>
      screen.getByRole("combobox", { name: /zaaktype/i });
    const groepField = () =>
      screen.getByRole("combobox", { name: /actie.zaak.toekennen.groep/ });
    const behandelaarField = () =>
      screen.getByRole("combobox", {
        name: /actie.zaak.toekennen.medewerker/,
      });
    const vertrouwelijkheidaanduidingField = () =>
      screen.getByRole("combobox", { name: /vertrouwelijkheidaanduiding/i });
    const initiatorField = () =>
      screen.getByRole("textbox", { name: /initiator/i });
    const submitButton = () =>
      screen.getByRole("button", { name: "actie.aanmaken" });

    const chooseZaaktype = async (omschrijving: string) => {
      await user.clear(zaaktypeField());
      await user.click(zaaktypeField());
      await sleep(10);
      await user.click(screen.getByRole("option", { name: omschrijving }));
      await waitFor(() => expect(zaaktypeField()).toHaveValue(omschrijving));
    };

    const settingsRequest = (zaaktypeUuid: string) =>
      waitFor(() =>
        httpTestingController.expectOne(`/rest/zaaktypen/${zaaktypeUuid}`),
      );

    const answer = async (
      zaaktypeUuid: string,
      settings: GeneratedType<"RestZaaktypeAanmaakInstellingen">,
    ) => {
      (await settingsRequest(zaaktypeUuid)).flush(settings);
      await sleep(10);
    };

    const fillOtherRequiredFields = async () => {
      await user.type(
        screen.getByRole("textbox", { name: /omschrijving/i }),
        "fakeOmschrijving",
      );
      await user.click(
        screen.getByRole("combobox", { name: /communicatiekanaal/i }),
      );
      await user.click(
        await screen.findByRole("option", { name: "Rooksignalen" }),
      );
      await sleep(10);
    };

    beforeEach(async () => {
      jest.mocked(zakenService.readZaaktypeForCreationQuery).mockRestore();
      httpTestingController = TestBed.inject(HttpTestingController);
      fixture.destroy();
      fixture = TestBed.createComponent(ZaakCreateComponent);
      fixture.autoDetectChanges();
      await waitFor(() =>
        expect(TestBed.inject(QueryClient).isFetching()).toBe(0),
      );
      await sleep(10);
    });

    it("shows the vertrouwelijkheidaanduiding, the default groep and the default behandelaar of the zaaktype", async () => {
      await chooseZaaktype("test-cmmn-description-1");
      await answer("test-cmmn-zaaktype-1", cmmnSettings);

      await waitFor(() => expect(behandelaarField()).toHaveValue("test user"));
      expect(groepField()).toHaveValue("test group CMMN");
      expect(vertrouwelijkheidaanduidingField()).toHaveTextContent(
        "vertrouwelijkheidaanduiding.openbaar",
      );
    });

    it("cannot be submitted while the settings of the chosen zaaktype have not arrived", async () => {
      await chooseZaaktype("test-cmmn-description-1");
      await answer("test-cmmn-zaaktype-1", cmmnSettings);
      await fillOtherRequiredFields();
      await waitFor(() => expect(submitButton()).toBeEnabled());

      await chooseZaaktype("test-bpmn-description-1");
      const request = await settingsRequest("test-bpmn-zaaktype-1");

      expect(submitButton()).toBeDisabled();

      request.flush(bpmnSettings);
      await sleep(10);

      await waitFor(() => expect(submitButton()).toBeEnabled());
    });

    it("applies only the settings of the zaaktype that is still chosen when the user switches before the first settings arrive", async () => {
      await chooseZaaktype("test-cmmn-description-1");
      const cmmnRequest = await settingsRequest("test-cmmn-zaaktype-1");
      await chooseZaaktype("test-bpmn-description-1");
      await answer("test-bpmn-zaaktype-1", bpmnSettings);

      cmmnRequest.flush(cmmnSettings);
      await sleep(10);

      expect(zaaktypeField()).toHaveValue("test-bpmn-description-1");
      expect(groepField()).toHaveValue("test group BPMN");
      expect(vertrouwelijkheidaanduidingField()).toHaveTextContent(
        "vertrouwelijkheidaanduiding.vertrouwelijk",
      );
    });

    it("applies the settings of the new zaaktype when the user changes the zaaktype", async () => {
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
      await chooseZaaktype("test-cmmn-description-1");
      await answer("test-cmmn-zaaktype-1", cmmnSettings);
      await fixture.componentInstance.initiatorSelected(
        fromPartial<GeneratedType<"RestPersoon">>({
          identificatieType: "BSN",
          bsn: "999993896",
          naam: "fakeInitiatorNaam",
        }),
      );
      expect(await screen.findByText("fakeInitiatorNaam")).toBeInTheDocument();
      expect(initiatorField()).toBeEnabled();

      fixture.componentInstance["form"].controls.zaaktype.setValue({
        uuid: "test-bpmn-zaaktype-1",
        omschrijving: "test-bpmn-description-1",
      });
      await answer("test-bpmn-zaaktype-1", bpmnSettings);

      await waitFor(() =>
        expect(screen.queryByText("fakeInitiatorNaam")).not.toBeInTheDocument(),
      );
      expect(initiatorField()).toBeDisabled();
    });

    it("creates the zaak with only the uuid of the chosen zaaktype", async () => {
      await chooseZaaktype("test-cmmn-description-1");
      await answer("test-cmmn-zaaktype-1", cmmnSettings);
      await fillOtherRequiredFields();
      await waitFor(() => expect(submitButton()).toBeEnabled());

      await user.click(submitButton());
      await sleep(10);

      expect(createZaakMutationFn).toHaveBeenCalledWith(
        expect.objectContaining({
          zaak: expect.objectContaining({
            zaaktype: { uuid: "test-cmmn-zaaktype-1" },
          }),
        }),
        expect.anything(),
      );
    });
  });

  describe("creating a zaak that is linked to the current zaak", () => {
    const user = userEvent.setup({ delay: null });

    const deelzaaktype: GeneratedType<"RestZaaktypeKeuze"> = {
      uuid: "fake-deelzaaktype-uuid",
      omschrijving: "fakeDeelzaaktype",
    };
    const otherZaaktype: GeneratedType<"RestZaaktypeKeuze"> = {
      uuid: "fake-other-zaaktype-uuid",
      omschrijving: "fakeOtherZaaktype",
    };
    const settingsWithOnlyBrpKoppeling = (
      zaaktype: GeneratedType<"RestZaaktypeKeuze">,
    ) =>
      fromPartial<GeneratedType<"RestZaaktypeAanmaakInstellingen">>({
        ...zaaktype,
        vertrouwelijkheidaanduiding: "OPENBAAR",
        defaultGroepId: "test-cmmn-group-id",
        isBrpKoppelenEnabled: true,
        isKvkKoppelenEnabled: false,
      });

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

    const renderLinked = async (koppeling: ZaakCreateKoppeling) => {
      fixture.destroy();
      for (const omschrijving of ["fakeDeelzaaktype", "fakeOtherZaaktype"]) {
        TestBed.inject(QueryClient).setQueryData(
          identityService.listBehandelaarGroupsForZaaktype(omschrijving)
            .queryKey,
          [{ id: "test-cmmn-group-id", naam: "test group CMMN" }],
        );
      }
      jest
        .spyOn(zakenService, "listZaaktypesForCreationQuery")
        .mockReturnValue(
          createQueryOptions([deelzaaktype, otherZaaktype]) as never,
        );
      zaaktypeSettings[deelzaaktype.uuid] =
        settingsWithOnlyBrpKoppeling(deelzaaktype);
      zaaktypeSettings[otherZaaktype.uuid] =
        settingsWithOnlyBrpKoppeling(otherZaaktype);
      fixture = TestBed.createComponent(ZaakCreateComponent);
      fixture.autoDetectChanges();
      fixture.componentRef.setInput("koppeling", koppeling);
      const zaakCreated = jest.fn();
      const cancelled = jest.fn();
      fixture.componentInstance.zaakCreated.subscribe(zaakCreated);
      fixture.componentInstance.cancelled.subscribe(cancelled);
      await settle();
      return { zaakCreated, cancelled };
    };

    const settle = async () => {
      fixture.detectChanges();
      await waitFor(() =>
        expect(TestBed.inject(QueryClient).isFetching()).toBe(0),
      );
      await sleep(10);
      await fixture.whenStable();
      fixture.detectChanges();
    };

    const zaaktypeField = () =>
      screen.getByRole("combobox", { name: /zaaktype/i });

    const offeredZaaktypen = async () => {
      await user.click(zaaktypeField());
      return screen
        .queryAllByRole("option")
        .map((option) => option.textContent.trim());
    };

    const chooseZaaktype = async (omschrijving: string) => {
      await user.click(zaaktypeField());
      await fixture.whenStable();
      await user.click(screen.getByRole("option", { name: omschrijving }));
      await settle();
      await waitFor(() => expect(zaaktypeField()).toHaveValue(omschrijving));
    };

    const fillRequiredFieldsAndSubmit = async () => {
      await user.type(
        screen.getByRole("textbox", { name: /omschrijving/i }),
        "fakeOmschrijving",
      );
      await user.click(
        screen.getByRole("combobox", { name: /communicatiekanaal/i }),
      );
      await fixture.whenStable();
      await user.click(screen.getByRole("option", { name: "Rooksignalen" }));
      await fixture.whenStable();
      await user.click(screen.getByRole("button", { name: "actie.aanmaken" }));
      await settle();
    };

    const mockCreateZaak = (
      mutationFn: jest.Mock = jest.fn().mockResolvedValue(
        fromPartial<GeneratedType<"CreateZaakResponse">>({
          identificatie: "ZAAK-2026-002",
        }),
      ),
    ) => {
      jest
        .spyOn(zakenService, "createZaak")
        .mockReturnValue(fromPartial({ mutationFn }));
      return mutationFn;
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

      await waitFor(() =>
        expect(
          screen.getByRole("combobox", { name: /actie.zaak.toekennen.groep/ }),
        ).toHaveValue("test group CMMN"),
      );
      expect(zakenService.readZaaktypeForCreationQuery).toHaveBeenCalledWith(
        "fake-deelzaaktype-uuid",
      );
    });

    it("clears the chosen zaaktype when the relation changes to one that does not offer it", async () => {
      const zaak = createCurrentZaak();
      await renderLinked({ zaak, relatieType: "GERELATEERD" });
      await chooseZaaktype("fakeOtherZaaktype");
      expect(zaaktypeField()).toHaveValue("fakeOtherZaaktype");

      fixture.componentRef.setInput("koppeling", {
        zaak,
        relatieType: "DEELZAAK",
      });
      await settle();

      await waitFor(() => expect(zaaktypeField()).toHaveValue(""));
    });

    it("keeps the chosen zaaktype when the relation changes to one that still offers it", async () => {
      const zaak = createCurrentZaak();
      await renderLinked({ zaak, relatieType: "GERELATEERD" });
      await chooseZaaktype("fakeDeelzaaktype");

      fixture.componentRef.setInput("koppeling", {
        zaak,
        relatieType: "DEELZAAK",
      });
      await settle();

      await waitFor(() =>
        expect(zaaktypeField()).toHaveValue("fakeDeelzaaktype"),
      );
    });

    it("shows the initiator of the current zaak, which cannot be changed", async () => {
      const klantenService = TestBed.inject(KlantenService);
      jest.spyOn(klantenService, "readPersoon").mockReturnValue(
        klantQueryOptions(
          fromPartial<GeneratedType<"RestPersoon">>({
            naam: "fakeInitiatorNaam",
          }),
        ),
      );

      await renderLinked({
        zaak: createCurrentZaak({ initiatorIdentificatie: personInitiator }),
        relatieType: "GERELATEERD",
      });

      expect(screen.getByText("fakeInitiatorNaam")).toBeInTheDocument();
      expect(
        screen.getByRole("textbox", { name: /initiator/i }),
      ).toBeDisabled();
      expect(klantenService.readPersoon).toHaveBeenCalledWith(
        "fake-temporary-person-id",
        "fake-current-zaaktype-uuid",
      );
    });

    it("says that the initiator is copied from the current zaak on the initiator button, which cannot be clicked", async () => {
      jest.spyOn(TestBed.inject(KlantenService), "readPersoon").mockReturnValue(
        klantQueryOptions(
          fromPartial<GeneratedType<"RestPersoon">>({
            naam: "fakeInitiatorNaam",
          }),
        ),
      );
      await renderLinked({
        zaak: createCurrentZaak({ initiatorIdentificatie: personInitiator }),
        relatieType: "GERELATEERD",
      });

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

      expect(screen.getByRole("textbox", { name: /initiator/i })).toHaveValue(
        "",
      );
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
      jest.spyOn(TestBed.inject(KlantenService), "readPersoon").mockReturnValue(
        klantQueryOptions(
          fromPartial<GeneratedType<"RestPersoon">>({
            naam: "fakeInitiatorNaam",
          }),
        ),
      );
      const createZaak = mockCreateZaak();
      const { zaakCreated } = await renderLinked({
        zaak: createCurrentZaak({ initiatorIdentificatie: personInitiator }),
        relatieType: "DEELZAAK",
      });

      await chooseZaaktype("fakeDeelzaaktype");
      await fillRequiredFieldsAndSubmit();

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
      expect(zaakCreated).toHaveBeenCalledWith("ZAAK-2026-002");
      expect(router.navigate).not.toHaveBeenCalled();
    });

    it("creates the zaak with the startdatum as a date without a time", async () => {
      const createZaak = mockCreateZaak();
      await renderLinked({
        zaak: createCurrentZaak(),
        relatieType: "GERELATEERD",
      });

      await chooseZaaktype("fakeDeelzaaktype");
      await user.clear(screen.getByLabelText(/startdatum/i));
      await user.type(screen.getByLabelText(/startdatum/i), "2026-01-30");
      await fillRequiredFieldsAndSubmit();

      expect(createZaak).toHaveBeenCalledWith(
        expect.objectContaining({
          zaak: expect.objectContaining({ startdatum: "2026-01-30" }),
        }),
        expect.anything(),
      );
    });

    it("creates the zaak without the initiator and says so when the zaaktype does not allow that kind of initiator", async () => {
      jest.spyOn(TestBed.inject(KlantenService), "readBedrijf").mockReturnValue(
        klantQueryOptions(
          fromPartial<GeneratedType<"RestBedrijf">>({
            naam: "fakeBedrijfNaam",
          }),
        ),
      );
      const createZaak = mockCreateZaak();
      await renderLinked({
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
      });
      expect(screen.getByText("fakeBedrijfNaam")).toBeInTheDocument();

      await chooseZaaktype("fakeOtherZaaktype");

      expect(
        screen.getByText("zaak.aanmaken.initiator.niet-overgenomen"),
      ).toBeInTheDocument();
      expect(screen.queryByText("fakeBedrijfNaam")).not.toBeInTheDocument();

      await fillRequiredFieldsAndSubmit();

      expect(createZaak).toHaveBeenCalledWith(
        expect.objectContaining({
          zaak: expect.objectContaining({ initiatorIdentificatie: null }),
          koppeling: {
            zaakUuid: "fake-current-zaak-uuid",
            relatieType: "GERELATEERD",
          },
        }),
        expect.anything(),
      );
    });

    it("keeps the entered data and reports nothing when the server refuses the zaak", async () => {
      mockCreateZaak(jest.fn().mockRejectedValue(new Error("fakeError")));
      const { zaakCreated } = await renderLinked({
        zaak: createCurrentZaak(),
        relatieType: "GERELATEERD",
      });

      await chooseZaaktype("fakeOtherZaaktype");
      await fillRequiredFieldsAndSubmit();

      expect(zaakCreated).not.toHaveBeenCalled();
      expect(
        screen.getByRole("textbox", { name: /omschrijving/i }),
      ).toHaveValue("fakeOmschrijving");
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
