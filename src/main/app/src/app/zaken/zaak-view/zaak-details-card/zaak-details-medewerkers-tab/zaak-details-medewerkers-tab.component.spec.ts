/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TestBed } from "@angular/core/testing";
import { MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { createMutationOptions, fromPartial } from "src/test-helpers";
import { testQueryClient } from "../../../../../../setupJest";
import { IdentityService } from "../../../../identity/identity.service";
import { DialogWrite } from "../../../../shared/dialog/dialog-write";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import { ZaakDialogService } from "../../../zaak-dialog.service";
import { ZakenService } from "../../../zaken.service";
import { ZaakDetailsMedewerkersTabComponent } from "./zaak-details-medewerkers-tab.component";

describe(ZaakDetailsMedewerkersTabComponent.name, () => {
  const user = userEvent.setup();

  const zaakUuid = "fake-zaak-uuid";
  const detachLabel =
    "actie.zaakspecifiek-geautoriseerde-medewerker.ontkoppelen";

  const behandelaar: GeneratedType<"RestGeautoriseerdeMedewerker"> = {
    id: "fake-behandelaar-id",
    naam: "Anna de Vries",
    roltype: "Behandelaar",
    isDetachable: false,
  };
  const addedMedewerker: GeneratedType<"RestGeautoriseerdeMedewerker"> = {
    id: "fake-medewerker-id",
    naam: "Emma Jansen",
    roltype: "Zaakspecifiek geautoriseerde medewerker",
    isDetachable: true,
  };

  const renderTab = async (
    medewerkers: GeneratedType<"RestGeautoriseerdeMedewerker">[],
    canDetach = false,
    loggedInUserId: string | null = "fake-logged-in-user-id",
  ) => {
    const openDetach = jest
      .fn()
      .mockReturnValue(
        fromPartial<MatDialogRef<unknown>>({ afterClosed: () => of(false) }),
      );
    const deleteMedewerkerMutation = createMutationOptions<
      void,
      { medewerkerId: string; reden: string }
    >(undefined);
    await render(ZaakDetailsMedewerkersTabComponent, {
      inputs: { zaakUuid, canDetach },
      providers: [
        provideTranslateService(),
        {
          provide: ZaakDialogService,
          useValue: {
            openDetachZaakspecifiekGeautoriseerdeMedewerker: openDetach,
          },
        },
      ],
      configureTestBed: (testBed) => {
        const zakenService = testBed.inject(ZakenService);
        jest
          .spyOn(zakenService, "deleteZaakspecifiekGeautoriseerdeMedewerker")
          .mockReturnValue(deleteMedewerkerMutation as never);
        testQueryClient.setQueryData(
          zakenService.listGeautoriseerdeMedewerkersQuery(zaakUuid).queryKey,
          medewerkers,
        );
        if (loggedInUserId) {
          testQueryClient.setQueryData(
            testBed.inject(IdentityService).readLoggedInUser().queryKey,
            fromPartial<GeneratedType<"RestLoggedInUser">>({
              username: loggedInUserId,
            }),
          );
        }
      },
    });
    return { openDetach, deleteMedewerkerMutation };
  };

  async function detachWithReden(openDetach: jest.Mock, reden: string) {
    await user.click(screen.getByRole("button", { name: detachLabel }));
    const [naam, write] = openDetach.mock.calls[0] as [
      string,
      DialogWrite<string>,
    ];
    await write.mutateAsync(reden);
    return { naam };
  }

  it("shows each medewerker with access to the zaak together with their rol, in the order the backend sorted them", async () => {
    await renderTab([behandelaar, addedMedewerker]);

    const rows = screen.getAllByRole("row").slice(1);
    expect(
      rows.map((row) => row.textContent.replace(/\s+/g, " ").trim()),
    ).toEqual([
      "Anna de Vries Behandelaar",
      "Emma Jansen Zaakspecifiek geautoriseerde medewerker",
    ]);
  });

  it("labels the columns with the naam and the rol", async () => {
    await renderTab([]);

    expect(
      screen.getByRole("columnheader", { name: "naam" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("columnheader", { name: "rol" }),
    ).toBeInTheDocument();
  });

  it("tells the user that no medewerkers were found when nobody holds a rol on the zaak", async () => {
    await renderTab([]);

    expect(
      screen.getByRole("cell", { name: "msg.geen.gegevens.gevonden" }),
    ).toBeInTheDocument();
  });

  it("shows a placeholder for a medewerker whose name is unknown", async () => {
    await renderTab([
      { id: "fake-behandelaar-id", naam: null, roltype: "Behandelaar" },
    ]);

    expect(screen.getByRole("cell", { name: "-" })).toBeInTheDocument();
  });

  it("offers detaching only for the medewerkers the backend marks as detachable", async () => {
    await renderTab([behandelaar, addedMedewerker], true);

    const detachButtons = screen.getAllByRole("button", {
      name: detachLabel,
    });
    expect(detachButtons).toHaveLength(1);
    expect(
      within(screen.getAllByRole("row")[2]).getByRole("button", {
        name: detachLabel,
      }),
    ).toBe(detachButtons[0]);
  });

  it("offers no detaching until the logged-in user is known, so detaching yourself can never refresh the zaak", async () => {
    await renderTab([addedMedewerker], true, null);

    expect(
      screen.queryByRole("button", { name: detachLabel }),
    ).not.toBeInTheDocument();
  });

  it("offers no detaching to a user who may not change the zaak", async () => {
    await renderTab([behandelaar, addedMedewerker], false);

    expect(
      screen.queryByRole("button", { name: detachLabel }),
    ).not.toBeInTheDocument();
  });

  it("asks for a reden and detaches the medewerker with it", async () => {
    const { openDetach, deleteMedewerkerMutation } = await renderTab(
      [addedMedewerker],
      true,
    );

    const { naam } = await detachWithReden(openDetach, "fake-reden");

    expect(naam).toBe("Emma Jansen");
    expect(
      TestBed.inject(ZakenService).deleteZaakspecifiekGeautoriseerdeMedewerker,
    ).toHaveBeenCalledWith(zaakUuid);
    expect(deleteMedewerkerMutation.mutationFn).toHaveBeenCalledWith(
      {
        medewerkerId: "fake-medewerker-id",
        medewerkerNaam: "Emma Jansen",
        reden: "fake-reden",
        isLoggedInUser: false,
      },
      expect.anything(),
    );
  });

  it("tells the detachment that the user detaches themselves, since they may no longer see the zaak", async () => {
    const { openDetach, deleteMedewerkerMutation } = await renderTab(
      [addedMedewerker],
      true,
      "fake-medewerker-id",
    );

    await detachWithReden(openDetach, "fake-reden");

    expect(deleteMedewerkerMutation.mutationFn).toHaveBeenCalledWith(
      expect.objectContaining({ isLoggedInUser: true }),
      expect.anything(),
    );
  });
});
