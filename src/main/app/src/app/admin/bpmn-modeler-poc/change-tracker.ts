/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { computed, signal } from "@angular/core";

export type CommandStackTrigger = "execute" | "undo" | "redo" | "clear" | null;

export class ChangeTracker {
  private readonly changeCount = signal(0);
  private readonly savedChangeCount = signal<number | null>(0);

  readonly hasChanges = computed(
    () => this.changeCount() !== this.savedChangeCount(),
  );

  track(trigger: CommandStackTrigger) {
    switch (trigger) {
      case "execute": {
        const savedChangeCount = this.savedChangeCount();
        // a new change after undo drops the saved state from the redo stack
        if (
          savedChangeCount !== null &&
          this.changeCount() < savedChangeCount
        ) {
          this.savedChangeCount.set(null);
        }
        this.changeCount.update((count) => count + 1);
        break;
      }
      case "redo":
        this.changeCount.update((count) => count + 1);
        break;
      case "undo":
        this.changeCount.update((count) => count - 1);
        break;
    }
  }

  currentChange() {
    return this.changeCount();
  }

  markSaved(change: number) {
    this.savedChangeCount.set(change);
  }

  // bpmn-js clears the command stack on import without a changed event
  reset() {
    this.changeCount.set(0);
    this.markSaved(0);
  }
}
