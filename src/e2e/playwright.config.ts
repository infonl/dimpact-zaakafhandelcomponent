/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { defineConfig, devices } from "@playwright/test";
import { defineBddConfig } from "playwright-bdd";
import { ENV } from "./config/env";

const journeysDirectory = defineBddConfig({
  featuresRoot: "bdd",
  features: "bdd/**/*.feature",
  steps: ["bdd/**/*.steps.ts", "bdd/fixtures.ts"],
  aiFix: { promptAttachment: true },
});

// A recording of a sign in holds a password.
const recordingsOfSignIn = ENV.hasPublicReport ? { trace: "off" as const } : {};

export default defineConfig({
  fullyParallel: true,
  forbidOnly: ENV.runsInCi,
  retries: ENV.runsInCi ? 1 : 0,
  failOnFlakyTests: ENV.runsInCi,
  workers: ENV.runsInCi ? 2 : 4,
  timeout: ENV.timeouts.testMilliseconds,
  expect: { timeout: ENV.timeouts.expectMilliseconds },
  reporter: ENV.runsInCi
    ? [
        ["html", { open: "never" }],
        ["github"],
        ["list"],
        // scripts/github/comment-e2e-result.sh lists the failed scenarios of this report on the pull request
        ["json", { outputFile: "reports/results.json" }],
        // the shards of .github/workflows/run-e2e-on-kind.yml merge these into one report
        ["blob"],
      ]
    : [["html", { open: "never" }], ["list"]],
  use: {
    ...devices["Desktop Chrome"],
    baseURL: ENV.zacUrl,
    locale: "nl-NL",
    timezoneId: "Europe/Amsterdam",
    ...(ENV.hasPublicReport
      ? {
          trace: "on",
          screenshot: "on",
          video: "on",
        }
      : {
          // A flaky scenario fails only in its first attempt, so that attempt needs the trace.
          trace: ENV.runsInCi ? "retain-on-failure" : "on",
          screenshot: "only-on-failure",
          video: "retain-on-failure",
        }),
  },
  projects: [
    {
      name: "setup",
      testDir: "setup",
      testMatch: /.*\.setup\.ts/,
      use: recordingsOfSignIn,
    },
    {
      name: "login",
      testDir: journeysDirectory,
      dependencies: ["setup"],
      grep: /@login/,
      use: recordingsOfSignIn,
    },
    {
      name: "journeys",
      testDir: journeysDirectory,
      dependencies: ["setup"],
      // Live scenarios need the real external systems, which only some targets have.
      grepInvert: ENV.runsLiveScenarios ? /@login/ : /@login|@live-env-only/,
    },
  ],
});
