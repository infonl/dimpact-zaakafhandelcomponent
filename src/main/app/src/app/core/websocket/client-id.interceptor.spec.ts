/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  HttpClient,
  provideHttpClient,
  withInterceptors,
} from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { clientIdInterceptor } from "./client-id.interceptor";
import { TAB_ID } from "./tab-id";

describe("clientIdInterceptor", () => {
  let httpClient: HttpClient;
  let httpTestingController: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([clientIdInterceptor])),
        provideHttpClientTesting(),
        { provide: TAB_ID, useValue: "fake-tab-id" },
      ],
    });
    httpClient = TestBed.inject(HttpClient);
    httpTestingController = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTestingController.verify());

  it("sends the tab id with a request to ZAC, so that ZAC does not send the change back to this tab", () => {
    httpClient.get("/rest/zaken/zaak/fake-uuid").subscribe();

    const request = httpTestingController.expectOne(
      "/rest/zaken/zaak/fake-uuid",
    );
    expect(request.request.headers.get("X-ZAC-Client-Id")).toBe("fake-tab-id");
    request.flush({});
  });

  it("does not send the tab id to another origin", () => {
    httpClient.get("https://example.com/feed").subscribe();

    const request = httpTestingController.expectOne("https://example.com/feed");
    expect(request.request.headers.has("X-ZAC-Client-Id")).toBe(false);
    request.flush({});
  });
});
