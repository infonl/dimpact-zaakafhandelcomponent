/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ENV } from "../../config/env";

// ZAC answers a write, such as the creation of a zaak, only after several calls to Open Zaak. On a CI runner that
// runs two journeys at once this takes 7 seconds and more, which is too close to the timeout of an assertion.
const WRITE_TIMEOUT_ON_KIND_MILLISECONDS = 30_000;

/** How long the screen may take to show the result of a write to ZAC. */
export const WRITE_TIMEOUT_MILLISECONDS = Math.max(
  WRITE_TIMEOUT_ON_KIND_MILLISECONDS,
  ENV.timeouts.expectMilliseconds,
);
