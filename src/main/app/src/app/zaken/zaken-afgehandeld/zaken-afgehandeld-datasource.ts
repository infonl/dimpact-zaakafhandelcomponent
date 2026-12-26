/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ZoekenDataSource } from "../../shared/dynamic-table/datasource/zoeken-data-source";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZoekParameters } from "../../zoeken/model/zoek-parameters";
import { ZoekenService } from "../../zoeken/zoeken.service";

export class ZakenAfgehandeldDatasource extends ZoekenDataSource<
  GeneratedType<"RestZaakZoekObject">
> {
  constructor(zoekenService: ZoekenService) {
    super("AFGEHANDELDE_ZAKEN", zoekenService);
  }

  protected initZoekparameters(zoekParameters: ZoekParameters) {
    return {
      ...zoekParameters,
      type: "ZAAK",
      alleenAfgeslotenZaken: true,
    } satisfies ZoekParameters;
  }
}
