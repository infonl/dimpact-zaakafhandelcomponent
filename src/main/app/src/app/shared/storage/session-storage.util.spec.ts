/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TestBed } from "@angular/core/testing";
import { SessionStorageUtil } from "./session-storage.util";
const localStorageMock = (() => {
  let store: Record<string, unknown> = {};

  return {
    getItem(key: string) {
      return store[key] || null;
    },
    setItem(key: string, value: unknown) {
      store[key] = String(value);
    },
    removeItem(key: string) {
      delete store[key];
    },
    clear() {
      store = {};
    },
  };
})();

describe("SessionStorageService", () => {
  beforeEach(() => {
    Object.defineProperty(window, "sessionStorage", {
      value: localStorageMock,
    });
    TestBed.configureTestingModule({
      providers: [SessionStorageUtil],
    }).compileComponents();
    TestBed.inject(SessionStorageUtil);
  });

  afterEach(() => {
    SessionStorageUtil.clearSessionStorage();
  });

  it("should return a gebruikersnaam with naam Jaap", () => {
    const gebruiker = { gebruikersnaam: "Jaap" };
    const gebruikerJSON = JSON.stringify(gebruiker);

    const getItemSpy = jest.spyOn(window.sessionStorage, "getItem");

    SessionStorageUtil.setItem("gebruikersnaam", gebruikerJSON);

    expect(SessionStorageUtil.getItem("gebruikersnaam")).toEqual(gebruikerJSON);
    expect(getItemSpy).toHaveBeenCalled();
  });

  it("key value v should be equal to v", () => {
    expect(SessionStorageUtil.getItem("k", "v")).toEqual("v");
  });

  it("should return Jaap", () => {
    const naam = SessionStorageUtil.setItem("gebruikersnaam", "Jaap");
    expect(naam).toBe("Jaap");
  });

  it("should return a copy of the default, not the default itself", () => {
    const defaults = { page: 0 };

    const item = SessionStorageUtil.getItem("key", defaults);

    expect(item).toEqual(defaults);
    expect(item).not.toBe(defaults);
  });

  it("should return and store a falsy default when nothing is stored", () => {
    expect(SessionStorageUtil.getItem("columns", "")).toBe("");
    expect(SessionStorageUtil.getItem("columns")).toBe("");
  });

  // session storage word momenteel niet leeggegooid. Echter, in de afterAll() gebeurt dit wel
  it("should call clear", () => {
    jest.spyOn(sessionStorage, "clear");
    SessionStorageUtil.setItem("testWaarde", "waarde");
    SessionStorageUtil.clearSessionStorage();
    expect(sessionStorage.clear).toHaveBeenCalled();
    expect(SessionStorageUtil.getItem("testWaarde")).toBe(null);
  });
});
