/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { GeneratedType } from "../../shared/utils/generated-types";
import { DashboardCardId } from "./dashboard-card-id";
import { DashboardCardType } from "./dashboard-card-type";

export class DashboardCard {
  readonly id: DashboardCardId;
  readonly type: DashboardCardType;
  readonly signaleringType?: GeneratedType<"Type">;

  constructor(
    id: DashboardCardId,
    type: DashboardCardType,
    signaleringType?: GeneratedType<"Type">,
  ) {
    this.id = id;
    this.type = type;
    this.signaleringType = signaleringType;
  }
}

export class SignaleringDashboardCard extends DashboardCard {
  declare readonly signaleringType: GeneratedType<"Type">;

  // eslint-disable-next-line @typescript-eslint/no-useless-constructor -- it makes signaleringType required
  constructor(
    id: DashboardCardId,
    type: DashboardCardType,
    signaleringType: GeneratedType<"Type">,
  ) {
    super(id, type, signaleringType);
  }
}
