/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { Component, input } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MatDrawer } from "@angular/material/sidenav";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import { sleep, testQueryClient } from "../../../setupJest";
import { fromPartial } from "../../test-helpers";
import { IdentityService } from "../identity/identity.service";
import { GeneratedType } from "../shared/utils/generated-types";
import { NotitiesComponent } from "./notities.component";

@Component({
  imports: [NotitiesComponent],
  standalone: true,
  template: `<zac-notities
    zaakUuid="fakeZaakUuid"
    [sideNav]="sideNav"
    [notitieRechten]="notitieRechten()"
  ></zac-notities>`,
})
class TestHostComponent {
  readonly sideNav = fromPartial<MatDrawer>({ close: jest.fn() });
  readonly notitieRechten = input<
    GeneratedType<"RestNotitieRechten"> | undefined
  >();
}

const currentUser: GeneratedType<"RestLoggedInUser"> = {
  username: "currentUser",
  naam: "test",
};

describe("NotitiesComponent in a host template", () => {
  async function renderNotities(
    notitieRechten?: GeneratedType<"RestNotitieRechten">,
  ) {
    await render(TestHostComponent, {
      inputs: { notitieRechten },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        testQueryClient.setQueryData(
          testBed.inject(IdentityService).readLoggedInUser().queryKey,
          currentUser,
        );
      },
    });
    await sleep();
    TestBed.inject(HttpTestingController)
      .expectOne("/rest/notities/zaken/fakeZaakUuid")
      .flush([{ id: 1, zaakUUID: "fakeZaakUuid", tekst: "fakeTekst" }]);
    expect(await screen.findByText("fakeTekst")).toBeInTheDocument();
  }

  it("should show the notities of the zaak it is given as a static attribute", async () => {
    await renderNotities();

    expect(screen.getByText("fakeTekst")).toBeInTheDocument();
  });

  it.each`
    str      | wijzigen | expected
    ${""}    | ${true}  | ${true}
    ${"not"} | ${false} | ${false}
  `(
    "should $str show textarea when wijzigen is $wijzigen",
    async ({ wijzigen, expected }) => {
      await renderNotities({
        canLezen: false,
        canWijzigen: wijzigen,
      });

      expect(screen.queryByRole("textbox") !== null).toBe(expected);
    },
  );
});
