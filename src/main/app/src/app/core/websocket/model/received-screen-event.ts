/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { GeneratedType } from "../../../shared/utils/generated-types";

/** A screen event as the server sends it: `byYou` is set when the user of this tab caused it. */
export type ReceivedScreenEvent = GeneratedType<"ScreenEvent"> & {
  byYou?: boolean;
};
