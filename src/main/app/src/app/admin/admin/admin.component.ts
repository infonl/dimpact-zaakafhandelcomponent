/*
 * SPDX-FileCopyrightText: 2022 - 2024-2025 Dimpact, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component, computed, inject, signal } from "@angular/core";
import { injectQuery } from "@tanstack/angular-query-experimental";
import { ConfiguratieService } from "../../configuratie/configuratie.service";
import { UtilService } from "../../core/service/util.service";
import { ViewComponent } from "../../shared/abstract-view/view-component";
import { HeaderMenuItem } from "../../shared/side-nav/menu-item/header-menu-item";
import { LinkMenuItem } from "../../shared/side-nav/menu-item/link-menu-item";
import { MenuItem } from "../../shared/side-nav/menu-item/menu-item";

@Component({
  template: "",
  standalone: true,
})
export abstract class AdminComponent extends ViewComponent {
  readonly utilService = inject(UtilService);
  readonly configuratieService = inject(ConfiguratieService);

  private readonly bpmnModelerEnabledQuery = injectQuery(() =>
    this.configuratieService.readBpmnModelerEnabled(),
  );

  protected readonly activeMenu = signal<string | null>(null);
  protected readonly menu = computed(() => {
    const activeMenu = this.activeMenu();
    return activeMenu === null ? [] : this.menuItems(activeMenu);
  });

  protected setupMenu(title: string) {
    this.activeMenu.set(title);
  }

  private menuItems(activeMenu: string): MenuItem[] {
    const menuLink = (title: string, url: string, icon: string) => {
      const menuItem = new LinkMenuItem(title, url, icon);
      menuItem.activated = activeMenu === title;
      return menuItem;
    };
    const bpmnModelerLink =
      this.bpmnModelerEnabledQuery.data() === true
        ? [
            menuLink(
              "title.bpmn-modeler-poc",
              "/admin/bpmn-modeler-poc",
              "draw",
            ),
          ]
        : [];
    return [
      new HeaderMenuItem("actie.admin"),
      menuLink(
        "title.signaleringen.settings.groep",
        "/admin/groepen",
        "notifications_active",
      ),
      menuLink(
        "title.referentietabellen",
        "/admin/referentietabellen",
        "schema",
      ),
      menuLink("title.mailtemplates", "/admin/mailtemplates", "mail"),
      menuLink("title.parameters", "/admin/parameters", "tune"),
      menuLink(
        "title.bpmn-procesdefinities",
        "/admin/bpmn-procesdefinities",
        "design_services",
      ),
      ...bpmnModelerLink,
      menuLink("title.inrichtingscheck", "/admin/check", "health_and_safety"),
    ];
  }
}
