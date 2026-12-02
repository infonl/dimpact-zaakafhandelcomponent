/*
 * SPDX-FileCopyrightText: 2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Injectable } from "@angular/core";
import { MatDialog } from "@angular/material/dialog";
import { UtilService } from "../core/service/util.service";
import { PutBody } from "../shared/http/http-client";
import { ZacQueryClient } from "../shared/http/zac-query-client";
import { GeneratedType } from "../shared/utils/generated-types";
import {
  OntkoppeldeDocumentenBulkFoutenDialogComponent,
  OntkoppeldeDocumentenBulkFoutenDialogData,
} from "./ontkoppelde-documenten-bulk-fouten-dialog/ontkoppelde-documenten-bulk-fouten-dialog.component";

@Injectable({
  providedIn: "root",
})
export class OntkoppeldeDocumentenService {
  private readonly zacQueryClient = inject(ZacQueryClient);
  private readonly utilService = inject(UtilService);
  private readonly dialog = inject(MatDialog);

  list(body: PutBody<"/rest/ontkoppeldedocumenten">) {
    return this.zacQueryClient.PUT_QUERY("/rest/ontkoppeldedocumenten", body);
  }

  delete() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.DELETE(
        "/rest/ontkoppeldedocumenten/{id}",
        (detachedDocument: GeneratedType<"RestDetachedDocument">) => ({
          parameters: { path: { id: detachedDocument.id ?? -1 } },
        }),
      ),
      {
        onSuccess: (_data, detachedDocument) => {
          this.utilService.openSnackbar("msg.document.verwijderen.uitgevoerd", {
            document: detachedDocument.titel,
          });
        },
      },
    );
  }

  deleteOntkoppeldeDocumenten() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PUT(
        "/rest/ontkoppeldedocumenten/lijst/verwijderen",
        ({
          documenten: _documenten,
          ...body
        }: PutBody<"/rest/ontkoppeldedocumenten/lijst/verwijderen"> & {
          documenten: GeneratedType<"RestDetachedDocument">[];
        }) => ({ body }),
      ),
      {
        onSuccess: (result, { documenten }) =>
          this.reportBulkResult(result, "verwijderen", documenten),
      },
    );
  }

  linkOntkoppeldeDocumenten() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PUT(
        "/rest/ontkoppeldedocumenten/lijst/koppelen",
        ({
          documenten: _documenten,
          ...body
        }: PutBody<"/rest/ontkoppeldedocumenten/lijst/koppelen"> & {
          documenten: GeneratedType<"RestDetachedDocument">[];
        }) => ({ body }),
      ),
      {
        onSuccess: (result, { documenten, nieuweZaakID }) =>
          this.reportBulkResult(result, "koppelen", documenten, {
            case: nieuweZaakID,
          }),
      },
    );
  }

  reportBulkResult(
    result: GeneratedType<"RestDetachedDocumentBulkResult">,
    actie: "verwijderen" | "koppelen",
    selectedDocuments: GeneratedType<"RestDetachedDocument">[],
    args: object = {},
  ) {
    const aantal = result.verwerkt?.length ?? 0;
    if (aantal > 0) {
      this.utilService.openSnackbar(
        `msg.ontkoppelde-documenten.bulk.${actie}.uitgevoerd${aantal === 1 ? ".enkelvoud" : ""}`,
        { aantal, ...args },
      );
    }
    if (result.mislukt?.length) {
      this.dialog.open(OntkoppeldeDocumentenBulkFoutenDialogComponent, {
        data: {
          actie,
          nietsVerwerkt: aantal === 0,
          mislukt: result.mislukt.map((failure) => ({
            ...failure,
            titel:
              failure.titel ??
              selectedDocuments.find(({ id }) => id === failure.id)?.titel ??
              null,
          })),
        } satisfies OntkoppeldeDocumentenBulkFoutenDialogData,
      });
    }
  }
}
