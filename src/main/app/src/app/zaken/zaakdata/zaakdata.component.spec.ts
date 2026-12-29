/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Clipboard } from "@angular/cdk/clipboard";
import { TestBed } from "@angular/core/testing";
import { MatDrawer } from "@angular/material/sidenav";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZakenService } from "../zaken.service";
import { ZaakdataComponent } from "./zaakdata.component";

const makeZaak = (
  fields: Partial<GeneratedType<"RestZaak">> = {},
): GeneratedType<"RestZaak"> =>
  fromPartial<GeneratedType<"RestZaak">>({
    uuid: "zaak-uuid-1",
    zaakdata: { field1: "value1" },
    ...fields,
  });

describe(ZaakdataComponent.name, () => {
  const setup = async (zaak: GeneratedType<"RestZaak"> = makeZaak()) => {
    const sideNav = fromPartial<MatDrawer>({ close: jest.fn() });
    const { rerender } = await render(ZaakdataComponent, {
      inputs: { zaak, sideNav },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) =>
        testQueryClient.setQueryData(
          testBed.inject(ZakenService).listProcesVariabelen().queryKey,
          [],
        ),
    });
    const reload = (reloadedZaak: GeneratedType<"RestZaak">) =>
      rerender({ inputs: { zaak: reloadedZaak }, partialUpdate: true });
    return { reload, sideNav, user: userEvent.setup() };
  };

  it("shows bekijken title", async () => {
    await setup();
    expect(
      screen.getByRole("heading", {
        level: 3,
        name: "actie.zaakdata.bekijken",
      }),
    ).toBeInTheDocument();
  });

  it("shows archief title when the zaakdata is archived", async () => {
    await setup(makeZaak({ isZaakdataGearchiveerd: true }));
    expect(
      screen.getByRole("heading", { level: 3, name: "actie.zaakdata.archief" }),
    ).toBeInTheDocument();
  });

  it("shows the archief toelichting when the zaakdata is archived", async () => {
    await setup(makeZaak({ isZaakdataGearchiveerd: true }));

    expect(
      screen.getByText("msg.zaakdata.archief.toelichting"),
    ).toBeInTheDocument();
  });

  it("does not show the archief toelichting when the zaakdata is not archived", async () => {
    await setup();

    expect(
      screen.queryByText("msg.zaakdata.archief.toelichting"),
    ).not.toBeInTheDocument();
  });

  it("calls sideNav close when close button is clicked", async () => {
    const { sideNav, user } = await setup();
    await user.click(screen.getByText("close"));
    expect(sideNav.close).toHaveBeenCalled();
  });

  it("has no save/cancel buttons", async () => {
    await setup();
    const buttons = screen.getAllByRole("button", {
      name: /^(?!action.copy-text)/,
    });
    expect(buttons).toHaveLength(1);
    expect(buttons[0]).toHaveAccessibleName("actie.sluiten");
  });

  describe("when the zaak reloads while the panel is open", () => {
    it("shows the new value of a field the panel already shows", async () => {
      const { reload } = await setup(
        makeZaak({ zaakdata: { zaakBehandelaar: "user1" } }),
      );

      await reload(makeZaak({ zaakdata: { zaakBehandelaar: "user2" } }));

      expect(
        screen.getByRole("textbox", { name: /zaakBehandelaar/ }),
      ).toHaveValue("user2");
    });

    it("shows a field the reloaded zaak adds", async () => {
      const { reload } = await setup(
        makeZaak({ zaakdata: { zaakGroep: "group1" } }),
      );

      await reload(
        makeZaak({
          zaakdata: { zaakGroep: "group1", zaakBehandelaar: "user1" },
        }),
      );

      expect(
        screen.getByRole("textbox", { name: /zaakBehandelaar/ }),
      ).toHaveValue("user1");
    });

    it("no longer shows a field the reloaded zaak removes", async () => {
      const { reload } = await setup(
        makeZaak({
          zaakdata: { zaakGroep: "group1", zaakBehandelaar: "user1" },
        }),
      );

      await reload(makeZaak({ zaakdata: { zaakGroep: "group1" } }));

      expect(
        screen.queryByRole("textbox", { name: /zaakBehandelaar/ }),
      ).not.toBeInTheDocument();
    });
  });

  describe("clipboard copy icons", () => {
    it("copies the field name to clipboard when icon is clicked", async () => {
      const { user } = await setup(
        makeZaak({ zaakdata: { myField: "someValue" } }),
      );
      const clipboard = TestBed.inject(Clipboard);
      jest.spyOn(clipboard, "copy");
      await user.click(
        screen.getByRole("button", { name: "action.copy-text: myField" }),
      );
      expect(clipboard.copy).toHaveBeenCalledWith("myField");
    });

    it("applies copy-icon--sm class only when control value is null/undefined/empty string", async () => {
      await setup(
        makeZaak({
          zaakdata: { emptyField: "", filledField: "hello", zeroField: 0 },
        }),
      );
      const [emptyFieldIcon, filledFieldIcon, zeroFieldIcon] =
        screen.getAllByText("content_copy");
      expect(emptyFieldIcon).toHaveClass("copy-icon--sm");
      expect(filledFieldIcon).not.toHaveClass("copy-icon--sm");
      expect(zeroFieldIcon).not.toHaveClass("copy-icon--sm");
    });
  });
});
