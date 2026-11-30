/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import { provideHttpClientTesting } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { testQueryClient } from "../../setupJest";
import { AppComponent } from "./app.component";
import { IdentityService } from "./identity/identity.service";

describe(AppComponent.name, () => {
  let identityService: IdentityService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [
        provideTranslateService(),
        IdentityService,
        provideHttpClient(withXhr(), withInterceptorsFromDi()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
      ],
    });

    identityService = TestBed.inject(IdentityService);
  });

  it("forgets the logged-in user that the session persisted when it starts, so that it reads the user's current roles", () => {
    const loggedInUser = identityService.readLoggedInUser().queryKey;
    testQueryClient.setQueryData(loggedInUser, {
      username: "fakeUsername",
      naam: "fakeNaam",
    });

    TestBed.createComponent(AppComponent).detectChanges();

    expect(testQueryClient.getQueryData(loggedInUser)).toBeUndefined();
  });
});
