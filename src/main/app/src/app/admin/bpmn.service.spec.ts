/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { MatDialog } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { type MutationFunctionContext } from "@tanstack/angular-query-experimental";
import { sleep, testQueryClient } from "../../../setupJest";
import {
  fromPartial,
  injectTestMutation,
  runMutationOnSuccess,
} from "../../test-helpers";
import { UtilService } from "../core/service/util.service";
import { FoutAfhandelingService } from "../fout-afhandeling/fout-afhandeling.service";
import { BpmnService } from "./bpmn.service";

describe(BpmnService.name, () => {
  let service: BpmnService;
  let utilService: UtilService;
  let httpTestingController: HttpTestingController;
  let dialog: MatDialog;
  let foutAfhandelingService: FoutAfhandelingService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService()],
    });

    service = TestBed.inject(BpmnService);
    utilService = TestBed.inject(UtilService);
    httpTestingController = TestBed.inject(HttpTestingController);
    dialog = TestBed.inject(MatDialog);
    jest.spyOn(utilService, "openSnackbar").mockImplementation(() => {});
    jest.spyOn(utilService, "openSnackbarError").mockImplementation(() => {});
    jest
      .spyOn(utilService, "downloadBlobResponse")
      .mockImplementation(() => {});
    foutAfhandelingService = TestBed.inject(FoutAfhandelingService);
    jest.spyOn(foutAfhandelingService, "foutAfhandelen");
    jest.spyOn(dialog, "open").mockImplementation(() => ({}) as never);
  });

  describe("downloadProcessDefinition", () => {
    const DOWNLOAD_URL =
      "/rest/bpmn-process-definitions/fakeProcessDefinitionKey/download";

    const download = () =>
      testQueryClient.query(
        service.downloadProcessDefinition("fakeProcessDefinitionKey"),
      );

    it("requests the zip of the given process definition as a blob response", async () => {
      const zipBlob = new Blob(["fakeZipContent"]);

      const response = download();
      await sleep();

      const request = httpTestingController.expectOne(DOWNLOAD_URL);
      expect(request.request.method).toBe("GET");
      expect(request.request.responseType).toBe("blob");

      request.flush(zipBlob, {
        headers: { "Content-Disposition": 'attachment; filename="zaak.zip"' },
      });

      const { body, headers } = await response;
      expect(body).toBe(zipBlob);
      expect(headers.get("Content-Disposition")).toBe(
        'attachment; filename="zaak.zip"',
      );
    });

    it("serves the next download of the same model from the cache, because the BPMN rules of the maps keep it current", async () => {
      const firstDownload = download();
      await sleep();
      httpTestingController.expectOne(DOWNLOAD_URL).flush(new Blob());
      await firstDownload;

      await download();

      httpTestingController.expectNone(DOWNLOAD_URL);
    });

    it("reports a failure to its caller instead of to the generic error dialog", async () => {
      const response = download();
      await sleep();

      httpTestingController
        .expectOne(DOWNLOAD_URL)
        .flush(null, { status: 500, statusText: "Server Error" });

      await expect(response).rejects.toMatchObject({ status: 500 });
      expect(dialog.open).not.toHaveBeenCalled();
    });
  });

  describe("downloadProcessDefinitionZip", () => {
    const DOWNLOAD_URL =
      "/rest/bpmn-process-definitions/fakeProcessDefinitionKey/download";
    const zipBlob = new Blob(["fakeZipContent"]);

    const download = () =>
      injectTestMutation(service.downloadProcessDefinitionZip()).mutate({
        key: "fakeProcessDefinitionKey",
        version: 2,
      });

    describe("in a browser that can ask where to save a file", () => {
      let writableStream: { write: jest.Mock; close: jest.Mock };
      let fileHandle: FileSystemFileHandle;

      beforeEach(() => {
        writableStream = { write: jest.fn(), close: jest.fn() };
        fileHandle = fromPartial<FileSystemFileHandle>({
          createWritable: jest.fn().mockResolvedValue(writableStream),
        });
        window.showSaveFilePicker = jest.fn().mockResolvedValue(fileHandle);
      });

      afterEach(() => {
        delete window.showSaveFilePicker;
      });

      it("writes the zip to the file the user chose, under the suggested name of the version", async () => {
        download();
        await sleep();
        httpTestingController.expectOne(DOWNLOAD_URL).flush(zipBlob);
        await sleep();

        expect(window.showSaveFilePicker).toHaveBeenCalledWith({
          suggestedName: "fakeProcessDefinitionKey-v2.zip",
          types: [{ accept: { "application/zip": [".zip"] } }],
        });
        expect(writableStream.write).toHaveBeenCalledWith(zipBlob);
        expect(writableStream.close).toHaveBeenCalled();
        expect(utilService.downloadBlobResponse).not.toHaveBeenCalled();
      });

      it("asks where to save before requesting the zip, which outlives the user activation of the click", async () => {
        let chooseFile!: (fileHandle: FileSystemFileHandle) => void;
        window.showSaveFilePicker = jest.fn(
          () =>
            new Promise<FileSystemFileHandle>((resolve) => {
              chooseFile = resolve;
            }),
        );

        download();
        await sleep();

        httpTestingController.expectNone(DOWNLOAD_URL);

        chooseFile(fileHandle);
        await sleep();
        httpTestingController.expectOne(DOWNLOAD_URL).flush(zipBlob);
        await sleep();

        expect(writableStream.write).toHaveBeenCalledWith(zipBlob);
      });

      it("reports a failed save of the zip with its own error message", async () => {
        writableStream.write.mockRejectedValue(new Error("fakeWriteError"));

        download();
        await sleep();
        httpTestingController.expectOne(DOWNLOAD_URL).flush(zipBlob);
        await sleep();

        expect(utilService.openSnackbarError).toHaveBeenCalledWith(
          "msg.error.bpmn.process.definition.download.failed",
        );
      });

      it("requests nothing and reports nothing when the user closes the dialog", async () => {
        window.showSaveFilePicker = jest
          .fn()
          .mockRejectedValue(
            new DOMException("fakeAbortMessage", "AbortError"),
          );

        download();
        await sleep();

        httpTestingController.expectNone(DOWNLOAD_URL);
        expect(utilService.openSnackbarError).not.toHaveBeenCalled();
        expect(foutAfhandelingService.foutAfhandelen).not.toHaveBeenCalled();
      });
    });

    it("names the zip after the Content-Disposition of the response", async () => {
      download();
      await sleep();
      httpTestingController.expectOne(DOWNLOAD_URL).flush(zipBlob, {
        headers: {
          "Content-Disposition": 'attachment; filename="fakeName-v2.zip"',
        },
      });
      await sleep();

      expect(utilService.downloadBlobResponse).toHaveBeenCalledWith(
        zipBlob,
        "fakeName-v2.zip",
      );
    });

    it("falls back to the process definition key when the response has no filename", async () => {
      download();
      await sleep();
      httpTestingController.expectOne(DOWNLOAD_URL).flush(zipBlob);
      await sleep();

      expect(utilService.downloadBlobResponse).toHaveBeenCalledWith(
        zipBlob,
        "fakeProcessDefinitionKey.zip",
      );
    });

    it("shows only its own error message, not the generic error dialog, when the request fails", async () => {
      download();
      await sleep();
      httpTestingController
        .expectOne(DOWNLOAD_URL)
        .flush(null, { status: 404, statusText: "Not Found" });
      await sleep();

      expect(utilService.openSnackbarError).toHaveBeenCalledWith(
        "msg.error.bpmn.process.definition.download.failed",
      );
      expect(foutAfhandelingService.foutAfhandelen).not.toHaveBeenCalled();
      expect(dialog.open).not.toHaveBeenCalled();
      expect(utilService.downloadBlobResponse).not.toHaveBeenCalled();
    });
  });

  describe("deleteProcessDefinition", () => {
    it("addresses the process definition by its key", async () => {
      const request = service.deleteProcessDefinition().mutationFn(
        {
          key: "fakeProcessDefinitionKey",
          name: "fakeProcessDefinitionName",
        },
        fromPartial<MutationFunctionContext>({}),
      );
      httpTestingController
        .expectOne("/rest/bpmn-process-definitions/fakeProcessDefinitionKey")
        .flush(null);

      await request;
    });

    it("names the deleted process definition in the confirmation", async () => {
      await runMutationOnSuccess(service.deleteProcessDefinition(), {
        key: "fakeProcessDefinitionKey",
        name: "fakeProcessDefinitionName",
      });

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.bpmn.process-definition.deleted",
        { naam: "fakeProcessDefinitionName" },
      );
    });
  });

  describe("uploadProcessDefinitionQuery", () => {
    it("names the uploaded file in the confirmation", async () => {
      await runMutationOnSuccess(service.uploadProcessDefinitionQuery(), {
        filename: "fakeFilename.bpmn",
        content: "<definitions />",
      });

      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.bpmn.process-definition.upload.success",
        { naam: "fakeFilename.bpmn" },
      );
    });
  });

  describe("uploadProcessDefinitionForms", () => {
    const forms = [
      { filename: "fakeFormName.json", content: '{"form": true}' },
      { filename: "fakeOtherFormName.json", content: "{}" },
    ];

    it("posts each form to the process definition it belongs to", async () => {
      injectTestMutation(
        service.uploadProcessDefinitionForms("fakeProcessDefinitionKey"),
      ).mutate(forms);
      await sleep();

      const requests = httpTestingController.match(
        "/rest/bpmn-process-definitions/fakeProcessDefinitionKey/forms",
      );
      expect(requests.map(({ request }) => request.method)).toEqual([
        "POST",
        "POST",
      ]);
      expect(requests.map(({ request }) => request.body as unknown)).toEqual(
        forms,
      );
      requests.forEach((request) => request.flush(null));
    });

    it("names every uploaded form in one confirmation", async () => {
      await runMutationOnSuccess(
        service.uploadProcessDefinitionForms("fakeProcessDefinitionKey"),
        forms,
      );

      expect(utilService.openSnackbar).toHaveBeenCalledTimes(1);
      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.bpmn.task-forms.upload.success",
        { namen: "fakeFormName.json, fakeOtherFormName.json" },
      );
    });

    it("confirms nothing when an upload fails", async () => {
      injectTestMutation(
        service.uploadProcessDefinitionForms("fakeProcessDefinitionKey"),
      ).mutate(forms.slice(0, 1));
      await sleep();
      httpTestingController
        .expectOne(
          "/rest/bpmn-process-definitions/fakeProcessDefinitionKey/forms",
        )
        .flush(null, { status: 400, statusText: "Bad Request" });
      await sleep();

      expect(utilService.openSnackbar).not.toHaveBeenCalled();
    });
  });

  describe("deleteProcessDefinitionForms", () => {
    it("addresses each form by its process definition key and name", async () => {
      injectTestMutation(service.deleteProcessDefinitionForms()).mutate({
        processDefinitionKey: "fakeProcessDefinitionKey",
        names: ["fakeFormName", "fakeOtherFormName"],
      });
      await sleep();

      httpTestingController
        .expectOne(
          "/rest/bpmn-process-definitions/fakeProcessDefinitionKey/forms/fakeFormName",
        )
        .flush(null);
      httpTestingController
        .expectOne(
          "/rest/bpmn-process-definitions/fakeProcessDefinitionKey/forms/fakeOtherFormName",
        )
        .flush(null);
      await sleep();
    });

    it("names every deleted form in one confirmation", async () => {
      await runMutationOnSuccess(service.deleteProcessDefinitionForms(), {
        processDefinitionKey: "fakeProcessDefinitionKey",
        names: ["fakeFormName", "fakeOtherFormName"],
      });

      expect(utilService.openSnackbar).toHaveBeenCalledTimes(1);
      expect(utilService.openSnackbar).toHaveBeenCalledWith(
        "msg.bpmn.task-forms.deleted",
        { namen: "fakeFormName, fakeOtherFormName" },
      );
    });
  });

  describe("mutations that change the process definitions", () => {
    let invalidateQueries: jest.SpyInstance;

    beforeEach(() => {
      invalidateQueries = jest
        .spyOn(testQueryClient, "invalidateQueries")
        .mockResolvedValue(undefined);
    });

    const expectListingInvalidated = () =>
      expect(invalidateQueries).toHaveBeenCalledWith({
        queryKey: ["/rest/bpmn-process-definitions"],
      });

    it("invalidates every listing variant after an upload", async () => {
      await runMutationOnSuccess(service.uploadProcessDefinitionQuery(), {
        filename: "fakeFilename.bpmn",
        content: "<definitions />",
      });

      expectListingInvalidated();
    });

    it("invalidates every listing variant after deleting a definition", async () => {
      await runMutationOnSuccess(service.deleteProcessDefinition(), {
        key: "fakeProcessDefinitionKey",
        name: "fakeProcessDefinitionName",
      });

      expectListingInvalidated();
    });

    it("invalidates every listing variant after uploading forms", async () => {
      await runMutationOnSuccess(
        service.uploadProcessDefinitionForms("fakeProcessDefinitionKey"),
        [{ filename: "fakeFormName.json", content: "{}" }],
      );

      expectListingInvalidated();
    });

    it("invalidates every listing variant after uploading forms of which one fails, because the others are saved", async () => {
      injectTestMutation(
        service.uploadProcessDefinitionForms("fakeProcessDefinitionKey"),
      ).mutate([
        { filename: "fakeFormName.json", content: "{}" },
        { filename: "fakeOtherFormName.json", content: "{}" },
      ]);
      await sleep();
      const [saved, failed] = httpTestingController.match(
        "/rest/bpmn-process-definitions/fakeProcessDefinitionKey/forms",
      );
      saved.flush(null);
      failed.flush(null, { status: 400, statusText: "Bad Request" });
      await sleep();

      expectListingInvalidated();
    });

    it("invalidates every listing variant after deleting forms of which one fails, because the others are deleted", async () => {
      injectTestMutation(service.deleteProcessDefinitionForms()).mutate({
        processDefinitionKey: "fakeProcessDefinitionKey",
        names: ["fakeFormName", "fakeOtherFormName"],
      });
      await sleep();
      httpTestingController
        .expectOne(
          "/rest/bpmn-process-definitions/fakeProcessDefinitionKey/forms/fakeFormName",
        )
        .flush(null);
      httpTestingController
        .expectOne(
          "/rest/bpmn-process-definitions/fakeProcessDefinitionKey/forms/fakeOtherFormName",
        )
        .flush(null, { status: 400, statusText: "Bad Request" });
      await sleep();

      expectListingInvalidated();
    });

    it("invalidates every listing variant after deleting forms", async () => {
      await runMutationOnSuccess(service.deleteProcessDefinitionForms(), {
        processDefinitionKey: "fakeProcessDefinitionKey",
        names: ["fakeFormName"],
      });

      expectListingInvalidated();
    });
  });
});
