/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { LOCALE_ID } from "@angular/core";
import { DeferBlockBehavior, TestBed } from "@angular/core/testing";
import { MatDialog } from "@angular/material/dialog";
import { ActivatedRoute } from "@angular/router";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import { queryOptions } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor, within } from "@testing-library/angular";
import { userEvent } from "@testing-library/user-event";
import { BehaviorSubject } from "rxjs";
import { UtilService } from "src/app/core/service/util.service";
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
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "../../shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZakenService } from "../zaken.service";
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
    configureTestBed?: (testBed: TestBed) => void,
  ) => {
    const routeData = new BehaviorSubject({ zaak: zaakToShow });
    const bagObjectenQuery = {
      ...createQueryOptions([]),
      queryKey: [
        "/rest/bag/zaak/{zaakUuid}",
        { path: { zaakUuid: zaak.uuid } },
      ],
    };

    const { fixture } = await render(ZaakViewComponent, {
      deferBlockBehavior: DeferBlockBehavior.Playthrough,
      providers: [
        provideTranslateService(),
        { provide: ActivatedRoute, useValue: { data: routeData } },
        { provide: MatDialog, useValue: { open: jest.fn() } },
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
      component: fixture.componentInstance,
      bagObjectenQuery,
      routeData,
    };
  };

  const menu = () => within(screen.getByRole("navigation"));

  const cacheZaak = (changedZaak: GeneratedType<"RestZaak">) =>
    TestBed.inject(ZakenService).cacheZaak(changedZaak);

  describe("content margins", () => {
    afterEach(() => jest.useRealTimers());

    it("updates them once the view is initialised, also when the menu is already final on the first effect pass", async () => {
      jest.useFakeTimers();
      const { component } = await renderZaak(zaak, (testBed) =>
        jest
          .spyOn(testBed.inject(PolicyService), "readBrpRechten")
          .mockReturnValue(
            queryOptions({
              queryKey: ["fakeBrpRechten"],
              queryFn: () =>
                fromPartial<GeneratedType<"RestBrpRechten">>({
                  canZoeken: true,
                }),
              initialData: fromPartial<GeneratedType<"RestBrpRechten">>({
                canZoeken: true,
              }),
            }) as ReturnType<PolicyService["readBrpRechten"]>,
          ),
      );

      const updateContentMargins = jest.spyOn(
        component.sideNavContainer(),
        "updateContentMargins",
      );
      const delayAfterInitialisation = 300;
      await jest.advanceTimersByTimeAsync(delayAfterInitialisation - 1);
      updateContentMargins.mockClear();
      await jest.advanceTimersByTimeAsync(1);

      expect(updateContentMargins).toHaveBeenCalled();
    });
  });

  describe("notities", () => {
    const notitie = (id: number) =>
      fromPartial<GeneratedType<"RestNote">>({
        id,
        zaakUUID: zaak.uuid,
        tekst: `fakeTekst${id}`,
      });

    const notitiesQueryKey = [
      "/rest/notities/zaken/{uuid}",
      { path: { uuid: zaak.uuid } },
    ];

    let notitiesOnServer: GeneratedType<"RestNote">[];

    const openZaak = async (
      notitieRechten?: GeneratedType<"RestNotitieRechten">,
    ) => {
      const { component } = await renderZaak(zaak, (testBed) => {
        jest
          .spyOn(testBed.inject(NotitieService), "listNotities")
          .mockReturnValue(
            queryOptions({
              queryKey: notitiesQueryKey,
              queryFn: () => Promise.resolve(notitiesOnServer),
              staleTime: StaleTimes.Long,
            }) as ReturnType<NotitieService["listNotities"]>,
          );
        testQueryClient.setQueryData(
          testBed.inject(IdentityService).readLoggedInUser().queryKey,
          fromPartial<GeneratedType<"RestLoggedInUser">>({
            username: "fakeGebruiker",
          }),
        );
        if (notitieRechten) {
          testQueryClient.setQueryData(
            testBed.inject(PolicyService).readNotitieRechten().queryKey,
            notitieRechten,
          );
        }
      });
      expect(
        await menu().findByRole("button", {
          name: /planitem\.intake-afronden/,
        }),
      ).toBeInTheDocument();
      return { component, user: userEvent.setup() };
    };

    const scrollTo = Element.prototype.scrollTo;

    beforeEach(() => {
      Element.prototype.scrollTo = jest.fn();
      notitiesOnServer = [notitie(1), notitie(2)];
    });

    afterEach(() => {
      Element.prototype.scrollTo = scrollTo;
    });

    it("shows the menu action with the number of notes to an employee who may read notes", async () => {
      await openZaak({ canLezen: true, canWijzigen: false });

      expect(
        await screen.findByRole("button", { name: "notities (2)" }),
      ).toBeInTheDocument();
    });

    it("shows the menu action to an employee who may only change notes", async () => {
      await openZaak({ canLezen: false, canWijzigen: true });

      expect(
        await screen.findByRole("button", { name: "notities (2)" }),
      ).toBeInTheDocument();
    });

    it("does not show the menu action when the employee may neither read nor change notes", async () => {
      await openZaak({ canLezen: false, canWijzigen: false });

      expect(
        screen.queryByRole("button", { name: /^notities/ }),
      ).not.toBeInTheDocument();
      expect(
        testQueryClient.getQueryState(notitiesQueryKey)?.fetchStatus ?? "idle",
      ).toBe("idle");
      expect(testQueryClient.getQueryData(notitiesQueryKey)).toBeUndefined();
    });

    it("does not show the menu action while the notes rights are unknown", async () => {
      await openZaak();

      expect(
        screen.queryByRole("button", { name: /^notities/ }),
      ).not.toBeInTheDocument();
    });

    it("shows no notes button outside the menu", async () => {
      await openZaak({ canLezen: true, canWijzigen: true });

      expect(
        await screen.findAllByRole("button", { name: /^notities/i }),
      ).toHaveLength(1);
    });

    it("updates the number in the menu when the notes of the zaak change elsewhere", async () => {
      await openZaak({ canLezen: true, canWijzigen: false });
      expect(
        await screen.findByRole("button", { name: "notities (2)" }),
      ).toBeInTheDocument();

      notitiesOnServer = [notitie(1), notitie(2), notitie(3)];
      await receiveScreenEvent("ZAAK_NOTITIES", zaak.uuid);

      expect(
        await screen.findByRole("button", { name: "notities (3)" }),
      ).toBeInTheDocument();
    });

    it("raises the number in the menu and the panel heading when the employee adds a note", async () => {
      const { user } = await openZaak({ canLezen: true, canWijzigen: true });
      await user.click(
        await screen.findByRole("button", { name: "notities (2)" }),
      );

      await user.type(
        await screen.findByRole("textbox", { name: "Notitie" }),
        "fakeTekst3",
      );
      await user.click(screen.getByRole("button", { name: "actie.toevoegen" }));
      const request = await waitFor(() =>
        TestBed.inject(HttpTestingController).expectOne("/rest/notities"),
      );
      request.flush(notitie(3));

      expect(
        await screen.findByRole("button", { name: "notities (3)" }),
      ).toBeInTheDocument();
      expect(
        screen.getByRole("heading", { level: 2, name: "notities (3)" }),
      ).toBeInTheDocument();
    });

    it("opens the notes in the side panel when the employee chooses the menu action", async () => {
      const { component, user } = await openZaak({
        canLezen: true,
        canWijzigen: false,
      });
      const openSpy = jest.spyOn(component.actionsSidenav(), "open");

      await user.click(
        await screen.findByRole("button", { name: "notities (2)" }),
      );

      expect(openSpy).toHaveBeenCalled();
      expect(
        await screen.findByRole("heading", {
          level: 2,
          name: "notities (2)",
        }),
      ).toBeInTheDocument();
    });
  });

  describe("zaak from cache", () => {
    it("renders the zaak the route resolved", async () => {
      const { component } = await renderZaak(zaak);

      expect(component.zaak.uuid).toBe("1234");
    });

    it("re-renders from a cache write without a route emission", async () => {
      await renderZaak(zaak);

      cacheZaak({ ...zaak, omschrijving: "fakeUpdatedOmschrijving" });

      expect(
        await screen.findByText("fakeUpdatedOmschrijving"),
      ).toBeInTheDocument();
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
      await renderZaak(zaakWithZaakdata(true));

      expect(
        await menu().findByRole("button", { name: "actie.zaakdata.archief" }),
      ).toBeInTheDocument();
      expect(
        menu().queryByRole("button", { name: "actie.zaakdata.bekijken" }),
      ).not.toBeInTheDocument();
    });

    it("labels the zaakdata menu item as bekijken when the zaak reports it not archived", async () => {
      await renderZaak(zaakWithZaakdata(false));

      expect(
        await menu().findByRole("button", { name: "actie.zaakdata.bekijken" }),
      ).toBeInTheDocument();
      expect(
        menu().queryByRole("button", { name: "actie.zaakdata.archief" }),
      ).not.toBeInTheDocument();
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

    it("does not reload BAG objects when only zaak content changes", async () => {
      const { bagObjectenQuery } = await renderZaak(opschortbareZaak);
      await waitFor(() => expect(bagObjectenQuery.queryFn).toHaveBeenCalled());
      bagObjectenQuery.queryFn.mockClear();

      cacheZaak({
        ...opschortbareZaak,
        omschrijving: "fakeUpdatedOmschrijving",
      });

      expect(
        await screen.findByText("fakeUpdatedOmschrijving"),
      ).toBeInTheDocument();
      expect(bagObjectenQuery.queryFn).not.toHaveBeenCalled();
    });

    it("rebuilds the action menu when rechten change", async () => {
      await renderZaak(opschortbareZaak);
      const opschorten = { name: "actie.zaak.opschorten" };
      expect(await menu().findByRole("button", opschorten)).toBeInTheDocument();

      cacheZaak({
        ...opschortbareZaak,
        rechten: { ...opschortbareZaak.rechten, canBehandelen: false },
      });

      await waitFor(() =>
        expect(
          menu().queryByRole("button", opschorten),
        ).not.toBeInTheDocument(),
      );
    });

    const opschortingUrl = (zaakUuid: string) =>
      `/rest/zaken/zaak/${zaakUuid}/opschorting`;

    const findOpschortingRequest = (zaakUuid: string) =>
      waitFor(() =>
        TestBed.inject(HttpTestingController).expectOne(
          opschortingUrl(zaakUuid),
        ),
      );

    const renderWithCachedOpschorting = async () => {
      const opschorting = fromPartial<GeneratedType<"RestZaakOpschorting">>({
        duurDagen: 14,
      });
      await renderZaak(
        { ...opschortbareZaak, isOpgeschort: true },
        (testBed) => {
          const translateService = testBed.inject(TranslateService);
          translateService.setTranslation("nl", {
            "duur-dagen-opschorting": "Opgeschort voor {{duur}} dagen",
          });
          translateService.use("nl");
          testQueryClient.setQueryData(
            testBed
              .inject(ZakenService)
              .readOpschortingZaak(opschortbareZaak.uuid).queryKey,
            opschorting,
          );
        },
      );
      expect(
        await screen.findByText(/Opgeschort voor 14 dagen/),
      ).toBeInTheDocument();
    };

    it("does not read the opschorting of a zaak that is not opgeschort", async () => {
      await renderZaak({ ...opschortbareZaak, isOpgeschort: false });
      expect(
        await menu().findByRole("button", { name: "actie.zaak.opschorten" }),
      ).toBeInTheDocument();
      await sleep();

      TestBed.inject(HttpTestingController).expectNone(
        opschortingUrl(opschortbareZaak.uuid),
      );
    });

    it("does not reload the opschorting when only zaak content changes", async () => {
      await renderZaak({ ...opschortbareZaak, isOpgeschort: true });
      const request = await findOpschortingRequest(opschortbareZaak.uuid);
      request.flush(fromPartial<GeneratedType<"RestZaakOpschorting">>({}));

      cacheZaak({
        ...opschortbareZaak,
        isOpgeschort: true,
        omschrijving: "fakeUpdatedOmschrijving",
      });

      expect(
        await screen.findByText("fakeUpdatedOmschrijving"),
      ).toBeInTheDocument();
      await sleep();
      TestBed.inject(HttpTestingController).expectNone(
        opschortingUrl(opschortbareZaak.uuid),
      );
    });

    it("reloads the opschorting when navigating from one opgeschorte zaak to another", async () => {
      const { routeData } = await renderZaak({
        ...opschortbareZaak,
        isOpgeschort: true,
      });
      const request = await findOpschortingRequest(opschortbareZaak.uuid);
      request.flush(fromPartial<GeneratedType<"RestZaakOpschorting">>({}));

      routeData.next({
        zaak: {
          ...opschortbareZaak,
          uuid: "fakeOtherZaakUuid",
          isOpgeschort: true,
        },
      });

      const otherRequest = await findOpschortingRequest("fakeOtherZaakUuid");
      expect(otherRequest.request.method).toBe("GET");
    });

    it("shows the opschorting from the cache when the zaak is opened again", async () => {
      await renderWithCachedOpschorting();

      TestBed.inject(HttpTestingController).expectNone(
        opschortingUrl(opschortbareZaak.uuid),
      );
      expect(screen.getByText(/Opgeschort voor 14 dagen/)).toBeInTheDocument();
    });

    it("stops showing the opschorting once the zaak is no longer opgeschort, so the details card drops the expected duration", async () => {
      await renderWithCachedOpschorting();

      cacheZaak({ ...opschortbareZaak, isOpgeschort: false });

      await waitFor(() =>
        expect(
          screen.queryByText(/Opgeschort voor 14 dagen/),
        ).not.toBeInTheDocument(),
      );
    });
  });

  describe("a change of the zaak by another user", () => {
    const httpTestingController = () => TestBed.inject(HttpTestingController);

    // the documents of the zaak are read again too, as they include those of the zaken linked to it
    const flushDocumenten = () =>
      httpTestingController()
        .match((request) =>
          request.url.endsWith(
            "/rest/informatieobjecten/informatieobjectenList",
          ),
        )
        .forEach((request) => request.flush([]));

    const flushRefetch = async (body: GeneratedType<"RestZaak">) => {
      await new Promise(requestAnimationFrame);
      httpTestingController()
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
      httpTestingController()
        .expectOne((request) => request.url.endsWith("/rest/zaken/zaak/1234"))
        .flush("fakeClientError", {
          status: 400,
          statusText: "Bad Request",
        });
      flushDocumenten();
      await new Promise(requestAnimationFrame);
    };

    const openZaak = async () => {
      const { bagObjectenQuery } = await renderZaak(zaak);
      const openSnackbar = jest.spyOn(
        TestBed.inject(UtilService),
        "openSnackbar",
      );
      // Mounting the component fires several unrelated queries (identity,
      // policy, betrokkenen, ...). Drain them so the check after each test
      // only has to account for the zaak refetch the test triggers itself.
      await sleep();
      flushDocumenten();
      httpTestingController().match(() => true);
      await sleep();
      bagObjectenQuery.queryFn.mockClear();
      return { bagObjectenQuery, openSnackbar };
    };

    it("stays quiet when the refetch returns identical data", async () => {
      const { openSnackbar } = await openZaak();

      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetch({ ...zaak });
      await pending;

      expect(openSnackbar).not.toHaveBeenCalled();
    });

    it("notifies when the refetch returns different data", async () => {
      const { openSnackbar } = await openZaak();

      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetch({ ...zaak, omschrijving: "changedByOtherUser" });
      await pending;

      expect(openSnackbar).toHaveBeenCalled();
    });

    it("renders the changed zaak in the details card", async () => {
      await openZaak();

      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetch({
        ...zaak,
        status: fromPartial<GeneratedType<"RestZaakStatus">>({
          naam: "fakeChangedStatusNaam",
        }),
      });
      await pending;

      expect(
        await screen.findByText("fakeChangedStatusNaam"),
      ).toBeInTheDocument();
    });

    it("reloads the bag objecten, which are fetched separately from the zaak", async () => {
      const { bagObjectenQuery } = await openZaak();

      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetch({ ...zaak, omschrijving: "changedByOtherUser" });
      await pending;

      expect(TestBed.inject(BAGService).list).toHaveBeenCalledWith(zaak.uuid);
      expect(bagObjectenQuery.queryFn).toHaveBeenCalled();
    });

    it("reloads the bag objecten of an unchanged zaak, since they are not part of it", async () => {
      const { bagObjectenQuery } = await openZaak();

      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetch({ ...zaak });
      await pending;

      expect(TestBed.inject(BAGService).list).toHaveBeenCalledWith(zaak.uuid);
      expect(bagObjectenQuery.queryFn).toHaveBeenCalled();
    });

    it("notifies when the refetch fails, rather than silently treating it as an echo", async () => {
      const { openSnackbar } = await openZaak();

      const pending = receiveScreenEvent("ZAAK", zaak.uuid);
      await flushRefetchError();
      await pending;

      expect(openSnackbar).toHaveBeenCalled();
    });
  });
});
