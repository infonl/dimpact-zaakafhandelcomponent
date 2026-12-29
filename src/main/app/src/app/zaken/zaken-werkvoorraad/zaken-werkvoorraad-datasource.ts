/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ZoekenDataSource } from "../../shared/dynamic-table/datasource/zoeken-data-source";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZoekParameters } from "../../zoeken/model/zoek-parameters";
import { ZoekenService } from "../../zoeken/zoeken.service";

/**
 * Datasource voor de werkvoorraad zaken. Via deze class wordt de data voor de tabel opgehaald
 */
export class ZakenWerkvoorraadDatasource extends ZoekenDataSource<
  GeneratedType<"RestZaakZoekObject">
> {
  constructor(zoekenService: ZoekenService) {
    super("WERKVOORRAAD_ZAKEN", zoekenService);
  }

  protected initZoekparameters(zoekParameters: ZoekParameters) {
    return {
      ...zoekParameters,
      type: "ZAAK",
      alleenOpenstaandeZaken: true,
      sorteerVeld: "ZAAK_IDENTIFICATIE",
      sorteerRichting: "asc",
    } satisfies ZoekParameters;
  }
}
