/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, signal } from "@angular/core";
import { MatDrawerMode, MatSidenavContainer } from "@angular/material/sidenav";
import { render, waitFor } from "@testing-library/angular";
import { Subscription } from "rxjs";
import { fromPartial } from "src/test-helpers";
import { ViewComponent } from "./view-component";

@Component({
  standalone: true,
  template: "",
})
class TestViewComponent extends ViewComponent {
  readonly updateContentMarginsMock = jest.fn();

  readonly sideNavContainer = signal(
    fromPartial<MatSidenavContainer>({
      updateContentMargins: this.updateContentMarginsMock,
    }),
  );

  public constructor() {
    super();
  }

  get mode(): MatDrawerMode {
    return this.sideNavMode();
  }

  triggerModeChange(mode: string): void {
    this.menuModeChanged(mode);
  }

  addSubscription(sub: Subscription): void {
    this.subscriptions$.push(sub);
  }
}

const renderView = async () => {
  const { fixture } = await render(TestViewComponent);
  return { fixture, component: fixture.componentInstance };
};

describe(ViewComponent.name, () => {
  it("should update sideNavMode when mode changes", async () => {
    const { component } = await renderView();

    component.triggerModeChange("over");

    expect(component.mode).toBe("over");
  });

  it("should call updateContentMargins after mode change", async () => {
    const { component } = await renderView();

    component.triggerModeChange("over");
    expect(component.updateContentMarginsMock).not.toHaveBeenCalled();

    await waitFor(() =>
      expect(component.updateContentMarginsMock).toHaveBeenCalled(),
    );
  });

  it("should unsubscribe all subscriptions on destroy", async () => {
    const { component, fixture } = await renderView();
    const subscription = new Subscription();
    jest.spyOn(subscription, "unsubscribe");
    component.addSubscription(subscription);

    fixture.destroy();

    expect(subscription.unsubscribe).toHaveBeenCalled();
  });
});
