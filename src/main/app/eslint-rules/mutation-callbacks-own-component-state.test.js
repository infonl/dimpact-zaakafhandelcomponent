/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

const { describe, it } = require("node:test");
const { RuleTester } = require("eslint");
const tseslint = require("typescript-eslint");
const { RULE_NAME, rule } = require("./mutation-callbacks-own-component-state");

RuleTester.describe = describe;
RuleTester.it = it;

const ruleTester = new RuleTester({
  languageOptions: { parser: tseslint.parser },
});

const invalid = (code, messageId, filename) => ({
  code,
  errors: [{ messageId }],
  ...(filename ? { filename } : {}),
});

ruleTester.run(RULE_NAME, rule, {
  valid: [
    "injectMutation(() => ({ ...this.service.save(), onSuccess: () => this.dialogRef.close(true) }));",
    "injectMutation(() => ({ ...this.service.save(), onSuccess: (response) => this.form.reset(response) }));",
    "injectMutation(() => { return { ...this.service.save(), onError: () => this.lastSubmitFailed.set(true) }; });",
    "effect(() => { this.dialogRef.disableClose = this.mutation.isPending(); });",
    "this.mutation.mutate(variables);",
    "void this.mutation.mutateAsync(variables);",
    "this.router.navigate(['/zaken']);",
    {
      code: "const options = mutationOptions({ mutationKey: ['x'], mutationFn, onSuccess: () => undefined });",
      filename: "src/app/x/x.component.ts",
    },
    {
      code: "class Service { save() { return this.zacQueryClient.withEffects(this.zacQueryClient.POST('/rest/x'), { onSuccess: () => this.utilService.openSnackbar('x') }); } }",
      filename: "src/app/x/x.service.ts",
    },
    {
      code: "const value = { onSuccess: () => undefined };",
      filename: "src/app/x/x.service.ts",
    },
  ],
  invalid: [
    invalid(
      "injectMutation(() => ({ ...this.service.save(), onSuccess: () => this.utilService.openSnackbar('msg.x') }));",
      "platformEffect",
    ),
    invalid(
      "injectMutation(() => ({ ...this.service.save(), onError: () => this.utilService.openSnackbarError('msg.x') }));",
      "platformEffect",
    ),
    invalid(
      "injectMutation(() => ({ ...this.service.save(), onSuccess: () => { void this.router.navigate(['/zaken']); } }));",
      "platformEffect",
    ),
    invalid(
      "injectMutation(() => ({ ...this.service.download(), onSuccess: (blob) => this.utilService.downloadBlobResponse(blob, 'x.csv') }));",
      "platformEffect",
    ),
    invalid(
      "injectMutation(() => ({ ...this.service.save(), onError: (error) => this.foutAfhandelingService.foutAfhandelen(error) }));",
      "platformEffect",
    ),
    invalid(
      "injectMutation(() => ({ ...this.service.edit(), onSuccess: (url) => window.open(url) }));",
      "windowOpen",
    ),
    invalid(
      "injectMutation(() => ({ ...this.service.save(), onMutate: () => this.loading.set(true) }));",
      "manualLoading",
    ),
    invalid(
      "injectMutation(() => ({ ...this.service.save(), onMutate: () => { this.dialogRef.disableClose = true; } }));",
      "manualLoading",
    ),
    invalid(
      "injectMutation(() => ({ ...this.service.save(), onMutate: () => this.utilService.setLoading(true) }));",
      "platformEffect",
    ),
    invalid(
      "this.mutation.mutate(variables, { onSuccess: () => this.close() });",
      "mutateCallbacks",
    ),
    invalid(
      "this.mutation.mutateAsync(variables, { onSettled: () => this.close() });",
      "mutateCallbacks",
    ),
    invalid(
      "this.mutation.mutateAsync(variables).then(() => this.close());",
      "mutateAsyncChain",
    ),
    invalid(
      "this.mutation.mutateAsync(variables).finally(() => this.close());",
      "mutateAsyncChain",
    ),
    invalid(
      "class Service { save() { return { ...this.zacQueryClient.POST('/rest/x'), onSuccess: () => this.utilService.openSnackbar('x') }; } }",
      "serviceCallback",
      "src/app/x/x.service.ts",
    ),
    invalid(
      "class Service { save() { return mutationOptions({ mutationKey: ['x'], mutationFn, onSettled: () => undefined }); } }",
      "serviceCallback",
      "src/app/x/x.service.ts",
    ),
  ],
});
