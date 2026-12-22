/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TestBed } from "@angular/core/testing";
import { fromPartial } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { ConfiguratieService } from "../../configuratie/configuratie.service";
import { IdentityService } from "../../identity/identity.service";
import { InformatieObjectenService } from "../../informatie-objecten/informatie-objecten.service";
import { PolicyService } from "../../policy/policy.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { TakenService } from "../../taken/taken.service";
import { ZakenService } from "../zaken.service";

/**
 * Caches the reads that mounting the zaak view starts besides the zaak itself, so a harness
 * does not wait for reads that a spec never answers. A spec that needs other values sets its own.
 */
export function cacheZaakViewReads(zaak: GeneratedType<"RestZaak">) {
  const zaakUuid = zaak.uuid;
  const policyService = TestBed.inject(PolicyService);
  const zakenService = TestBed.inject(ZakenService);
  const informatieObjectenService = TestBed.inject(InformatieObjectenService);
  testQueryClient.setQueryData(
    TestBed.inject(IdentityService).readLoggedInUser().queryKey,
    fromPartial<GeneratedType<"RestLoggedInUser">>({}),
  );
  testQueryClient.setQueryData(
    policyService.readBrpRechten().queryKey,
    fromPartial<GeneratedType<"RestBrpRechten">>({}),
  );
  testQueryClient.setQueryData(
    policyService.readNotitieRechten().queryKey,
    fromPartial<GeneratedType<"RestNotitieRechten">>({}),
  );
  testQueryClient.setQueryData(
    TestBed.inject(TakenService).listTakenVoorZaak(zaakUuid).queryKey,
    [],
  );
  testQueryClient.setQueryData(
    zakenService.listBetrokkenenVoorZaakQuery(zaakUuid).queryKey,
    [],
  );
  testQueryClient.setQueryData(
    informatieObjectenService.listEnkelvoudigInformatieobjecten({
      zaakUUID: zaakUuid,
      shouldIncludeGekoppeldeZaakDocumenten: false,
    }).queryKey,
    [],
  );
  testQueryClient.setQueryData(
    zakenService.readOpschortingZaak(zaakUuid).queryKey,
    fromPartial<GeneratedType<"RestZaakOpschorting">>({}),
  );
  testQueryClient.setQueryData(
    zakenService.listBesluittypes(zaak.zaaktype.uuid).queryKey,
    [],
  );
  testQueryClient.setQueryData(
    zakenService.listAfzendersVoorZaak(zaakUuid).queryKey,
    [],
  );
  testQueryClient.setQueryData(
    zakenService.listProcesVariabelen().queryKey,
    [],
  );
  testQueryClient.setQueryData(
    zakenService.listZaaktypesToLinkQuery().queryKey,
    [],
  );
  testQueryClient.setQueryData(
    informatieObjectenService.listInformatieobjecttypesForZaak(zaakUuid)
      .queryKey,
    [],
  );
  testQueryClient.setQueryData(
    informatieObjectenService.listInformatieobjectenVoorVerzenden(zaakUuid)
      .queryKey,
    [],
  );
  testQueryClient.setQueryData(
    TestBed.inject(ConfiguratieService).readDefaultTaal().queryKey,
    fromPartial<GeneratedType<"RestTaal">>({}),
  );
}
