/*
 * SPDX-FileCopyrightText: 2022 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { SortDirection } from "@angular/material/sort";
import { ZoekFilters } from "../../gebruikersvoorkeuren/zoekopdracht/zoekfilters.model";
import { GeneratedType } from "../../shared/utils/generated-types";

type RestZoekParameters = GeneratedType<"RestZoekParameters">;

/**
 * The search parameters as a werklijst keeps them: the collections and the sort
 * direction are always filled in, where the wire format leaves them optional.
 */
export type ZoekParameters = Omit<
  RestZoekParameters,
  "zoeken" | "filters" | "datums" | "sorteerRichting"
> & {
  readonly filtersType: "ZoekParameters";
  zoeken: NonNullable<RestZoekParameters["zoeken"]>;
  filters: NonNullable<RestZoekParameters["filters"]>;
  datums: NonNullable<RestZoekParameters["datums"]>;
  sorteerRichting: SortDirection;
};

export function getDefaultZoekParameters(): ZoekParameters {
  return {
    filtersType: "ZoekParameters",
    rows: 25,
    page: 0,
    alleenMijnZaken: false,
    alleenOpenstaandeZaken: false,
    alleenAfgeslotenZaken: false,
    alleenMijnTaken: false,
    datums: {},
    zoeken: {},
    filters: {},
    sorteerRichting: "",
  };
}

export function hasActiveSearchFilters(zoekFilters: ZoekFilters) {
  if (zoekFilters.zoeken) {
    // eslint-disable-next-line no-restricted-properties -- only the values matter: is any search text filled in?
    return Object.values(zoekFilters.zoeken).some((zoekTekst) =>
      Boolean(zoekTekst),
    );
  }
  if (zoekFilters.filters) {
    // eslint-disable-next-line no-restricted-properties -- only the values matter: does any filter have a value?
    return Object.values(zoekFilters.filters).some(
      (filter) => filter?.values?.length,
    );
  }
  if (zoekFilters.datums) {
    // eslint-disable-next-line no-restricted-properties -- only the values matter: does any date range have a bound?
    return Object.values(zoekFilters.datums).some(
      ({ from, through }) =>
        (from !== null && from !== undefined) ||
        (through !== null && through !== undefined),
    );
  }
  return false;
}
