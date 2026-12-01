/*
 * SPDX-FileCopyrightText: 2024 Dimpact, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpErrorResponse, HttpResponse } from "@angular/common/http";
import { inject, Injectable } from "@angular/core";
import {
  mutationOptions,
  QueryClient,
  queryOptions,
} from "@tanstack/angular-query-experimental";
import { UtilService } from "../core/service/util.service";
import { PathParameters } from "../shared/http/http-client";
import { ZacQueryClient } from "../shared/http/zac-query-client";
import { promptForSaveLocation, writeFile } from "../shared/utils/save-file";
import { extractAttachmentFilename } from "./bpmn-process-definitions/file.helper";

const PROCESS_DEFINITIONS_PATH = "/rest/bpmn-process-definitions";

@Injectable({
  providedIn: "root",
})
export class BpmnService {
  private readonly zacQueryClient = inject(ZacQueryClient);
  private readonly utilService = inject(UtilService);
  private readonly queryClient = inject(QueryClient);

  listProcessDefinitionsQuery(details: boolean = false) {
    return this.zacQueryClient.GET(PROCESS_DEFINITIONS_PATH, {
      query: { details },
    });
  }

  uploadProcessDefinitionQuery() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.POST(PROCESS_DEFINITIONS_PATH),
      {
        onSuccess: (_response, { filename }) => {
          this.utilService.openSnackbar(
            "msg.bpmn.process-definition.upload.success",
            { naam: filename },
          );
        },
      },
    );
  }

  /**
   * Each download hits the server, and a failure is reported by whoever
   * fetches this, instead of by the generic error dialog as well.
   */
  downloadProcessDefinition(key: string) {
    const { queryKey, queryFn, staleTime, gcTime } = this.zacQueryClient.GET(
      "/rest/bpmn-process-definitions/{key}/download",
      {
        path: { key },
        responseType: "blob",
        observe: "response",
      } as PathParameters<
        "/rest/bpmn-process-definitions/{key}/download",
        "get"
      > &
        Record<string, unknown>,
    );

    return queryOptions<HttpResponse<Blob>, HttpErrorResponse>({
      queryKey,
      queryFn: queryFn as unknown as () => Promise<HttpResponse<Blob>>,
      staleTime: staleTime as number,
      gcTime,
      retry: false,
      meta: { reportErrors: false },
    });
  }

  deleteProcessDefinition() {
    return this.zacQueryClient.withEffects(
      this.zacQueryClient.DELETE(
        "/rest/bpmn-process-definitions/{key}",
        (processDefinition: { key: string; name: string }) => ({
          parameters: { path: { key: processDefinition.key } },
        }),
      ),
      {
        onSuccess: (_data, processDefinition) => {
          this.utilService.openSnackbar("msg.bpmn.process-definition.deleted", {
            naam: processDefinition.name,
          });
        },
      },
    );
  }

  /**
   * Asks where to save the zip before requesting it, because the browser only
   * opens its save dialog within the user activation of the click. A failure
   * shows a snackbar instead of the generic error dialog.
   */
  downloadProcessDefinitionZip() {
    return this.zacQueryClient.withEffects(
      mutationOptions({
        mutationKey: ["/rest/bpmn-process-definitions/{key}/download"],
        mutationFn: async ({
          key,
          version,
        }: {
          key: string;
          version: number;
        }) => {
          const fileHandle = await promptForSaveLocation({
            suggestedName: `${key}-v${version}.zip`,
            types: [{ accept: { "application/zip": [".zip"] } }],
          });
          const response = await this.queryClient.query(
            this.downloadProcessDefinition(key),
          );
          return { fileHandle, response };
        },
        meta: { invalidate: undefined, reportErrors: false },
      }),
      {
        onSuccess: async ({ fileHandle, response }, { key }) => {
          if (!response.body) return;
          if (fileHandle) {
            await writeFile(fileHandle, response.body);
            return;
          }
          this.utilService.downloadBlobResponse(
            response.body,
            extractAttachmentFilename(
              response.headers.get("Content-Disposition"),
            ) ?? `${key}.zip`,
          );
        },
        onSettled: (_response, error) => {
          if (!error) return;
          if ((error as Error).name === "AbortError") return;
          this.utilService.openSnackbarError(
            "msg.error.bpmn.process.definition.download.failed",
          );
        },
      },
    );
  }

  /** Uploads the forms together and names them all in one confirmation. */
  uploadProcessDefinitionForms(key: string) {
    const upload = this.zacQueryClient.POST(
      "/rest/bpmn-process-definitions/{key}/forms",
      { path: { key } },
    );

    return this.zacQueryClient.withEffects(
      mutationOptions({
        mutationKey: upload.mutationKey,
        mutationFn: (forms: { filename: string; content: string }[], context) =>
          Promise.all(forms.map((form) => upload.mutationFn!(form, context))),
        meta: {
          ...upload.meta,
          invalidate: (outcome) =>
            Promise.all(
              (
                outcome.variables as { filename: string; content: string }[]
              ).map((variables) =>
                upload.meta?.invalidate?.({ ...outcome, variables }),
              ),
            ),
        },
      }),
      {
        onSuccess: (_response, forms) => {
          this.utilService.openSnackbar("msg.bpmn.task-forms.upload.success", {
            namen: forms.map(({ filename }) => filename).join(", "),
          });
        },
      },
    );
  }

  /** Deletes the forms together and names them all in one confirmation. */
  deleteProcessDefinitionForms() {
    const remove = this.zacQueryClient.DELETE(
      "/rest/bpmn-process-definitions/{key}/forms/{name}",
      (processDefinitionForm: {
        processDefinitionKey: string;
        name: string;
      }) => ({
        parameters: {
          path: {
            key: processDefinitionForm.processDefinitionKey,
            name: processDefinitionForm.name,
          },
        },
      }),
    );
    const toForms = ({
      processDefinitionKey,
      names,
    }: {
      processDefinitionKey: string;
      names: string[];
    }) => names.map((name) => ({ processDefinitionKey, name }));

    return this.zacQueryClient.withEffects(
      mutationOptions({
        mutationKey: remove.mutationKey,
        mutationFn: (
          forms: { processDefinitionKey: string; names: string[] },
          context,
        ) =>
          Promise.all(
            toForms(forms).map((form) => remove.mutationFn!(form, context)),
          ),
        meta: {
          ...remove.meta,
          invalidate: (outcome) =>
            Promise.all(
              toForms(outcome.variables as Parameters<typeof toForms>[0]).map(
                (variables) =>
                  remove.meta?.invalidate?.({ ...outcome, variables }),
              ),
            ),
        },
      }),
      {
        onSuccess: (_response, { names }) => {
          this.utilService.openSnackbar("msg.bpmn.task-forms.deleted", {
            namen: names.join(", "),
          });
        },
      },
    );
  }
}
