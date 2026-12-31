/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { GeneratedType } from "../utils/generated-types";

export type WerklijstZoekParameter =
  `${GeneratedType<"Werklijst">}_LIJSTPARAMETERS`;

export class SessionStorageUtil {
  static getItem(key: string): unknown;
  static getItem<T>(key: string, defaultValue: T): T;
  static getItem<T>(key: string, defaultValue?: T): T | null {
    let item = JSON.parse(String(sessionStorage.getItem(key))) as T | null;
    if (item === null && defaultValue !== undefined) {
      item = JSON.parse(JSON.stringify(defaultValue)) as T;
      this.setItem(key, item);
    }
    return item;
  }

  static setItem<ANY>(key: string, value: ANY) {
    sessionStorage.setItem(key, JSON.stringify(value));
    return value;
  }

  static removeItem(key: string) {
    sessionStorage.removeItem(key);
  }

  static clearSessionStorage() {
    sessionStorage.clear();
  }
}
