/*
 * SPDX-FileCopyrightText: 2022 Atos, 2025, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse } from "@angular/common/http";
import { inject, Injectable } from "@angular/core";
import { Router } from "@angular/router";
import { type CreateMutationOptions } from "@tanstack/angular-query-experimental";
import { UtilService } from "../core/service/util.service";
import { PostBody } from "../shared/http/http-client";
import { ZacQueryClient } from "../shared/http/zac-query-client";
import { GeneratedType } from "../shared/utils/generated-types";

@Injectable({
  providedIn: "root",
})
export class MailtemplateBeheerService {
  private readonly zacQueryClient = inject(ZacQueryClient);
  private readonly utilService = inject(UtilService);
  private readonly router = inject(Router);

  readMailtemplateQuery(id: number) {
    return this.zacQueryClient.GET("/rest/beheer/mailtemplates/{id}", {
      path: { id },
    });
  }

  listMailtemplates() {
    return this.zacQueryClient.GET("/rest/beheer/mailtemplates");
  }

  listKoppelbareMailtemplates() {
    return this.zacQueryClient.GET("/rest/beheer/mailtemplates/koppelbaar");
  }

  deleteMailtemplate() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.DELETE(
        "/rest/beheer/mailtemplates/{id}",
        (id: number) => ({ parameters: { path: { id } } }),
      ),
      {
        onSuccess: () => {
          this.utilService.openSnackbar(
            "msg.mailtemplate.verwijderen.uitgevoerd",
          );
        },
      },
    );
  }

  saveMailtemplate(id: number | null | undefined) {
    // The create endpoint declares no response schema, so it is generated as `{}`
    // where the update returns the saved template. Neither caller reads the
    // response, so both are typed by the little they have in common.
    const save = (
      id === null || id === undefined
        ? this.zacQueryClient.POST("/rest/beheer/mailtemplates")
        : this.zacQueryClient.PUT("/rest/beheer/mailtemplates/{id}", {
            path: { id },
          })
    ) as CreateMutationOptions<
      unknown,
      HttpErrorResponse,
      PostBody<"/rest/beheer/mailtemplates">,
      void
    >;

    return this.zacQueryClient.withEffects(save, {
      onSuccess: () => {
        this.utilService.openSnackbar("msg.mailtemplate.opgeslagen");
        void this.router.navigate(["/admin/mailtemplates"]);
      },
    });
  }

  ophalenVariabelenVoorMail(mail: GeneratedType<"Mail">) {
    return this.zacQueryClient.GET(
      "/rest/beheer/mailtemplates/variabelen/{mail}",
      {
        path: { mail },
      },
    );
  }
}
