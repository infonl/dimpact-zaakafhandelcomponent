/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { createQueryOptions, fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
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
  let fixture: ComponentFixture<TestDashboardCardComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [TestDashboardCardComponent],
      providers: [
        provideQueryClient(testQueryClient),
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
    }).compileComponents();
  });

  async function createCard(signaleringType?: GeneratedType<"Type">) {
    fixture = TestBed.createComponent(TestDashboardCardComponent);
    fixture.componentRef.setInput(
      "data",
      new DashboardCard(
        DashboardCardId.MIJN_TAKEN_NIEUW,
        DashboardCardType.TAKEN,
        signaleringType,
      ),
    );
    fixture.detectChanges();
    await sleep();
  }

  it("loads its content once when it is shown", async () => {
    await createCard("TAAK_OP_NAAM");

    expect(onLoad).toHaveBeenCalledTimes(1);
  });
});
