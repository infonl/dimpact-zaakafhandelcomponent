/*
 * SPDX-FileCopyrightText: 2021 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
import { Location } from "@angular/common";
import { HttpErrorResponse } from "@angular/common/http";
import { inject, Injectable } from "@angular/core";
import { MatDialog } from "@angular/material/dialog";
import { Router } from "@angular/router";
import { type CreateMutationOptions } from "@tanstack/angular-query-experimental";
import { UtilService } from "../core/service/util.service";
import { DeleteBody, PostBody, PutBody } from "../shared/http/http-client";
import { ZacQueryClient } from "../shared/http/zac-query-client";
import {
  findOrigin,
  navigateToBreadcrumb,
} from "../shared/navigation/navigation-origin";
import {
  NotificationDialogComponent,
  NotificationDialogData,
} from "../shared/notification-dialog/notification-dialog.component";

@Injectable({
  providedIn: "root",
})
export class InformatieObjectenService {
  private readonly zacQueryClient = inject(ZacQueryClient);
  private readonly utilService = inject(UtilService);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  private readonly dialog = inject(MatDialog);

  private basepath = "/rest/informatieobjecten";

  readEnkelvoudigInformatieobject(uuid: string) {
    return {
      ...this.zacQueryClient.GET(
        "/rest/informatieobjecten/informatieobject/{uuid}",
        {
          path: { uuid },
        },
      ),
      meta: { reportFailedRefetch: true },
    };
  }

  readEnkelvoudigInformatieobjectVersie(uuid: string, version: number) {
    return {
      ...this.zacQueryClient.GET(
        "/rest/informatieobjecten/informatieobject/versie/{uuid}/{version}",
        {
          path: { uuid, version },
        },
      ),
      meta: { reportFailedRefetch: true },
    };
  }

  listInformatieobjecttypes(zaakTypeUuid: string) {
    return this.zacQueryClient.GET(
      "/rest/informatieobjecten/informatieobjecttypes/{zaakTypeUuid}",
      {
        path: { zaakTypeUuid },
      },
    );
  }

  listInformatieobjecttypesForZaak(zaakUuid: string) {
    return this.zacQueryClient.GET(
      "/rest/informatieobjecten/informatieobjecttypes/zaak/{zaakUuid}",
      {
        path: { zaakUuid },
      },
    );
  }

  createEnkelvoudigInformatieobject(
    zaakUuid: string,
    documentReferenceId: string,
    taakObject: boolean,
  ) {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST_WITH_PROGRESS(
        "/rest/informatieobjecten/informatieobject/{zaakUuid}/{documentReferenceId}",
        {
          path: { zaakUuid, documentReferenceId },
          query: { taakObject },
        },
      ),
      {
        onSuccess: () =>
          this.utilService.openSnackbar(
            "msg.document.nieuwe.versie.toegevoegd",
          ),
      },
    );
  }

  createDocumentAttendedMutation() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST(
        "/rest/document-creation/create-document-attended",
      ),
      {
        onSuccess: ({ redirectURL, message }) => {
          if (redirectURL) {
            window.open(redirectURL);
            return;
          }
          this.dialog.open(NotificationDialogComponent, {
            data: new NotificationDialogData(message!),
          });
        },
      },
    );
  }

  readHuidigeVersieEnkelvoudigInformatieObject(uuid: string) {
    return {
      ...this.zacQueryClient.GET(
        "/rest/informatieobjecten/informatieobject/{uuid}/huidigeversie",
        {
          path: { uuid },
        },
      ),
      meta: { reportFailedRefetch: true },
    };
  }

  updateEnkelvoudigInformatieobject(uuid: string, zaakUuid: string) {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.PUT_WITH_PROGRESS(
        "/rest/informatieobjecten/informatieobject/{uuid}",
        {
          path: { uuid },
          query: { zaak: zaakUuid },
        },
      ),
      {
        onSuccess: () =>
          this.utilService.openSnackbar(
            "msg.document.nieuwe.versie.toegevoegd",
          ),
      },
    );
  }

  listEnkelvoudigInformatieobjecten(
    body: PutBody<"/rest/informatieobjecten/informatieobjectenList">,
  ) {
    return this.zacQueryClient.PUT_QUERY(
      "/rest/informatieobjecten/informatieobjectenList",
      body,
    );
  }

  readEnkelvoudigInformatieobjectByZaakInformatieobjectUUID(uuid: string) {
    return {
      ...this.zacQueryClient.GET(
        "/rest/informatieobjecten/zaakinformatieobject/{uuid}/informatieobject",
        {
          path: { uuid },
        },
      ),
    };
  }

  listZaakInformatieobjecten(uuid: string) {
    return {
      ...this.zacQueryClient.GET(
        "/rest/informatieobjecten/informatieobject/{uuid}/zaakinformatieobjecten",
        {
          path: { uuid },
        },
      ),
      meta: { reportFailedRefetch: true },
    };
  }

  listInformatieobjectenVoorVerzenden(zaakUuid: string) {
    return {
      ...this.zacQueryClient.GET(
        "/rest/informatieobjecten/informatieobjecten/zaak/{zaakUuid}/teVerzenden",
        {
          path: { zaakUuid },
        },
      ),
      meta: { reportFailedRefetch: true },
    };
  }

  verzenden() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST(
        "/rest/informatieobjecten/informatieobjecten/verzenden",
      ),
      {
        onSuccess: (_data, { informatieobjecten }) =>
          this.utilService.openSnackbar(
            informatieobjecten.length > 1
              ? "msg.documenten.verzenden.uitgevoerd"
              : "msg.document.verzenden.uitgevoerd",
          ),
      },
    );
  }

  listHistorie(uuid: string) {
    return {
      ...this.zacQueryClient.GET(
        "/rest/informatieobjecten/informatieobject/{uuid}/historie",
        {
          path: { uuid },
        },
      ),
      meta: { reportFailedRefetch: true },
    };
  }

  lockInformatieObject(uuid: string, zaakUuid: string) {
    return this.zacQueryClient.POST(
      "/rest/informatieobjecten/informatieobject/{uuid}/lock",
      {
        path: { uuid },
        query: { zaak: zaakUuid },
      },
    );
  }

  unlockInformatieObject(uuid: string, zaakUuid?: string) {
    return this.zacQueryClient.POST(
      "/rest/informatieobjecten/informatieobject/{uuid}/unlock",
      {
        path: { uuid },
        query: { zaak: zaakUuid ?? null },
      },
    );
  }

  ondertekenInformatieObject(uuid: string, zaakUuid: string) {
    return this.zacQueryClient.POST(
      "/rest/informatieobjecten/informatieobject/{uuid}/onderteken",
      {
        path: { uuid },
        query: { zaak: zaakUuid },
      },
    );
  }

  getDownloadURL(uuid: string, versie?: number | null): string {
    if (versie) {
      return `${this.basepath}/informatieobject/${uuid}/${versie}/download`;
    }
    return `${this.basepath}/informatieobject/${uuid}/download`;
  }

  /**
   * The zip is a file rather than JSON, so `responseType` rides along with the
   * parameters to reach the Angular `HttpClient`, and the response is typed as
   * the `Blob` it is at runtime.
   */
  getZIPDownload() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST(
        "/rest/informatieobjecten/download/zip",
        ({
          uuids,
        }: {
          uuids: PostBody<"/rest/informatieobjecten/download/zip">;
          bestandsnaam: string;
        }) => ({
          parameters: { responseType: "blob" } as never,
          body: uuids,
        }),
      ) as unknown as CreateMutationOptions<
        Blob,
        HttpErrorResponse,
        {
          uuids: PostBody<"/rest/informatieobjecten/download/zip">;
          bestandsnaam: string;
        },
        void
      >,
      {
        onSuccess: (zip, { bestandsnaam }) =>
          this.utilService.downloadBlobResponse(zip, bestandsnaam),
      },
    );
  }

  getPreviewUrl(uuid: string, versie?: number | null): string {
    if (versie) {
      return `${this.basepath}/informatieobject/${uuid}/${versie}/preview`;
    }
    return `${this.basepath}/informatieobject/${uuid}/preview`;
  }

  editEnkelvoudigInformatieObjectInhoud() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST(
        "/rest/informatieobjecten/informatieobject/{uuid}/edit",
        ({ uuid, zaakUuid }: { uuid: string; zaakUuid: string }) => ({
          parameters: { path: { uuid }, query: { zaak: zaakUuid } },
        }),
      ),
      { onSuccess: (url) => window.open(url) },
    );
  }

  linkDocumentToCaseMutation() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST(
        "/rest/informatieobjecten/informatieobject/verplaats",
        ({
          actie: _actie,
          documentTitel: _documentTitel,
          ...body
        }: PostBody<"/rest/informatieobjecten/informatieobject/verplaats"> & {
          actie: "koppelen" | "verplaatsen";
          documentTitel?: string | null;
        }) => ({ body }),
      ),
      {
        onSuccess: (_response, { actie, documentTitel, nieuweZaakID }) =>
          this.utilService.openSnackbar(`msg.document.${actie}.uitgevoerd`, {
            document: documentTitel,
            case: nieuweZaakID,
          }),
      },
    );
  }

  deleteEnkelvoudigInformatieObject() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.DELETE(
        "/rest/informatieobjecten/informatieobject/{uuid}",
        ({
          uuid,
          documentTitel: _documentTitel,
          zaakIdentificatie: _zaakIdentificatie,
          ...body
        }: {
          uuid: string;
          documentTitel?: string | null;
          zaakIdentificatie?: string | null;
        } & DeleteBody<"/rest/informatieobjecten/informatieobject/{uuid}">) => ({
          parameters: { path: { uuid } },
          body,
        }),
      ),
      {
        onSuccess: (_response, { documentTitel, zaakIdentificatie }) => {
          this.utilService.openSnackbar("msg.document.verwijderen.uitgevoerd", {
            document: documentTitel,
          });
          const origin = findOrigin(this.location);
          void (origin?.key
            ? navigateToBreadcrumb(origin, this.router)
            : this.router.navigateByUrl(
                zaakIdentificatie
                  ? `/zaken/${zaakIdentificatie}`
                  : "/documenten/ontkoppelde",
              ));
        },
      },
    );
  }

  listZaakIdentificatiesForInformatieobject(informatieObjectUuid: string) {
    return {
      ...this.zacQueryClient.GET(
        "/rest/informatieobjecten/informatieobject/{informatieObjectUuid}/zaakidentificaties",
        {
          path: { informatieObjectUuid },
        },
      ),
    };
  }

  convertInformatieObjectToPDF(uuid: string, zaakUuid: string) {
    return this.zacQueryClient.POST(
      "/rest/informatieobjecten/informatieobject/{uuid}/convert",
      {
        path: { uuid },
        query: { zaak: zaakUuid },
      },
    );
  }
}
