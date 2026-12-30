/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component } from "@angular/core";
import { render } from "@testing-library/angular";
import { createQueryOptions, fromPartial } from "src/test-helpers";
import { sleep } from "../../../../setupJest";
import { IdentityService } from "../../identity/identity.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { DashboardCard } from "../model/dashboard-card";
import { DashboardCardId } from "../model/dashboard-card-id";
import { DashboardCardType } from "../model/dashboard-card-type";
import { DashboardCardComponent } from "./dashboard-card.component";

const onLoad = jest.fn();

@Component({
  selector: "zac-test-dashboard-card",
  template: "",
})
class TestDashboardCardComponent extends DashboardCardComponent {
  readonly columns = [];

  protected override onLoad() {
    onLoad();
  }
}

describe(DashboardCardComponent.name, () => {
  async function renderCard(signaleringType?: GeneratedType<"Type">) {
    await render(TestDashboardCardComponent, {
      inputs: {
        data: new DashboardCard(
          DashboardCardId.MIJN_TAKEN_NIEUW,
          DashboardCardType.TAKEN,
          signaleringType,
        ),
      },
      providers: [
        {
          provide: IdentityService,
          useValue: fromPartial<IdentityService>({
            readLoggedInUser: () =>
              createQueryOptions(
                fromPartial<GeneratedType<"RestUser">>({
                  username: "fakeUserId",
                }),
              ),
          }),
        },
      ],
    });
    await sleep();
  }

  it("loads its content once when it is shown", async () => {
    await renderCard("TAAK_OP_NAAM");

    expect(onLoad).toHaveBeenCalledTimes(1);
  });
});
