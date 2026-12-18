/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, signal } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { MatSidenavContainer } from "@angular/material/sidenav";
import { createQueryOptions, fromPartial } from "src/test-helpers";
import { sleep } from "../../../../setupJest";
import { ConfiguratieService } from "../../configuratie/configuratie.service";
import { UtilService } from "../../core/service/util.service";
import { HeaderMenuItem } from "../../shared/side-nav/menu-item/header-menu-item";
import { LinkMenuItem } from "../../shared/side-nav/menu-item/link-menu-item";
import { MenuItem } from "../../shared/side-nav/menu-item/menu-item";
import { AdminComponent } from "./admin.component";

@Component({
  template: "",
  standalone: true,
})
class TestAdminComponent extends AdminComponent {
  readonly sideNavContainer = signal(
    fromPartial<MatSidenavContainer>({
      updateContentMargins: jest.fn(),
    }),
  );

  callSetupMenu(title: string): void {
    this.setupMenu(title);
  }

  get testMenu(): MenuItem[] {
    return this.menu();
  }

  get testActiveMenu(): string | null {
    return this.activeMenu();
  }
}

async function createComponent(bpmnModelerEnabled: boolean) {
  await TestBed.configureTestingModule({
    imports: [TestAdminComponent],
    providers: [
      { provide: UtilService, useValue: {} },
      {
        provide: ConfiguratieService,
        useValue: fromPartial<ConfiguratieService>({
          readBpmnModelerEnabled: () => ({
            ...createQueryOptions(bpmnModelerEnabled),
            queryKey: ["bpmnModelerEnabled"],
          }),
        }),
      },
    ],
  }).compileComponents();

  const fixture: ComponentFixture<TestAdminComponent> =
    TestBed.createComponent(TestAdminComponent);
  fixture.detectChanges();
  await sleep();
  return fixture.componentInstance;
}

function menuLinkTitles(menu: MenuItem[]) {
  return menu
    .filter((item) => item instanceof LinkMenuItem)
    .map((item) => item.title);
}

describe(AdminComponent.name, () => {
  let component: TestAdminComponent;

  beforeEach(async () => {
    component = await createComponent(false);
  });

  it("should set activeMenu to the provided title on setupMenu", () => {
    component.callSetupMenu("title.parameters");
    expect(component.testActiveMenu).toBe("title.parameters");
  });

  it("should populate menu with a header item followed by link items", () => {
    component.callSetupMenu("title.mailtemplates");
    expect(component.testMenu[0]).toBeInstanceOf(HeaderMenuItem);
    expect(
      component.testMenu.slice(1).every((i) => i instanceof LinkMenuItem),
    ).toBe(true);
  });

  it("should mark the active menu link as activated", () => {
    component.callSetupMenu("title.mailtemplates");
    const activeLinks = component.testMenu.filter(
      (i) => i instanceof LinkMenuItem && (i as LinkMenuItem).activated,
    );
    expect(activeLinks).toHaveLength(1);
    expect((activeLinks[0] as LinkMenuItem).title).toBe("title.mailtemplates");
  });
});

describe(`${AdminComponent.name} with the BPMN modeler feature flag`, () => {
  it("should show the BPMN modeler (POC) in the menu when the feature flag is on", async () => {
    const component = await createComponent(true);

    component.callSetupMenu("title.parameters");

    expect(menuLinkTitles(component.testMenu)).toContain(
      "title.bpmn-modeler-poc",
    );
  });

  it("should leave the BPMN modeler (POC) out of the menu when the feature flag is off", async () => {
    const component = await createComponent(false);

    component.callSetupMenu("title.parameters");

    expect(menuLinkTitles(component.testMenu)).not.toContain(
      "title.bpmn-modeler-poc",
    );
    expect(menuLinkTitles(component.testMenu)).toContain(
      "title.bpmn-procesdefinities",
    );
  });
});
