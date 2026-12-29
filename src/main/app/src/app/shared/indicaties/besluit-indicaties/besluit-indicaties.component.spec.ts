/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TranslateLoader, provideTranslateService } from "@ngx-translate/core";
import { render, screen, within } from "@testing-library/angular";
import { of } from "rxjs";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../utils/generated-types";
import { IndicatiesLayout } from "../indicaties.component";
import { BesluitIndicatiesComponent } from "./besluit-indicaties.component";

const translations = {
  "besluit.vervalreden.ingetrokken-overheid": "Ingetrokken door de overheid",
  "besluit.vervalreden.ingetrokken-belanghebbende":
    "Ingetrokken door de belanghebbende",
};

const makeBesluit = (
  fields: Partial<GeneratedType<"RestBesluit">> = {},
): GeneratedType<"RestBesluit"> =>
  fromPartial<GeneratedType<"RestBesluit">>({
    isIngetrokken: false,
    ...fields,
  });

const setup = async (besluit: GeneratedType<"RestBesluit">) => {
  const view = await render(BesluitIndicatiesComponent, {
    inputs: { besluit, layout: IndicatiesLayout.EXTENDED },
    providers: [
      provideTranslateService({
        loader: {
          provide: TranslateLoader,
          useValue: { getTranslation: () => of(translations) },
        },
        lang: "nl",
      }),
    ],
  });
  await view.fixture.whenStable();
  return view;
};

const chipWithTooltip = (tooltip: string) =>
  screen.getByRole("presentation", { description: tooltip });

describe(BesluitIndicatiesComponent.name, () => {
  it("shows no indicaties when the besluit is not ingetrokken", async () => {
    await setup(makeBesluit({ isIngetrokken: false }));

    expect(screen.queryAllByRole("option")).toHaveLength(0);
  });

  it("shows INGETROKKEN as a plain 'stop' chip with the translated vervalreden as tooltip", async () => {
    await setup(
      makeBesluit({
        isIngetrokken: true,
        vervalreden: "ingetrokken_overheid",
      }),
    );

    const chip = chipWithTooltip("Ingetrokken door de overheid");
    const option = within(chip).getByRole("option", {
      name: "indicatie.ingetrokken",
    });
    expect(within(option).getByText("stop")).toBeInTheDocument();
    expect(chip).not.toHaveClass("mat-mdc-chip-highlighted");
  });

  it("shows INGETROKKEN without a tooltip when the besluit has no vervalreden", async () => {
    await setup(makeBesluit({ isIngetrokken: true, vervalreden: null }));

    expect(
      screen.getByRole("option", { name: "indicatie.ingetrokken" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("presentation", {
        description: /besluit.vervalreden/,
      }),
    ).not.toBeInTheDocument();
  });

  it("shows INGETROKKEN once the besluit input changes to an ingetrokken besluit", async () => {
    const { rerender } = await setup(makeBesluit({ isIngetrokken: false }));

    fixture.componentRef.setInput(
      "besluit",
      makeBesluit({
        isIngetrokken: true,
        vervalreden: "ingetrokken_belanghebbende",
      }),
    );
    fixture.detectChanges();
    await fixture.whenStable();

    const chip = await screen.findByRole("presentation", {
      description: "Ingetrokken door de belanghebbende",
    });
    expect(
      within(chip).getByRole("option", { name: "indicatie.ingetrokken" }),
    ).toBeInTheDocument();
  });

  it("removes INGETROKKEN when the besluit input changes to a besluit that is not ingetrokken", async () => {
    const { rerender } = await setup(
      makeBesluit({
        isIngetrokken: true,
        vervalreden: "ingetrokken_overheid",
      }),
    );

    await rerender({
      inputs: { besluit: makeBesluit({ isIngetrokken: false }) },
      partialUpdate: true,
    });

    expect(screen.queryAllByRole("option")).toHaveLength(0);
  });
});
