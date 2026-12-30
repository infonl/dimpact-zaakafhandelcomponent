/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { signal } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { Router } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor } from "@testing-library/angular";
import { injectPendingTestMutation } from "src/test-helpers";
import { testQueryClient } from "../../../../setupJest";
import { Progress, UtilService } from "../service/util.service";
import { LoadingComponent } from "./loading.component";

describe(LoadingComponent.name, () => {
  const progressBar = () => screen.getByRole("progressbar", { hidden: true });

  async function progressBarHasMode(mode: string) {
    await waitFor(() => expect(progressBar()).toHaveAttribute("mode", mode));
  }

  async function renderIdle() {
    const progress = signal<Progress | null>(null);
    await render(LoadingComponent, {
      providers: [
        provideTranslateService(),
        {
          provide: UtilService,
          useValue: { progress } satisfies Pick<UtilService, "progress">,
        },
      ],
    });
    await progressBarHasMode("determinate");
    return { progress };
  }

  it("should show a determinate progress bar at 100% when idle", async () => {
    await renderIdle();

    expect(progressBar()).toHaveAttribute("mode", "determinate");
    expect(progressBar()).toHaveAttribute("aria-valuenow", "100");
  });

  it("hides the idle bar from screen readers, because nothing is in progress", async () => {
    await renderIdle();

    expect(screen.queryByRole("progressbar")).not.toBeInTheDocument();
  });

  describe("while the router navigates", () => {
    it("should show a query progress bar", async () => {
      await renderIdle();
      const router = TestBed.inject(Router);
      router.resetConfig([
        {
          path: "slow",
          canActivate: [() => new Promise(() => {})],
          children: [],
        },
      ]);

      void router.navigateByUrl("/slow");

      await progressBarHasMode("query");
    });
  });

  describe("when something reports its progress", () => {
    const uploadProgress = {
      percentage: 40,
      description: "msg.document.uploaden.voortgang",
    };

    it("should show how far along it is", async () => {
      const { progress } = await renderIdle();

      progress.set(uploadProgress);

      await waitFor(() =>
        expect(progressBar()).toHaveAttribute("aria-valuenow", "40"),
      );
      expect(progressBar()).toHaveAttribute("mode", "determinate");
    });

    it("should name the action it is reporting on, so the bar has an accessible name", async () => {
      const { progress } = await renderIdle();

      progress.set(uploadProgress);

      expect(
        await screen.findByRole("progressbar", {
          name: "msg.document.uploaden.voortgang",
        }),
      ).toBeInTheDocument();
    });

    it("should show the progress instead of the indeterminate bar of the mutation that carries it", async () => {
      const { progress } = await renderIdle();
      injectPendingTestMutation().mutation.mutate();
      await progressBarHasMode("indeterminate");

      progress.set(uploadProgress);

      await progressBarHasMode("determinate");
      expect(progressBar()).toHaveAttribute("aria-valuenow", "40");
    });
  });

  describe("when TanStack Query is active", () => {
    it("should show an indeterminate progress bar while mutating", async () => {
      await renderIdle();

      injectPendingTestMutation().mutation.mutate();

      await progressBarHasMode("indeterminate");
    });

    it("should show a query progress bar while fetching", async () => {
      await renderIdle();

      // Swallow CancelledError thrown when testQueryClient.clear() cancels
      // the in-flight query in setupJest's global afterEach.
      void testQueryClient
        .query({
          queryKey: ["test-fetching"],
          queryFn: () => new Promise<void>(() => {}),
        })
        .catch(() => {});

      await progressBarHasMode("query");
    });
  });
});
