/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { inject, Service } from "@angular/core";
import { ZacQueryClient } from "../shared/http/zac-query-client";
import { GeneratedType } from "../shared/utils/generated-types";

@Service()
export class MailtemplateService {
  private readonly zacQueryClient = inject(ZacQueryClient);

  findMailtemplate(mailtemplateEnum: GeneratedType<"Mail">, zaakUUID: string) {
    return {
      ...this.zacQueryClient.GET(
        "/rest/mailtemplates/{mailtemplateEnum}/{zaakUUID}",
        {
          path: { mailtemplateEnum, zaakUUID },
        },
      ),
      // the endpoint gives nothing when there is no template, which its OpenAPI type leaves out
      select: (
        mailtemplate: GeneratedType<"RestMailtemplate">,
      ): GeneratedType<"RestMailtemplate"> | null => mailtemplate,
    };
  }
}
