/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import { fromPartial } from "src/test-helpers";
import { testQueryClient } from "../../../setupJest";
import { GeneratedType } from "../shared/utils/generated-types";
import { IdentityComponent } from "./identity.component";
import { IdentityService } from "./identity.service";

const makeLoggedInUser = (
  fields: Partial<GeneratedType<"RestLoggedInUser">> = {},
): GeneratedType<"RestLoggedInUser"> =>
  fromPartial<GeneratedType<"RestLoggedInUser">>({
    username: "user-1",
    naam: "Test User",
    groupIds: [],
    functionalRoles: [],
    applicationRoles: {},
    ...fields,
  });

describe(IdentityComponent.name, () => {
  const setup = (user: GeneratedType<"RestLoggedInUser">) =>
    render(IdentityComponent, {
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        testQueryClient.setQueryData(
          testBed.inject(IdentityService).readLoggedInUser().queryKey,
          user,
        );
      },
    });

  const cardTitles = () =>
    screen
      .getAllByText(/./, { selector: "mat-card-title" })
      .map((title) => title.textContent);

  const listItems = (selector = "mat-list-item *") =>
    screen
      .queryAllByText(/./, { selector })
      .map((listItem) => listItem.textContent);

  it("renders the Groepen card with one list item per group", async () => {
    await setup(makeLoggedInUser({ groupIds: ["groep-a", "groep-b"] }));

    expect(cardTitles()[0]).toBe("Groepen");
    expect(listItems("mat-card:nth-of-type(1) mat-list-item *")).toEqual([
      "groep-a",
      "groep-b",
    ]);
  });

  it("renders the Rollen card with one list item per role", async () => {
    await setup(
      makeLoggedInUser({ functionalRoles: ["rol-1", "rol-2", "rol-3"] }),
    );

    expect(cardTitles()[1]).toBe("Rollen");
    expect(listItems("mat-card:nth-of-type(2) mat-list-item *")).toEqual([
      "rol-1",
      "rol-2",
      "rol-3",
    ]);
  });

  it("renders an empty Groepen card when groupIds is null", async () => {
    await setup(makeLoggedInUser({ groupIds: null }));

    expect(cardTitles()[0]).toBe("Groepen");
    expect(listItems()).toHaveLength(0);
  });

  it("renders an empty Rollen card when functionalRoles is null", async () => {
    await setup(makeLoggedInUser({ functionalRoles: null }));

    expect(cardTitles()[1]).toBe("Rollen");
    expect(listItems()).toHaveLength(0);
  });

  it("renders one card per zaaktype under Rollen per zaaktype", async () => {
    await setup(
      makeLoggedInUser({
        applicationRoles: {
          "zaaktype-A": [],
          "zaaktype-B": [],
        },
      }),
    );

    expect(cardTitles().slice(2)).toEqual(["zaaktype-A", "zaaktype-B"]);
  });

  it("renders no zaaktype cards when applicationRoles is empty", async () => {
    await setup(makeLoggedInUser({ applicationRoles: {} }));

    expect(cardTitles()).toEqual(["Groepen", "Rollen"]);
  });

  it("renders no zaaktype cards when applicationRoles is null", async () => {
    await setup(makeLoggedInUser({ applicationRoles: null }));

    expect(cardTitles()).toEqual(["Groepen", "Rollen"]);
  });

  it("renders the h1 heading for Rollen per zaaktype", async () => {
    await setup(makeLoggedInUser());

    expect(
      screen.getByRole("heading", { level: 1, name: "Rollen per zaaktype" }),
    ).toBeInTheDocument();
  });

  it("renders group code elements inside the Groepen list", async () => {
    await setup(makeLoggedInUser({ groupIds: ["my-group"] }));

    expect(
      screen.getByText("my-group", { selector: "code" }),
    ).toBeInTheDocument();
  });

  it("renders role code elements inside the Rollen list", async () => {
    await setup(makeLoggedInUser({ functionalRoles: ["ROLE_ADMIN"] }));

    expect(
      screen.getByText("ROLE_ADMIN", { selector: "code" }),
    ).toBeInTheDocument();
  });
});
