/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ZoekenDataSource } from "../../shared/dynamic-table/datasource/zoeken-data-source";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZoekParameters } from "../../zoeken/model/zoek-parameters";
import { ZoekenService } from "../../zoeken/zoeken.service";

/**
 * Datasource voor de werkvoorraad taken. Via deze class wordt de data voor de tabel opgehaald
 */
export class TakenWerkvoorraadDatasource extends ZoekenDataSource<
  GeneratedType<"RestTaakZoekObject">
> {
  constructor(zoekenService: ZoekenService) {
    super("WERKVOORRAAD_TAKEN", zoekenService);
  }

  protected initZoekparameters(zoekParameters: ZoekParameters) {
    return {
      ...zoekParameters,
      type: "TAAK",
    } satisfies ZoekParameters;
  }
}
