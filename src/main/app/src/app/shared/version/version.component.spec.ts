/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import { sleep } from "../../../../setupJest";
import { GeneratedType } from "../utils/generated-types";
import { VersionComponent, VersionLayout } from "./version.component";

const BUILD_INFORMATIE_URL = "/rest/health-check/build-informatie";

describe(VersionComponent.name, () => {
  const buildInformatie: GeneratedType<"RestBuildInformation"> = {
    versienummer: "1.2.3",
    buildId: "build-42",
    buildDatumTijd: "2024-01-15T12:00:00",
    commit: "abc123",
  };

  const renderVersion = (layout?: VersionLayout) =>
    render(VersionComponent, {
      inputs: { layout },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        const translateService = testBed.inject(TranslateService);
        translateService.setTranslation("nl", {
          "health-check.build-informatie.version": "Versie: {{version}}",
          "health-check.build-informatie.build": "Build: {{build}}",
          "health-check.build-informatie.commit": "Commit: {{commit}}",
        });
        translateService.use("nl");
      },
    });

  async function setup(
    layout?: VersionLayout,
    response: GeneratedType<"RestBuildInformation"> = buildInformatie,
  ) {
    const view = await renderVersion(layout);
    await sleep();
    TestBed.inject(HttpTestingController)
      .expectOne(BUILD_INFORMATIE_URL)
      .flush(response);
    return view;
  }

  const inChip = { selector: "mat-chip *" };
  const inCard = { selector: "mat-card *" };

  it("should show chip and not card in normal layout by default", async () => {
    await setup();

    expect(await screen.findByText("Versie: 1.2.3", inChip)).toBeVisible();
    expect(screen.queryByText(/Versie/, inCard)).not.toBeInTheDocument();
  });

  it("should show card and not chip in verbose layout", async () => {
    await setup(VersionLayout.VERBOSE);

    expect(await screen.findByText("Versie: 1.2.3", inCard)).toBeVisible();
    expect(screen.queryByText(/Versie/, inChip)).not.toBeInTheDocument();
  });

  it("shows the chip and not the card in NORMAL layout", async () => {
    await setup(VersionLayout.NORMAL);

    expect(await screen.findByText("Versie: 1.2.3", inChip)).toBeVisible();
    expect(screen.queryByText(/Versie/, inCard)).not.toBeInTheDocument();
  });

  it("switches from the card back to the chip once the layout changes from VERBOSE to NORMAL", async () => {
    const { rerender } = await setup(VersionLayout.VERBOSE);
    expect(
      await screen.findByText("Versie: 1.2.3", inCard),
    ).toBeInTheDocument();

    await rerender({ inputs: { layout: VersionLayout.NORMAL } });

    expect(screen.getByText("Versie: 1.2.3", inChip)).toBeVisible();
    expect(screen.queryByText(/Versie/, inCard)).not.toBeInTheDocument();
  });

  it("does not read the build information again when the layout changes", async () => {
    const { rerender } = await setup();
    expect(
      await screen.findByText("Versie: 1.2.3", inChip),
    ).toBeInTheDocument();

    await rerender({ inputs: { layout: VersionLayout.VERBOSE } });
    await sleep();

    expect(screen.getByText("Versie: 1.2.3", inCard)).toBeVisible();
    TestBed.inject(HttpTestingController).expectNone(BUILD_INFORMATIE_URL);
  });

  it("should show version, build and commit in verbose layout when all info is present", async () => {
    await setup(VersionLayout.VERBOSE);

    expect(await screen.findByText("Versie: 1.2.3", inCard)).toBeVisible();
    expect(screen.getByText("Build: build-42", inCard)).toBeVisible();
    expect(screen.getByText("Commit: abc123", inCard)).toBeVisible();
  });

  it("should hide build info in verbose layout when buildId is absent", async () => {
    await setup(VersionLayout.VERBOSE, { ...buildInformatie, buildId: null });

    expect(await screen.findByText("Versie: 1.2.3", inCard)).toBeVisible();
    expect(screen.queryByText(/Build/)).not.toBeInTheDocument();
    expect(screen.getByText("Commit: abc123", inCard)).toBeVisible();
  });

  describe("the version label", () => {
    it("shows the version number in upper case", async () => {
      await setup(undefined, { ...buildInformatie, versienummer: "v1.2.3" });

      expect(await screen.findByText("Versie: V1.2.3")).toBeInTheDocument();
    });

    it("shows no placeholder when the build information has no version number", async () => {
      await setup(undefined, { ...buildInformatie, versienummer: null });
      expect(await screen.findByText("Build: build-42")).toBeInTheDocument();

      expect(screen.getByText("Versie:")).toBeInTheDocument();
    });

    it("shows no placeholder while the build information is loading", async () => {
      await renderVersion();

      expect(screen.getByText("Versie:")).toBeInTheDocument();
    });
  });

  it("should hide commit info in verbose layout when commit is absent", async () => {
    await setup(VersionLayout.VERBOSE, { ...buildInformatie, commit: null });

    expect(await screen.findByText("Versie: 1.2.3", inCard)).toBeVisible();
    expect(screen.getByText("Build: build-42", inCard)).toBeVisible();
    expect(screen.queryByText(/Commit/)).not.toBeInTheDocument();
  });
});
