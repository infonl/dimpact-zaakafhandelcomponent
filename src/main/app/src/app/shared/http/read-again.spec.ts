/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { readAgainOnRequest } from "./read-again";

describe(readAgainOnRequest.name, () => {
  it("reads the query again, because the user asked for it", async () => {
    const refetch = jest.fn().mockResolvedValue("fakeResult");

    await expect(readAgainOnRequest({ refetch })).resolves.toBe("fakeResult");
    expect(refetch).toHaveBeenCalledTimes(1);
  });
});
