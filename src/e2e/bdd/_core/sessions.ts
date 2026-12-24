/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { expect, type Page, type TestInfo } from "@playwright/test";
import path from "node:path";
import { ENV } from "../../config/env";
import { ROLES, type Account, type Role } from "../../config/targets/target";
import { dashboard } from "../screens/header";
import { signIn } from "../screens/keycloak";

const SESSIONS_DIRECTORY = path.resolve(__dirname, "../../.auth");

export const SIGNED_OUT = { cookies: [], origins: [] };

export function isRole(name: string): name is Role {
  return ROLES.some((role) => role === name);
}

/** The role of a scenario is its role tag. A scenario without a role tag runs signed out. */
export function roleOfTags(tags: string[]): Role | undefined {
  const roles = ROLES.filter((role) => tags.includes(`@${role}`));
  if (roles.length > 1) {
    throw new Error(
      `A scenario runs as one role, but it has the role tags ${roles.map((role) => `@${role}`).join(" and ")}.`,
    );
  }
  return roles[0];
}

/** The account of the role in the target. Skips the test when the target has no account for the role. */
export function accountOrSkip(role: Role, testInfo: TestInfo) {
  const account = ENV.accounts[role];
  testInfo.skip(
    !account,
    `The target "${ENV.target}" has no account for the role ${role}.`,
  );
  // skip() ends the test when the target has no account, so there is one from here on.
  return account as Account;
}

/**
 * The file with the signed-in session of the role, which `saveSessionOf` wrote. The file belongs to the target, so a
 * run against another target never reuses it. Skips the test when the target has no account for the role.
 */
export function sessionOf(role: Role, testInfo: TestInfo) {
  accountOrSkip(role, testInfo);
  return path.join(SESSIONS_DIRECTORY, ENV.target, `${role}.json`);
}

/** A probe that gets no answer within this time is dropped and repeated, so that one stalled connection costs little. */
const ZAC_PROBE_TIMEOUT_MILLISECONDS = 5_000;

/**
 * Waits until ZAC answers without a server error. ZAC of a shared environment can be unreachable for a moment, for
 * example while it restarts or before the firewall rule of the runner is in effect. Then the connection is refused or
 * gets no answer at all. Every probe has its own short timeout, so that a stalled connection does not use up the whole
 * wait. Reading the start page is safe to repeat.
 */
export async function waitUntilZacIsReachable(page: Page) {
  // expect.poll does not retry when the request itself fails, such as on a refused connection.
  await expect(async () => {
    const response = await page.request.get("/", {
      maxRedirects: 0,
      timeout: ZAC_PROBE_TIMEOUT_MILLISECONDS,
    });
    expect(response.status(), "ZAC does not answer").toBeLessThan(500);
  }).toPass({
    intervals: [1_000, 2_000, 5_000],
    timeout: ENV.timeouts.testMilliseconds / 2,
  });
}

/** Signs in as the role and saves the session, which the scenarios of the role then reuse. */
export async function saveSessionOf(
  role: Role,
  page: Page,
  testInfo: TestInfo,
) {
  const account = accountOrSkip(role, testInfo);
  await waitUntilZacIsReachable(page);
  await page.goto("/");
  await signIn(page, account);
  await expect(dashboard(page)).toBeVisible();
  await page.context().storageState({ path: sessionOf(role, testInfo) });
}
