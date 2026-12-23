/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ZoekenDataSource } from "../../shared/dynamic-table/datasource/zoeken-data-source";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZoekParameters } from "../../zoeken/model/zoek-parameters";
import { ZoekenService } from "../../zoeken/zoeken.service";

export class TakenMijnDatasource extends ZoekenDataSource<
  GeneratedType<"RestTaakZoekObject">
> {
  constructor(zoekenService: ZoekenService) {
    super("MIJN_TAKEN", zoekenService);
  }

  protected initZoekparameters(zoekParameters: ZoekParameters) {
    return TakenMijnDatasource.mijnLopendeTaken(zoekParameters);
  }

  public static mijnLopendeTaken(zoekParameters: ZoekParameters) {
    return {
      ...zoekParameters,
      type: "TAAK",
      alleenMijnTaken: true,
    } satisfies ZoekParameters;
  }
}
