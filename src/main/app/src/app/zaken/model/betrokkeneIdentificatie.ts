/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { GeneratedType } from "../../shared/utils/generated-types";

export class BetrokkeneIdentificatie implements GeneratedType<"BetrokkeneIdentificatie"> {
  public readonly temporaryPersonId?: string | null = null;
  public readonly bsn?: string | null = null;
  public readonly kvkNummer?: string | null = null;
  public readonly vestigingsnummer?: string | null = null;
  // Older data can have an rsin and no kvkNummer.
  public readonly rsin?: string | null = null;
  public readonly type: GeneratedType<"IdentificatieType">;

  constructor(
    betrokkene: GeneratedType<
      | "RestPersoon"
      | "RestBedrijf"
      | "RestZaakBetrokkene"
      | "BetrokkeneIdentificatie"
    >,
  ) {
    this.type = this.getType(betrokkene);
    switch (this.type) {
      case "BSN":
        if ("bsn" in betrokkene && betrokkene.bsn !== null) {
          this.bsn = betrokkene.bsn;
        }
        if (
          "temporaryPersonId" in betrokkene &&
          betrokkene.temporaryPersonId !== null
        ) {
          this.temporaryPersonId = betrokkene.temporaryPersonId;
          break;
        }
        throw new Error(
          `${BetrokkeneIdentificatie.name}: Tried to add a ${this.type} betrokkene without a BSN number`,
        );
      case "VN":
        if (
          "vestigingsnummer" in betrokkene &&
          betrokkene.vestigingsnummer !== null
        ) {
          if ("kvkNummer" in betrokkene && betrokkene.kvkNummer !== null) {
            this.kvkNummer = betrokkene.kvkNummer;
          }
          this.vestigingsnummer = betrokkene.vestigingsnummer;
          break;
        }

        throw new Error(
          `${BetrokkeneIdentificatie.name}: Tried to add a "${this.type}" betrokkene without a vestigingsnummer`,
        );
      case "RSIN":
        if (
          ("kvkNummer" in betrokkene && betrokkene.kvkNummer !== null) ||
          ("rsin" in betrokkene && betrokkene.rsin !== null)
        ) {
          this.kvkNummer = betrokkene.kvkNummer; // A `rechtspersoon` has the type RSIN
          if ("rsin" in betrokkene) this.rsin = betrokkene.rsin;
          break;
        }
        throw new Error(
          `${BetrokkeneIdentificatie.name}: Tried to add a "${this.type}" betrokkene without a kvkNummer or rsin`,
        );
      default:
        throw new Error(
          `${BetrokkeneIdentificatie.name}: Unsupported identificatie type "${String(this.type)}"`,
        );
    }
  }

  private getType(
    betrokkene: GeneratedType<
      | "RestPersoon"
      | "RestBedrijf"
      | "RestZaakBetrokkene"
      | "BetrokkeneIdentificatie"
    >,
  ): GeneratedType<"IdentificatieType"> {
    if ("identificatieType" in betrokkene && betrokkene.identificatieType) {
      return betrokkene.identificatieType;
    }

    if ("type" in betrokkene) {
      switch (betrokkene.type) {
        case "RECHTSPERSOON":
        case "RSIN":
          return "RSIN";
        case "VN":
        case "BSN":
          return betrokkene.type;
        default:
          throw new Error(
            `Unsupported betrokkene type "${String(betrokkene.type)}"`,
          );
      }
    }

    throw new Error(
      `${BetrokkeneIdentificatie.name}: Unsupported betrokkene type`,
    );
  }
}
