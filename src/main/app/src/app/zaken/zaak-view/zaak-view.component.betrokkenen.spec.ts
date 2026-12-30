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
import { BehaviorSubject, of } from "rxjs";
import { UtilService } from "src/app/core/service/util.service";
import { createQueryOptions, fromPartial, required } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { BAGService } from "../../bag/bag.service";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { KlantenService } from "../../klanten/klanten.service";
import { KlantGegevens } from "../../klanten/model/klanten/klant-gegevens";
import { PlanItemsService } from "../../plan-items/plan-items.service";
import { PolicyService } from "../../policy/policy.service";
import { DialogWrite } from "../../shared/dialog/dialog-write";
import { RedenDialogFormComponent } from "../../shared/dialog/reden-dialog-form/reden-dialog-form.component";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "../../shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakDialogService } from "../zaak-dialog.service";
import { ZakenService } from "../zaken.service";
import { ZaakSideActionService } from "./services/zaak-side-action.service";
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
    const openDialog = jest
      .fn()
      .mockReturnValue({ afterClosed: () => of(undefined) });
    const bagObjectenQuery = {
      ...createQueryOptions([]),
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

  // Opening the zaak starts several unrelated requests; answering none of them
  // leaves only the request of the action under test.
  const renderSettledZaak = async (zaakToShow: GeneratedType<"RestZaak">) => {
    const view = await renderZaak(zaakToShow);
    await sleep();
    TestBed.inject(HttpTestingController).match(() => true);
    return view;
  };

  describe("allowPersoon", () => {
    const zaakWithPersoonRechten = {
      ...zaak,
      rechten: {
        ...zaak.rechten,
        canToevoegenInitiatorPersoon: true,
      },
      zaaktype: {
        ...zaak.zaaktype,
        zaakafhandelparameters: fromPartial<
          GeneratedType<"RestZaaktypeConfiguration">
        >({
          betrokkeneKoppelingen: fromPartial<
            GeneratedType<"RestBetrokkeneKoppelingen">
          >({ isBrpKoppelenEnabled: true }),
        }),
      },
    } satisfies GeneratedType<"RestZaak">;

    const setBrpZoeken = (canZoeken: boolean) =>
      testQueryClient.setQueryData(
        TestBed.inject(PolicyService).readBrpRechten().queryKey,
        fromPartial<GeneratedType<"RestBrpRechten">>({ canZoeken }),
      );

    const renderAllowedZaak = async () => {
      const { component, routeData } = await renderZaak(
        zaakWithPersoonRechten,
        () => setBrpZoeken(true),
      );
      await waitFor(() => expect(component["allowPersoon"]()).toBe(true));
      return { component, routeData };
    };

    it("should return true when toevoegenInitiatorPersoon, brpKoppelen and brpZoeken are all true", async () => {
      const { component } = await renderAllowedZaak();

      expect(component["allowPersoon"]()).toBe(true);
    });

    it("should return false when toevoegenInitiatorPersoon is false", async () => {
      const { component, routeData } = await renderAllowedZaak();

      routeData.next({
        zaak: {
          ...zaakWithPersoonRechten,
          rechten: {
            ...zaakWithPersoonRechten.rechten,
            canToevoegenInitiatorPersoon: false,
          },
        },
      });

      await waitFor(() => expect(component["allowPersoon"]()).toBe(false));
    });

    it("should return false when brpKoppelen is false", async () => {
      const { component, routeData } = await renderAllowedZaak();

      routeData.next({
        zaak: {
          ...zaakWithPersoonRechten,
          zaaktype: {
            ...zaakWithPersoonRechten.zaaktype,
            zaakafhandelparameters: fromPartial<
              GeneratedType<"RestZaaktypeConfiguration">
            >({
              betrokkeneKoppelingen: fromPartial<
                GeneratedType<"RestBetrokkeneKoppelingen">
              >({ isBrpKoppelenEnabled: false }),
            }),
          },
        },
      });

      await waitFor(() => expect(component["allowPersoon"]()).toBe(false));
    });

    it("should return false when brpZoeken is false", async () => {
      const { component } = await renderAllowedZaak();

      setBrpZoeken(false);

      await waitFor(() => expect(component["allowPersoon"]()).toBe(false));
    });
  });

  describe("what the initiator panel is wired to", () => {
    const clickInitiatorButton = async (name: string) => {
      const view = await renderZaak({
        ...zaak,
        zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
          ...zaak.zaaktype,
          zaakafhandelparameters: {
            betrokkeneKoppelingen: {
              isBrpKoppelenEnabled: true,
              isKvkKoppelenEnabled: true,
            },
          },
        }),
        rechten: {
          ...zaak.rechten,
          canToevoegenInitiatorBedrijf: true,
          canVerwijderenInitiator: true,
        },
      });
      await userEvent
        .setup()
        .click(await screen.findByRole("button", { name }));
      return view;
    };

    it("opens the koppel side-action when the panel asks to add or edit", async () => {
      const { sideActions } = await clickInitiatorButton(
        "actie.initiator.wijzigen",
      );

      expect(sideActions.activeAction()).toBe("actie.initiator.koppelen");
    });

    it("asks for a reason when the panel asks to ontkoppel the initiator", async () => {
      const { openDialog } = await clickInitiatorButton("actie.ontkoppelen");

      expect(openDialog).toHaveBeenCalled();
    });
  });

  describe("ontkoppelen met een reden", () => {
    const confirmWithReden = (openDialog: jest.Mock) => {
      const { data } = required(
        openDialog.mock.calls.at(-1)?.[1],
        "dialog call",
      );
      (data as { write: DialogWrite<string> }).write
        .mutateAsync("fakeReden")
        .catch(() => undefined);
    };

    const flushServerError = async (url: string) => {
      const request = await waitFor(() =>
        TestBed.inject(HttpTestingController).expectOne(({ url: requestUrl }) =>
          requestUrl.endsWith(url),
        ),
      );
      request.flush(null, { status: 500, statusText: "Server Error" });
    };

    const renderWithErrorHandler = async () => {
      const { component, openDialog } = await renderSettledZaak(zaak);
      const foutAfhandelen = jest
        .spyOn(TestBed.inject(FoutAfhandelingService), "foutAfhandelen")
        .mockReturnValue(of());
      return { component, openDialog, foutAfhandelen };
    };

    it("reports a failing initiator ontkoppelen through the error handler", async () => {
      const { component, openDialog, foutAfhandelen } =
        await renderWithErrorHandler();

      component["deleteInitiator"]();
      confirmWithReden(openDialog);

      await flushServerError(`/rest/zaken/${zaak.uuid}/initiator`);

      await waitFor(() => expect(foutAfhandelen).toHaveBeenCalled());
    });

    it("reports a failing BAG-object ontkoppelen through the error handler", async () => {
      const { component, openDialog, foutAfhandelen } =
        await renderWithErrorHandler();

      component["bagObjectVerwijderen"](
        fromPartial<GeneratedType<"RestBagObjectGegevens">>({
          uuid: "fake-bag-object-uuid",
          zaakobject: { omschrijving: "fake bag object" },
        }),
      );
      confirmWithReden(openDialog);

      await flushServerError("/rest/bag");

      await waitFor(() => expect(foutAfhandelen).toHaveBeenCalled());
    });
  });

  describe("koppelen van een initiator", () => {
    const initiator = fromPartial<GeneratedType<"RestPersoon">>({
      naam: "fakeInitiatorNaam",
      identificatieType: "BSN",
      bsn: "fakeBsn",
      temporaryPersonId: "fakeTemporaryPersonId",
    });

    const zaakZonderInitiator = fromPartial<GeneratedType<"RestZaak">>({
      ...zaak,
      initiatorIdentificatie: undefined,
    });

    it("asks for a reason before replacing an initiator the zaak already has", async () => {
      const { component } = await renderZaak(zaak);
      const zaakDialogService = TestBed.inject(ZaakDialogService);
      const openWijzigInitiator = jest
        .spyOn(zaakDialogService, "openWijzigInitiator")
        .mockReturnValue(
          fromPartial<MatDialogRef<RedenDialogFormComponent>>({
            afterClosed: () => of(undefined),
          }),
        );
      const updateInitiator = jest.spyOn(
        TestBed.inject(ZakenService),
        "updateInitiator",
      );

      component["initiatorGeselecteerd"](initiator);

      expect(openWijzigInitiator).toHaveBeenCalledWith(
        "fakeInitiatorNaam",
        expect.objectContaining({ mutateAsync: expect.any(Function) }),
      );
      expect(updateInitiator).not.toHaveBeenCalled();
    });

    it("couples the initiator straight away when the zaak has none yet", async () => {
      const { component } = await renderSettledZaak(zaakZonderInitiator);
      const updatedZaak = fromPartial<GeneratedType<"RestZaak">>({
        ...zaakZonderInitiator,
        initiatorIdentificatie: fromPartial<
          GeneratedType<"BetrokkeneIdentificatie">
        >({ kvkNummer: "fakeKvkNummer" }),
      });
      const openSnackbar = jest.spyOn(
        TestBed.inject(UtilService),
        "openSnackbar",
      );

      component["initiatorGeselecteerd"](initiator);
      const request = await waitFor(() =>
        TestBed.inject(HttpTestingController).expectOne((httpRequest) =>
          httpRequest.url.endsWith("/rest/zaken/initiator"),
        ),
      );
      request.flush(updatedZaak);

      await waitFor(() => expect(openSnackbar).toHaveBeenCalled());
      expect(request.request.body).toEqual(
        expect.objectContaining({ zaakUUID: zaakZonderInitiator.uuid }),
      );
      expect(openSnackbar).toHaveBeenCalledWith("msg.initiator.gekoppeld", {
        naam: "fakeKvkNummer",
      });
    });

    it("forgets the active panel when the ontkoppelen dialog closes, leaving the zaak to the mutation", async () => {
      const { component, sideActions } = await renderZaak(zaak);
      const zaakDialogService = TestBed.inject(ZaakDialogService);
      jest.spyOn(zaakDialogService, "openOntkoppelInitiator").mockReturnValue(
        fromPartial<MatDialogRef<RedenDialogFormComponent>>({
          afterClosed: () => of(zaakZonderInitiator),
        }),
      );
      const readZaak = jest.spyOn(TestBed.inject(ZakenService), "readZaak");

      component["deleteInitiator"]();

      expect(readZaak).not.toHaveBeenCalled();
      expect(sideActions.activeAction()).toBeNull();
    });
  });

  describe("koppelen van een betrokkene en een BAG-object", () => {
    it("closes the sidenav and reports the roltype when a betrokkene is coupled", async () => {
      const { component } = await renderSettledZaak(zaak);
      const openSnackbar = jest.spyOn(
        TestBed.inject(UtilService),
        "openSnackbar",
      );
      const closeSideNav = jest
        .spyOn(component.actionsSidenav(), "close")
        .mockResolvedValue("close");

      const klantGegevens = new KlantGegevens(
        fromPartial<GeneratedType<"RestPersoon">>({
          naam: "fakeKlantNaam",
          identificatieType: "BSN",
          bsn: "fakeKlantBsn",
          temporaryPersonId: "fakeKlantTemporaryPersonId",
        }),
      );
      klantGegevens.betrokkeneRoltype = fromPartial<
        GeneratedType<"RestRoltype">
      >({ uuid: "fakeRoltypeUuid", naam: "fakeRoltypeNaam" });
      klantGegevens.betrokkeneToelichting = "fakeToelichting";

      component["betrokkeneGeselecteerd"](klantGegevens);
      const request = await waitFor(() =>
        TestBed.inject(HttpTestingController).expectOne((httpRequest) =>
          httpRequest.url.endsWith("/rest/zaken/betrokkene"),
        ),
      );
      request.flush(zaak);

      await waitFor(() => expect(openSnackbar).toHaveBeenCalled());
      expect(closeSideNav).toHaveBeenCalled();
      expect(request.request.body).toEqual(
        expect.objectContaining({
          zaakUUID: zaak.uuid,
          roltypeUUID: "fakeRoltypeUuid",
          roltoelichting: "fakeToelichting",
        }),
      );
      expect(openSnackbar).toHaveBeenCalledWith("msg.betrokkene.gekoppeld", {
        roltype: "fakeRoltypeNaam",
      });
    });

    it("couples an adres to the zaak", async () => {
      const { component, bagObjectenQuery } = await renderSettledZaak(zaak);
      const bagObject = fromPartial<GeneratedType<"RestBagObject">>({
        omschrijving: "fakeBagObjectOmschrijving",
      });
      const openSnackbar = jest.spyOn(
        TestBed.inject(UtilService),
        "openSnackbar",
      );
      bagObjectenQuery.queryFn.mockClear();

      component["adresGeselecteerd"](bagObject);
      const request = await waitFor(() =>
        TestBed.inject(HttpTestingController).expectOne((httpRequest) =>
          httpRequest.url.endsWith("/rest/bag"),
        ),
      );
      request.flush(null);

      await waitFor(() => expect(openSnackbar).toHaveBeenCalled());
      expect(request.request.method).toBe("POST");
      expect(request.request.body).toEqual({
        zaakUuid: zaak.uuid,
        zaakobject: bagObject,
      });
      expect(openSnackbar).toHaveBeenCalledWith("msg.bag-object.gekoppeld");
    });
  });
});
