/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, input, LOCALE_ID, output } from "@angular/core";
import { DeferBlockBehavior, TestBed } from "@angular/core/testing";
import { MatDialog } from "@angular/material/dialog";
import { MatDrawer } from "@angular/material/sidenav";
import { ActivatedRoute } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { queryOptions } from "@tanstack/angular-query-experimental";
import { render, screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { UtilService } from "src/app/core/service/util.service";
import { createQueryOptions, fromPartial } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { BAGService } from "../../bag/bag.service";
import { ConfiguratieService } from "../../configuratie/configuratie.service";
import { InformatieObjectCreateAttendedComponent } from "../../informatie-objecten/informatie-object-create-attended/informatie-object-create-attended.component";
import { InformatieObjectenService } from "../../informatie-objecten/informatie-objecten.service";
import { KlantenService } from "../../klanten/klanten.service";
import { MailtemplateService } from "../../mailtemplate/mailtemplate.service";
import { PlanItemsService } from "../../plan-items/plan-items.service";
import { VertrouwelijkaanduidingToTranslationKeyPipe } from "../../shared/pipes/vertrouwelijkaanduiding-to-translation-key.pipe";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakBrondatumZettenDialogComponent } from "../zaak-brondatum-zetten-dialog/zaak-brondatum-zetten-dialog.component";
import { CaseLocationEditComponent } from "../zaak-locatie-wijzigen/zaak-locatie-wijzigen.component";
import { ZakenService } from "../zaken.service";
import { ZaakSideActionService } from "./services/zaak-side-action.service";
import { ZaakViewComponent } from "./zaak-view.component";

const planItemsQuery = (planItems: GeneratedType<"RestPlanItem">[]) =>
  queryOptions({
    queryKey: ["fakePlanItems", planItems],
    queryFn: () => planItems,
    initialData: planItems,
  }) as ReturnType<PlanItemsService["listHumanTaskPlanItemsQuery"]>;

@Component({
  selector: "zac-informatie-object-create-attended",
  standalone: true,
  template: "<h3>actie.document.maken</h3>",
})
class InformatieObjectCreateAttendedStubComponent {
  readonly sideNav = input<MatDrawer>();
  readonly zaak = input<GeneratedType<"RestZaak">>();
  readonly document = output();
}

// OpenLayers builds a real map on construction, which jsdom has no ResizeObserver for
@Component({
  selector: "zac-case-location-edit",
  standalone: true,
  template: "<h3>actie.zaak.locatie.koppelen</h3>",
})
class CaseLocationEditStubComponent {
  readonly sideNav = input<MatDrawer>();
  readonly zaak = input<GeneratedType<"RestZaak">>();
  readonly locatie = output();
}

describe(ZaakViewComponent.name, () => {
  const user = userEvent.setup();

  const menu = () => within(screen.getByRole("navigation"));

  const panelHeading = async (title: string) => {
    const [heading] = await screen.findAllByRole("heading", {
      name: new RegExp(title),
    });
    return heading;
  };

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

  const intakeAfronden = fromPartial<GeneratedType<"RestPlanItem">>({
    userEventListenerActie: "INTAKE_AFRONDEN",
  });

  async function renderZaak(
    zaakToShow: GeneratedType<"RestZaak">,
    {
      dialogResult,
      userEventListenerPlanItems = [intakeAfronden],
      humanTaskPlanItems = [],
      configureTestBed,
    }: {
      dialogResult?: string;
      userEventListenerPlanItems?: GeneratedType<"RestPlanItem">[];
      humanTaskPlanItems?: GeneratedType<"RestPlanItem">[];
      configureTestBed?: (testBed: TestBed) => void;
    } = {},
  ) {
    const dialog = fromPartial<MatDialog>({
      open: jest.fn().mockReturnValue({ afterClosed: () => of(dialogResult) }),
    });

    const { fixture } = await render(ZaakViewComponent, {
      deferBlockBehavior: DeferBlockBehavior.Playthrough,
      importOverrides: [
        {
          replace: InformatieObjectCreateAttendedComponent,
          with: InformatieObjectCreateAttendedStubComponent,
        },
        {
          replace: CaseLocationEditComponent,
          with: CaseLocationEditStubComponent,
        },
      ],
      providers: [
        provideTranslateService(),
        {
          provide: ActivatedRoute,
          useValue: { data: of({ zaak: zaakToShow }) },
        },
        { provide: MatDialog, useValue: dialog },
        VertrouwelijkaanduidingToTranslationKeyPipe,
        // matches the locale the app provides, so dates format as they do in production
        { provide: LOCALE_ID, useValue: "nl-NL" },
      ],
      configureTestBed: (testBed) => {
        const zakenService = testBed.inject(ZakenService);
        // Invalidating the zaak query refetches it; serve the refetch from the
        // cache so that no request goes out.
        const readZaakQuery = zakenService.readZaakQuery.bind(zakenService);
        jest
          .spyOn(zakenService, "readZaakQuery")
          .mockImplementation((uuid: string) => ({
            ...readZaakQuery(uuid),
            queryFn: () =>
              Promise.resolve(
                testQueryClient.getQueryData(
                  readZaakQuery(uuid).queryKey,
                ) as GeneratedType<"RestZaak">,
              ),
          }));
        jest.spyOn(testBed.inject(BAGService), "list").mockReturnValue({
          ...createQueryOptions([]),
          queryKey: ["fakeBagObjectenQueryKey"],
        } as never);

        const planItemsService = testBed.inject(PlanItemsService);
        jest
          .spyOn(planItemsService, "listUserEventListenerPlanItemsQuery")
          .mockReturnValue(planItemsQuery(userEventListenerPlanItems));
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

        configureTestBed?.(testBed);
      },
    });

    return {
      dialog,
      actionsSidenav: fixture.componentInstance.actionsSidenav(),
      sideActions: fixture.debugElement.injector.get(ZaakSideActionService),
    };
  }

  describe("actie.zaak.opschorten", () => {
    const opschortenZaak = {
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

    it("should show the button", async () => {
      await renderZaak(opschortenZaak);

      expect(
        menu().getByRole("button", { name: "actie.zaak.opschorten" }),
      ).toBeInTheDocument();
    });

    describe("eerdereOpschorting", () => {
      it("should not show the button", async () => {
        await renderZaak({
          ...opschortenZaak,
          hasEerdereOpschorting: true,
        });

        expect(
          menu().queryByRole("button", { name: "actie.zaak.opschorten" }),
        ).not.toBeInTheDocument();
      });
    });
  });

  describe("actie.zaak.hervatten", () => {
    const hervattenZaak = {
      ...zaak,
      isOpgeschort: true,
      rechten: {
        ...zaak.rechten,
        canBehandelen: true,
      },
      isProcesGestuurd: false,
    } satisfies GeneratedType<"RestZaak">;

    it("should show the button", async () => {
      await renderZaak(hervattenZaak);

      expect(
        menu().getByRole("button", { name: "actie.zaak.hervatten" }),
      ).toBeInTheDocument();
    });

    describe("when behandelen right is false", () => {
      it("should not show the button", async () => {
        await renderZaak({
          ...hervattenZaak,
          rechten: {
            ...hervattenZaak.rechten,
            canBehandelen: false,
          },
        });

        expect(
          menu().queryByRole("button", { name: "actie.zaak.hervatten" }),
        ).not.toBeInTheDocument();
      });
    });

    describe("when isOpgeschort is false", () => {
      it("should not show the button", async () => {
        await renderZaak({
          ...hervattenZaak,
          isOpgeschort: false,
        });

        expect(
          menu().queryByRole("button", { name: "actie.zaak.hervatten" }),
        ).not.toBeInTheDocument();
      });
    });

    describe("when isProcesGestuurd is true", () => {
      it("should not show the button", async () => {
        await renderZaak({
          ...hervattenZaak,
          isProcesGestuurd: true,
        });

        expect(
          menu().queryByRole("button", { name: "actie.zaak.hervatten" }),
        ).not.toBeInTheDocument();
      });
    });
  });

  describe("actie.ontvangstbevestiging.versturen", () => {
    const baseZaak = {
      ...zaak,
      isOntvangstbevestigingVerstuurd: false,
      rechten: {
        ...zaak.rechten,
        canBehandelen: true,
        canVersturenOntvangstbevestiging: true,
      },
      isProcesGestuurd: false,
      indicaties: ["ONTVANGSTBEVESTIGING_NIET_VERSTUURD"],
    } satisfies GeneratedType<"RestZaak">;

    it("should show the button when all conditions are met", async () => {
      await renderZaak(baseZaak);

      expect(
        menu().getByRole("button", {
          name: "actie.ontvangstbevestiging.versturen",
        }),
      ).toBeInTheDocument();
    });

    describe("when behandelen right is false", () => {
      it("should not show the button", async () => {
        await renderZaak({
          ...baseZaak,
          isOntvangstbevestigingVerstuurd: false,
          rechten: {
            ...baseZaak.rechten,
            canBehandelen: false,
          },
        });

        expect(
          menu().queryByRole("button", {
            name: "actie.ontvangstbevestiging.versturen",
          }),
        ).not.toBeInTheDocument();
      });
    });

    describe("when isProcesGestuurd is true", () => {
      it("should show the button, as for a zaak with a CMMN case", async () => {
        await renderZaak({
          ...baseZaak,
          isProcesGestuurd: true,
        });

        expect(
          menu().getByRole("button", {
            name: "actie.ontvangstbevestiging.versturen",
          }),
        ).toBeInTheDocument();
      });
    });

    describe("when versturenOntvangstbevestiging right is false", () => {
      it("should not show the button", async () => {
        await renderZaak({
          ...baseZaak,
          rechten: {
            ...baseZaak.rechten,
            canVersturenOntvangstbevestiging: false,
          },
        });

        expect(
          menu().queryByRole("button", {
            name: "actie.ontvangstbevestiging.versturen",
          }),
        ).not.toBeInTheDocument();
      });
    });

    describe("when heeftOntvangstbevestigingVerstuurd is set", () => {
      it("should not show the button", async () => {
        await renderZaak({
          ...baseZaak,
          isOntvangstbevestigingVerstuurd: true,
        });

        expect(
          menu().queryByRole("button", {
            name: "actie.ontvangstbevestiging.versturen",
          }),
        ).not.toBeInTheDocument();
      });
    });
  });

  describe("planitem.intake-afronden menu item", () => {
    it("should open side menu and set action when dialog returns 'openBesluitVastleggen'", async () => {
      const { actionsSidenav, sideActions } = await renderZaak(zaak, {
        dialogResult: "openBesluitVastleggen",
      });
      const openSpy = jest.spyOn(actionsSidenav, "open");

      await user.click(
        menu().getByRole("button", { name: /planitem.intake-afronden/ }),
      );

      expect(openSpy).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe("actie.besluit.vastleggen");
    });

    it("forgets the active panel when the dialog returns another value", async () => {
      const { dialog, sideActions } = await renderZaak(zaak, {
        dialogResult: "otherValue",
      });

      await user.click(
        menu().getByRole("button", { name: /planitem.intake-afronden/ }),
      );

      expect(dialog.open).toHaveBeenCalled();
      expect(sideActions.activeAction()).toBe(null);
    });
  });

  describe("actie.zaak.brondatum-zetten", () => {
    const brondatumZettenZaak = {
      ...zaak,
      rechten: {
        ...zaak.rechten,
        canBrondatumZetten: true,
      },
      resultaat: fromPartial<GeneratedType<"RestZaakResultaat">>({
        resultaattype: fromPartial<GeneratedType<"RestResultaattype">>({
          bronArchiefprocedure: fromPartial<
            GeneratedType<"BrondatumArchiefprocedure">
          >({
            // the backend returns this value in lowercase, unlike the
            // uppercase generated typescript enum type
            afleidingswijze:
              "eigenschap",
          }),
        }),
      }),
    } satisfies GeneratedType<"RestZaak">;

    it("should show the button when the brondatumZetten right is true and the afleidingswijze is EIGENSCHAP", async () => {
      await renderZaak(brondatumZettenZaak);

      expect(
        menu().getByRole("button", { name: "actie.zaak.brondatum-zetten" }),
      ).toBeInTheDocument();
    });

    it("should not show the button when the brondatumZetten right is false", async () => {
      await renderZaak({
        ...brondatumZettenZaak,
        rechten: {
          ...brondatumZettenZaak.rechten,
          canBrondatumZetten: false,
        },
      });

      expect(
        menu().queryByRole("button", { name: "actie.zaak.brondatum-zetten" }),
      ).not.toBeInTheDocument();
    });

    it("should not show the button when the afleidingswijze is not EIGENSCHAP", async () => {
      mockActivatedRoute.data.next({
        zaak: {
          ...brondatumZettenZaak,
          resultaat: fromPartial<GeneratedType<"RestZaakResultaat">>({
            resultaattype: fromPartial<GeneratedType<"RestResultaattype">>({
              bronArchiefprocedure: fromPartial<
                GeneratedType<"BrondatumArchiefprocedure">
              >({
                afleidingswijze: "termijn",
              }),
            }),
          }),
        }),
      });

      expect(
        menu().queryByRole("button", { name: "actie.zaak.brondatum-zetten" }),
      ).not.toBeInTheDocument();
    });

    it("should not show the button when the resultaat is absent", async () => {
      await renderZaak({ ...brondatumZettenZaak, resultaat: null });

      expect(
        menu().queryByRole("button", { name: "actie.zaak.brondatum-zetten" }),
      ).not.toBeInTheDocument();
    });

    it("should open the dialog with the zaak data when clicked", async () => {
      const { dialog } = await renderZaak(brondatumZettenZaak);

      await user.click(
        menu().getByRole("button", { name: "actie.zaak.brondatum-zetten" }),
      );

      expect(dialog.open).toHaveBeenCalledWith(
        ZaakBrondatumZettenDialogComponent,
        { data: { zaak: brondatumZettenZaak } },
      );
    });

    it("should not show a snackbar when the dialog closes without a result", async () => {
      const { dialog } = await renderZaak(brondatumZettenZaak);
      const snackbarSpy = jest.spyOn(
        TestBed.inject(UtilService),
        "openSnackbar",
      );

      await user.click(
        menu().getByRole("button", { name: "actie.zaak.brondatum-zetten" }),
      );

      expect(dialog.open).toHaveBeenCalled();
      expect(snackbarSpy).not.toHaveBeenCalled();
    });
  });

  describe("actie.zaak.acties header", () => {
    const baseZaak = {
      ...zaak,
      isOpen: true,
      rechten: {
        ...zaak.rechten,
        canBehandelen: true,
      },
      isProcesGestuurd: false,
      isHeropend: false,
      isOpgeschort: false,
      hasEerdereOpschorting: false,
      zaaktype: {
        ...zaak.zaaktype,
        isOpschortingMogelijk: false,
        isVerlengingMogelijk: false,
      },
    } satisfies GeneratedType<"RestZaak">;

    it("should add header when userEventListenerPlanItems.length > 0 and actionMenuItems.length === 0", async () => {
      await renderZaak(baseZaak, {
        userEventListenerPlanItems: [intakeAfronden],
      });

      expect(
        menu().getByRole("heading", { name: "actie.zaak.acties" }),
      ).toBeInTheDocument();
    });

    it("should add header when userEventListenerPlanItems.length === 0 and actionMenuItems.length > 0", async () => {
      await renderZaak(
        {
          ...baseZaak,
          isOpen: false,
          rechten: {
            ...baseZaak.rechten,
            canHeropenen: true,
          },
        },
        { userEventListenerPlanItems: [] },
      );

      expect(
        menu().getByRole("heading", { name: "actie.zaak.acties" }),
      ).toBeInTheDocument();
    });

    it("should not add header when both userEventListenerPlanItems.length === 0 and actionMenuItems.length === 0", async () => {
      await renderZaak(baseZaak, { userEventListenerPlanItems: [] });

      expect(
        menu().queryByRole("heading", { name: "actie.zaak.acties" }),
      ).not.toBeInTheDocument();
    });
  });

  describe("Process Definition Flow tests", () => {
    const bpmnProcessDefinition = fromPartial<
      GeneratedType<"RestZaakBpmnProcessDefinition">
    >({
      processDefinitionKey: "test-key",
      processDefinitionName: "Test Process",
      processDefinitionVersion: 3,
    });

    const zaakWithBpmn = {
      ...zaak,
      bpmnProcessDefinition,
    } satisfies GeneratedType<"RestZaak">;

    describe("when bpmnProcessDefinition is set", () => {
      it("should show the button", async () => {
        await renderZaak(zaakWithBpmn);

        expect(
          menu().getByRole("button", { name: "actie.procesverloop.bekijken" }),
        ).toBeInTheDocument();
      });

      it("should open the sidenav and set the active action when clicked", async () => {
        const { actionsSidenav, sideActions } = await renderZaak(zaakWithBpmn);
        const openSpy = jest.spyOn(actionsSidenav, "open");

        await user.click(
          menu().getByRole("button", { name: "actie.procesverloop.bekijken" }),
        );

        expect(openSpy).toHaveBeenCalled();
        expect(sideActions.activeAction()).toBe("actie.procesverloop.bekijken");
      });

      it("should render the process flow sidenav when clicked", async () => {
        await renderZaak(zaakWithBpmn);
        await user.click(
          menu().getByRole("button", { name: "actie.procesverloop.bekijken" }),
        );

        expect(
          await panelHeading("actie.procesverloop.bekijken"),
        ).toBeVisible();
      });
    });

    describe("when bpmnProcessDefinition is not set", () => {
      it("should not show the button", async () => {
        await renderZaak(zaak);

        expect(
          menu().queryByRole("button", {
            name: "actie.procesverloop.bekijken",
          }),
        ).not.toBeInTheDocument();
      });
    });
  });

  describe("Menu item ordering", () => {
    it("should sort human task plan items alphabetically by their name", async () => {
      await renderZaak(zaak, {
        humanTaskPlanItems: [
          "Goedkeuren",
          "Advies extern",
          "Document verzenden",
          "Advies intern",
        ].map((naam) => fromPartial<GeneratedType<"RestPlanItem">>({ naam })),
      });

      const [startHeader, ...humanTasks] = menu().getAllByText(
        /^(actie\.taak\.starten|Goedkeuren|Advies .*|Document verzenden)$/,
      );
      expect(startHeader).toHaveTextContent("actie.taak.starten");
      expect(humanTasks.map(({ textContent }) => textContent.trim())).toEqual([
        "Advies extern",
        "Advies intern",
        "Document verzenden",
        "Goedkeuren",
      ]);
    });
  });

  describe("the panel each menu button opens", () => {
    const zaakWithEveryPanel = fromPartial<GeneratedType<"RestZaak">>({
      ...zaak,
      isOpen: true,
      isInIntakeFase: false,
      isBesluittypeAanwezig: true,
      isOntvangstbevestigingVerstuurd: false,
      zaakdata: { fakeZaakdataKey: "fakeZaakdataValue" },
      zaakgeometrie: undefined,
      bpmnProcessDefinition: fromPartial<
        GeneratedType<"RestZaakBpmnProcessDefinition">
      >({ processDefinitionKey: "fakeProcessDefinitionKey" }),
      rechten: {
        ...zaak.rechten,
        canBehandelen: true,
        canWijzigen: true,
        canWijzigenLocatie: true,
        canCreerenDocument: true,
        canVersturenEmail: true,
        canVersturenOntvangstbevestiging: true,
        canBekijkenZaakdata: true,
        canToevoegenBagObject: true,
        canToevoegenInitiatorBedrijf: true,
      },
      zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
        ...zaak.zaaktype,
        zaakafhandelparameters: fromPartial<
          GeneratedType<"RestZaaktypeConfiguration">
        >({
          processDefinition: fromPartial<
            GeneratedType<"RestProcessDefinition">
          >({
            processEngine: "CMMN",
            key: "fakeCaseDefinitionKey",
          }),
          smartDocuments: {
            isEnabledForZaaktype: true,
            isEnabledGlobally: true,
          },
          betrokkeneKoppelingen: { isKvkKoppelenEnabled: true },
        }),
      }),
    });

    const panelsOpenedFromTheMenu = [
      "actie.ontvangstbevestiging.versturen",
      "actie.mail.versturen",
      "actie.document.maken",
      "actie.document.toevoegen",
      "actie.document.verzenden",
      "actie.besluit.vastleggen",
      "actie.zaakdata.bekijken",
      "actie.procesverloop.bekijken",
      "actie.betrokkene.koppelen",
      "actie.bag-object.koppelen",
      "actie.zaak.koppelen",
      "actie.zaak.locatie.koppelen",
    ];

    const cachePanelData = (testBed: TestBed) => {
      const configuratieService = testBed.inject(ConfiguratieService);
      testQueryClient.setQueryData(
        configuratieService.readAllowedFileTypesQuery().queryKey,
        [],
      );
      testQueryClient.setQueryData(
        configuratieService.listTalen().queryKey,
        [],
      );
      testQueryClient.setQueryData(
        configuratieService.readMaxFileSizeMB().queryKey,
        80,
      );
      const mailtemplateService = testBed.inject(MailtemplateService);
      for (const mail of [
        "ZAAK_ALGEMEEN",
        "TAAK_ONTVANGSTBEVESTIGING",
      ] as const) {
        testQueryClient.setQueryData(
          mailtemplateService.findMailtemplate(mail, zaakWithEveryPanel.uuid)
            .queryKey,
          fromPartial<GeneratedType<"RestMailtemplate">>({}),
        );
      }
      const klantenService = testBed.inject(KlantenService);
      testQueryClient.setQueryData(
        klantenService.getPersonenParameters().queryKey,
        [],
      );
      testQueryClient.setQueryData(
        klantenService.listBetrokkeneRoltypen(zaakWithEveryPanel.zaaktype.uuid)
          .queryKey,
        [],
      );
      jest
        .spyOn(
          testBed.inject(InformatieObjectenService),
          "listEnkelvoudigInformatieobjecten",
        )
        .mockReturnValue(createQueryOptions([]) as never);
    };

    it.each(panelsOpenedFromTheMenu)(
      "shows %s in the sidenav",
      async (title) => {
        await renderZaak(zaakWithEveryPanel, {
          configureTestBed: cachePanelData,
        });

        await user.click(menu().getByRole("button", { name: title }));

        expect(await panelHeading(title)).toBeVisible();
      },
    );
  });
});
