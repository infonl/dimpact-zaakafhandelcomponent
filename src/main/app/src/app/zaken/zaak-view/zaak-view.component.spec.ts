/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { LOCALE_ID } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { MatDialog, MatDialogRef } from "@angular/material/dialog";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { ActivatedRoute } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import {
  provideQueryClient,
  queryOptions,
} from "@tanstack/angular-query-experimental";
import { within } from "@testing-library/angular";
import { userEvent } from "@testing-library/user-event";
import { of, ReplaySubject } from "rxjs";
import { UtilService } from "src/app/core/service/util.service";
import { StaticTextComponent } from "src/app/shared/static-text/static-text.component";
import {
  createQueryOptions,
  fromPartial,
  receiveScreenEvent,
} from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { BAGService } from "../../bag/bag.service";
import { IdentityService } from "../../identity/identity.service";
import { KlantenService } from "../../klanten/klanten.service";
import { NotitieService } from "../../notities/notities.service";
import { PlanItemsService } from "../../plan-items/plan-items.service";
import { PolicyService } from "../../policy/policy.service";
import { StaleTimes } from "../../shared/http/zac-query-client";
import { ZaakIndicatiesComponent } from "../../shared/indicaties/zaak-indicaties/zaak-indicaties.component";
import { EmptyPipe } from "../../shared/pipes/empty.pipe";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "../../shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { SideNavComponent } from "../../shared/side-nav/side-nav.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakBetrokkeneListComponent } from "../zaak-betrokkenen-list/zaak-betrokkene-list.component";
import { ZaakDocumentenComponent } from "../zaak-documenten/zaak-documenten.component";
import { ZaakProcessFlowComponent } from "../zaak-process-flow/zaak-process-flow.component";
import { ZakenService } from "../zaken.service";
import { ZaakDetailsCardComponent } from "./zaak-details-card/zaak-details-card.component";
import { ZaakInitiatorPanelComponent } from "./zaak-initiator-panel/zaak-initiator-panel.component";
import { ZaakViewComponent } from "./zaak-view.component";

const planItemsQuery = (planItems: GeneratedType<"RestPlanItem">[]) =>
  queryOptions({
    queryKey: ["fakePlanItems", planItems],
    queryFn: () => planItems,
    initialData: planItems,
  }) as ReturnType<PlanItemsService["listHumanTaskPlanItemsQuery"]>;

describe(ZaakViewComponent.name, () => {
  let fixture: ComponentFixture<ZaakViewComponent>;

  const screen = () => within(fixture.nativeElement as HTMLElement);

  let utilService: UtilService;
  let zakenService: ZakenService;
  let bagService: BAGService;
  let bagObjectenQuery: Omit<
    ReturnType<typeof createQueryOptions<never[]>>,
    "queryKey"
  > & { queryKey: readonly unknown[] };
  let planItemsService: PlanItemsService;
  let dialogRef: MatDialogRef<unknown>;

  const mockActivatedRoute = {
    data: new ReplaySubject<{ zaak: GeneratedType<"RestZaak"> }>(1),
  };

  const zaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "1234",
    zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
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

  beforeEach(async () => {
    dialogRef = fromPartial<MatDialogRef<unknown>>({
      afterClosed: jest.fn().mockReturnValue(of(undefined)),
    });

    const dialogMock = {
      open: jest.fn().mockReturnValue(dialogRef),
    };

    await TestBed.configureTestingModule({
      imports: [
        ZaakViewComponent,
        ZaakDocumentenComponent,
        ZaakBetrokkeneListComponent,
        ZaakDetailsCardComponent,
        ZaakInitiatorPanelComponent,
        ZaakIndicatiesComponent,
        SideNavComponent,
        StaticTextComponent,
        ZaakProcessFlowComponent,
        VertrouwelijkaanduidingToTranslationKeyPipe,
        NoopAnimationsModule,
        EmptyPipe,
      ],
      providers: [
        provideTranslateService(),
        provideQueryClient(testQueryClient),
        PlanItemsService,
        {
          provide: ActivatedRoute,
          useValue: mockActivatedRoute,
        },
        {
          provide: MatDialog,
          useValue: dialogMock,
        },
        VertrouwelijkaanduidingToTranslationKeyPipe,
        // matches the locale the app provides, so dates format as they do in production
        { provide: LOCALE_ID, useValue: "nl-NL" },
      ],
    }).compileComponents();

    utilService = TestBed.inject(UtilService);

    zakenService = TestBed.inject(ZakenService);
    bagService = TestBed.inject(BAGService);
    bagObjectenQuery = {
      ...createQueryOptions([]),
      queryKey: [
        "/rest/bag/zaak/{zaakUuid}",
        { path: { zaakUuid: zaak.uuid } },
      ],
    };
    jest.spyOn(bagService, "list").mockReturnValue(bagObjectenQuery as never);

    planItemsService = TestBed.inject(PlanItemsService);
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

    TestBed.inject(KlantenService);

    TestBed.inject(PolicyService);
    TestBed.inject(MatDialog);

    fixture = TestBed.createComponent(ZaakViewComponent);
  });

  describe("content margins", () => {
    it("updates them once the view is initialised, also when the menu is already final on the first effect pass", () => {
      jest
        .spyOn(TestBed.inject(PolicyService), "readBrpRechten")
        .mockReturnValue(
          queryOptions({
            queryKey: ["fakeBrpRechten"],
            queryFn: () =>
              fromPartial<GeneratedType<"RestBrpRechten">>({ canZoeken: true }),
            initialData: fromPartial<GeneratedType<"RestBrpRechten">>({
              canZoeken: true,
            }),
          }) as ReturnType<PolicyService["readBrpRechten"]>,
        );
      const updateMargins = jest.spyOn(
        fixture.componentInstance as unknown as { updateMargins: () => void },
        "updateMargins",
      );

      mockActivatedRoute.data.next({ zaak });
      fixture.detectChanges();
      fixture.detectChanges();

      expect(updateMargins).toHaveBeenCalled();
    });
  });

  describe("subscriptions$", () => {
    let subscriptionsPushSpy: jest.SpyInstance;

    beforeEach(async () => {
      subscriptionsPushSpy = jest.spyOn(
        fixture.componentInstance["subscriptions$"],
        "push",
      );
      mockActivatedRoute.data.next({ zaak });

      await sleep();
      fixture.detectChanges();
    });

    it("builds the menu without registering a subscription to unsubscribe later", () => {
      expect(subscriptionsPushSpy).not.toHaveBeenCalled();
    });
  });

  describe("notities", () => {
    let policyService: PolicyService;
    let notitiesOnServer: GeneratedType<"RestNote">[];

    const notitie = (id: number) =>
      fromPartial<GeneratedType<"RestNote">>({
        id,
        zaakUUID: zaak.uuid,
        tekst: `fakeTekst${id}`,
      });

    async function openZaak(
      notitieRechten?: GeneratedType<"RestNotitieRechten">,
    ) {
      if (notitieRechten) {
        testQueryClient.setQueryData(
          policyService.readNotitieRechten().queryKey,
          notitieRechten,
        );
      }
      mockActivatedRoute.data.next({ zaak });
      fixture.detectChanges();
      await sleep();
      fixture.detectChanges();
    }

    const scrollTo = Element.prototype.scrollTo;

    afterEach(() => {
      Element.prototype.scrollTo = scrollTo;
    });

    beforeEach(() => {
      Element.prototype.scrollTo = jest.fn();
      policyService = TestBed.inject(PolicyService);
      notitiesOnServer = [notitie(1), notitie(2)];

      jest.spyOn(NotitieService.prototype, "listNotities").mockReturnValue(
        queryOptions({
          queryKey: [
            "/rest/notities/zaken/{uuid}",
            { path: { uuid: zaak.uuid } },
          ],
          queryFn: () => Promise.resolve(notitiesOnServer),
          staleTime: StaleTimes.Long,
        }) as ReturnType<NotitieService["listNotities"]>,
      );
    });

    it("shows the menu action with the number of notes to an employee who may read notes", async () => {
      await openZaak({ canLezen: true, canWijzigen: false });

      expect(
        await screen().findByRole("button", { name: "notities (2)" }),
      ).toBeInTheDocument();
    });

    it("shows the menu action to an employee who may only change notes", async () => {
      await openZaak({ canLezen: false, canWijzigen: true });

      expect(
        await screen().findByRole("button", { name: "notities (2)" }),
      ).toBeInTheDocument();
    });

    it("does not show the menu action when the employee may neither read nor change notes", async () => {
      await openZaak({ canLezen: false, canWijzigen: false });

      expect(
        screen().queryByRole("button", { name: /^notities/ }),
      ).not.toBeInTheDocument();
      expect(
        testQueryClient.getQueryState(["fakeNotities"])?.fetchStatus ?? "idle",
      ).toBe("idle");
      expect(testQueryClient.getQueryData(["fakeNotities"])).toBeUndefined();
    });

    it("does not show the menu action while the notes rights are unknown", async () => {
      await openZaak();

      expect(
        screen().queryByRole("button", { name: /^notities/ }),
      ).not.toBeInTheDocument();
    });

    it("shows no notes button outside the menu", async () => {
      await openZaak({ canLezen: true, canWijzigen: true });

      expect(
        await screen().findAllByRole("button", { name: /^notities/i }),
      ).toHaveLength(1);
    });

    it("updates the number in the menu when the notes of the zaak change elsewhere", async () => {
      await openZaak({ canLezen: true, canWijzigen: false });
      expect(
        await screen().findByRole("button", { name: "notities (2)" }),
      ).toBeInTheDocument();

      notitiesOnServer = [notitie(1), notitie(2), notitie(3)];
      await receiveScreenEvent("ZAAK_NOTITIES", zaak.uuid);
      await sleep();
      fixture.detectChanges();

      expect(
        await screen().findByRole("button", { name: "notities (3)" }),
      ).toBeInTheDocument();
    });

    it("raises the number in the menu and the panel heading when the employee adds a note", async () => {
      const user = userEvent.setup();
      testQueryClient.setQueryData(
        TestBed.inject(IdentityService).readLoggedInUser().queryKey,
        fromPartial<GeneratedType<"RestLoggedInUser">>({
          username: "fakeGebruiker",
        }),
      );
      await openZaak({ canLezen: true, canWijzigen: true });
      await user.click(
        await screen().findByRole("button", { name: "notities (2)" }),
      );
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      await user.type(
        await screen().findByRole("textbox", { name: "Notitie" }),
        "fakeTekst3",
      );
      fixture.detectChanges();
      await user.click(
        screen().getByRole("button", { name: "actie.toevoegen" }),
      );
      TestBed.inject(HttpTestingController)
        .expectOne("/rest/notities")
        .flush(notitie(3));
      await sleep();
      fixture.detectChanges();

      expect(
        await screen().findByRole("button", { name: "notities (3)" }),
      ).toBeInTheDocument();
      expect(
        screen().getByRole("heading", { level: 3, name: "notities (3)" }),
      ).toBeInTheDocument();
    });

    it("opens the notes in the side panel when the employee chooses the menu action", async () => {
      await openZaak({ canLezen: true, canWijzigen: false });
      const openSpy = jest.spyOn(
        fixture.componentInstance.actionsSidenav(),
        "open",
      );

      await userEvent
        .setup()
        .click(await screen().findByRole("button", { name: "notities (2)" }));
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      expect(openSpy).toHaveBeenCalled();
      expect(
        await screen().findByRole("heading", {
          level: 3,
          name: "notities (2)",
        }),
      ).toBeInTheDocument();
    });
  });

  describe("zaak from cache", () => {
    beforeEach(async () => {
      mockActivatedRoute.data.next({ zaak });
      await sleep();
      fixture.detectChanges();
    });

    it("renders the zaak the route resolved", () => {
      expect(fixture.componentInstance.zaak.uuid).toBe("1234");
    });

    it("re-renders from a cache write without a route emission", async () => {
      zakenService.cacheZaak({
        ...zaak,
        omschrijving: "fakeUpdatedOmschrijving",
      });
      await sleep();
      fixture.detectChanges();

      expect(fixture.componentInstance.zaak.omschrijving).toBe(
        "fakeUpdatedOmschrijving",
      );
    });
  });

  describe("isZaakdataGearchiveerd", () => {
    // The archief determination itself now happens on the backend (RestZaak.isZaakdataGearchiveerd);
    // this only checks that the component threads the zaak's own value through to the menu unchanged.
    const zaakWithZaakdata = (isZaakdataGearchiveerd: boolean) =>
      fromPartial<GeneratedType<"RestZaak">>({
        ...zaak,
        zaakdata: { fakeKey: "fakeValue" },
        rechten: { ...zaak.rechten, canBekijkenZaakdata: true },
        isZaakdataGearchiveerd,
      });

    it("labels the zaakdata menu item as archief when the zaak reports it archived", async () => {
      mockActivatedRoute.data.next({ zaak: zaakWithZaakdata(true) });
      await sleep();
      fixture.detectChanges();

      const titles = fixture.componentInstance["menu"]().map(
        (item) => item.title,
      );
      expect(titles).toContain("actie.zaakdata.archief");
      expect(titles).not.toContain("actie.zaakdata.bekijken");
    });

    it("labels the zaakdata menu item as bekijken when the zaak reports it not archived", async () => {
      mockActivatedRoute.data.next({ zaak: zaakWithZaakdata(false) });
      await sleep();
      fixture.detectChanges();

      const titles = fixture.componentInstance["menu"]().map(
        (item) => item.title,
      );
      expect(titles).toContain("actie.zaakdata.bekijken");
      expect(titles).not.toContain("actie.zaakdata.archief");
    });
  });

  describe("side effects on zaak changes", () => {
    const opschortbareZaak = {
      ...zaak,
      isOpen: true,
      rechten: {
        ...zaak.rechten,
        canBehandelen: true,
      },
      zaaktype: {
        ...zaak.zaaktype,
        isOpschortingMogelijk: true,
      },
      isHeropend: false,
      isOpgeschort: false,
      hasEerdereOpschorting: false,
      isProcesGestuurd: false,
    } satisfies GeneratedType<"RestZaak">;

    beforeEach(async () => {
      mockActivatedRoute.data.next({ zaak: opschortbareZaak });
      await sleep();
      fixture.detectChanges();
      bagObjectenQuery.queryFn.mockClear();
    });

    it("does not reload BAG objects when only zaak content changes", async () => {
      zakenService.cacheZaak({
        ...opschortbareZaak,
        omschrijving: "fakeUpdatedOmschrijving",
      });
      await sleep();
      fixture.detectChanges();

      expect(bagObjectenQuery.queryFn).not.toHaveBeenCalled();
    });

    it("rebuilds the action menu when rechten change", async () => {
      const menuTitlesBeforeWrite = fixture.componentInstance["menu"]().map(
        (item) => item.title,
      );
      expect(menuTitlesBeforeWrite).toContain("actie.zaak.opschorten");

      zakenService.cacheZaak({
        ...opschortbareZaak,
        rechten: { ...opschortbareZaak.rechten, canBehandelen: false },
      });
      await sleep();
      fixture.detectChanges();

      const menuTitlesAfterWrite = fixture.componentInstance["menu"]().map(
        (item) => item.title,
      );
      expect(menuTitlesAfterWrite).not.toContain("actie.zaak.opschorten");
    });

    const opschortingUrl = (zaakUuid: string) =>
      `/rest/zaken/zaak/${zaakUuid}/opschorting`;

    async function openZaak(openedZaak: GeneratedType<"RestZaak">) {
      mockActivatedRoute.data.next({ zaak: openedZaak });
      fixture.detectChanges();
      await sleep();
      fixture.detectChanges();
      await sleep();
    }

    it("does not read the opschorting of a zaak that is not opgeschort", async () => {
      await openZaak({ ...opschortbareZaak, isOpgeschort: false });

      TestBed.inject(HttpTestingController).expectNone(
        opschortingUrl(opschortbareZaak.uuid),
      );
    });

    it("does not reload the opschorting when only zaak content changes", async () => {
      const httpTestingController = TestBed.inject(HttpTestingController);
      await openZaak({ ...opschortbareZaak, isOpgeschort: true });
      httpTestingController
        .expectOne(opschortingUrl(opschortbareZaak.uuid))
        .flush(fromPartial<GeneratedType<"RestZaakOpschorting">>({}));

      zakenService.cacheZaak({
        ...opschortbareZaak,
        isOpgeschort: true,
        omschrijving: "fakeUpdatedOmschrijving",
      });
      fixture.detectChanges();
      await sleep();

      httpTestingController.expectNone(opschortingUrl(opschortbareZaak.uuid));
    });

    it("reloads the opschorting when navigating from one opgeschorte zaak to another", async () => {
      const httpTestingController = TestBed.inject(HttpTestingController);
      await openZaak({ ...opschortbareZaak, isOpgeschort: true });
      httpTestingController
        .expectOne(opschortingUrl(opschortbareZaak.uuid))
        .flush(fromPartial<GeneratedType<"RestZaakOpschorting">>({}));

      await openZaak({
        ...opschortbareZaak,
        uuid: "fakeOtherZaakUuid",
        isOpgeschort: true,
      });

      httpTestingController.expectOne(opschortingUrl("fakeOtherZaakUuid"));
    });

    it("shows the opschorting from the cache when the zaak is opened again", async () => {
      const opschorting = fromPartial<GeneratedType<"RestZaakOpschorting">>({
        duurDagen: 14,
      });
      testQueryClient.setQueryData(
        zakenService.readOpschortingZaak(opschortbareZaak.uuid).queryKey,
        opschorting,
      );

      await openZaak({ ...opschortbareZaak, isOpgeschort: true });

      TestBed.inject(HttpTestingController).expectNone(
        opschortingUrl(opschortbareZaak.uuid),
      );
      expect(fixture.componentInstance["opschorting"]()).toEqual(opschorting);
    });

    it("stops showing the opschorting once the zaak is no longer opgeschort, so the details card drops the expected duration", async () => {
      testQueryClient.setQueryData(
        zakenService.readOpschortingZaak(opschortbareZaak.uuid).queryKey,
        fromPartial<GeneratedType<"RestZaakOpschorting">>({ duurDagen: 14 }),
      );
      await openZaak({ ...opschortbareZaak, isOpgeschort: true });

      zakenService.cacheZaak({ ...opschortbareZaak, isOpgeschort: false });
      await sleep();
      fixture.detectChanges();
      await sleep();

      expect(fixture.componentInstance["opschorting"]()).toBeUndefined();
    });
  });

  describe("a change of the zaak by another user", () => {
    let httpTestingController: HttpTestingController;

    // the documents of the zaak are read again too, as they include those of the zaken linked to it
    const flushDocumenten = () =>
      httpTestingController
        .match((request) =>
          request.url.endsWith(
            "/rest/informatieobjecten/informatieobjectenList",
          ),
        )
        .forEach((request) => request.flush([]));

    const flushRefetch = async (body: GeneratedType<"RestZaak">) => {
      await new Promise(requestAnimationFrame);
      httpTestingController
        .expectOne((request) => request.url.endsWith("/rest/zaken/zaak/1234"))
        .flush(body);
      flushDocumenten();
      await new Promise(requestAnimationFrame);
    };

    // A 4xx status is used (rather than 5xx) because ZacQueryClient.GET retries
    // 5xx/network failures up to DEFAULT_RETRY_COUNT times, which would make this
    // helper race the retry backoff instead of resolving after a single failure.
    const flushRefetchError = async () => {
      await new Promise(requestAnimationFrame);
      httpTestingController
        .expectOne((request) => request.url.endsWith("/rest/zaken/zaak/1234"))
        .flush("fakeClientError", {
          status: 400,
          statusText: "Bad Request",
        });
      flushDocumenten();
      await new Promise(requestAnimationFrame);
    };

    beforeEach(async () => {
      httpTestingController = TestBed.inject(HttpTestingController);
      jest.spyOn(utilService, "openSnackbar");
      mockActivatedRoute.data.next({ zaak });
      await sleep();
      fixture.detectChanges();
      flushDocumenten();
      // Mounting the component fires several unrelated queries (identity,
      // policy, betrokkenen, ...). Drain them so this describe's afterEach
      // only has to account for the zaak refetch it triggers itself.
      httpTestingController.match(() => true);
    });

    afterEach(() => {
      httpTestingController.verify();
    });

    it("stays quiet when the refetch returns identical data", async () => {
      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetch({ ...zaak });
      await pending;

      expect(utilService.openSnackbar).not.toHaveBeenCalled();
    });

    it("notifies when the refetch returns different data", async () => {
      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetch({ ...zaak, omschrijving: "changedByOtherUser" });
      await pending;

      expect(utilService.openSnackbar).toHaveBeenCalled();
    });

    it("renders the changed zaak in the details card", async () => {
      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetch({
        ...zaak,
        status: fromPartial<GeneratedType<"RestZaakStatus">>({
          naam: "fakeChangedStatusNaam",
        }),
      });
      await pending;
      fixture.detectChanges();

      expect(screen().getByText("fakeChangedStatusNaam")).toBeInTheDocument();
    });

    it("reloads the bag objecten, which are fetched separately from the zaak", async () => {
      bagObjectenQuery.queryFn.mockClear();

      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetch({ ...zaak, omschrijving: "changedByOtherUser" });
      await pending;

      expect(bagService.list).toHaveBeenCalledWith(zaak.uuid);
      expect(bagObjectenQuery.queryFn).toHaveBeenCalled();
    });

    it("reloads the bag objecten of an unchanged zaak, since they are not part of it", async () => {
      bagObjectenQuery.queryFn.mockClear();

      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetch({ ...zaak });
      await pending;

      expect(bagService.list).toHaveBeenCalledWith(zaak.uuid);
      expect(bagObjectenQuery.queryFn).toHaveBeenCalled();
    });

    it("notifies when the refetch fails, rather than silently treating it as an echo", async () => {
      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetchError();
      await pending;

      expect(utilService.openSnackbar).toHaveBeenCalled();
    });
  });
});
