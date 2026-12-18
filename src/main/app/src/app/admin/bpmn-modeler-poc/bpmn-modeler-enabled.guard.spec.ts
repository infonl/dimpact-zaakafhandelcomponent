/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TestBed } from "@angular/core/testing";
import { provideRouter, Router, UrlTree } from "@angular/router";
import {
  QueryClient,
  queryOptions,
} from "@tanstack/angular-query-experimental";
import { fromPartial } from "src/test-helpers";
import { ConfiguratieService } from "../../configuratie/configuratie.service";
import { bpmnModelerEnabledGuard } from "./bpmn-modeler-enabled.guard";

function runGuard(bpmnModelerEnabled: boolean) {
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      QueryClient,
      {
        provide: ConfiguratieService,
        useValue: fromPartial<ConfiguratieService>({
          readBpmnModelerEnabled: () =>
            queryOptions({
              queryKey: ["bpmnModelerEnabled"],
              queryFn: () => Promise.resolve(bpmnModelerEnabled),
            }),
        }),
      },
    ],
  });
  return TestBed.runInInjectionContext(() =>
    bpmnModelerEnabledGuard(fromPartial({}), [], fromPartial({})),
  );
}

describe("bpmnModelerEnabledGuard", () => {
  it("should open the BPMN modeler when the feature flag is on", async () => {
    expect(await runGuard(true)).toBe(true);
  });

  it("should send a user to the admin start page when the feature flag is off, so the BPMN modeler cannot be opened by its url", async () => {
    const result = await runGuard(false);

    expect(result).toBeInstanceOf(UrlTree);
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe(
      "/admin",
    );
  });
});
