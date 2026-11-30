/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { testQueryClient } from "../../../../setupJest";
import { forgetPersistedLoggedInUser } from "./forget-persisted-session";

describe(forgetPersistedLoggedInUser.name, () => {
  it("forgets the logged-in user, and nothing else", () => {
    const loggedInUser = ["/rest/identity/loggedInUser"];
    const fileTypes = ["/rest/configuration/file-types"];
    testQueryClient.setQueryData(loggedInUser, { id: "fakeUserId" });
    testQueryClient.setQueryData(fileTypes, ["pdf"]);

    forgetPersistedLoggedInUser(testQueryClient);

    expect(testQueryClient.getQueryData(loggedInUser)).toBeUndefined();
    expect(testQueryClient.getQueryData(fileTypes)).toEqual(["pdf"]);
  });
});
