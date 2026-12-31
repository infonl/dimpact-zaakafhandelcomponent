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
  const user = userEvent.setup();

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

  const zaakWithKoppelRechten = {
    ...zaak,
    rechten: {
      ...zaak.rechten,
      canToevoegenInitiatorPersoon: true,
      canVerwijderenInitiator: true,
      canToevoegenBagObject: true,
    },
    zaaktype: {
      ...zaak.zaaktype,
      uuid: "fakeZaaktypeUuid",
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

  const renderZaak = async (
    zaakToShow: GeneratedType<"RestZaak">,
    gekoppeldeBagObjecten: GeneratedType<"RestBagObjectGegevens">[] = [],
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

        setBrpZoeken(true);
        testQueryClient.setQueryData(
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
      },
    });

    return {
      fixture,
      component: fixture.componentInstance,
      sideActions: fixture.debugElement.injector.get(ZaakSideActionService),
      openDialog,
      routeData,
    };
  };

  // Opening the zaak starts several unrelated requests; answering none of them
  // leaves only the request of the action under test.
  const renderSettledZaak = async (
    ...parameters: Parameters<typeof renderZaak>
  ) => {
    const view = await renderZaak(...parameters);
    await sleep();
    TestBed.inject(HttpTestingController).match(() => true);
    return view;
  };

  const requestTo = (url: string) =>
    waitFor(() =>
      TestBed.inject(HttpTestingController).expectOne((request) =>
        request.url.endsWith(url),
      ),
    );

  const clickButton = async (name: string) =>
    user.click(await screen.findByRole("button", { name }));

  const searchAndSelectPersoon = async (
    persoon: GeneratedType<"RestPersoon">,
  ) => {
    await user.click(await screen.findByLabelText("Bsn"));
    await user.paste("999990408");
    await user.keyboard("{Enter}");
    (await requestTo("/rest/klanten/personen")).flush({
      resultaten: [persoon],
      totaal: 1,
    });
    expect(
      await screen.findByText(required(persoon.bsn, "bsn")),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "actie.selecteren" }));
  };

  describe("searching for a persoon in the initiator panel", () => {
    const persoonTab = { name: "betrokkene.persoon" };

    const openInitiatorPanel = async () => {
      const { routeData } = await renderZaak(zaakWithKoppelRechten);
      await clickButton("actie.initiator.wijzigen");
      expect(await screen.findByRole("tab", persoonTab)).toBeInTheDocument();
      return { routeData };
    };

    const expectNoPersoonTab = async () => {
      await waitFor(() =>
        expect(screen.queryByRole("tab", persoonTab)).not.toBeInTheDocument(),
      );
      expect(
        screen.getByRole("heading", { name: "actie.initiator.koppelen" }),
      ).toBeInTheDocument();
    };

    it("is offered when toevoegenInitiatorPersoon, brpKoppelen and brpZoeken are all true", async () => {
      await openInitiatorPanel();

      expect(screen.getByRole("tab", persoonTab)).toBeInTheDocument();
    });

    it("is not offered when toevoegenInitiatorPersoon is false", async () => {
      const { routeData } = await openInitiatorPanel();

      routeData.next({
        zaak: {
          ...zaakWithKoppelRechten,
          rechten: {
            ...zaakWithKoppelRechten.rechten,
            canToevoegenInitiatorPersoon: false,
          },
        },
      });

      await expectNoPersoonTab();
    });

    it("is not offered when brpKoppelen is false", async () => {
      const { routeData } = await openInitiatorPanel();

      routeData.next({
        zaak: {
          ...zaakWithKoppelRechten,
          zaaktype: {
            ...zaakWithKoppelRechten.zaaktype,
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

      await expectNoPersoonTab();
    });

    it("is not offered when brpZoeken is false", async () => {
      await openInitiatorPanel();

      setBrpZoeken(false);

      await expectNoPersoonTab();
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
      await clickButton(name);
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
      const request = await requestTo(url);
      request.flush(null, { status: 500, statusText: "Server Error" });
    };

    const renderWithErrorHandler = async () => {
      const { openDialog } = await renderSettledZaak(zaakWithKoppelRechten, [
        fromPartial<GeneratedType<"RestBagObjectGegevens">>({
          uuid: "fake-bag-object-uuid",
          zaakobject: { omschrijving: "fake bag object" },
        }),
      ]);
      const foutAfhandelen = jest
        .spyOn(TestBed.inject(FoutAfhandelingService), "foutAfhandelen")
        .mockReturnValue(of());
      return { openDialog, foutAfhandelen };
    };

    it("reports a failing initiator ontkoppelen through the error handler", async () => {
      const { openDialog, foutAfhandelen } = await renderWithErrorHandler();

      await clickButton("actie.ontkoppelen");
      confirmWithReden(openDialog);

      await flushServerError(`/rest/zaken/${zaak.uuid}/initiator`);

      await waitFor(() => expect(foutAfhandelen).toHaveBeenCalled());
    });

    it("reports a failing BAG-object ontkoppelen through the error handler", async () => {
      const { openDialog, foutAfhandelen } = await renderWithErrorHandler();

      await user.click(
        await screen.findByRole("tab", { name: /bag-objecten/ }),
      );
      await clickButton("actie.bag-object.ontkoppelen");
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
      ...zaakWithKoppelRechten,
      initiatorIdentificatie: undefined,
    });

    it("asks for a reason before replacing an initiator the zaak already has", async () => {
      await renderZaak(zaakWithKoppelRechten);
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

      await clickButton("actie.initiator.wijzigen");
      await searchAndSelectPersoon(initiator);

      expect(openWijzigInitiator).toHaveBeenCalledWith(
        "fakeInitiatorNaam",
        expect.objectContaining({ mutateAsync: expect.any(Function) }),
      );
      expect(updateInitiator).not.toHaveBeenCalled();
    });

    it("couples the initiator straight away when the zaak has none yet", async () => {
      await renderSettledZaak(zaakZonderInitiator);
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

      await clickButton("actie.initiator.koppelen");
      await searchAndSelectPersoon(initiator);
      const request = await requestTo("/rest/zaken/initiator");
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
      const { sideActions } = await renderZaak(zaakWithKoppelRechten);
      const zaakDialogService = TestBed.inject(ZaakDialogService);
      jest.spyOn(zaakDialogService, "openOntkoppelInitiator").mockReturnValue(
        fromPartial<MatDialogRef<RedenDialogFormComponent>>({
          afterClosed: () => of(zaakZonderInitiator),
        }),
      );
      const readZaak = jest.spyOn(TestBed.inject(ZakenService), "readZaak");

      await clickButton("actie.initiator.wijzigen");
      expect(sideActions.activeAction()).toBe("actie.initiator.koppelen");
      await clickButton("actie.ontkoppelen");

      expect(readZaak).not.toHaveBeenCalled();
      expect(sideActions.activeAction()).toBeNull();
    });
  });

  describe("koppelen van een betrokkene en een BAG-object", () => {
    it("closes the sidenav and reports the roltype when a betrokkene is coupled", async () => {
      const { component } = await renderSettledZaak(zaakWithKoppelRechten);
      const openSnackbar = jest.spyOn(
        TestBed.inject(UtilService),
        "openSnackbar",
      );
      const closeSideNav = jest
        .spyOn(component.actionsSidenav(), "close")
        .mockResolvedValue("close");

      await clickButton("actie.betrokkene.koppelen");
      (
        await requestTo("/rest/klanten/roltype/fakeZaaktypeUuid/betrokkene")
      ).flush([
        fromPartial<GeneratedType<"RestRoltype">>({
          uuid: "fakeRoltypeUuid",
          naam: "fakeRoltypeNaam",
        }),
      ]);
      await user.click(await screen.findByLabelText("Betrokkene-roltype"));
      await user.click(
        await screen.findByRole("option", { name: "fakeRoltypeNaam" }),
      );
      await user.click(screen.getByLabelText("Toelichting"));
      await user.paste("fakeToelichting");
      await searchAndSelectPersoon(
        fromPartial<GeneratedType<"RestPersoon">>({
          naam: "fakeKlantNaam",
          identificatieType: "BSN",
          bsn: "fakeKlantBsn",
          temporaryPersonId: "fakeKlantTemporaryPersonId",
        }),
      );
      const request = await requestTo("/rest/zaken/betrokkene");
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
      await renderSettledZaak(zaakWithKoppelRechten);
      const bagObject = fromPartial<GeneratedType<"RestBagObject">>({
        identificatie: "fakeBagObjectIdentificatie",
        bagObjectType: "WOONPLAATS",
        omschrijving: "fakeBagObjectOmschrijving",
      });
      const openSnackbar = jest.spyOn(
        TestBed.inject(UtilService),
        "openSnackbar",
      );

      await clickButton("actie.bag-object.koppelen");
      await user.click(await screen.findByLabelText("bag-objecten"));
      await user.paste("fakeTrefwoord");
      await user.keyboard("{Enter}");
      (await requestTo("/rest/bag/adres")).flush({
        resultaten: [bagObject],
        totaal: 1,
      });
      expect(
        await screen.findByText("fakeBagObjectIdentificatie"),
      ).toBeInTheDocument();
      await user.click(screen.getByRole("button", { name: "actie.koppelen" }));
      const request = await requestTo("/rest/bag");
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
