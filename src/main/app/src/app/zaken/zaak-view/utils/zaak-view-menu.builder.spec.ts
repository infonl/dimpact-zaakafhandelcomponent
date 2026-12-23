/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { fromPartial } from "../../../../test-helpers";
import { ButtonMenuItem } from "../../../shared/side-nav/menu-item/button-menu-item";
import { MenuItem } from "../../../shared/side-nav/menu-item/menu-item";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { required } from "../../../shared/utils/required";
import {
  buildZaakMenu,
  userEventListenerIcon,
  ZaakMenuDialogs,
  ZaakMenuHandlers,
  ZaakMenuPlanItems,
} from "./zaak-view-menu.builder";

type Zaaktype = GeneratedType<"RestZaak">["zaaktype"];

function createHandlers(): jest.Mocked<ZaakMenuHandlers> {
  return {
    openSideAction: jest.fn(),
    startHumanTask: jest.fn(),
  };
}

function createDialogs(): jest.Mocked<ZaakMenuDialogs> {
  return {
    openPlanItemStarten: jest.fn(),
    openHeropenen: jest.fn(),
    openOpschorten: jest.fn(),
    openVerlengen: jest.fn(),
    openHervatten: jest.fn(),
    openAfbreken: jest.fn(),
    openAfsluiten: jest.fn(),
    openBrondatumZetten: jest.fn(),
  };
}

function createZaak(
  zaak: Partial<GeneratedType<"RestZaak">> = {},
  rechten: Partial<GeneratedType<"RestZaakRechten">> = {},
) {
  return fromPartial<GeneratedType<"RestZaak">>({
    uuid: "fakeZaakUuid",
    zaaktype: fromPartial({}),
    ...zaak,
    rechten: fromPartial(rechten),
  });
}

const noPlanItems: ZaakMenuPlanItems = { userEventListener: [], humanTask: [] };

function titles(menu: MenuItem[]) {
  return menu.map(({ title }) => title);
}

function buttonNamed(menu: MenuItem[], title: string) {
  const item = menu.find((menuItem) => menuItem.title === title);
  return item as ButtonMenuItem | undefined;
}

describe(buildZaakMenu.name, () => {
  let handlers: jest.Mocked<ZaakMenuHandlers>;
  let dialogs: jest.Mocked<ZaakMenuDialogs>;

  beforeEach(() => {
    handlers = createHandlers();
    dialogs = createDialogs();
  });

  describe("while the plan items are still loading", () => {
    it("renders the zaak section without the acties, taken and koppelingen sections", () => {
      const menu = buildZaakMenu(
        createZaak(
          {},
          { canBehandelen: true, canWijzigen: true, canAfbreken: true },
        ),
        null,
        handlers,
        dialogs,
        true,
        false,
        null,
      );

      expect(titles(menu)).toEqual(["zaak"]);
    });
  });

  describe("the zaak section", () => {
    it("offers the ontvangstbevestiging only when it has not been sent yet", () => {
      const rechten = {
        canBehandelen: true,
        canVersturenOntvangstbevestiging: true,
      };

      expect(
        titles(
          buildZaakMenu(
            createZaak({ isOntvangstbevestigingVerstuurd: false }, rechten),
            noPlanItems,
            handlers,
            dialogs,
            false,
            false,
            null,
          ),
        ),
      ).toContain("actie.ontvangstbevestiging.versturen");

      expect(
        titles(
          buildZaakMenu(
            createZaak({ isOntvangstbevestigingVerstuurd: true }, rechten),
            noPlanItems,
            handlers,
            dialogs,
            false,
            false,
            null,
          ),
        ),
      ).not.toContain("actie.ontvangstbevestiging.versturen");
    });

    describe("on a procesgestuurde zaak, as on a zaak with a CMMN case", () => {
      const buildMenuFor = (
        zaak: Partial<GeneratedType<"RestZaak">>,
        rechten: Partial<GeneratedType<"RestZaakRechten">> = {},
      ) =>
        titles(
          buildZaakMenu(
            createZaak(
              { isOpen: true, isProcesGestuurd: true, ...zaak },
              { canBehandelen: true, ...rechten },
            ),
            noPlanItems,
            handlers,
            dialogs,
            false,
            false,
            null,
          ),
        );

      it("offers e-mail versturen when the user may send email", () => {
        expect(buildMenuFor({}, { canVersturenEmail: true })).toContain(
          "actie.mail.versturen",
        );
      });

      it("does not offer e-mail versturen when the user may not send email", () => {
        expect(buildMenuFor({}, { canVersturenEmail: false })).not.toContain(
          "actie.mail.versturen",
        );
      });

      it("offers the ontvangstbevestiging until it has been sent", () => {
        const rechten = { canVersturenOntvangstbevestiging: true };

        expect(
          buildMenuFor({ isOntvangstbevestigingVerstuurd: false }, rechten),
        ).toContain("actie.ontvangstbevestiging.versturen");
        expect(
          buildMenuFor({ isOntvangstbevestigingVerstuurd: true }, rechten),
        ).not.toContain("actie.ontvangstbevestiging.versturen");
      });

      it("offers besluit vastleggen when the zaaktype has a besluittype and the zaak is past its intake", () => {
        expect(
          buildMenuFor({ isBesluittypeAanwezig: true, isInIntakeFase: false }),
        ).toContain("actie.besluit.vastleggen");
      });

      it("does not offer besluit vastleggen when the zaaktype has no besluittype", () => {
        expect(
          buildMenuFor({ isBesluittypeAanwezig: false, isInIntakeFase: false }),
        ).not.toContain("actie.besluit.vastleggen");
      });

      it("does not offer besluit vastleggen while the zaak is in its intake", () => {
        expect(
          buildMenuFor({ isBesluittypeAanwezig: true, isInIntakeFase: true }),
        ).not.toContain("actie.besluit.vastleggen");
      });
    });

    it("offers document maken only when SmartDocuments is enabled both globally and for the zaaktype", () => {
      const menuFor = (enabledGlobally: boolean, enabledForZaaktype: boolean) =>
        titles(
          buildZaakMenu(
            createZaak(
              {
                zaaktype: fromPartial({
                  zaakafhandelparameters: fromPartial({
                    smartDocuments: fromPartial({
                      isEnabledGlobally: enabledGlobally,
                      isEnabledForZaaktype: enabledForZaaktype,
                    }),
                  }),
                }),
              },
              { canCreerenDocument: true },
            ),
            noPlanItems,
            handlers,
            dialogs,
            false,
            false,
            null,
          ),
        );

      expect(menuFor(true, true)).toContain("actie.document.maken");
      expect(menuFor(true, false)).not.toContain("actie.document.maken");
      expect(menuFor(false, true)).not.toContain("actie.document.maken");
    });

    it("offers toevoegen and verzenden whenever documents may be created, regardless of SmartDocuments", () => {
      const menu = buildZaakMenu(
        createZaak({}, { canCreerenDocument: true }),
        noPlanItems,
        handlers,
        dialogs,
        false,
        false,
        null,
      );

      expect(titles(menu)).toEqual(
        expect.arrayContaining([
          "actie.document.toevoegen",
          "actie.document.verzenden",
        ]),
      );
    });

    it("offers zaakdata bekijken only when the zaak actually carries zaakdata", () => {
      const rechten = { canBekijkenZaakdata: true };

      expect(
        titles(
          buildZaakMenu(
            createZaak({ zaakdata: { fakeKey: "fakeValue" } }, rechten),
            noPlanItems,
            handlers,
            dialogs,
            false,
            false,
            null,
          ),
        ),
      ).toContain("actie.zaakdata.bekijken");

      expect(
        titles(
          buildZaakMenu(
            createZaak({ zaakdata: {} }, rechten),
            noPlanItems,
            handlers,
            dialogs,
            false,
            false,
            null,
          ),
        ),
      ).not.toContain("actie.zaakdata.bekijken");
    });

    it("labels the zaakdata button as archief when the zaakdata is archived", () => {
      const rechten = { canBekijkenZaakdata: true };
      const zaak = createZaak({ zaakdata: { fakeKey: "fakeValue" } }, rechten);
      const hasBrpSearchRight = false;
      const isArchief = true;
      const isNotArchief = false;

      expect(
        titles(
          buildZaakMenu(
            zaak,
            noPlanItems,
            handlers,
            dialogs,
            hasBrpSearchRight,
            isArchief,
            null,
          ),
        ),
      ).toContain("actie.zaakdata.archief");
      expect(
        titles(
          buildZaakMenu(
            zaak,
            noPlanItems,
            handlers,
            dialogs,
            hasBrpSearchRight,
            isArchief,
            null,
          ),
        ),
      ).not.toContain("actie.zaakdata.bekijken");

      expect(
        titles(
          buildZaakMenu(
            zaak,
            noPlanItems,
            handlers,
            dialogs,
            hasBrpSearchRight,
            isNotArchief,
            null,
          ),
        ),
      ).toContain("actie.zaakdata.bekijken");
      expect(
        titles(
          buildZaakMenu(
            zaak,
            noPlanItems,
            handlers,
            dialogs,
            hasBrpSearchRight,
            isNotArchief,
            null,
          ),
        ),
      ).not.toContain("actie.zaakdata.archief");
    });

    it("routes every zaak section button to the side action panel", () => {
      const menu = buildZaakMenu(
        createZaak({}, { canCreerenDocument: true }),
        noPlanItems,
        handlers,
        dialogs,
        false,
        false,
        null,
      );

      buttonNamed(menu, "actie.document.toevoegen")?.fn();

      expect(handlers.openSideAction).toHaveBeenCalled();
    });
  });

  describe("the notities item", () => {
    function buildMenuWithNotities(
      zaak: GeneratedType<"RestZaak">,
      aantalNotities: number | null,
    ) {
      return buildZaakMenu(
        zaak,
        noPlanItems,
        handlers,
        dialogs,
        false,
        false,
        aantalNotities,
      );
    }

    it("shows the number of notes on the item", () => {
      const menu = buildMenuWithNotities(createZaak(), 2);

      expect(buttonNamed(menu, "notities")).toEqual(
        expect.objectContaining({ icon: "sticky_note_2", count: 2 }),
      );
    });

    it("sits after the document actions and before zaakdata", () => {
      const menu = buildMenuWithNotities(
        createZaak(
          { zaakdata: { fakeKey: "fakeValue" } },
          { canCreerenDocument: true, canBekijkenZaakdata: true },
        ),
        2,
      );

      expect(titles(menu)).toEqual([
        "zaak",
        "actie.document.toevoegen",
        "actie.document.verzenden",
        "notities",
        "actie.zaakdata.bekijken",
      ]);
    });

    it("is left out for an employee who may not see the notes", () => {
      const menu = buildMenuWithNotities(createZaak(), null);

      expect(titles(menu)).not.toContain("notities");
    });

    it("is offered on a closed zaak", () => {
      const menu = buildMenuWithNotities(createZaak({ isOpen: false }), 0);

      expect(titles(menu)).toContain("notities");
    });

    it("is offered on a procesgestuurde zaak", () => {
      const menu = buildMenuWithNotities(
        createZaak({ isProcesGestuurd: true }, { canBehandelen: true }),
        0,
      );

      expect(titles(menu)).toContain("notities");
    });

    it("opens the side action panel", () => {
      const menu = buildMenuWithNotities(createZaak(), 0);

      required(buttonNamed(menu, "notities"), "notities button").fn();

      expect(handlers.openSideAction).toHaveBeenCalled();
    });
  });

  describe("the acties section", () => {
    it.each([
      [
        "actie.zaak.heropenen",
        { isOpen: false },
        { canHeropenen: true },
        "openHeropenen" as const,
      ],
      [
        "actie.zaak.opschorten",
        {
          isOpen: true,
          zaaktype: fromPartial<Zaaktype>({ isOpschortingMogelijk: true }),
        },
        { canBehandelen: true },
        "openOpschorten" as const,
      ],
      [
        "actie.zaak.verlengen",
        {
          isOpen: true,
          zaaktype: fromPartial<Zaaktype>({ isVerlengingMogelijk: true }),
        },
        { canWijzigenDoorlooptijd: true },
        "openVerlengen" as const,
      ],
      [
        "actie.zaak.hervatten",
        { isOpgeschort: true },
        { canBehandelen: true },
        "openHervatten" as const,
      ],
      [
        "actie.zaak.afbreken",
        { isOpen: true },
        { canAfbreken: true },
        "openAfbreken" as const,
      ],
      [
        "actie.zaak.afsluiten",
        { isHeropend: true },
        { canBehandelen: true },
        "openAfsluiten" as const,
      ],
    ])(
      "wires %s to its own dialog, on the zaak the menu was built for",
      (title, zaakState, rechten, dialog) => {
        const zaak = createZaak(zaakState, { canBehandelen: true, ...rechten });
        const menu = buildZaakMenu(
          zaak,
          noPlanItems,
          handlers,
          dialogs,
          false,
          false,
          null,
        );

        buttonNamed(menu, title)?.fn();

        expect(dialogs[dialog]).toHaveBeenCalledWith(zaak);
      },
    );

    it("offers brondatum zetten only when the resultaattype derives the brondatum from an eigenschap", () => {
      const zaakWith = (afleidingswijze: string) =>
        createZaak(
          {
            resultaat: fromPartial({
              resultaattype: fromPartial({
                bronArchiefprocedure: fromPartial({
                  // ZGW sends lowercase values; the generated union lists the uppercase enum names
                  afleidingswijze:
                    afleidingswijze as GeneratedType<"AfleidingswijzeEnum">,
                }),
              }),
            }),
          },
          { canBrondatumZetten: true },
        );

      expect(
        titles(
          buildZaakMenu(
            zaakWith("eigenschap"),
            noPlanItems,
            handlers,
            dialogs,
            false,
            false,
            null,
          ),
        ),
      ).toContain("actie.zaak.brondatum-zetten");
      expect(
        titles(
          buildZaakMenu(
            zaakWith("afgehandeld"),
            noPlanItems,
            handlers,
            dialogs,
            false,
            false,
            null,
          ),
        ),
      ).not.toContain("actie.zaak.brondatum-zetten");
    });

    describe("on a closed procesgestuurde zaak whose resultaattype derives the brondatum from an eigenschap", () => {
      const closedProcesgestuurdeZaak = (canBrondatumZetten: boolean) =>
        createZaak(
          {
            isOpen: false,
            isProcesGestuurd: true,
            resultaat: fromPartial({
              resultaattype: fromPartial({
                bronArchiefprocedure: fromPartial({
                  afleidingswijze:
                    "eigenschap" as GeneratedType<"AfleidingswijzeEnum">,
                }),
              }),
            }),
          },
          { canBrondatumZetten },
        );

      it("offers brondatum zetten when the user may set the brondatum", () => {
        const zaak = closedProcesgestuurdeZaak(true);
        const menu = buildZaakMenu(
          zaak,
          noPlanItems,
          handlers,
          dialogs,
          false,
          false,
          null,
        );

        buttonNamed(menu, "actie.zaak.brondatum-zetten")?.fn();

        expect(dialogs.openBrondatumZetten).toHaveBeenCalledWith(zaak);
      });

      it("does not offer brondatum zetten when the user may not set the brondatum", () => {
        const menu = buildZaakMenu(
          closedProcesgestuurdeZaak(false),
          noPlanItems,
          handlers,
          dialogs,
          false,
          false,
          null,
        );

        expect(titles(menu)).not.toContain("actie.zaak.brondatum-zetten");
      });
    });

    it("does not offer opschorten when the zaak was already opgeschort before", () => {
      const menu = buildZaakMenu(
        createZaak(
          {
            isOpen: true,
            hasEerdereOpschorting: true,
            zaaktype: fromPartial({ isOpschortingMogelijk: true }),
          },
          { canBehandelen: true },
        ),
        noPlanItems,
        handlers,
        dialogs,
        false,
        false,
        null,
      );

      expect(titles(menu)).not.toContain("actie.zaak.opschorten");
    });

    it("omits the acties header when there is neither an action nor a user event listener", () => {
      const menu = buildZaakMenu(
        createZaak({ isOpen: true }, { canBehandelen: true }),
        noPlanItems,
        handlers,
        dialogs,
        false,
        false,
        null,
      );

      expect(titles(menu)).not.toContain("actie.zaak.acties");
    });
  });

  describe("the plan item sections", () => {
    const humanTask = (naam: string, id: string) =>
      fromPartial<GeneratedType<"RestPlanItem">>({ naam, id });

    it("sorts the human tasks by name", () => {
      const menu = buildZaakMenu(
        createZaak({}, { canBehandelen: true }),
        {
          userEventListener: [],
          humanTask: [
            humanTask("Zienswijze", "3"),
            humanTask("Advies", "1"),
            humanTask("Goedkeuren", "2"),
          ],
        },
        handlers,
        dialogs,
        false,
        false,
        null,
      );

      expect(titles(menu)).toEqual(
        expect.arrayContaining(["Advies", "Goedkeuren", "Zienswijze"]),
      );
      expect(titles(menu).indexOf("Advies")).toBeLessThan(
        titles(menu).indexOf("Goedkeuren"),
      );
      expect(titles(menu).indexOf("Goedkeuren")).toBeLessThan(
        titles(menu).indexOf("Zienswijze"),
      );
    });

    it("gives each plan item button the id of its plan item, so two plan items with the same name keep their own button", () => {
      const menu = buildZaakMenu(
        createZaak({}, { canBehandelen: true }),
        {
          userEventListener: [
            fromPartial<GeneratedType<"RestPlanItem">>({
              userEventListenerActie: "INTAKE_AFRONDEN",
              id: "4",
            }),
          ],
          humanTask: [humanTask("Advies", "1"), humanTask("Advies", "2")],
        },
        handlers,
        dialogs,
        false,
        false,
        null,
      );

      expect(buttonNamed(menu, "planitem.intake-afronden")?.id).toBe("4");
      expect(
        menu
          .filter((menuItem) => menuItem.title === "Advies")
          .map((menuItem) => menuItem.id),
      ).toEqual(["1", "2"]);
    });

    it("hides both plan item sections from a user without the behandelen recht", () => {
      const menu = buildZaakMenu(
        createZaak({}, { canBehandelen: false }),
        {
          userEventListener: [
            fromPartial<GeneratedType<"RestPlanItem">>({
              userEventListenerActie: "INTAKE_AFRONDEN",
            }),
          ],
          humanTask: [humanTask("Advies", "1")],
        },
        handlers,
        dialogs,
        false,
        false,
        null,
      );

      expect(titles(menu)).not.toContain("actie.taak.starten");
      expect(titles(menu)).not.toContain("planitem.intake-afronden");
    });

    it("wires a human task to startHumanTask with the plan item it belongs to", () => {
      const planItem = humanTask("Advies", "1");
      const menu = buildZaakMenu(
        createZaak({}, { canBehandelen: true }),
        { userEventListener: [], humanTask: [planItem] },
        handlers,
        dialogs,
        false,
        false,
        null,
      );

      buttonNamed(menu, "Advies")?.fn();

      expect(handlers.startHumanTask).toHaveBeenCalledWith(planItem);
    });

    it("wires a user event listener to startUserEventListener", () => {
      const planItem = fromPartial<GeneratedType<"RestPlanItem">>({
        userEventListenerActie: "ZAAK_AFHANDELEN",
      });
      const zaak = createZaak({}, { canBehandelen: true });
      const menu = buildZaakMenu(
        zaak,
        { userEventListener: [planItem], humanTask: [] },
        handlers,
        dialogs,
        false,
        false,
        null,
      );

      buttonNamed(menu, "planitem.zaak-afhandelen")?.fn();

      expect(dialogs.openPlanItemStarten).toHaveBeenCalledWith(zaak, planItem);
    });
  });

  describe("the koppelingen section", () => {
    it("is left out entirely for a user with neither behandelen nor wijzigen", () => {
      const menu = buildZaakMenu(
        createZaak({}, { canToevoegenBagObject: true }),
        noPlanItems,
        handlers,
        dialogs,
        true,
        false,
        null,
      );

      expect(titles(menu)).not.toContain("koppelingen");
      expect(titles(menu)).not.toContain("actie.bag-object.koppelen");
    });

    it("offers locatie koppelen only while the zaak has no geometrie yet", () => {
      const rechten = { canWijzigen: true, canWijzigenLocatie: true };

      expect(
        titles(
          buildZaakMenu(
            createZaak({}, rechten),
            noPlanItems,
            handlers,
            dialogs,
            false,
            false,
            null,
          ),
        ),
      ).toContain("actie.zaak.locatie.koppelen");

      expect(
        titles(
          buildZaakMenu(
            createZaak({ zaakgeometrie: fromPartial({}) }, rechten),
            noPlanItems,
            handlers,
            dialogs,
            false,
            false,
            null,
          ),
        ),
      ).not.toContain("actie.zaak.locatie.koppelen");
    });

    it("offers betrokkene koppelen only when the BRP search permission backs the brp koppeling", () => {
      const zaak = createZaak(
        {
          zaaktype: fromPartial({
            zaakafhandelparameters: fromPartial({
              betrokkeneKoppelingen: fromPartial({
                isBrpKoppelenEnabled: true,
              }),
            }),
          }),
        },
        { canWijzigen: true, canToevoegenInitiatorPersoon: true },
      );

      expect(
        titles(
          buildZaakMenu(
            zaak,
            noPlanItems,
            handlers,
            dialogs,
            true,
            false,
            null,
          ),
        ),
      ).toContain("actie.betrokkene.koppelen");
      expect(
        titles(
          buildZaakMenu(
            zaak,
            noPlanItems,
            handlers,
            dialogs,
            false,
            false,
            null,
          ),
        ),
      ).not.toContain("actie.betrokkene.koppelen");
    });

    describe("medewerker koppelen", () => {
      const medewerkerKoppelen =
        "actie.zaakspecifiek-geautoriseerde-medewerker.koppelen";

      function menuFor(
        isZaakspecifiekGeautoriseerd: boolean,
        canWijzigen: boolean,
      ) {
        return buildZaakMenu(
          createZaak(
            { isZaakspecifiekGeautoriseerd },
            { canWijzigen, canBehandelen: true },
          ),
          noPlanItems,
          handlers,
          dialogs,
          false,
          false,
          null,
        );
      }

      it("is offered on a zaakspecifiek geautoriseerde zaak to a user with wijzigen", () => {
        expect(titles(menuFor(true, true))).toContain(medewerkerKoppelen);
      });

      it("is not offered on a zaak that is not zaakspecifiek geautoriseerd", () => {
        expect(titles(menuFor(false, true))).not.toContain(medewerkerKoppelen);
      });

      it("is not offered to a user without wijzigen", () => {
        expect(titles(menuFor(true, false))).not.toContain(medewerkerKoppelen);
      });

      it("is offered between bag-object koppelen and locatie koppelen", () => {
        const menu = buildZaakMenu(
          createZaak(
            { isZaakspecifiekGeautoriseerd: true },
            {
              canWijzigen: true,
              canToevoegenBagObject: true,
              canWijzigenLocatie: true,
            },
          ),
          noPlanItems,
          handlers,
          dialogs,
          false,
          false,
          null,
        );

        const koppelingen = titles(menu).filter((title) =>
          [
            "actie.bag-object.koppelen",
            medewerkerKoppelen,
            "actie.zaak.locatie.koppelen",
          ].includes(title),
        );
        expect(koppelingen).toEqual([
          "actie.bag-object.koppelen",
          medewerkerKoppelen,
          "actie.zaak.locatie.koppelen",
        ]);
      });

      it("opens the side action panel", () => {
        buttonNamed(menuFor(true, true), medewerkerKoppelen)?.fn();

        expect(handlers.openSideAction).toHaveBeenCalled();
      });
    });
  });
});

describe(userEventListenerIcon.name, () => {
  it.each([
    ["INTAKE_AFRONDEN", "thumbs_up_down"],
    ["ZAAK_AFHANDELEN", "thumb_up_alt"],
  ] as const)("maps %s to %s", (actie, icon) => {
    expect(userEventListenerIcon(actie)).toBe(icon);
  });

  it("falls back to a generic icon for an unknown actie", () => {
    expect(userEventListenerIcon(undefined)).toBe("fact_check");
  });
});
