/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { Component } from "@angular/core";
import { MatProgressBar } from "@angular/material/progress-bar";
import { MatSidenavModule } from "@angular/material/sidenav";
import { RouterOutlet } from "@angular/router";
import { BreadcrumbsComponent } from "./core/breadcrumbs/breadcrumbs.component";
import { LoadingComponent } from "./core/loading/loading.component";
import { ToolbarComponent } from "./core/toolbar/toolbar.component";
import { ZoekComponent } from "./zoeken/zoek/zoek.component";

@Component({
  selector: "zac-root",
  templateUrl: "./app.component.html",
  styleUrls: ["./app.component.less"],
  imports: [
    MatProgressBar,
    MatSidenavModule,
    ToolbarComponent,
    BreadcrumbsComponent,
    ZoekComponent,
    LoadingComponent,
    RouterOutlet,
  ],
})
export class AppComponent {}
