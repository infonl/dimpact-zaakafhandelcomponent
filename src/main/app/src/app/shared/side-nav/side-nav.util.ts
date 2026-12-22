/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { MatDrawerMode } from "@angular/material/sidenav";
import { SessionStorageUtil } from "../storage/session-storage.util";
import { MenuMode } from "./side-nav.component";

export class SideNavUtil {
  static getMode(): MatDrawerMode {
    const menuMode = this.load();
    return menuMode === MenuMode.CLOSED || menuMode === MenuMode.OPEN
      ? "side"
      : "over";
  }

  static store(menuMode: MenuMode): void {
    SessionStorageUtil.setItem("menuMode", menuMode);
  }

  static load(): MenuMode {
    return SessionStorageUtil.getItem("menuMode", MenuMode.OPEN);
  }
}
