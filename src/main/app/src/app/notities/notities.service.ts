/*
 * SPDX-FileCopyrightText: 2021 Atos, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Injectable } from "@angular/core";
import { QueryClient } from "@tanstack/angular-query-experimental";
import { ZacQueryClient } from "../shared/http/zac-query-client";
import { GeneratedType } from "../shared/utils/generated-types";

type Notitie = GeneratedType<"RestNote">;

@Injectable({
  providedIn: "root",
})
export class NotitieService {
  private readonly zacQueryClient = inject(ZacQueryClient);
  private readonly queryClient = inject(QueryClient);

  listNotities(uuid: string) {
    return this.zacQueryClient.GET("/rest/notities/zaken/{uuid}", {
      path: { uuid },
    });
  }

  private updateCachedNotities(
    zaakUuid: string,
    update: (notities: Notitie[]) => Notitie[],
  ) {
    this.queryClient.setQueryData(
      this.listNotities(zaakUuid).queryKey,
      (notities) => update(notities ?? []),
    );
  }

  createNotitie() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST("/rest/notities"),
      {
        onSuccess: (notitie, { zaakUUID }) =>
          this.updateCachedNotities(zaakUUID, (notities) => [
            notitie,
            ...notities,
          ]),
      },
    );
  }

  updateNotitie() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PATCH("/rest/notities"),
      {
        onSuccess: (updatedNotitie, { id, zaakUUID }) =>
          this.updateCachedNotities(zaakUUID, (notities) =>
            notities.map((cachedNotitie) =>
              cachedNotitie.id === id
                ? { ...cachedNotitie, ...updatedNotitie }
                : cachedNotitie,
            ),
          ),
      },
    );
  }

  deleteNotitie() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.DELETE(
        "/rest/notities/{id}",
        ({ id }: { id: number; zaakUuid: string }) => ({
          parameters: { path: { id } },
        }),
      ),
      {
        onSuccess: (_response, { id, zaakUuid }) =>
          this.updateCachedNotities(zaakUuid, (notities) =>
            notities.filter((notitie) => notitie.id !== id),
          ),
      },
    );
  }
}
