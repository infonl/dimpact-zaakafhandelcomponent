/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { MatDialog, MatDialogRef } from "@angular/material/dialog";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { provideTranslateService } from "@ngx-translate/core";
import { notifyManager } from "@tanstack/query-core";
import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of } from "rxjs";
import { createMutationOptions, fromPartial } from "src/test-helpers";
import { sleep } from "../../../../../setupJest";
import { FoutAfhandelingService } from "../../../fout-afhandeling/fout-afhandeling.service";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { BpmnService } from "../../bpmn.service";
import { readFileContent } from "../file.helper";
import { BpmnProcessDefinitionItemComponent } from "./bpmn-process-definition-item.component";

jest.mock("../file.helper", () => ({
  ...jest.requireActual("../file.helper"),
  readFileContent: jest.fn(),
}));

function makeFileList(...files: File[]): FileList {
  return fromPartial<FileList>({
    ...files,
    length: files.length,
    item: (index: number) => files[index] ?? null,
  });
}

const uploadedForm: GeneratedType<"RestBpmnProcessDefinitionForm"> = {
  formKey: "form-uploaded",
  title: "Uploaded Form",
  isUploaded: true,
};

const missingForm: GeneratedType<"RestBpmnProcessDefinitionForm"> = {
  formKey: "form-missing",
  title: "Missing Form",
  isUploaded: false,
};

const orphanedForm: GeneratedType<"RestBpmnProcessDefinitionForm"> = {
  formKey: "form-orphaned",
  title: "Orphaned Form",
  isUploaded: true,
};

const baseProcessDefinition = fromPartial<
  GeneratedType<"RestBpmnProcessDefinition">
>({
  id: "pd-1",
  key: "test-key",
  name: "Test Process",
  version: 2,
  details: {
    isInUse: false,
    uploadDate: "2026-01-15T10:00:00Z",
    modificationDate: "2026-02-20T14:30:00Z",
    documentation: "Test documentation",
    forms: [uploadedForm, missingForm],
    orphanedForms: [],
  },
});

type ProcessDefinitionDetails = NonNullable<
  GeneratedType<"RestBpmnProcessDefinition">["details"]
>;

function withDetails(details: Partial<ProcessDefinitionDetails>) {
  return fromPartial<GeneratedType<"RestBpmnProcessDefinition">>({
    ...baseProcessDefinition,
    details: { ...baseProcessDefinition.details, ...details },
  });
}

describe(BpmnProcessDefinitionItemComponent.name, () => {
  let bpmnService: Pick<
    BpmnService,
    | "uploadProcessDefinitionForms"
    | "deleteProcessDefinitionForms"
    | "downloadProcessDefinitionZip"
  >;
  let foutAfhandelingService: Pick<FoutAfhandelingService, "foutAfhandelen">;
  let uploadProcessDefinitionFormsMutation: ReturnType<
    typeof createMutationOptions<
      object,
      { filename: string; content: string }[]
    >
  >;
  let deleteProcessDefinitionFormsMutation: ReturnType<
    typeof createMutationOptions<
      object,
      { processDefinitionKey: string; names: string[] }
    >
  >;
  let downloadProcessDefinitionZipMutation: ReturnType<
    typeof createMutationOptions<object, { key: string; version: number }>
  >;
  let dialogOpen: jest.SpyInstance;
  let container: HTMLElement;
  let detectChanges: () => void;

  const user = userEvent.setup({ delay: null });

  async function setup(processDefinition = baseProcessDefinition) {
    const rendered = await render(BpmnProcessDefinitionItemComponent, {
      inputs: { processDefinition },
      imports: [NoopAnimationsModule],
      providers: [
        provideTranslateService(),
        { provide: BpmnService, useValue: bpmnService },
        { provide: FoutAfhandelingService, useValue: foutAfhandelingService },
      ],
    });
    container = rendered.container;
    detectChanges = () => rendered.detectChanges();
    // the mat-table creates its row views in one pass and binds the cells in the next
    rendered.detectChanges();
  }

  function fileInput() {
    // eslint-disable-next-line no-restricted-syntax, testing-library/no-node-access -- the file input is `display: none` and label-less by design; the upload button opens it programmatically, so it is not in the accessibility tree
    return container.querySelector<HTMLInputElement>('input[type="file"]')!;
  }

  function dropFiles(...files: File[]) {
    fireEvent.drop(
      screen.getByRole("heading", {
        name: "bpmn.process-definition.card.task-forms.title",
      }),
      { dataTransfer: { files: makeFileList(...files) } },
    );
  }

  function rowOf(formKey: string) {
    return screen.getByRole("row", { name: new RegExp(formKey) });
  }

  function confirmNextDialog() {
    dialogOpen.mockReturnValue(
      fromPartial<MatDialogRef<unknown>>({ afterClosed: () => of(true) }),
    );
  }

  beforeEach(() => {
    dialogOpen = jest
      .spyOn(MatDialog.prototype, "open")
      .mockReturnValue(
        fromPartial<MatDialogRef<unknown>>({ afterClosed: () => of(false) }),
      );
    uploadProcessDefinitionFormsMutation = createMutationOptions<
      object,
      { filename: string; content: string }[]
    >({});
    deleteProcessDefinitionFormsMutation = createMutationOptions<
      object,
      { processDefinitionKey: string; names: string[] }
    >({});
    downloadProcessDefinitionZipMutation = createMutationOptions<
      object,
      { key: string; version: number }
    >({});
    bpmnService = {
      uploadProcessDefinitionForms: jest
        .fn()
        .mockReturnValue(uploadProcessDefinitionFormsMutation),
      deleteProcessDefinitionForms: jest
        .fn()
        .mockReturnValue(deleteProcessDefinitionFormsMutation),
      downloadProcessDefinitionZip: jest
        .fn()
        .mockReturnValue(downloadProcessDefinitionZipMutation),
    };
    foutAfhandelingService = { foutAfhandelen: jest.fn() };
  });

  afterEach(() => {
    jest.useRealTimers();
  });

  it("shows the version, key and documentation of the process definition", async () => {
    await setup();

    expect(screen.getByText("test-key")).toBeVisible();
    expect(screen.getByText("Test documentation")).toBeVisible();
    expect(
      // eslint-disable-next-line no-restricted-syntax, testing-library/no-node-access -- zac-static-text renders a <label> that is not associated with a form control, so its value cannot be reached by role or label query
      container.querySelector('zac-static-text[label="versie"]'),
    ).toHaveTextContent("2");
  });

  describe("downloading the process definition", () => {
    const downloadButton = () =>
      screen.getByRole("button", {
        name: "bpmn.process-definition.card.details.button.download",
      });

    it("downloads the key and version on screen", async () => {
      await setup();

      await user.click(downloadButton());
      await sleep();

      expect(
        downloadProcessDefinitionZipMutation.mutationFn,
      ).toHaveBeenCalledWith(
        { key: "test-key", version: 2 },
        expect.anything(),
      );
    });

    it("disables the button while the download is running", async () => {
      // let the mutation state reach the template without waiting for a batch
      notifyManager.setScheduler((fn) => fn());
      try {
        let finishDownload!: (value: object) => void;
        downloadProcessDefinitionZipMutation.mutationFn.mockReturnValue(
          new Promise<object>((resolve) => {
            finishDownload = resolve;
          }),
        );
        await setup();

        await user.click(downloadButton());
        await sleep();
        detectChanges();

        expect(downloadButton()).toBeDisabled();

        finishDownload({});
        await sleep();
        detectChanges();

        expect(downloadButton()).toBeEnabled();
      } finally {
        notifyManager.setScheduler((fn) => setTimeout(fn, 0));
      }
    });
  });

  it("tells the user when the process definition is in use", async () => {
    await setup(withDetails({ isInUse: true }));

    expect(
      screen.getByText("bpmn.process-definition.card.details.in-use"),
    ).toBeVisible();
  });

  it("says nothing about being in use when it is not", async () => {
    await setup();

    expect(
      screen.queryByText("bpmn.process-definition.card.details.in-use"),
    ).not.toBeInTheDocument();
  });

  it("warns when not every task form has been uploaded", async () => {
    await setup();

    expect(
      screen.getByText("bpmn.process-definition.card.task-forms.title.tooltip"),
    ).toBeVisible();
  });

  it("does not warn when every task form has been uploaded", async () => {
    await setup(withDetails({ forms: [uploadedForm] }));

    expect(
      screen.queryByText(
        "bpmn.process-definition.card.task-forms.title.tooltip",
      ),
    ).not.toBeInTheDocument();
  });

  it("shows a row per task form and marks the uploaded ones", async () => {
    await setup();

    expect(
      within(rowOf("form-uploaded")).getByText("check_circle"),
    ).toBeVisible();
    expect(within(rowOf("form-missing")).getByText("error")).toBeVisible();
  });

  it("shows an empty message when there are no task forms", async () => {
    await setup(withDetails({ forms: [] }));

    expect(screen.queryAllByRole("row", { name: /form-/ })).toHaveLength(0);
    expect(screen.getByText("msg.geen.gegevens.gevonden")).toBeVisible();
  });

  it("only offers to delete task forms that have been uploaded", async () => {
    await setup();

    expect(
      within(rowOf("form-uploaded")).getByRole("button", {
        name: "actie.verwijderen",
      }),
    ).toBeEnabled();
    expect(
      within(rowOf("form-missing")).queryByRole("button", {
        name: "actie.verwijderen",
      }),
    ).not.toBeInTheDocument();
  });

  it("does not allow deleting task forms of a process definition that is in use", async () => {
    await setup(withDetails({ isInUse: true }));

    expect(
      within(rowOf("form-uploaded")).getByRole("button", {
        name: "actie.verwijderen",
      }),
    ).toBeDisabled();
  });

  it("opens the file picker from the upload button", async () => {
    await setup();
    const click = jest.spyOn(fileInput(), "click");

    await user.click(
      screen.getByRole("button", {
        name: "bpmn.process-definition.task-forms.button.upload.title",
      }),
    );

    expect(click).toHaveBeenCalled();
  });

  it("uploads the chosen task form", async () => {
    jest.useFakeTimers();
    const fileContent = '{"form": true}';
    (readFileContent as jest.Mock).mockResolvedValue(fileContent);
    await setup();

    await user.upload(fileInput(), new File([fileContent], "test-form.json"));
    await jest.advanceTimersByTimeAsync(0);

    expect(bpmnService.uploadProcessDefinitionForms).toHaveBeenCalledWith(
      "test-key",
    );
    expect(
      uploadProcessDefinitionFormsMutation.mutationFn,
    ).toHaveBeenCalledWith(
      [{ filename: "test-form.json", content: fileContent }],
      expect.anything(),
    );
  });

  it("stops warning once every missing task form has been uploaded", async () => {
    (readFileContent as jest.Mock).mockResolvedValue("{}");
    await setup();

    await user.upload(fileInput(), new File(["{}"], "form-missing.json"));
    await sleep();
    detectChanges();

    await waitFor(() =>
      expect(
        screen.queryByText(
          "bpmn.process-definition.card.task-forms.title.tooltip",
        ),
      ).not.toBeInTheDocument(),
    );
  });

  it("lets the same task form be chosen again after uploading it", async () => {
    (readFileContent as jest.Mock).mockResolvedValue("{}");
    await setup();

    await user.upload(fileInput(), new File(["{}"], "test-form.json"));

    expect(fileInput().value).toBe("");
  });

  it("reports a task form that cannot be read", async () => {
    const error = new Error("read error");
    (readFileContent as jest.Mock).mockRejectedValue(error);
    await setup();

    await user.upload(fileInput(), new File(["bad"], "bad.json"));
    await sleep();

    expect(foutAfhandelingService.foutAfhandelen).toHaveBeenCalledWith(error);
  });

  it("uploads dropped task forms", async () => {
    jest.useFakeTimers();
    const fileContent = '{"form": true}';
    (readFileContent as jest.Mock).mockResolvedValue(fileContent);
    await setup();

    dropFiles(new File([fileContent], "dropped-form.json"));
    await jest.advanceTimersByTimeAsync(0);

    expect(bpmnService.uploadProcessDefinitionForms).toHaveBeenCalledWith(
      "test-key",
    );
    expect(
      uploadProcessDefinitionFormsMutation.mutationFn,
    ).toHaveBeenCalledWith(
      [{ filename: "dropped-form.json", content: fileContent }],
      expect.anything(),
    );
  });

  it("accepts a dropped task form whose extension is upper case", async () => {
    const fileContent = '{"form": true}';
    (readFileContent as jest.Mock).mockResolvedValue(fileContent);
    await setup();

    dropFiles(new File([fileContent], "form.JSON"));
    await sleep();

    expect(bpmnService.uploadProcessDefinitionForms).toHaveBeenCalledWith(
      "test-key",
    );
    expect(
      uploadProcessDefinitionFormsMutation.mutationFn,
    ).toHaveBeenCalledWith(
      [{ filename: "form.JSON", content: fileContent }],
      expect.anything(),
    );
  });

  it("ignores dropped files that are not task forms", async () => {
    await setup();

    dropFiles(new File(["<bpmn/>"], "process.bpmn"));
    await sleep();

    expect(
      uploadProcessDefinitionFormsMutation.mutationFn,
    ).not.toHaveBeenCalled();
  });

  it("reports a dropped task form that cannot be read", async () => {
    const error = new Error("read error");
    (readFileContent as jest.Mock).mockRejectedValue(error);
    await setup();

    dropFiles(new File(["bad"], "bad.json"));
    await sleep();

    expect(foutAfhandelingService.foutAfhandelen).toHaveBeenCalledWith(error);
  });

  it("asks for confirmation naming the task form to delete", async () => {
    await setup();

    await user.click(
      within(rowOf("form-uploaded")).getByRole("button", {
        name: "actie.verwijderen",
      }),
    );

    const dialogData = dialogOpen.mock.calls[0][1].data;
    expect(dialogData._melding.key).toBe("msg.bpmn.task-forms.delete.confirm");
    expect(dialogData._melding.args).toEqual({ naam: "form-uploaded" });
  });

  it("deletes the task form once confirmed", async () => {
    await setup();
    confirmNextDialog();

    await user.click(
      within(rowOf("form-uploaded")).getByRole("button", {
        name: "actie.verwijderen",
      }),
    );
    await sleep();

    expect(
      deleteProcessDefinitionFormsMutation.mutationFn,
    ).toHaveBeenCalledWith(
      { processDefinitionKey: "test-key", names: ["form-uploaded"] },
      expect.anything(),
    );
  });

  it("keeps the task form when the confirmation is cancelled", async () => {
    await setup();

    await user.click(
      within(rowOf("form-uploaded")).getByRole("button", {
        name: "actie.verwijderen",
      }),
    );
    await sleep();

    expect(
      deleteProcessDefinitionFormsMutation.mutationFn,
    ).not.toHaveBeenCalled();
  });

  it("does not show the orphaned forms section when there are none", async () => {
    await setup();

    expect(
      screen.queryByText(
        "bpmn.process-definition.card.task-forms.orphaned.title",
      ),
    ).not.toBeInTheDocument();
  });

  it("deletes every orphaned form at once", async () => {
    await setup(withDetails({ orphanedForms: [orphanedForm] }));

    await user.click(
      screen.getByRole("button", {
        name: "bpmn.process-definition.card.task-forms.orphaned.title",
      }),
    );

    expect(screen.getByText("form-orphaned")).toBeVisible();

    await user.click(
      screen.getByRole("button", {
        name: "bpmn.process-definition.task-forms.orphaned.button.delete.title",
      }),
    );
    await sleep();

    expect(
      deleteProcessDefinitionFormsMutation.mutationFn,
    ).toHaveBeenCalledWith(
      { processDefinitionKey: "test-key", names: ["form-orphaned"] },
      expect.anything(),
    );
  });
});
