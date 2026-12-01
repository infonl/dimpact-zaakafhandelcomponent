/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { computed, inject, signal } from "@angular/core";
import { injectQuery } from "@tanstack/angular-query-experimental";
import { KlantenService } from "./klanten.service";

export type KvkProfielAanvraag =
  | { vestigingsnummer: string }
  | { kvkNummer: string }
  | null;

/**
 * The vestigingsprofiel of a vestiging, or the basisprofiel of a rechtspersoon.
 *
 * Must be called within an injection context (constructor or field initializer).
 */
export function injectKvkProfiel(aanvraag: () => KvkProfielAanvraag) {
  const klantenService = inject(KlantenService);

  const vestigingsnummer = computed(() => {
    const profielAanvraag = aanvraag();
    return profielAanvraag && "vestigingsnummer" in profielAanvraag
      ? profielAanvraag.vestigingsnummer
      : null;
  });

  const kvkNummer = computed(() => {
    const profielAanvraag = aanvraag();
    return profielAanvraag && "kvkNummer" in profielAanvraag
      ? profielAanvraag.kvkNummer
      : null;
  });

  // A failed read keeps its error under its key, so asking the KVK again is a read under a key of its own.
  const poging = signal(0);
  const metPoging = <Options extends { queryKey: readonly unknown[] }>(
    options: Options,
  ) => ({
    ...options,
    queryKey: (poging()
      ? [...options.queryKey, { poging: poging() }]
      : options.queryKey) as Options["queryKey"],
  });

  const vestigingsprofielQuery = injectQuery(() => ({
    ...metPoging(
      klantenService.readVestigingsprofiel(vestigingsnummer() ?? ""),
    ),
    meta: { reportErrors: false },
    enabled: !!vestigingsnummer(),
  }));

  const basisprofielQuery = injectQuery(() => ({
    ...metPoging(klantenService.readBasisprofiel(kvkNummer() ?? "")),
    meta: { reportErrors: false },
    enabled: !!kvkNummer(),
  }));

  const actieveQuery = computed(() => {
    if (vestigingsnummer()) return vestigingsprofielQuery;
    if (kvkNummer()) return basisprofielQuery;
    return null;
  });

  const profiel = computed(() => actieveQuery()?.data() ?? null);

  const laden = computed(() => {
    const query = actieveQuery();
    return (
      !!query && query.isFetching() && (query.isPending() || query.isError())
    );
  });

  const foutmelding = computed(() =>
    laden() ? null : toKvkFoutmelding(actieveQuery()?.error() ?? null),
  );

  return {
    profiel,
    adressen: computed(() =>
      laden() || foutmelding() ? [] : (profiel()?.adressen ?? []),
    ),
    laden,
    foutmelding,
    opnieuwOphalen: () => poging.update((vorige) => vorige + 1),
  };
}

function toKvkFoutmelding(error: HttpErrorResponse | null) {
  if (!error) return null;
  return error.status === 404
    ? "msg.hint.kvk.outdated"
    : "msg.hint.kvk.other-error";
}
