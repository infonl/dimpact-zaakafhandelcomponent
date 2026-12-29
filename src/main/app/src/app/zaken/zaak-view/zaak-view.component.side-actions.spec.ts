/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { LOCALE_ID } from "@angular/core";
import { DeferBlockBehavior, TestBed } from "@angular/core/testing";
import { MatDialog, MatDialogRef } from "@angular/material/dialog";
import { By } from "@angular/platform-browser";
import { ActivatedRoute } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { queryOptions } from "@tanstack/angular-query-experimental";
import { render, waitFor } from "@testing-library/angular";
import { BehaviorSubject, of } from "rxjs";
import { createQueryOptions, fromPartial, required } from "src/test-helpers";
import { BagZoekComponent } from "../../bag/bag-zoek/bag-zoek.component";
import { BAGService } from "../../bag/bag.service";
import { KlantenService } from "../../klanten/klanten.service";
import { PlanItemsService } from "../../plan-items/plan-items.service";
import { RedenDialogFormComponent } from "../../shared/dialog/reden-dialog-form/reden-dialog-form.component";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "../../shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakDialogService } from "../zaak-dialog.service";
import { ZaakSideActionService } from "./services/zaak-side-action.service";
import { ZaakDetailsCardComponent } from "./zaak-details-card/zaak-details-card.component";
import { ZaakViewComponent } from "./zaak-view.component";

const planItemsQuery = (planItems: GeneratedType<"RestPlanItem">[]) =>
  queryOptions({
    queryKey: ["fakePlanItems", planItems],
    queryFn: () => planItems,
    initialData: planItems,
  }) as ReturnType<PlanItemsService["listHumanTaskPlanItemsQuery"]>;

describe(ZaakViewComponent.name, () => {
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
      configureTestBed,
    }: {
      gekoppeldeBagObjecten?: GeneratedType<"RestBagObjectGegevens">[];
      configureTestBed?: (testBed: TestBed) => void;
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
          .mockReturnValue(planItemsQuery([]));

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

        configureTestBed?.(testBed);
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
  ) => {
    const { fixture, component, openDialog, sideActions } =
      await renderZaak(zaakToShow);
    const openSideNav = jest
      .spyOn(component.actionsSidenav(), "open")
      .mockResolvedValue("open");
    return { fixture, component, openDialog, openSideNav, sideActions };
  };

  describe("closing the side action panel after an action finished", () => {
    it("closes the sidenav and forgets both the panel and the plan item on documentCreated", async () => {
      const { component, sideActions } = await renderZaak(zaak);
      const closeSideNav = jest
        .spyOn(component.actionsSidenav(), "close")
        .mockResolvedValue("close");
      sideActions.activeAction.set("actie.mail.versturen");
      sideActions.actiefPlanItem.set(
        fromPartial<GeneratedType<"RestPlanItem">>({ id: "fakePlanItemId" }),
      );

      component["documentCreated"]();

      expect(closeSideNav).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBeNull();
      expect(sideActions.actiefPlanItem()).toBeNull();
    });
  });

  describe("panels the view switches to itself", () => {
    it("opens the initiator panel when the view asks to add or edit the initiator", async () => {
      const { component, sideActions, openSideNav } = await renderWithOpenSpy();

      component["addOrEditZaakInitiator"]();

      expect(openSideNav).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.initiator.koppelen");
    });

    it("opens the besluit wijzigen panel with the besluit it was handed", async () => {
      const { component, sideActions, openSideNav } = await renderWithOpenSpy();

      const besluit = fromPartial<GeneratedType<"RestBesluit">>({
        uuid: "fakeBesluitUuid",
      });

      component["besluitWijzigen"](besluit);

      expect(openSideNav).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.besluit.wijzigen");
      expect(component.teWijzigenBesluit()).toBe(besluit);
    });

    it("opens the verplaatsen panel with the document it was handed", async () => {
      const { component, sideActions, openSideNav } = await renderWithOpenSpy();

      const document = fromPartial<
        GeneratedType<"RestEnkelvoudigInformatieobject">
      >({ uuid: "fakeInformatieobjectUuid" });

      component["documentMoveToCase"](document);

      expect(openSideNav).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.document.verplaatsen");
      expect(component.documentToMove()).toBe(document);
    });

    it("follows the panel the side nav reports without opening the sidenav itself", async () => {
      const { component, sideActions, openSideNav } = await renderWithOpenSpy();

      component["menuItemChanged"]("actie.document.toevoegen");

      expect(sideActions.activeAction()).toBe("actie.document.toevoegen");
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
      const { component, openSideNav, sideActions } = await renderWithOpenSpy();
      component["startHumanTaskPlanItem"](humanTaskPlanItem);
      const request = await waitFor(() =>
        TestBed.inject(HttpTestingController).expectOne(planItemUrl),
      );
      request.flush(humanTaskPlanItem);
      await waitFor(() =>
        expect(sideActions.activeAction()).toBe("fakeHumanTaskNaam"),
      );
      return { component, openSideNav, sideActions };
    };

    it("fetches the full plan item and opens its own panel", async () => {
      const { openSideNav, sideActions } = await startHumanTask();

      expect(sideActions.actiefPlanItem()).toEqual(humanTaskPlanItem);
      expect(sideActions.activeAction()).toBe("fakeHumanTaskNaam");
      expect(openSideNav).toHaveBeenCalled();
    });

    it("reopens the panel of the plan item it already loaded without fetching it again", async () => {
      const { component, sideActions } = await startHumanTask();
      sideActions.clear();

      component["startHumanTaskPlanItem"](humanTaskPlanItem);

      await waitFor(() =>
        expect(sideActions.activeAction()).toBe("fakeHumanTaskNaam"),
      );
      TestBed.inject(HttpTestingController).expectNone(planItemUrl);
    });
  });

  describe("wiring between the zaak view and the details card", () => {
    const renderDetailsCard = async () => {
      const { fixture, openDialog, openSideNav, sideActions } =
        await renderWithOpenSpy({
          ...zaak,
          rechten: {
            ...zaak.rechten,
            canWijzigen: true,
            canWijzigenLocatie: true,
          },
        });
      const detailsCard = fixture.debugElement.query(
        By.directive(ZaakDetailsCardComponent),
      ).componentInstance as ZaakDetailsCardComponent;
      return { detailsCard, openDialog, openSideNav, sideActions };
    };

    it("opens the wijzigen side action when the card asks to edit the zaak", async () => {
      const { sideActions, openSideNav, detailsCard } =
        await renderDetailsCard();

      detailsCard.editCaseDetails.emit();

      expect(openSideNav).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.zaak.wijzigen");
    });

    it("opens the locatie side action when the card asks to edit the locatie", async () => {
      const { sideActions, openSideNav, detailsCard } =
        await renderDetailsCard();

      detailsCard.editLocationDetails.emit();

      expect(openSideNav).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.zaak.locatie.koppelen");
    });

    it("opens the ontkoppelen dialog for the gerelateerde zaak the card reports", async () => {
      const { openDialog, detailsCard } = await renderDetailsCard();

      detailsCard.zaakOntkoppelen.emit(
        fromPartial<GeneratedType<"RestGerelateerdeZaak">>({
          identificatie: "fakeGerelateerdeZaakIdentificatie",
          relatieType: "VERVOLG",
        }),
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
      const { detailsCard } = await renderDetailsCard();

      const zaakDialogService = TestBed.inject(ZaakDialogService);
      const openVerwijderBagObject = jest
        .spyOn(zaakDialogService, "openVerwijderBagObject")
        .mockReturnValue(
          fromPartial<MatDialogRef<RedenDialogFormComponent>>({
            afterClosed: () => of(undefined),
          }),
        );

      detailsCard.bagObjectVerwijderen.emit(
        fromPartial<GeneratedType<"RestBagObjectGegevens">>({
          uuid: "fakeBagObjectGegevensUuid",
          zaakobject: fromPartial<GeneratedType<"RestBagObject">>({
            omschrijving: "fakeBagObjectOmschrijving",
          }),
        }),
      );

      expect(openVerwijderBagObject).toHaveBeenCalledWith(
        "fakeBagObjectOmschrijving",
        expect.objectContaining({ mutateAsync: expect.any(Function) }),
      );
    });
  });

  describe("the BAG object koppelen side action", () => {
    const openBagZoek = async (
      gekoppeldeBagObjecten: GeneratedType<"RestBagObjectGegevens">[] = [],
    ) => {
      const { fixture, sideActions } = await renderZaak(zaak, {
        gekoppeldeBagObjecten,
      });
      sideActions.activeAction.set("actie.bag-object.koppelen");
      const bagZoek = await waitFor(
        () =>
          required(
            fixture.debugElement.query(By.directive(BagZoekComponent)),
            "BAG search",
          ).componentInstance as BagZoekComponent,
      );
      return { bagZoek };
    };

    it("makes the BAG search selectable", async () => {
      const { bagZoek } = await openBagZoek();

      expect(bagZoek.isSelectable()).toBe(true);
    });

    it("passes the bag objecten that are linked to the zaak to the BAG search", async () => {
      const gekoppeldBagObject = fromPartial<GeneratedType<"RestBagObject">>({
        identificatie: "fakeGekoppeldBagObjectIdentificatie",
        bagObjectType: "ADRES",
        omschrijving: "fakeGekoppeldBagObjectOmschrijving",
      });
      const { bagZoek } = await openBagZoek([
        fromPartial<GeneratedType<"RestBagObjectGegevens">>({
          uuid: "fakeGekoppeldBagObjectGegevensUuid",
          bagObject: gekoppeldBagObject,
          zaakobject: gekoppeldBagObject,
        }),
      ]);

      await waitFor(() =>
        expect(bagZoek.gekoppeldeBagObjecten()).toEqual([gekoppeldBagObject]),
      );
    });
  });
});
