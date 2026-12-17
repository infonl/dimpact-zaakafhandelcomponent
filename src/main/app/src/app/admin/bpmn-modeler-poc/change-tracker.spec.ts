/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ChangeTracker } from "./change-tracker";

describe("ChangeTracker", () => {
  it("should have no changes after a reset", () => {
    const tracker = new ChangeTracker();
    tracker.track("execute");

    tracker.reset();

    expect(tracker.hasChanges()).toBe(false);
  });

  it("should have changes after an edit, and none after undoing that edit", () => {
    const tracker = new ChangeTracker();

    tracker.track("execute");
    expect(tracker.hasChanges()).toBe(true);

    tracker.track("undo");
    expect(tracker.hasChanges()).toBe(false);
  });

  it("should have no changes after a redo back to the saved state", () => {
    const tracker = new ChangeTracker();
    tracker.track("execute");
    tracker.markSaved(tracker.currentChange());

    tracker.track("undo");
    expect(tracker.hasChanges()).toBe(true);

    tracker.track("redo");
    expect(tracker.hasChanges()).toBe(false);
  });

  it("should keep the changes after an undo below the saved state and a new edit, because the saved state is then gone from the redo stack", () => {
    const tracker = new ChangeTracker();
    tracker.track("execute");
    tracker.markSaved(tracker.currentChange());
    tracker.track("undo");

    tracker.track("execute");

    expect(tracker.hasChanges()).toBe(true);
    tracker.track("undo");
    expect(tracker.hasChanges()).toBe(true);
  });

  it("should mark as saved only the edits made before the file was written", () => {
    const tracker = new ChangeTracker();
    tracker.track("execute");
    const changeInFile = tracker.currentChange();

    tracker.track("execute");
    tracker.markSaved(changeInFile);

    expect(tracker.hasChanges()).toBe(true);
    tracker.track("undo");
    expect(tracker.hasChanges()).toBe(false);
  });

  it("should not count a clear of the command stack as a change", () => {
    const tracker = new ChangeTracker();

    tracker.track("clear");

    expect(tracker.hasChanges()).toBe(false);
  });
});
