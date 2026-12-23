/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Service } from "@angular/core";
import { PutBody } from "../shared/http/http-client";
import { StaleTimes, ZacQueryClient } from "../shared/http/zac-query-client";
import { BetrokkeneIdentificatie } from "../zaken/model/betrokkeneIdentificatie";

@Service()
export class KlantenService {
  private readonly zacQueryClient = inject(ZacQueryClient);

  /* istanbul ignore next */
  readPersoon(temporaryPersonId: string, zaaktypeUuid?: string) {
    return this.zacQueryClient.GET("/rest/klanten/person/{temporaryPersonId}", {
      path: { temporaryPersonId: temporaryPersonId },
      ...(zaaktypeUuid && {
        header: { "X-ZAAKTYPE-UUID": zaaktypeUuid },
      }),
    });
  }

  readBedrijf(betrokkeneIdentificatie: BetrokkeneIdentificatie) {
    switch (betrokkeneIdentificatie.type) {
      case "VN":
        return this.readVestiging(
          betrokkeneIdentificatie.vestigingsnummer,
          betrokkeneIdentificatie.kvkNummer,
        );
      case "RSIN":
        return this.readRechtspersoon(
          betrokkeneIdentificatie.kvkNummer,
          betrokkeneIdentificatie.rsin,
        );
      case "BSN":
      default:
        throw new Error(
          `${KlantenService.name}: Unsupported identificatie type ${betrokkeneIdentificatie.type}`,
        );
    }
  }

  readBedrijfProfiel(betrokkeneIdentificatie: BetrokkeneIdentificatie) {
    switch (betrokkeneIdentificatie.type) {
      case "VN":
        return this.readVestigingsprofiel(
            betrokkeneIdentificatie.vestigingsnummer!
        );
      case "RSIN":
        return this.readBasisprofiel(
            betrokkeneIdentificatie.kvkNummer!,
        );
      default:
        throw new Error(
            `${KlantenService.name}: Unsupported identificatie type ${betrokkeneIdentificatie.type}`,
        );
    }
  }

  /* istanbul ignore next */
  private readRechtspersoon(kvkNummer?: string | null, rsin?: string | null) {
    if (kvkNummer) {
      return this.zacQueryClient.GET(
        "/rest/klanten/rechtspersoon/kvknummer/{kvkNummer}",
        {
          path: { kvkNummer },
        },
      );
    }

    if (!rsin) {
      throw new Error("Rsin is required for rechtspersoon lookup.");
    }

    // legacy solution
    return this.zacQueryClient.GET("/rest/klanten/rechtspersoon/rsin/{rsin}", {
      path: { rsin },
    });
  }

  /* istanbul ignore next */
  private readVestiging(
    vestigingsnummer?: string | null,
    kvkNummer?: string | null,
  ) {
    if (kvkNummer && vestigingsnummer) {
      return this.zacQueryClient.GET(
        "/rest/klanten/vestiging/{vestigingsnummer}/{kvkNummer}",
        {
          path: { vestigingsnummer, kvkNummer },
        },
      );
    }

    if (!vestigingsnummer) {
      throw new Error("Vestigingsnummer is required for vestiging lookup.");
    }

    // legacy solution
    return this.zacQueryClient.GET(
      "/rest/klanten/vestiging/{vestigingsnummer}",
      {
        path: { vestigingsnummer },
      },
    );
  }

  /* istanbul ignore next */
  readVestigingsprofiel(vestigingsnummer: string) {
    return this.zacQueryClient.GET(
      "/rest/klanten/vestigingsprofiel/{vestigingsnummer}",
      {
        path: { vestigingsnummer },
      },
    );
  }

  /* istanbul ignore next */
  readBasisprofiel(kvkNummer: string) {
    return this.zacQueryClient.GET("/rest/klanten/basisprofiel/{kvkNummer}", {
      path: { kvkNummer },
    });
  }

  /* istanbul ignore next */
  getPersonenParameters() {
    return this.zacQueryClient.GET("/rest/klanten/personen/parameters");
  }

  listAuthorisedBrpGemeenten() {
    return this.zacQueryClient.GET("/rest/klanten/personen/gemeenten");
  }

  /* istanbul ignore next */
  listPersonen(
    body: PutBody<"/rest/klanten/personen">,
    zaaktypeUuid?: string | null,
  ) {
    return this.zacQueryClient.PUT_QUERY("/rest/klanten/personen", body, {
      ...(zaaktypeUuid && {
        header: { "X-ZAAKTYPE-UUID": zaaktypeUuid },
      }),
    });
  }

  /* istanbul ignore next */
  listBedrijven(body: PutBody<"/rest/klanten/bedrijven">) {
    const query = this.zacQueryClient.PUT_QUERY(
      "/rest/klanten/bedrijven",
      body,
    );
    // The backend answers a KVK failure with a foutmelding instead of an error status.
    return {
      ...query,
      staleTime: ({
        state,
      }: {
        state: { data?: { foutmelding?: string | null } };
      }) => (state.data?.foutmelding ? StaleTimes.Instant : StaleTimes.Short),
    };
  }

  /* istanbul ignore next */
  listBetrokkeneRoltypen(zaaktypeUuid: string) {
    return this.zacQueryClient.GET(
      "/rest/klanten/roltype/{zaaktypeUuid}/betrokkene",
      {
        path: { zaaktypeUuid },
      },
    );
  }

  /* istanbul ignore next */
  listRoltypen() {
    return this.zacQueryClient.GET("/rest/klanten/roltype");
  }

  /* istanbul ignore next */
  getContactDetailsForPerson(temporaryPersonId: string) {
    return this.zacQueryClient.GET(
      "/rest/klanten/contactdetails/person/{temporaryPersonId}",
      {
        path: { temporaryPersonId: temporaryPersonId },
      },
    );
  }
}
