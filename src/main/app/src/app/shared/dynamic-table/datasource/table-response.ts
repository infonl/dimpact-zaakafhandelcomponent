/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

export type TableResponse<RESTOBJECT> = {
  data: RESTOBJECT[];
  totalItems: number;
};
