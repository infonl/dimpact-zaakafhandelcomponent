/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { Injectable, inject } from "@angular/core";
import { CreateMutationOptions } from "@tanstack/angular-query-experimental";
import { UtilService } from "../core/service/util.service";
import { PathParameters } from "../shared/http/http-client";
import { ZacQueryClient } from "../shared/http/zac-query-client";
import { GeneratedType } from "../shared/utils/generated-types";

type CsvExport = {
  zoekParameters: GeneratedType<"RestZoekParameters">;
  filename: string;
};

@Injectable({
  providedIn: "root",
})
export class CsvService {
  private readonly zacQueryClient = inject(ZacQueryClient);
  private readonly utilService = inject(UtilService);

  exportToCSV() {
    const exportOptions = this.zacQueryClient.POST(
      "/rest/csv/export",
      ({ zoekParameters }: CsvExport) => ({
        parameters: { responseType: "blob" } as PathParameters<
          "/rest/csv/export",
          "post"
        > &
          Record<string, unknown>,
        body: zoekParameters,
      }),
    ) as unknown as CreateMutationOptions<
      Blob,
      HttpErrorResponse,
      CsvExport,
      void
    >;

    return this.zacQueryClient.withEffects(exportOptions, {
      onSuccess: (response, { filename }) =>
        this.utilService.downloadBlobResponse(response, filename),
    });
  }
}
