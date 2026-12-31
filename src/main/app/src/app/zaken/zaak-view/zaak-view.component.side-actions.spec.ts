/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { LOCALE_ID } from "@angular/core";
import { DeferBlockBehavior, TestBed } from "@angular/core/testing";
import { MatDialog, MatDialogRef } from "@angular/material/dialog";
import { ActivatedRoute } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { queryOptions } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { BehaviorSubject, NEVER, of } from "rxjs";
import { createQueryOptions, fromPartial, required } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { BAGService } from "../../bag/bag.service";
import { IdentityService } from "../../identity/identity.service";
import { KlantenService } from "../../klanten/klanten.service";
import { PlanItemsService } from "../../plan-items/plan-items.service";
import { RedenDialogFormComponent } from "../../shared/dialog/reden-dialog-form/reden-dialog-form.component";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "../../shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakDialogService } from "../zaak-dialog.service";
import { ZaakSideActionService } from "./services/zaak-side-action.service";
import { ZaakViewComponent } from "./zaak-view.component";

const planItemsQuery = (planItems: GeneratedType<"RestPlanItem">[]) =>
  queryOptions({
    queryKey: ["fakePlanItems", planItems],
    queryFn: () => planItems,
    initialData: planItems,
  }) as ReturnType<PlanItemsService["listHumanTaskPlanItemsQuery"]>;

describe(ZaakViewComponent.name, () => {
  const user = userEvent.setup();

  const zaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "1234",
    zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
      uuid: "fakeZaaktypeUuid",
      omschrijving: "mock description",
    }),
    indicaties: [],
    rechten: {
      canBehandelen: true,
    },
    groep: {},
    vertrouwelijkheidaanduiding: "OPENBAAR",
    gerelateerdeZaken: [],
    initiatorIdentificatie: fromPartial<
      GeneratedType<"BetrokkeneIdentificatie">
    >({
      type: "BSN",
    }),
  });

  const renderZaak = async (
    zaakToShow: GeneratedType<"RestZaak">,
    {
      gekoppeldeBagObjecten = [],
      humanTaskPlanItems = [],
    }: {
      gekoppeldeBagObjecten?: GeneratedType<"RestBagObjectGegevens">[];
      humanTaskPlanItems?: GeneratedType<"RestPlanItem">[];
    } = {},
  ) => {
    const routeData = new BehaviorSubject({ zaak: zaakToShow });
    const openDialog = jest
      .fn()
      .mockReturnValue({ afterClosed: () => of(undefined) });
    const bagObjectenQuery = {
      ...createQueryOptions(gekoppeldeBagObjecten),
      queryKey: ["fakeBagObjectenQueryKey"],
    };

    const { fixture } = await render(ZaakViewComponent, {
      deferBlockBehavior: DeferBlockBehavior.Playthrough,
      providers: [
        provideTranslateService(),
        { provide: ActivatedRoute, useValue: { data: routeData } },
        { provide: MatDialog, useValue: { open: openDialog } },
        VertrouwelijkaanduidingToTranslationKeyPipe,
        // matches the locale the app provides, so dates format as they do in production
        { provide: LOCALE_ID, useValue: "nl-NL" },
      ],
      configureTestBed: (testBed) => {
        jest
          .spyOn(testBed.inject(BAGService), "list")
          .mockReturnValue(bagObjectenQuery as never);

        const planItemsService = testBed.inject(PlanItemsService);
        jest
          .spyOn(planItemsService, "listUserEventListenerPlanItemsQuery")
          .mockReturnValue(
            planItemsQuery([
              fromPartial<GeneratedType<"RestPlanItem">>({
                userEventListenerActie: "INTAKE_AFRONDEN",
              }),
            ]),
          );
        jest
          .spyOn(planItemsService, "listHumanTaskPlanItemsQuery")
          .mockReturnValue(planItemsQuery(humanTaskPlanItems));

        const klantenService = testBed.inject(KlantenService);
        jest.spyOn(klantenService, "readPersoon").mockReturnValue(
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
        jest.spyOn(klantenService, "readBedrijf").mockReturnValue(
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

        testQueryClient.setQueryData(
          testBed.inject(IdentityService).readLoggedInUser().queryKey,
          fromPartial<GeneratedType<"RestLoggedInUser">>({
            username: "fakeGebruiker",
            naam: "fakeGebruikerNaam",
          }),
        );
      },
    });

    return {
      fixture,
      component: fixture.componentInstance,
      sideActions: fixture.debugElement.injector.get(ZaakSideActionService),
      bagObjectenQuery,
      openDialog,
      routeData,
    };
  };

  const renderWithOpenSpy = async (
    zaakToShow: GeneratedType<"RestZaak"> = zaak,
    options: Parameters<typeof renderZaak>[1] = {},
  ) => {
    const { fixture, component, openDialog, sideActions } = await renderZaak(
      zaakToShow,
      options,
    );
    const openSideNav = jest
      .spyOn(component.actionsSidenav(), "open")
      .mockResolvedValue("open");
    return { fixture, component, openDialog, openSideNav, sideActions };
  };

  const requestTo = (url: string) =>
    waitFor(() => TestBed.inject(HttpTestingController).expectOne(url));

  const clickButton = async (name: string) =>
    user.click(await screen.findByRole("button", { name }));

  describe("closing the side action panel after an action finished", () => {
    it("closes the sidenav and forgets both the panel and the plan item once a document is created", async () => {
      const { component, sideActions } = await renderZaak({
        ...zaak,
        rechten: { ...zaak.rechten, canCreerenDocument: true },
        zaaktype: {
          ...zaak.zaaktype,
          zaakafhandelparameters: fromPartial<
            GeneratedType<"RestZaaktypeConfiguration">
          >({
            smartDocuments: {
              isEnabledGlobally: true,
              isEnabledForZaaktype: true,
            },
          }),
        },
      });
      const closeSideNav = jest
        .spyOn(component.actionsSidenav(), "close")
        .mockResolvedValue("close");
      const openWindow = jest.spyOn(window, "open").mockReturnValue(null);
      sideActions.actiefPlanItem.set(
        fromPartial<GeneratedType<"RestPlanItem">>({ id: "fakePlanItemId" }),
      );

      await clickButton("actie.document.maken");
      (
        await requestTo(
          "/rest/zaakafhandelparameters/fakeZaaktypeUuid/smartdocuments-templates-mapping",
        )
      ).flush([
        fromPartial<GeneratedType<"RestMappedSmartDocumentsTemplateGroup">>({
          id: "fakeGroupId",
          name: "fakeGroup",
          templates: [{ id: "fakeTemplateId", name: "fakeTemplate" }],
        }),
      ]);
      await user.click(
        await screen.findByRole("combobox", { name: "sjabloon-groep" }),
      );
      await user.click(
        await screen.findByRole("option", { name: "fakeGroup" }),
      );
      await user.type(
        screen.getByRole("textbox", { name: "titel" }),
        "fakeTitel",
      );
      await clickButton("actie.toevoegen");
      const request = await requestTo(
        "/rest/document-creation/create-document-attended",
      );
      expect(closeSideNav).not.toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.document.maken");
      request.flush({ redirectURL: "https://example.com/fakeDocument" });

      await waitFor(() => expect(openWindow).toHaveBeenCalled());
      await waitFor(() => expect(closeSideNav).toHaveBeenCalled());
      expect(sideActions.activeAction()).toBeNull();
      expect(sideActions.actiefPlanItem()).toBeNull();
    });
  });

  describe("panels the view switches to itself", () => {
    it("opens the initiator panel when the view asks to add or edit the initiator", async () => {
      const { sideActions, openSideNav } = await renderWithOpenSpy({
        ...zaak,
        initiatorIdentificatie: null,
        rechten: { ...zaak.rechten, canToevoegenInitiatorBedrijf: true },
        zaaktype: {
          ...zaak.zaaktype,
          zaakafhandelparameters: fromPartial<
            GeneratedType<"RestZaaktypeConfiguration">
          >({ betrokkeneKoppelingen: { isKvkKoppelenEnabled: true } }),
        },
      });

      await clickButton("actie.initiator.koppelen");

      expect(openSideNav).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.initiator.koppelen");
    });

    it("opens the besluit wijzigen panel with the besluit it was handed", async () => {
      const besluit = fromPartial<GeneratedType<"RestBesluit">>({
        uuid: "fakeBesluitUuid",
        besluittype: { id: "fakeBesluittypeId", naam: "fakeBesluittype" },
        ingangsdatum: "2026-01-01",
        informatieobjecten: [],
      });
      const { component, sideActions, openSideNav } = await renderWithOpenSpy({
        ...zaak,
        isOpen: true,
        besluiten: [besluit],
      });

      await clickButton("actie.besluit.wijzigen");

      expect(openSideNav).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.besluit.wijzigen");
      expect(component.teWijzigenBesluit()).toEqual(besluit);
    });

    it("opens the verplaatsen panel with the document it was handed", async () => {
      const { component, sideActions, openSideNav } = await renderWithOpenSpy();

      const document = fromPartial<
        GeneratedType<"RestEnkelvoudigInformatieobject">
      >({
        uuid: "fakeInformatieobjectUuid",
        rechten: { canWijzigen: true },
      });
      (
        await requestTo("/rest/informatieobjecten/informatieobjectenList")
      ).flush([document]);

      await clickButton("actie.menu.openen");
      await user.click(
        await screen.findByRole("menuitem", {
          name: "actie.document.verplaatsen",
        }),
      );

      expect(openSideNav).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.document.verplaatsen");
      expect(component.documentToMove()).toEqual(document);
    });

    it("follows the panel the side nav reports without opening the sidenav itself", async () => {
      const { openDialog, sideActions, openSideNav } =
        await renderWithOpenSpy();
      openDialog.mockReturnValue({ afterClosed: () => NEVER });

      await clickButton("planitem.intake-afronden");

      expect(sideActions.activeAction()).toBe("planitem.intake-afronden");
      expect(openSideNav).not.toHaveBeenCalled();
    });
  });

  describe("starting a human task from the menu", () => {
    const humanTaskPlanItem = fromPartial<GeneratedType<"RestPlanItem">>({
      id: "fakeHumanTaskPlanItemId",
      naam: "fakeHumanTaskNaam",
    });

    const planItemUrl =
      "/rest/planitems/humanTaskPlanItem/fakeHumanTaskPlanItemId";

    const startHumanTask = async () => {
      const { openSideNav, sideActions } = await renderWithOpenSpy(zaak, {
        humanTaskPlanItems: [humanTaskPlanItem],
      });
      await clickButton("fakeHumanTaskNaam");
      const request = await requestTo(planItemUrl);
      request.flush(humanTaskPlanItem);
      await waitFor(() =>
        expect(sideActions.activeAction()).toBe("fakeHumanTaskNaam"),
      );
      return { openSideNav, sideActions };
    };

    it("fetches the full plan item and opens its own panel", async () => {
      const { openSideNav, sideActions } = await startHumanTask();

      expect(sideActions.actiefPlanItem()).toEqual(humanTaskPlanItem);
      expect(sideActions.activeAction()).toBe("fakeHumanTaskNaam");
      expect(openSideNav).toHaveBeenCalled();
    });

    it("reopens the panel of the plan item it already loaded without fetching it again", async () => {
      const { sideActions } = await startHumanTask();
      sideActions.clear();

      await clickButton("fakeHumanTaskNaam");

      await waitFor(() =>
        expect(sideActions.activeAction()).toBe("fakeHumanTaskNaam"),
      );
      TestBed.inject(HttpTestingController).expectNone(planItemUrl);
    });
  });

  describe("wiring between the zaak view and the details card", () => {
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

    const renderDetailsCard = (
      fields: Partial<GeneratedType<"RestZaak">> = {},
      gekoppeldeBagObjecten: GeneratedType<"RestBagObjectGegevens">[] = [],
    ) =>
      renderWithOpenSpy(
        {
          ...zaak,
          rechten: {
            ...zaak.rechten,
            canWijzigen: true,
            canWijzigenLocatie: true,
          },
          ...fields,
        },
        { gekoppeldeBagObjecten },
      );

    const openTab = async (name: RegExp) =>
      user.click(await screen.findByRole("tab", { name }));

    it("opens the wijzigen side action when the card asks to edit the zaak", async () => {
      const { sideActions, openSideNav } = await renderDetailsCard();

      await user.click(
        screen.getByRole("button", { name: "actie.zaak.wijzigen" }),
      );

      expect(openSideNav).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.zaak.wijzigen");
    });

    it("opens the locatie side action when the card asks to edit the locatie", async () => {
      const { sideActions, openSideNav } = await renderDetailsCard({
        zaakgeometrie: fromPartial<GeneratedType<"RestGeometry">>({
          type: "POINT",
          point: { longitude: 5, latitude: 52 },
        }),
      });

      await openTab(/locatie/);
      await user.click(
        await screen.findByRole("button", {
          name: "actie.zaak.locatie.wijzigen",
        }),
      );

      expect(openSideNav).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.zaak.locatie.koppelen");
    });

    it("opens the ontkoppelen dialog for the gerelateerde zaak the card reports", async () => {
      const { openDialog } = await renderDetailsCard({
        gerelateerdeZaken: [
          fromPartial<GeneratedType<"RestGerelateerdeZaak">>({
            identificatie: "fakeGerelateerdeZaakIdentificatie",
            relatieType: "VERVOLG",
            canOntkoppelen: true,
          }),
        ],
      });

      await openTab(/gerelateerde-zaken/);
      await user.click(
        await screen.findByRole("button", { name: "actie.zaak.ontkoppelen" }),
      );

      expect(
        required(openDialog.mock.calls.at(-1), "dialog call")[1],
      ).toMatchObject({
        data: {
          zaakUuid: zaak.uuid,
          gekoppeldeZaakIdentificatie: "fakeGerelateerdeZaakIdentificatie",
          relatieType: "VERVOLG",
        },
      });
    });

    it("opens the verwijder dialog for the bag object the card reports", async () => {
      const bagObject = fromPartial<GeneratedType<"RestBagObject">>({
        identificatie: "fakeBagObjectIdentificatie",
        bagObjectType: "PAND",
        omschrijving: "fakeBagObjectOmschrijving",
      });
      await renderDetailsCard({}, [
        fromPartial<GeneratedType<"RestBagObjectGegevens">>({
          uuid: "fakeBagObjectGegevensUuid",
          bagObject,
          zaakobject: bagObject,
        }),
      ]);
      const openVerwijderBagObject = jest
        .spyOn(TestBed.inject(ZaakDialogService), "openVerwijderBagObject")
        .mockReturnValue(
          fromPartial<MatDialogRef<RedenDialogFormComponent>>({
            afterClosed: () => of(undefined),
          }),
        );

      await openTab(/bag-objecten/);
      await user.click(
        await screen.findByRole("button", {
          name: "actie.bag-object.ontkoppelen",
        }),
      );

      expect(openVerwijderBagObject).toHaveBeenCalledWith(
        "fakeBagObjectOmschrijving",
        expect.objectContaining({ mutateAsync: expect.any(Function) }),
      );
    });
  });

  describe("the BAG object koppelen side action", () => {
    const bagObject = fromPartial<GeneratedType<"RestBagObject">>({
      identificatie: "fakeBagObjectIdentificatie",
      bagObjectType: "WOONPLAATS",
      omschrijving: "fakeBagObjectOmschrijving",
    });

    const findKoppelButton = async (
      gekoppeldeBagObjecten: GeneratedType<"RestBagObjectGegevens">[] = [],
    ) => {
      const { sideActions } = await renderZaak(zaak, { gekoppeldeBagObjecten });
      sideActions.open("actie.bag-object.koppelen");
      await user.type(
        await screen.findByRole("textbox", { name: "bag-objecten" }),
        "fakeTrefwoord{Enter}",
      );
      const request = await waitFor(() =>
        TestBed.inject(HttpTestingController).expectOne("/rest/bag/adres"),
      );
      request.flush({ resultaten: [bagObject], totaal: 1 });
      return screen.findByRole("button", { name: "actie.koppelen" });
    };

    it("lets the employee koppel a BAG object that the search found", async () => {
      expect(await findKoppelButton()).toBeEnabled();
    });

    it("does not let the employee koppel a BAG object that is already linked to the zaak", async () => {
      const koppelButton = await findKoppelButton([
        fromPartial<GeneratedType<"RestBagObjectGegevens">>({
          uuid: "fakeGekoppeldBagObjectGegevensUuid",
          bagObject,
          zaakobject: bagObject,
        }),
      ]);

      await waitFor(() => expect(koppelButton).toBeDisabled());
    });
  });
});
