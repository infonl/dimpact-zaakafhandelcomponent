/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import { TestBed } from "@angular/core/testing";
import { convertToParamMap } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { QueryClient } from "@tanstack/angular-query-experimental";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../shared/utils/generated-types";
import { KlantenService } from "../klanten.service";
import { PersoonResolverService } from "./persoon-resolver.service";

describe(PersoonResolverService.name, () => {
  let persoonResolverService: PersoonResolverService;
  let queryClient: QueryClient;

  const temporaryPersonId = "1438529a-eb41-4ff9-ac98-8c1f18892b7a";

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        PersoonResolverService,
        KlantenService,
        QueryClient,
        provideHttpClient(withXhr(), withInterceptorsFromDi()),
      ],
    });

    persoonResolverService = TestBed.inject(PersoonResolverService);

    TestBed.inject(KlantenService);
    queryClient = TestBed.inject(QueryClient);
    jest
      .spyOn(queryClient, "query")
      .mockResolvedValue(
        fromPartial<GeneratedType<"RestPersoon">>({ indicaties: [] }),
      );
  });

  describe(PersoonResolverService.prototype.resolve.name, () => {
    it("reads the persoon with the temporaryPersonId of the route", async () => {
      await persoonResolverService.resolve(
        fromPartial({
          get paramMap() {
            return convertToParamMap({ temporaryPersonId });
          },
        }),
      );

      expect(queryClient.query).toHaveBeenCalledWith(
        expect.objectContaining({
          queryKey: expect.arrayContaining([
            "/rest/klanten/person/{temporaryPersonId}",
            expect.objectContaining({
              path: { temporaryPersonId },
            }),
          ]),
        }),
      );
    });
  });
});
