/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { computed, effect, inject, Signal } from "@angular/core";
import { MatDialogRef } from "@angular/material/dialog";

/**
 * The write a dialog runs on confirm. Build it with {@link dialogWrite} from the caller's mutation.
 */
export type DialogWrite<TInput> = {
  isPending: Signal<boolean>;
  mutateAsync: (input: TInput) => Promise<unknown>;
};

/**
 * Hands a mutation, as returned by `injectMutation`, to a dialog, with the way the dialog's input
 * (for example the reden that the user typed) becomes the variables of that mutation.
 */
export function dialogWrite<TInput, TVariables>(
  mutation: {
    mutateAsync: (variables: TVariables) => Promise<unknown>;
    isPending: Signal<boolean>;
  },
  variables: (input: TInput) => TVariables,
): DialogWrite<TInput> {
  return {
    isPending: mutation.isPending,
    mutateAsync: (input) => mutation.mutateAsync(variables(input)),
  };
}

/**
 * Runs the write of a dialog: the dialog cannot close while the mutation is pending, and closes
 * with `true` after a success and with `false` after a failure, which the mutation cache reports.
 * Without a write, confirming closes the dialog with `true`.
 */
export function injectDialogWrite<TInput>(
  write: DialogWrite<TInput> | undefined,
) {
  const dialogRef = inject(MatDialogRef);
  const isPending = computed(() => write?.isPending() ?? false);

  effect(() => {
    dialogRef.disableClose = isPending();
  });

  return {
    isPending,
    run(input: TInput) {
      if (!write) {
        dialogRef.close(true);
        return;
      }
      write.mutateAsync(input).then(
        () => dialogRef.close(true),
        () => dialogRef.close(false),
      );
    },
  };
}
