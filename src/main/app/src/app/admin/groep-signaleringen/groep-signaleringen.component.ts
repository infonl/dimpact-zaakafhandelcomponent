/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  Component,
  effect,
  inject,
  OnInit,
  signal,
  viewChild,
} from "@angular/core";
import { MatCardModule } from "@angular/material/card";
import { MatCheckboxModule } from "@angular/material/checkbox";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatSelectModule } from "@angular/material/select";
import {
  MatSidenavContainer,
  MatSidenavModule,
} from "@angular/material/sidenav";
import { MatTableDataSource, MatTableModule } from "@angular/material/table";
import { TranslatePipe } from "@ngx-translate/core";
import {
  injectMutation,
  injectQuery,
} from "@tanstack/angular-query-experimental";
import { IdentityService } from "../../identity/identity.service";
import { TypedMatCellDefDirective } from "../../shared/directives/typed-mat-cell-def.directive";
import { I18nKeyPipe } from "../../shared/pipes/i18n-key.pipe";
import { SideNavComponent } from "../../shared/side-nav/side-nav.component";
import { GeneratedType } from "../../shared/utils/generated-types";
import { AdminComponent } from "../admin/admin.component";
import { SignaleringenSettingsBeheerService } from "../signaleringen-settings-beheer.service";

@Component({
  imports: [
    I18nKeyPipe,
    MatSidenavModule,
    MatCardModule,
    MatFormFieldModule,
    MatSelectModule,
    MatTableModule,
    TypedMatCellDefDirective,
    MatCheckboxModule,
    SideNavComponent,
    TranslatePipe,
  ],
  standalone: true,
  templateUrl: "./groep-signaleringen.component.html",
  styleUrl: "./groep-signaleringen.component.less",
})
export class GroepSignaleringenComponent
  extends AdminComponent
  implements OnInit
{
  private readonly signaleringenSettingsBeheerService = inject(
    SignaleringenSettingsBeheerService,
  );

  private readonly identityService = inject(IdentityService);

  protected readonly sideNavContainer =
    viewChild.required<MatSidenavContainer>("sideNavContainer");

  protected readonly groepId = signal<string | undefined>(undefined);
  protected columns: string[] = ["subjecttype", "type", "dashboard", "mail"];
  protected readonly settingPerColumn: Record<
    string,
    "isDashboardEnabled" | "isMailEnabled"
  > = {
    dashboard: "isDashboardEnabled",
    mail: "isMailEnabled",
  };
  protected dataSource = new MatTableDataSource<
    GeneratedType<"RestSignaleringInstellingen">
  >();

  protected readonly groepenQuery = injectQuery(() =>
    this.identityService.listGroups(),
  );

  protected readonly instellingenQuery = injectQuery(() => {
    const groepId = this.groepId();
    return {
      ...this.signaleringenSettingsBeheerService.list(groepId ?? ""),
      enabled: groepId !== undefined,
    };
  });

  private readonly putInstellingenMutation = injectMutation(() =>
    this.signaleringenSettingsBeheerService.put(this.groepId() ?? ""),
  );

  constructor() {
    super();

    effect(() => {
      this.dataSource.data = this.instellingenQuery.data() ?? [];
    });
  }

  ngOnInit(): void {
    this.setupMenu("title.signaleringen.settings.groep");
  }

  protected laadSignaleringSettings(groep: GeneratedType<"RestGroup">): void {
    this.groepId.set(groep.id);
  }

  protected changed(
    row: GeneratedType<"RestSignaleringInstellingen">,
    column: string,
    checked: boolean,
  ): void {
    const groepId = this.groepId();
    const setting = this.settingPerColumn[column];
    if (!groepId || !setting) return;
    row[setting] = checked;
    this.putInstellingenMutation.mutate(row);
  }
}
