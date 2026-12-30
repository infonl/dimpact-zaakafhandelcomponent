/*
 * SPDX-FileCopyrightText: 2025, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MatSidenav } from "@angular/material/sidenav";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import {
  render,
  RenderResult,
  screen,
  waitFor,
} from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial, reconnectWebsocket } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { GeneratedType } from "../../shared/utils/generated-types";
import { TakenService } from "../taken.service";
import { TaakEditComponent } from "./taak-edit.component";

const makeGroup = (fields: Partial<GeneratedType<"RestGroup">> = {}) =>
  fromPartial<GeneratedType<"RestGroup">>({
    id: "fakeGroupId",
    naam: "fakeGroupNaam",
    ...fields,
  });

const makeUser = (fields: Partial<GeneratedType<"RestUser">> = {}) =>
  fromPartial<GeneratedType<"RestUser">>({
    username: "fakeUserId",
    naam: "fakeUserNaam",
    ...fields,
  });

const makeTask = (fields: Partial<GeneratedType<"RestTask">> = {}) =>
  fromPartial<GeneratedType<"RestTask">>({
    id: "fakeTaakId",
    zaakUuid: "fakeZaakUuid",
    zaaktypeUUID: "fakeZaaktypeUuid",
    naam: "fakeTaakNaam",
    status: "TOEGEKEND",
    groep: makeGroup(),
    behandelaar: undefined,
    rechten: {
      canLezen: true,
      canToekennen: true,
      canWijzigen: true,
      canToevoegenDocument: true,
    },
    zaaktypeOmschrijving: "fakeZaaktypeOmschrijving",
    zaakIdentificatie: "fakeZaakIdentificatie",
    ...fields,
  });

describe(TaakEditComponent.name, () => {
  let httpTestingController: HttpTestingController;
  let rerender: RenderResult<TaakEditComponent>["rerender"];
  let sideNav: MatSidenav;

  const user = userEvent.setup();

  async function setup(
    task: GeneratedType<"RestTask"> = makeTask(),
    {
      groups = [makeGroup()],
      users = [makeUser()],
    }: {
      groups?: GeneratedType<"RestGroup">[];
      users?: GeneratedType<"RestUser">[];
    } = {},
  ) {
    sideNav = fromPartial<MatSidenav>({
      close: jest.fn().mockResolvedValue(true),
    });

    ({ rerender } = await render(TaakEditComponent, {
      inputs: { task, sideNav },
      providers: [
        provideTranslateService(),
        TakenService,
        provideHttpClient(withXhr(), withInterceptorsFromDi()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
      ],
    }));

    httpTestingController = TestBed.inject(HttpTestingController);

    await respondWith(
      `/rest/identity/zaaktype/${String(task.zaaktypeOmschrijving)}/behandelaar-groups`,
      groups,
    );
    if (task.groep) {
      await respondWith(`/rest/identity/groups/${task.groep.id}/users`, users);
    }
  }

  async function respondWith(url: string, body: unknown[]) {
    const request = await waitFor(() => httpTestingController.expectOne(url));
    request.flush(body);
    await sleep();
  }

  const groepSelect = () => screen.getByRole("combobox", { name: /Groep/ });
  const behandelaarSelect = () =>
    screen.getByRole("combobox", { name: /Behandelaar/ });
  const redenInput = () => screen.getByRole("textbox", { name: /Reden/ });
  const wijzigenButton = () =>
    screen.getByRole("button", { name: "actie.wijzigen" });

  async function openOptionsOf(select: HTMLElement) {
    await user.click(select);
    const options = screen
      .getAllByRole("option")
      .map((option) => option.textContent.trim());
    await user.keyboard("{Escape}");
    return options;
  }

  it("shows the edit heading", async () => {
    await setup();

    expect(screen.getByRole("heading")).toHaveTextContent(
      "actie.taak.wijzigen",
    );
  });

  it("closes the side navigation from the close button", async () => {
    await setup();

    await user.click(screen.getByRole("button", { name: "actie.sluiten" }));

    expect(sideNav.close).toHaveBeenCalledTimes(1);
  });

  it("offers the groups that may handle the zaaktype of the task", async () => {
    await setup(makeTask({ zaaktypeOmschrijving: "fakeZaaktypeOmschrijving" }));

    expect(await openOptionsOf(groepSelect())).toEqual(["fakeGroupNaam"]);
  });

  it("preselects the groep and behandelaar of the task", async () => {
    await setup(
      makeTask({
        groep: makeGroup({ id: "fakeGroupId42", naam: "fakeGroupNaam42" }),
        behandelaar: makeUser({
          username: "fakeUserId7",
          naam: "fakeUserNaam7",
        }),
      }),
      {
        groups: [makeGroup({ id: "fakeGroupId42", naam: "fakeGroupNaam42" })],
        users: [makeUser({ username: "fakeUserId7", naam: "fakeUserNaam7" })],
      },
    );

    await waitFor(() =>
      expect(groepSelect()).toHaveTextContent("fakeGroupNaam42"),
    );
    await waitFor(() =>
      expect(behandelaarSelect()).toHaveTextContent("fakeUserNaam7"),
    );
  });

  it("offers the groep of the task even when it is not among the loaded groups", async () => {
    await setup(
      makeTask({
        groep: makeGroup({
          id: "fakeAbsentGroupId",
          naam: "fakeAbsentGroupNaam",
        }),
      }),
      { groups: [makeGroup({ id: "fakeOtherGroupId" })] },
    );

    expect(await openOptionsOf(groepSelect())).toEqual([
      "fakeAbsentGroupNaam",
      "fakeGroupNaam",
    ]);
  });

  it("offers the groep of the task only once when it is among the loaded groups", async () => {
    const group = makeGroup({ id: "fakeGroupId", naam: "fakeGroupNaam" });
    await setup(makeTask({ groep: group }), { groups: [group] });

    expect(await openOptionsOf(groepSelect())).toEqual(["fakeGroupNaam"]);
  });

  it("marks an inactive groep as such in the options", async () => {
    await setup(makeTask({ groep: makeGroup({ id: "a" }) }), {
      groups: [
        makeGroup({ id: "a", naam: "fakeActiveGroup", isActive: true }),
        makeGroup({ id: "b", naam: "fakeInactiveGroup", isActive: false }),
        makeGroup({ id: "c", naam: "fakeUnknownGroup", isActive: undefined }),
      ],
    });

    expect(await openOptionsOf(groepSelect())).toEqual([
      "fakeActiveGroup",
      "fakeInactiveGroup (inactief)",
      "fakeUnknownGroup",
    ]);
  });

  it("does not let you pick a behandelaar while the task has no groep", async () => {
    await setup(makeTask({ groep: undefined }));

    expect(behandelaarSelect()).toHaveAttribute("aria-disabled", "true");
  });

  it("cannot be edited when the task is done", async () => {
    await setup(makeTask({ status: "AFGEROND" }));

    expect(groepSelect()).toHaveAttribute("aria-disabled", "true");
    expect(redenInput()).toBeDisabled();
    expect(wijzigenButton()).toBeDisabled();
  });

  it("cannot be edited without the right to assign the task", async () => {
    await setup(
      makeTask({
        rechten: {
          canLezen: true,
          canToekennen: false,
          canWijzigen: true,
          canToevoegenDocument: true,
        },
      }),
    );

    expect(groepSelect()).toHaveAttribute("aria-disabled", "true");
    expect(redenInput()).toBeDisabled();
  });

  it("can be edited when the task is open and may be assigned", async () => {
    await setup(makeTask({ status: "TOEGEKEND" }));

    expect(groepSelect()).not.toHaveAttribute("aria-disabled", "true");
    expect(redenInput()).toBeEnabled();
  });

  describe("picking another groep", () => {
    async function setupWithTwoGroups(
      task: GeneratedType<"RestTask"> = makeTask(),
    ) {
      await setup(task, {
        groups: [
          makeGroup(),
          makeGroup({ id: "fakeOtherGroupId", naam: "fakeOtherGroupNaam" }),
        ],
      });
    }

    async function pickOtherGroup() {
      await user.click(groepSelect());
      await user.click(
        screen.getByRole("option", { name: "fakeOtherGroupNaam" }),
      );
      await respondWith("/rest/identity/groups/fakeOtherGroupId/users", [
        makeUser(),
        makeUser({ username: "fakeUserId99", naam: "fakeUserNaam99" }),
      ]);
    }

    it("clears the behandelaar", async () => {
      await setupWithTwoGroups(makeTask({ behandelaar: makeUser() }));
      await waitFor(() =>
        expect(behandelaarSelect()).toHaveTextContent("fakeUserNaam"),
      );

      await pickOtherGroup();

      await waitFor(() =>
        expect(behandelaarSelect()).not.toHaveTextContent("fakeUserNaam"),
      );
    });

    it("offers the users of that groep as behandelaar", async () => {
      await setupWithTwoGroups();

      await pickOtherGroup();

      await waitFor(() =>
        expect(behandelaarSelect()).not.toHaveAttribute(
          "aria-disabled",
          "true",
        ),
      );
      expect(await openOptionsOf(behandelaarSelect())).toEqual([
        "geen.generiek",
        "fakeUserNaam",
        "fakeUserNaam99",
      ]);
    });
  });

  describe("reading the groups and users again", () => {
    it("keeps the groep that the user picked", async () => {
      await setup(makeTask(), {
        groups: [
          makeGroup(),
          makeGroup({ id: "fakeOtherGroupId", naam: "fakeOtherGroupNaam" }),
        ],
      });
      await user.click(groepSelect());
      await user.click(
        screen.getByRole("option", { name: "fakeOtherGroupNaam" }),
      );
      await respondWith("/rest/identity/groups/fakeOtherGroupId/users", []);

      reconnectWebsocket();
      await respondWith(
        "/rest/identity/zaaktype/fakeZaaktypeOmschrijving/behandelaar-groups",
        [
          makeGroup(),
          makeGroup({ id: "fakeOtherGroupId", naam: "fakeOtherGroupNaam" }),
          makeGroup({ id: "fakeNewGroupId", naam: "fakeNewGroupNaam" }),
        ],
      );

      expect(await openOptionsOf(groepSelect())).toContain("fakeNewGroupNaam");
      expect(groepSelect()).toHaveTextContent("fakeOtherGroupNaam");
    });

    it("keeps the behandelaar that the user picked", async () => {
      await setup(makeTask({ behandelaar: makeUser() }), {
        users: [
          makeUser(),
          makeUser({ username: "fakeUserId99", naam: "fakeUserNaam99" }),
        ],
      });
      await user.click(behandelaarSelect());
      await user.click(screen.getByRole("option", { name: "fakeUserNaam99" }));

      reconnectWebsocket();
      await respondWith("/rest/identity/groups/fakeGroupId/users", [
        makeUser(),
        makeUser({ username: "fakeUserId99", naam: "fakeUserNaam99" }),
        makeUser({ username: "fakeNewUserId", naam: "fakeNewUserNaam" }),
      ]);

      expect(await openOptionsOf(behandelaarSelect())).toContain(
        "fakeNewUserNaam",
      );
      expect(behandelaarSelect()).toHaveTextContent("fakeUserNaam99");
    });
  });

  describe("receiving the task again", () => {
    it("keeps the groep that the user picked, and its cleared behandelaar", async () => {
      await setup(makeTask({ behandelaar: makeUser() }), {
        groups: [
          makeGroup(),
          makeGroup({ id: "fakeOtherGroupId", naam: "fakeOtherGroupNaam" }),
        ],
      });
      await user.click(groepSelect());
      await user.click(
        screen.getByRole("option", { name: "fakeOtherGroupNaam" }),
      );
      await respondWith("/rest/identity/groups/fakeOtherGroupId/users", []);

      await rerender({
        inputs: { task: makeTask({ behandelaar: makeUser() }) },
        partialUpdate: true,
      });

      expect(await openOptionsOf(groepSelect())).toContain(
        "fakeOtherGroupNaam",
      );
      expect(groepSelect()).toHaveTextContent("fakeOtherGroupNaam");
      expect(behandelaarSelect()).not.toHaveTextContent("fakeUserNaam");
    });

    it("keeps the behandelaar that the user picked", async () => {
      await setup(makeTask({ behandelaar: makeUser() }), {
        users: [
          makeUser(),
          makeUser({ username: "fakeUserId99", naam: "fakeUserNaam99" }),
        ],
      });
      await user.click(behandelaarSelect());
      await user.click(screen.getByRole("option", { name: "fakeUserNaam99" }));

      await rerender({
        inputs: { task: makeTask({ behandelaar: makeUser() }) },
        partialUpdate: true,
      });

      expect(await openOptionsOf(behandelaarSelect())).toContain(
        "fakeUserNaam99",
      );
      expect(behandelaarSelect()).toHaveTextContent("fakeUserNaam99");
    });

    it("shows the new groep and behandelaar of the task when the user changed nothing", async () => {
      await setup(makeTask(), {
        groups: [
          makeGroup(),
          makeGroup({ id: "fakeOtherGroupId", naam: "fakeOtherGroupNaam" }),
        ],
      });

      await rerender({
        inputs: {
          task: makeTask({
            groep: makeGroup({
              id: "fakeOtherGroupId",
              naam: "fakeOtherGroupNaam",
            }),
            behandelaar: makeUser({
              username: "fakeUserId99",
              naam: "fakeUserNaam99",
            }),
          }),
        },
        partialUpdate: true,
      });
      await respondWith("/rest/identity/groups/fakeOtherGroupId/users", [
        makeUser({ username: "fakeUserId99", naam: "fakeUserNaam99" }),
      ]);

      await waitFor(() =>
        expect(groepSelect()).toHaveTextContent("fakeOtherGroupNaam"),
      );
      await waitFor(() =>
        expect(behandelaarSelect()).toHaveTextContent("fakeUserNaam99"),
      );
    });
  });

  describe("submitting", () => {
    it("assigns the task to the picked groep and behandelaar", async () => {
      await setup(
        makeTask({
          id: "fakeTaakId1",
          zaakUuid: "fakeZaakUuid1",
          groep: makeGroup({ id: "fakeGroupId1" }),
          behandelaar: makeUser({ username: "fakeUserId1" }),
        }),
      );

      await user.type(redenInput(), "fakeReden");
      await user.click(wijzigenButton());
      await sleep();

      const request = httpTestingController.expectOne("/rest/taken/toekennen");
      expect(request.request.method).toBe("PATCH");
      expect(request.request.body).toEqual(
        expect.objectContaining({
          taakId: "fakeTaakId1",
          zaakUuid: "fakeZaakUuid1",
          groepId: "fakeGroupId1",
          behandelaarId: "fakeUserId1",
          reden: "fakeReden",
        }),
      );
      request.flush({});
    });

    it("assigns the task without a behandelaar when none is picked", async () => {
      await setup(
        makeTask({
          id: "fakeTaakId2",
          zaakUuid: "fakeZaakUuid2",
          groep: makeGroup({ id: "fakeGroupId2" }),
          behandelaar: undefined,
        }),
      );

      await user.type(redenInput(), "fakeReden");
      await user.click(wijzigenButton());
      await sleep();

      const request = httpTestingController.expectOne("/rest/taken/toekennen");
      expect(request.request.body).toEqual(
        expect.objectContaining({ behandelaarId: undefined }),
      );
      request.flush({});
    });

    it("closes the side navigation once the task is assigned", async () => {
      await setup();

      await user.type(redenInput(), "fakeReden");
      await user.click(wijzigenButton());
      await sleep();

      httpTestingController.expectOne("/rest/taken/toekennen").flush({});
      await sleep();

      expect(sideNav.close).toHaveBeenCalledTimes(1);
    });
  });
});
