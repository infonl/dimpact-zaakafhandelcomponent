/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial, receiveScreenEvent, required } from "src/test-helpers";
import { sleep } from "../../../../setupJest";
import { UtilService } from "../../core/service/util.service";
import { SessionStorageUtil } from "../../shared/storage/session-storage.util";
import { GeneratedType } from "../../shared/utils/generated-types";
import { toI18nKey } from "../../shared/utils/i18n-key";
import { ZaakTakenComponent } from "./zaak-taken.component";

const zaak = fromPartial<GeneratedType<"RestZaak">>({ uuid: "fakeZaakUuid" });

const loggedInUser = fromPartial<GeneratedType<"RestLoggedInUser">>({
  username: "fakeLoggedInUserId",
  naam: "fakeLoggedInUserNaam",
  groupIds: ["fakeGroepId"],
});

const taak = (fields: Partial<GeneratedType<"RestTask">> = {}) =>
  fromPartial<GeneratedType<"RestTask">>({
    id: "fakeTaakId",
    naam: "fakeTaakNaam",
    status: "TOEGEKEND",
    creatiedatumTijd: "2026-01-01T00:00:00Z",
    fataledatum: "2026-06-01",
    groep: { id: "fakeGroepId", naam: "fakeGroepNaam" },
    behandelaar: { username: "fakeBehandelaarId", naam: "fakeBehandelaarNaam" },
    zaakUuid: "fakeZaakUuid",
    rechten: {
      canLezen: true,
      canToekennen: true,
      canWijzigen: true,
      canToevoegenDocument: true,
    },
    taakdata: {},
    tabellen: {},
    taakdocumenten: [],
    taakinformatie: {},
    ...fields,
  });

describe(ZaakTakenComponent.name, () => {
  let httpTestingController: HttpTestingController;
  let openSnackbar: jest.SpyInstance;

  const user = userEvent.setup();

  beforeEach(() => {
    SessionStorageUtil.clearSessionStorage();
  });

  async function setup(
    taken: GeneratedType<"RestTask">[] = [taak()],
    zaakToShow: GeneratedType<"RestZaak"> = zaak,
  ) {
    await render(ZaakTakenComponent, {
      inputs: { zaak: zaakToShow },
      providers: [provideTranslateService()],
    });

    httpTestingController = TestBed.inject(HttpTestingController);
    openSnackbar = jest
      .spyOn(TestBed.inject(UtilService), "openSnackbar")
      .mockReturnValue(undefined);

    httpTestingController
      .expectOne("/rest/identity/loggedInUser")
      .flush(loggedInUser);
    await respondWithTaken(taken, zaakToShow.uuid);
    const lopendeTaak = taken.find(({ status }) => status !== "AFGEROND");
    expect(
      await screen.findAllByText(
        lopendeTaak?.naam ?? "msg.geen.gegevens.gevonden",
      ),
    ).not.toHaveLength(0);
  }

  async function respondWithTaken(
    taken: GeneratedType<"RestTask">[],
    uuid = zaak.uuid,
  ) {
    httpTestingController
      .match(`/rest/taken/zaak/${uuid}`)
      .forEach((request) => request.flush(taken));
    await sleep();
  }

  function taakRows() {
    return screen
      .getAllByRole("row")
      .filter((row) => within(row).queryAllByRole("cell").length > 1);
  }

  function taaknamenInRowOrder() {
    return taakRows().map((row) =>
      within(row).getAllByRole("cell")[0].textContent.trim(),
    );
  }

  function rowOf(taaknaam: string) {
    return screen.getByRole("row", { name: new RegExp(taaknaam) });
  }

  function assignToMeButtonIn(taaknaam: string) {
    return within(rowOf(taaknaam)).queryByRole("button", {
      name: "actie.mij.toekennen",
    });
  }

  function toonAfgerondeTakenToggle() {
    return screen.getByRole("switch", { name: "toon-afgeronde-taken" });
  }

  async function showAfgerondeTaken() {
    await user.click(toonAfgerondeTakenToggle());
  }

  it("shows the taken of the zaak it is given", async () => {
    await setup(
      [taak({ naam: "andereTaakNaam" })],
      fromPartial<GeneratedType<"RestZaak">>({ uuid: "andereZaakUuid" }),
    );

    expect(rowOf("andereTaakNaam")).toBeVisible();
  });

  it("shows the no-data message when the zaak has no taken", async () => {
    await setup([]);

    expect(screen.getByText("msg.geen.gegevens.gevonden")).toBeVisible();
  });

  it("fetches the taken again when the taken of the zaak change elsewhere", async () => {
    await setup();
    void receiveScreenEvent("ZAAK_TAKEN", zaak.uuid);
    await sleep();
    await respondWithTaken([taak({ naam: "bijgewerkteTaakNaam" })]);

    expect(
      await screen.findByRole("row", { name: /bijgewerkteTaakNaam/ }),
    ).toBeVisible();
  });

  describe("sorting", () => {
    const takenInDifferentOrders = [
      taak({
        id: "eersteTaakId",
        naam: "aTaakNaam",
        groep: { id: "fakeGroepId", naam: "zGroepNaam" },
        behandelaar: {
          username: "fakeBehandelaarId",
          naam: "zBehandelaarNaam",
        },
      }),
      taak({
        id: "tweedeTaakId",
        naam: "zTaakNaam",
        groep: { id: "fakeGroepId", naam: "aGroepNaam" },
        behandelaar: {
          username: "fakeBehandelaarId",
          naam: "aBehandelaarNaam",
        },
      }),
    ];

    it("sorts the taken on their groep", async () => {
      await setup(takenInDifferentOrders);

      await user.click(screen.getByRole("columnheader", { name: "groep" }));

      expect(taaknamenInRowOrder()).toEqual(["zTaakNaam", "aTaakNaam"]);
    });

    it("sorts the taken on their behandelaar", async () => {
      await setup(takenInDifferentOrders);

      await user.click(
        screen.getByRole("columnheader", { name: "behandelaar" }),
      );

      expect(taaknamenInRowOrder()).toEqual(["zTaakNaam", "aTaakNaam"]);
    });

    it("sorts the taken on their naam", async () => {
      await setup(takenInDifferentOrders);

      await user.click(screen.getByRole("columnheader", { name: "naam" }));
      expect(taaknamenInRowOrder()).toEqual(["aTaakNaam", "zTaakNaam"]);

      await user.click(screen.getByRole("columnheader", { name: "naam" }));
      expect(taaknamenInRowOrder()).toEqual(["zTaakNaam", "aTaakNaam"]);
    });
  });

  describe("expanding taken", () => {
    function expandAllControl() {
      return screen.getByRole("button", { name: "actie.alles.uitklappen" });
    }

    function collapseAllControl() {
      return screen.getByRole("button", { name: "actie.alles.inklappen" });
    }

    it("expands and collapses every taak at once", async () => {
      await setup([taak({ id: "eersteTaakId" }), taak({ id: "tweedeTaakId" })]);

      await user.click(expandAllControl());
      expect(collapseAllControl()).toBeVisible();

      await user.click(collapseAllControl());
      expect(expandAllControl()).toBeVisible();
    });

    it("expands and collapses a single taak", async () => {
      await setup();

      await user.click(rowOf("fakeTaakNaam"));
      expect(rowOf("fakeTaakNaam")).toHaveAttribute("aria-expanded", "true");

      await user.click(rowOf("fakeTaakNaam"));
      expect(rowOf("fakeTaakNaam")).toHaveAttribute("aria-expanded", "false");
    });

    it("counts the taak that was expanded as the only one left", async () => {
      await setup();

      await user.click(rowOf("fakeTaakNaam"));

      expect(collapseAllControl()).toBeVisible();
    });

    describe("when the taken of the zaak change", () => {
      async function updateTaken(taken: GeneratedType<"RestTask">[]) {
        void receiveScreenEvent("ZAAK_TAKEN", zaak.uuid);
        await sleep();
        await respondWithTaken(taken);
        expect(
          await screen.findByText(toI18nKey("taak.status.NIET_TOEGEKEND")),
        ).toBeVisible();
      }

      it("keeps the expanded taak expanded", async () => {
        await setup([
          taak({ id: "eersteTaakId", naam: "eersteTaak" }),
          taak({ id: "tweedeTaakId", naam: "tweedeTaak" }),
        ]);
        await user.click(rowOf("eersteTaak"));

        await updateTaken([
          taak({
            id: "eersteTaakId",
            naam: "eersteTaak",
            status: "NIET_TOEGEKEND",
          }),
          taak({ id: "tweedeTaakId", naam: "tweedeTaak" }),
        ]);

        expect(rowOf("eersteTaak")).toHaveAttribute("aria-expanded", "true");
        expect(rowOf("tweedeTaak")).toHaveAttribute("aria-expanded", "false");
      });

      it("keeps every taak expanded after expand all, so the toggle matches the rows", async () => {
        await setup([
          taak({ id: "eersteTaakId", naam: "eersteTaak" }),
          taak({ id: "tweedeTaakId", naam: "tweedeTaak" }),
        ]);
        await user.click(expandAllControl());

        await updateTaken([
          taak({
            id: "eersteTaakId",
            naam: "eersteTaak",
            status: "NIET_TOEGEKEND",
          }),
          taak({ id: "tweedeTaakId", naam: "tweedeTaak" }),
        ]);

        expect(rowOf("eersteTaak")).toHaveAttribute("aria-expanded", "true");
        expect(rowOf("tweedeTaak")).toHaveAttribute("aria-expanded", "true");
        expect(collapseAllControl()).toBeVisible();
      });
    });

    it("counts the afgeronde taken as well while those are shown", async () => {
      await setup([
        taak({ id: "eersteTaakId" }),
        taak({ id: "afgerondeTaakId", status: "AFGEROND" }),
      ]);

      await showAfgerondeTaken();
      await user.click(expandAllControl());

      expect(collapseAllControl()).toBeVisible();
    });
  });

  describe("showing afgeronde taken", () => {
    const takenWithAfgeronde = [
      taak({ id: "lopendeTaakId", naam: "lopendeTaakNaam" }),
      taak({
        id: "afgerondeTaakId",
        naam: "afgerondeTaakNaam",
        status: "AFGEROND",
      }),
    ];

    it("hides the afgeronde taken", async () => {
      await setup(takenWithAfgeronde);

      expect(rowOf("lopendeTaakNaam")).toBeVisible();
      expect(
        screen.queryByRole("row", { name: /afgerondeTaakNaam/ }),
      ).toBeNull();
    });

    it("shows the afgeronde taken once the toggle is switched on", async () => {
      await setup(takenWithAfgeronde);

      await showAfgerondeTaken();

      expect(rowOf("afgerondeTaakNaam")).toBeVisible();
    });

    it("remembers that the afgeronde taken were shown", async () => {
      SessionStorageUtil.setItem("toonAfgerondeTaken", true);

      await setup(takenWithAfgeronde);

      expect(toonAfgerondeTakenToggle()).toBeChecked();
    });
  });

  describe("the groep column", () => {
    it("marks an inactive groep as inactief", async () => {
      await setup([
        taak({
          groep: { id: "fakeGroepId", naam: "fakeGroepNaam", isActive: false },
        }),
      ]);

      expect(
        within(rowOf("fakeTaakNaam")).getByText("(inactief)"),
      ).toBeVisible();
    });

    it("does not mark an active groep as inactief", async () => {
      await setup([
        taak({
          groep: { id: "fakeGroepId", naam: "fakeGroepNaam", isActive: true },
        }),
      ]);

      expect(
        within(rowOf("fakeTaakNaam")).queryByText("(inactief)"),
      ).toBeNull();
    });
  });

  describe("the status chip", () => {
    function chip(status: string) {
      const label: string = toI18nKey(`taak.status.${status}`);
      return screen.getByText(
        (_text, element) => element?.textContent.trim() === label,
        { selector: "mat-chip" },
      );
    }

    it("marks an afgeronde taak as a success", async () => {
      await setup([taak({ status: "AFGEROND" })]);

      await showAfgerondeTaken();

      expect(chip("AFGEROND")).toHaveClass("mat-success");
    });

    it("highlights a toegekende taak", async () => {
      await setup([taak({ status: "TOEGEKEND" })]);

      expect(chip("TOEGEKEND")).toHaveClass("mat-primary");
    });

    it("leaves any other status with the default styling", async () => {
      await setup([taak({ status: "NIET_TOEGEKEND" })]);

      expect(chip("NIET_TOEGEKEND")).toHaveClass("mat-primary");
    });
  });

  describe("assigning a taak to yourself", () => {
    it("does not offer an afgeronde taak", async () => {
      await setup([taak({ status: "AFGEROND" })]);

      await showAfgerondeTaken();

      expect(assignToMeButtonIn("fakeTaakNaam")).toBeNull();
    });

    it("does not offer a taak you may not assign", async () => {
      await setup([
        taak({
          rechten: fromPartial<GeneratedType<"RestTaakRechten">>({
            canToekennen: false,
          }),
        }),
      ]);

      expect(assignToMeButtonIn("fakeTaakNaam")).toBeNull();
    });

    it("does not offer a taak without a groep", async () => {
      await setup([taak({ groep: undefined })]);

      expect(assignToMeButtonIn("fakeTaakNaam")).toBeNull();
    });

    it("does not offer a taak you are already the behandelaar of", async () => {
      await setup([
        taak({
          behandelaar: {
            username: loggedInUser.username,
            naam: loggedInUser.naam,
          },
        }),
      ]);

      expect(assignToMeButtonIn("fakeTaakNaam")).toBeNull();
    });

    it("does not offer a taak of a groep you are not a member of", async () => {
      await setup([
        taak({ groep: { id: "andereGroepId", naam: "andereGroepNaam" } }),
      ]);

      expect(assignToMeButtonIn("fakeTaakNaam")).toBeNull();
    });

    it("offers a taak of your groep that somebody else is handling", async () => {
      await setup();

      expect(assignToMeButtonIn("fakeTaakNaam")).toBeVisible();
    });

    it("assigns the taak of the row it was clicked on", async () => {
      await setup();

      await user.click(
        required(assignToMeButtonIn("fakeTaakNaam"), "assign to me button"),
      );
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/taken/toekennen/mij",
      );
      expect(request.request.body).toEqual({
        taakId: "fakeTaakId",
        zaakUuid: "fakeZaakUuid",
        groepId: "fakeGroepId",
      });

      request.flush(taak());
      await sleep();
    });

    it("shows the assigned behandelaar on the row it was clicked on", async () => {
      await setup();

      await user.click(
        required(assignToMeButtonIn("fakeTaakNaam"), "assign to me button"),
      );
      await sleep();
      httpTestingController.expectOne("/rest/taken/toekennen/mij").flush(
        taak({
          behandelaar: {
            username: loggedInUser.username,
            naam: loggedInUser.naam,
          },
        }),
      );
      await sleep();

      expect(await screen.findByText("fakeLoggedInUserNaam")).toBeVisible();
      expect(openSnackbar).toHaveBeenCalledWith("msg.taak.toegekend", {
        behandelaar: "fakeLoggedInUserNaam",
      });
      expect(assignToMeButtonIn("fakeTaakNaam")).toBeNull();
    });

    it("keeps the expanded taken expanded, and does not read the taken again", async () => {
      await setup([
        taak({ id: "taakIdA", naam: "taakNaamA" }),
        taak({ id: "taakIdB", naam: "taakNaamB" }),
      ]);
      await user.click(rowOf("taakNaamA"));
      await user.click(rowOf("taakNaamB"));

      await user.click(
        required(assignToMeButtonIn("taakNaamA"), "assign to me button"),
      );
      await sleep();
      httpTestingController.expectOne("/rest/taken/toekennen/mij").flush(
        taak({
          id: "taakIdA",
          naam: "taakNaamA",
          behandelaar: {
            username: loggedInUser.username,
            naam: loggedInUser.naam,
          },
        }),
      );
      expect(await screen.findByText("fakeLoggedInUserNaam")).toBeVisible();

      httpTestingController.expectNone("/rest/taken/zaak/fakeZaakUuid");
      expect(rowOf("taakNaamA")).toHaveAttribute("aria-expanded", "true");
      expect(rowOf("taakNaamB")).toHaveAttribute("aria-expanded", "true");
    });

    it("shows the assigned behandelaar on every row that was assigned before the first response arrived", async () => {
      await setup([
        taak({ id: "taakIdA", naam: "taakNaamA" }),
        taak({ id: "taakIdB", naam: "taakNaamB" }),
      ]);

      await user.click(
        required(assignToMeButtonIn("taakNaamA"), "assign to me button"),
      );
      await sleep();
      await user.click(
        required(assignToMeButtonIn("taakNaamB"), "assign to me button"),
      );
      await sleep();
      httpTestingController
        .match("/rest/taken/toekennen/mij")
        .forEach((request) =>
          request.flush(
            taak({
              id: (request.request.body as { taakId: string }).taakId,
              behandelaar: {
                username:
                  "behandelaarIdVan" +
                  (request.request.body as { taakId: string }).taakId,
                naam:
                  "behandelaarVan" +
                  (request.request.body as { taakId: string }).taakId,
              },
            }),
          ),
        );
      await sleep();

      expect(
        await screen.findByRole("row", {
          name: /taakNaamA.*behandelaarVantaakIdA/,
        }),
      ).toBeVisible();
      expect(
        screen.getByRole("row", { name: /taakNaamB.*behandelaarVantaakIdB/ }),
      ).toBeVisible();
    });

    it("refuses a second click while the assignment is in flight", async () => {
      await setup();

      await user.click(
        required(assignToMeButtonIn("fakeTaakNaam"), "assign to me button"),
      );
      await sleep();

      await waitFor(() =>
        expect(assignToMeButtonIn("fakeTaakNaam")).toBeDisabled(),
      );

      const requests = httpTestingController.match("/rest/taken/toekennen/mij");
      expect(requests).toHaveLength(1);

      requests[0].flush(taak());
      await sleep();
    });

    it("offers the taak again once the assignment settled on somebody else", async () => {
      await setup();

      await user.click(
        required(assignToMeButtonIn("fakeTaakNaam"), "assign to me button"),
      );
      await sleep();
      httpTestingController.expectOne("/rest/taken/toekennen/mij").flush(
        taak({
          behandelaar: { username: "andereUserId", naam: "andereNaam" },
        }),
      );
      await sleep();

      expect(await screen.findByText("andereNaam")).toBeVisible();
      expect(assignToMeButtonIn("fakeTaakNaam")).toBeEnabled();
    });
  });
});
