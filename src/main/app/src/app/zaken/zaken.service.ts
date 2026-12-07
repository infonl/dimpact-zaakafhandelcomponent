/*
 * SPDX-FileCopyrightText: 2021 - 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { inject, Injectable } from "@angular/core";
import { Router } from "@angular/router";
import {
  type CreateMutationOptions,
  type MutationFunctionContext,
  mutationOptions,
  QueryClient,
  queryOptions,
} from "@tanstack/angular-query-experimental";
import { UtilService } from "../core/service/util.service";
import { PatchBody, PostBody, PutBody } from "../shared/http/http-client";
import { ZacQueryClient } from "../shared/http/zac-query-client";
import { GeneratedType } from "../shared/utils/generated-types";
import { toI18nKey } from "../shared/utils/i18n-key";

function withI18nKeySuffix(afzender: GeneratedType<"RestZaakAfzender">) {
  if (!afzender?.suffix) return afzender;
  return { ...afzender, suffix: toI18nKey(afzender.suffix) };
}

/** Fields the "zaakgegevens bewerken" form may update; all optional (partial PATCH). */
type ZaakDetailsUpdate = Partial<
  Pick<
    GeneratedType<"RestZaakCreateData">,
    | "groep"
    | "behandelaar"
    | "communicatiekanaal"
    | "startdatum"
    | "einddatumGepland"
    | "uiterlijkeEinddatumAfdoening"
    | "vertrouwelijkheidaanduiding"
    | "omschrijving"
    | "toelichting"
    | "isZaakspecifiekGeautoriseerd"
  >
>;

type ZaakDetailsUpdateVariables = Pick<
  GeneratedType<"RestZaakEditMetRedenGegevens">,
  "reden" | "isBehandelaarVrijgegeven"
> & {
  zaak: ZaakDetailsUpdate;
};

@Injectable({
  providedIn: "root",
})
export class ZakenService {
  private readonly zacQueryClient = inject(ZacQueryClient);
  private readonly utilService = inject(UtilService);
  private readonly queryClient = inject(QueryClient);
  private readonly router = inject(Router);

  readZaak(uuid: string) {
    return {
      ...this.readZaakQuery(uuid),
      meta: { reportFailedRefetch: true },
    };
  }

  readZaakQuery(uuid: string) {
    return this.zacQueryClient.GET("/rest/zaken/zaak/{uuid}", {
      path: { uuid },
    });
  }

  cacheZaak(zaak: GeneratedType<"RestZaak">) {
    this.queryClient.setQueryData(this.readZaakQuery(zaak.uuid).queryKey, zaak);
  }

  private zaakMutation<TError, TVariables, TOnMutateResult>(
    base: CreateMutationOptions<
      GeneratedType<"RestZaak">,
      TError,
      TVariables,
      TOnMutateResult
    >,
    snackbarMessage?: string,
  ) {
    return this.zacQueryClient.withEffects(base, {
      onSuccess: (zaak) => {
        if (snackbarMessage) this.utilService.openSnackbar(snackbarMessage);
        // A refetch that a websocket event started during the save reads the zaak as it was
        // before the save, and would overwrite the saved zaak if it resolved after it.
        void this.queryClient.cancelQueries({
          queryKey: this.readZaakQuery(zaak.uuid).queryKey,
        });
        this.cacheZaak(zaak);
      },
    });
  }

  readZaakByID(identificatie: string) {
    return this.zacQueryClient.GET("/rest/zaken/zaak/id/{identificatie}", {
      path: { identificatie },
    });
  }

  createZaak() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST("/rest/zaken/zaak"),
      {
        onSuccess: ({ identificatie }, { koppeling }) => {
          if (koppeling) {
            this.utilService.openSnackbar("msg.zaak.aangemaakt-en-gekoppeld", {
              case: identificatie,
            });
            return;
          }
          void this.router.navigate(["/zaken/", identificatie]);
        },
      },
    );
  }

  updateZaak(uuid: string) {
    const patch = this.zacQueryClient.PATCH("/rest/zaken/zaak/{uuid}", {
      path: { uuid },
    });
    // Endpoint accepts a partial zaak; the generated body type requires the
    // full RestZaakCreateData, so assert the partial here (one spot).
    const toBody = ({
      zaak,
      reden,
      isBehandelaarVrijgegeven,
    }: ZaakDetailsUpdateVariables) => ({
      zaak: zaak as PatchBody<"/rest/zaken/zaak/{uuid}">["zaak"],
      reden,
      isBehandelaarVrijgegeven,
    });

    return this.zaakMutation(
      mutationOptions<
        GeneratedType<"RestZaak">,
        HttpErrorResponse,
        ZaakDetailsUpdateVariables,
        void
      >({
        mutationKey: patch.mutationKey,
        mutationFn: (
          variables: ZaakDetailsUpdateVariables,
          context: MutationFunctionContext,
        ) => patch.mutationFn!(toBody(variables), context),
        // the variables have the shape of the body, so the rule of the PATCH reads them as is
        meta: patch.meta,
      }),
    );
  }

  readOpschortingZaak(uuid: string) {
    return {
      ...this.zacQueryClient.GET("/rest/zaken/zaak/{uuid}/opschorting", {
        path: { uuid },
      }),
      meta: { reportFailedRefetch: true },
    };
  }

  suspendZaak(uuid: string) {
    return this.zaakMutation(
      this.zacQueryClient.PATCH("/rest/zaken/zaak/{uuid}/suspend", {
        path: { uuid },
      }),
      "msg.zaak.opgeschort",
    );
  }

  resumeZaak() {
    return this.zaakMutation(
      this.zacQueryClient.PATCH(
        "/rest/zaken/zaak/{uuid}/resume",
        ({
          uuid,
          ...body
        }: PatchBody<"/rest/zaken/zaak/{uuid}/resume"> & { uuid: string }) => ({
          parameters: { path: { uuid } },
          body,
        }),
      ),
      "msg.zaak.hervat",
    );
  }

  verlengenZaak(uuid: string) {
    return this.zaakMutation(
      this.zacQueryClient.PATCH("/rest/zaken/zaak/{uuid}/verlenging", {
        path: { uuid },
      }),
      "msg.zaak.verlengd",
    );
  }

  listZaakWaarschuwingen() {
    return this.zacQueryClient.GET("/rest/zaken/waarschuwing");
  }

  listZaaktypesForCreationQuery() {
    return this.zacQueryClient.GET("/rest/zaaktypen");
  }

  readZaaktypeForCreationQuery(zaaktypeUuid: string) {
    return this.zacQueryClient.GET("/rest/zaaktypen/{zaaktypeUuid}", {
      path: { zaaktypeUuid },
    });
  }

  listZaaktypesToLinkQuery() {
    return this.zacQueryClient.GET("/rest/zaken/gekoppelde-zaken/zaaktypen");
  }

  verdelenVanuitLijst() {
    return this.zacQueryClient.PUT("/rest/zaken/lijst/verdelen");
  }

  vrijgevenVanuitLijst() {
    return this.zacQueryClient.PUT("/rest/zaken/lijst/vrijgeven");
  }

  toekennenAanIngelogdeMedewerker() {
    return this.zacQueryClient.PUT("/rest/zaken/toekennen/mij");
  }

  updateInitiator() {
    return this.zacQueryClient.withEffects(
      this.zaakMutation(this.zacQueryClient.PATCH("/rest/zaken/initiator")),
      {
        onSuccess: (zaak, { toelichting }) =>
          this.reportNewInitiator(
            toelichting === undefined
              ? "msg.initiator.gekoppeld"
              : "msg.initiator.gewijzigd",
            zaak,
          ),
      },
    );
  }

  private reportNewInitiator(
    notification: string,
    { initiatorIdentificatie }: GeneratedType<"RestZaak">,
  ) {
    const naam = [
      initiatorIdentificatie?.kvkNummer,
      initiatorIdentificatie?.vestigingsnummer,
    ].filter(Boolean);
    this.utilService.openSnackbar(notification, { naam: naam.join(" - ") });
  }

  deleteInitiator() {
    return this.zaakMutation(
      this.zacQueryClient.DELETE(
        "/rest/zaken/{uuid}/initiator",
        ({ zaakUuid, reden }: { zaakUuid: string; reden: string }) => ({
          parameters: { path: { uuid: zaakUuid } },
          body: { reden },
        }),
      ),
      "msg.initiator.ontkoppelen.uitgevoerd",
    );
  }

  createBetrokkene() {
    return this.zacQueryClient.withEffects(
      this.zaakMutation(
        this.zacQueryClient.POST(
          "/rest/zaken/betrokkene",
          ({
            roltypeNaam: _roltypeNaam,
            ...body
          }: PostBody<"/rest/zaken/betrokkene"> & {
            roltypeNaam?: string | null;
          }) => ({ body }),
        ),
      ),
      {
        onSuccess: (_zaak, { roltypeNaam }) =>
          this.utilService.openSnackbar("msg.betrokkene.gekoppeld", {
            roltype: roltypeNaam,
          }),
      },
    );
  }

  deleteBetrokkene() {
    return this.zacQueryClient.withEffects(
      this.zaakMutation(
        this.zacQueryClient.DELETE(
          "/rest/zaken/betrokkene/{uuid}",
          ({
            rolUuid,
            reden,
          }: {
            rolUuid: string;
            reden: string;
            betrokkeneOmschrijving: string;
          }) => ({
            parameters: { path: { uuid: rolUuid } },
            body: { reden },
          }),
        ),
      ),
      {
        onSuccess: (_zaak, { betrokkeneOmschrijving }) =>
          this.utilService.openSnackbar(
            "msg.betrokkene.ontkoppelen.uitgevoerd",
            { betrokkene: betrokkeneOmschrijving },
          ),
      },
    );
  }

  updateZaakLocatie(uuid: string) {
    return this.zaakMutation(
      this.zacQueryClient.PATCH("/rest/zaken/{uuid}/zaaklocatie", {
        path: { uuid },
      }),
    );
  }

  ontkoppelInformatieObject() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PUT(
        "/rest/zaken/zaakinformatieobjecten/ontkoppel",
        ({
          documentTitel: _documentTitel,
          ...body
        }: PutBody<"/rest/zaken/zaakinformatieobjecten/ontkoppel"> & {
          documentTitel?: string | null;
        }) => ({ body }),
      ),
      {
        onSuccess: (_response, { documentTitel }) =>
          this.utilService.openSnackbar("msg.document.ontkoppelen.uitgevoerd", {
            document: documentTitel,
          }),
      },
    );
  }

  toekennenAanIngelogdeMedewerkerVanuitLijst() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PUT("/rest/zaken/lijst/toekennen/mij"),
      {
        onSuccess: (zaak) =>
          this.utilService.openSnackbar("msg.zaak.toegekend", {
            behandelaar: zaak.behandelaar?.naam,
          }),
      },
    );
  }

  listHistorieVoorZaakQuery(uuid: string) {
    return queryOptions({
      ...this.zacQueryClient.GET("/rest/zaken/zaak/{uuid}/historie", {
        path: { uuid },
      }),
    });
  }

  listGeautoriseerdeMedewerkersQuery(uuid: string) {
    return {
      ...this.zacQueryClient.GET(
        "/rest/zaken/zaak/{uuid}/zaakspecifiek-geautoriseerde-medewerkers",
        { path: { uuid } },
      ),
    };
  }

  listZaakspecifiekGeautoriseerdeMedewerkerKandidatenQuery(
    uuid: string,
    groepId: string,
  ) {
    return {
      ...this.zacQueryClient.GET(
        "/rest/zaken/zaak/{uuid}/zaakspecifiek-geautoriseerde-medewerkers/kandidaten",
        { path: { uuid }, query: { groepId } },
      ),
    };
  }

  addZaakspecifiekGeautoriseerdeMedewerker(uuid: string) {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST(
        "/rest/zaken/zaak/{uuid}/zaakspecifiek-geautoriseerde-medewerkers",
        { path: { uuid } },
      ),
      {
        onSuccess: (medewerker) => {
          this.utilService.openSnackbar(
            "msg.zaakspecifiek-geautoriseerde-medewerker.toegevoegd",
            { medewerker: medewerker.naam },
          );
        },
      },
    );
  }

  deleteZaakspecifiekGeautoriseerdeMedewerker(uuid: string) {
    const remove = this.zacQueryClient.DELETE(
      "/rest/zaken/zaak/{uuid}/zaakspecifiek-geautoriseerde-medewerkers/{medewerkerId}",
      ({
        medewerkerId,
        reden,
      }: {
        medewerkerId: string;
        medewerkerNaam: string;
        reden: string;
        isLoggedInUser?: boolean;
      }) => ({
        parameters: { path: { uuid, medewerkerId } },
        body: { reden },
      }),
    );

    return this.zacQueryClient.withEffects(
      mutationOptions({
        ...remove,
        meta: {
          ...remove.meta,
          // An employee who removes themselves may no longer read the zaak.
          invalidate: (outcome) =>
            (
              outcome.variables as Parameters<
                typeof remove.mutationFn & object
              >[0]
            ).isLoggedInUser
              ? undefined
              : remove.meta?.invalidate?.(outcome),
        },
      }),
      {
        onSuccess: (_response, { medewerkerNaam, isLoggedInUser }) => {
          this.utilService.openSnackbar(
            "msg.zaakspecifiek-geautoriseerde-medewerker.ontkoppeld",
            { medewerker: medewerkerNaam },
          );
          if (isLoggedInUser) void this.router.navigateByUrl("/");
        },
      },
    );
  }

  listBetrokkenenVoorZaakQuery(uuid: string) {
    return queryOptions({
      ...this.zacQueryClient.GET("/rest/zaken/zaak/{uuid}/betrokkene", {
        path: { uuid },
      }),
    });
  }

  listAfzendersVoorZaak(uuid: string) {
    return queryOptions({
      ...this.zacQueryClient.GET("/rest/zaken/zaak/{uuid}/afzender", {
        path: { uuid },
      }),
      select: (afzenders) => afzenders.map(withI18nKeySuffix),
      meta: { reportFailedRefetch: true },
    });
  }

  afbreken() {
    return this.zaakMutation(
      this.zacQueryClient.PATCH(
        "/rest/zaken/zaak/{uuid}/afbreken",
        ({
          uuid,
          ...body
        }: PatchBody<"/rest/zaken/zaak/{uuid}/afbreken"> & {
          uuid: string;
        }) => ({
          parameters: { path: { uuid } },
          body,
        }),
      ),
      "msg.zaak.afgebroken",
    );
  }

  heropenen() {
    return this.zaakMutation(
      this.zacQueryClient.PATCH(
        "/rest/zaken/zaak/{uuid}/heropenen",
        ({
          uuid,
          ...body
        }: PatchBody<"/rest/zaken/zaak/{uuid}/heropenen"> & {
          uuid: string;
        }) => ({
          parameters: { path: { uuid } },
          body,
        }),
      ),
      "msg.zaak.heropend",
    );
  }

  afsluitenMutation(uuid: string) {
    return this.zaakMutation(
      this.zacQueryClient.PATCH("/rest/zaken/zaak/{uuid}/afsluiten", {
        path: { uuid },
      }),
      "msg.zaak.afgesloten",
    );
  }

  zetBrondatum(uuid: string) {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PUT("/rest/zaken/zaak/{uuid}/brondatum", {
        path: { uuid },
      }),
      {
        onSuccess: () =>
          this.utilService.openSnackbar("msg.zaak.brondatum.gezet"),
      },
    );
  }

  createBesluit() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST("/rest/zaken/besluit"),
      {
        onSuccess: () =>
          this.utilService.openSnackbar("msg.besluit.vastgelegd"),
      },
    );
  }

  updateBesluit() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PUT("/rest/zaken/besluit"),
      {
        onSuccess: () => {
          this.utilService.openSnackbar("msg.besluit.gewijzigd");
        },
      },
    );
  }

  intrekkenBesluit() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PUT("/rest/zaken/besluit/intrekken"),
      {
        onSuccess: () => {
          this.utilService.openSnackbar("msg.besluit.ingetrokken");
        },
      },
    );
  }

  listBesluittypes(zaaktypeUUID: string) {
    return this.zacQueryClient.GET("/rest/zaken/besluittypes/{zaaktypeUUID}", {
      path: { zaaktypeUUID },
    });
  }

  listResultaattypes(zaaktypeUUID: string) {
    return this.zacQueryClient.GET(
      "/rest/zaken/resultaattypes/{zaaktypeUUID}",
      {
        path: { zaaktypeUUID },
      },
    );
  }

  listStatustypes(zaaktypeUUID: string) {
    return this.zacQueryClient.GET("/rest/zaken/statustypes/{zaaktypeUUID}", {
      path: { zaaktypeUUID },
    });
  }

  koppelZaakMutation() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PATCH(
        "/rest/zaken/zaak/koppel",
        ({
          teKoppelenZaakIdentificatie: _teKoppelenZaakIdentificatie,
          ...body
        }: PatchBody<"/rest/zaken/zaak/koppel"> & {
          teKoppelenZaakIdentificatie?: string | null;
        }) => ({ body }),
      ),
      {
        onSuccess: (_response, { teKoppelenZaakIdentificatie }) =>
          this.utilService.openSnackbar("msg.zaak.gekoppeld", {
            case: teKoppelenZaakIdentificatie,
          }),
      },
    );
  }

  ontkoppelZaak() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PATCH("/rest/zaken/zaak/ontkoppel"),
      {
        onSuccess: () =>
          this.utilService.openSnackbar("msg.zaak.ontkoppelen.uitgevoerd"),
      },
    );
  }

  listBesluitHistorie(uuid: string) {
    return {
      ...this.zacQueryClient.GET("/rest/zaken/besluit/{uuid}/historie", {
        path: { uuid },
      }),
      meta: { reportFailedRefetch: true },
    };
  }

  listProcesVariabelen() {
    return this.zacQueryClient.GET("/rest/zaken/procesvariabelen");
  }
}
