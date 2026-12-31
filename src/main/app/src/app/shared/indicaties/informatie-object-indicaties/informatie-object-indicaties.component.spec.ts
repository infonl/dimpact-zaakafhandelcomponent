/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { LOCALE_ID } from "@angular/core";
import { TranslateLoader, provideTranslateService } from "@ngx-translate/core";
import { render, screen, waitFor, within } from "@testing-library/angular";
import { of } from "rxjs";
import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../utils/generated-types";
import { toI18nKey } from "../../utils/i18n-key";
import { IndicatiesLayout } from "../indicaties.component";
import { InformatieObjectIndicatiesComponent } from "./informatie-object-indicaties.component";

const translations = {
  "ondertekening.soort.digitaal": "digitaal",
  "ondertekening.soort.analoog": "analoog",
  "msg.document.vergrendeld": "Vergrendeld door {{gebruiker}}",
  "msg.document.besluit": "Vastgelegd in een besluit",
};

const dutchShortDate = (day: string, month: string, year: string) =>
  [day, month, year].join("‑");

const makeDocument = (
  indicaties: GeneratedType<"DocumentIndicatie">[],
): GeneratedType<"RestEnkelvoudigInformatieobject"> =>
  fromPartial<GeneratedType<"RestEnkelvoudigInformatieobject">>({
    gelockedDoor: { username: "fakeUserId", naam: "fakeGelockedDoorNaam" },
    ondertekening: { soort: "DIGITAAL", datum: "2024-01-15" },
    verzenddatum: "2024-01-20",
    indicaties,
  });

const makeDocumentZoekObject = (
  indicaties: GeneratedType<"DocumentIndicatie">[],
): GeneratedType<"RestDocumentZoekObject"> =>
  fromPartial<GeneratedType<"RestDocumentZoekObject">>({
    vergrendeldDoor: "fakeVergrendeldDoor",
    ondertekeningSoort: "ANALOOG",
    ondertekeningDatum: "2024-03-10",
    verzenddatum: "2024-03-15",
    indicaties,
  });

const tooltipOf = (
  indicatie: GeneratedType<"DocumentIndicatie">,
  toelichting: string,
) =>
  toelichting
    ? `${toI18nKey(`indicatie.${indicatie}`)}: ${toelichting}`
    : toI18nKey(`indicatie.${indicatie}`);

const setup = async (inputs: {
  layout: IndicatiesLayout;
  document?: GeneratedType<"RestEnkelvoudigInformatieobject">;
  documentZoekObject?: GeneratedType<"RestDocumentZoekObject">;
}) => {
  const view = await render(InformatieObjectIndicatiesComponent, {
    inputs,
    providers: [
      { provide: LOCALE_ID, useValue: "nl-NL" },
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

describe(InformatieObjectIndicatiesComponent.name, () => {
  afterEach(() => {
    jest.restoreAllMocks();
  });

  it("shows no indicaties when neither a document nor a documentZoekObject is given", async () => {
    await setup({ layout: IndicatiesLayout.COMPACT });

    expect(screen.queryAllByRole("option")).toHaveLength(0);
  });

  describe("given a document", () => {
    it.each<{
      indicatie: GeneratedType<"DocumentIndicatie">;
      expectedIcon: string;
      isHighlighted: boolean;
      expectedToelichting: string;
    }>([
      {
        indicatie: "VERGRENDELD",
        expectedIcon: "lock",
        isHighlighted: true,
        expectedToelichting: "Vergrendeld door fakeGelockedDoorNaam",
      },
      {
        indicatie: "ONDERTEKEND",
        expectedIcon: "fact_check",
        isHighlighted: false,
        expectedToelichting: `digitaal-${dutchShortDate("15", "01", "2024")}`,
      },
      {
        indicatie: "BESLUIT",
        expectedIcon: "gavel",
        isHighlighted: false,
        expectedToelichting: "Vastgelegd in een besluit",
      },
      {
        indicatie: "GEBRUIKSRECHT",
        expectedIcon: "privacy_tip",
        isHighlighted: true,
        expectedToelichting: "",
      },
      {
        indicatie: "VERZONDEN",
        expectedIcon: "local_post_office",
        isHighlighted: false,
        expectedToelichting: dutchShortDate("20", "01", "2024"),
      },
    ])(
      "shows $indicatie as a chip with icon '$expectedIcon' (highlighted: $isHighlighted) and toelichting '$expectedToelichting'",
      async ({
        indicatie,
        expectedIcon,
        isHighlighted,
        expectedToelichting,
      }) => {
        await setup({
          layout: IndicatiesLayout.COMPACT,
          document: makeDocument([indicatie]),
        });

        const chip = chipWithTooltip(tooltipOf(indicatie, expectedToelichting));
        expect(within(chip).getByText(expectedIcon)).toBeInTheDocument();
        expect(chip.classList.contains("mat-mdc-chip-highlighted")).toBe(
          isHighlighted,
        );
      },
    );

    it("shows every indicatie of the document, in the order given", async () => {
      await setup({
        layout: IndicatiesLayout.EXTENDED,
        document: makeDocument(["VERGRENDELD", "ONDERTEKEND", "BESLUIT"]),
      });

      const options = screen.getAllByRole("option");
      expect(options).toHaveLength(3);
      expect(options[0]).toHaveAccessibleName("indicatie.vergrendeld");
      expect(options[1]).toHaveAccessibleName("indicatie.ondertekend");
      expect(options[2]).toHaveAccessibleName("indicatie.besluit");
    });

    it("EXTENDED labels the chip with the indicatie name and puts only the toelichting in the tooltip", async () => {
      await setup({
        layout: IndicatiesLayout.EXTENDED,
        document: makeDocument(["VERGRENDELD"]),
      });

      const chip = chipWithTooltip("Vergrendeld door fakeGelockedDoorNaam");
      expect(
        within(chip).getByRole("option", { name: "indicatie.vergrendeld" }),
      ).toBeInTheDocument();
    });

    it("skips an unknown indicatie and warns about it", async () => {
      const warn = jest.spyOn(console, "warn").mockImplementation(() => {});

      await setup({
        layout: IndicatiesLayout.COMPACT,
        document: makeDocument([
          "ONBEKEND" as unknown as GeneratedType<"DocumentIndicatie">,
          "BESLUIT",
        ]),
      });

      expect(screen.getAllByRole("option")).toHaveLength(1);
      expect(
        chipWithTooltip("indicatie.besluit: Vastgelegd in een besluit"),
      ).toBeInTheDocument();
      expect(warn).toHaveBeenCalledWith(expect.stringContaining("ONBEKEND"));
    });

    it("replaces the indicaties when the document input changes", async () => {
      const { rerender } = await setup({
        layout: IndicatiesLayout.EXTENDED,
        document: makeDocument(["VERGRENDELD", "BESLUIT"]),
      });

      await rerender({
        inputs: { document: makeDocument(["BESLUIT"]) },
        partialUpdate: true,
      });

      const options = screen.getAllByRole("option");
      expect(options).toHaveLength(1);
      expect(options[0]).toHaveAccessibleName("indicatie.besluit");
    });
  });

  describe("given a documentZoekObject", () => {
    it.each<{
      indicatie: GeneratedType<"DocumentIndicatie">;
      expectedIcon: string;
      isHighlighted: boolean;
      expectedToelichting: string;
    }>([
      {
        indicatie: "VERGRENDELD",
        expectedIcon: "lock",
        isHighlighted: true,
        expectedToelichting: "Vergrendeld door fakeVergrendeldDoor",
      },
      {
        indicatie: "ONDERTEKEND",
        expectedIcon: "fact_check",
        isHighlighted: false,
        expectedToelichting: `analoog-${dutchShortDate("10", "03", "2024")}`,
      },
      {
        indicatie: "BESLUIT",
        expectedIcon: "gavel",
        isHighlighted: false,
        expectedToelichting: "Vastgelegd in een besluit",
      },
      {
        indicatie: "GEBRUIKSRECHT",
        expectedIcon: "privacy_tip",
        isHighlighted: true,
        expectedToelichting: "",
      },
      {
        indicatie: "VERZONDEN",
        expectedIcon: "local_post_office",
        isHighlighted: false,
        expectedToelichting: dutchShortDate("15", "03", "2024"),
      },
    ])(
      "shows $indicatie as a chip with icon '$expectedIcon' (highlighted: $isHighlighted) and toelichting '$expectedToelichting'",
      async ({
        indicatie,
        expectedIcon,
        isHighlighted,
        expectedToelichting,
      }) => {
        await setup({
          layout: IndicatiesLayout.SEARCH,
          documentZoekObject: makeDocumentZoekObject([indicatie]),
        });

        const chip = chipWithTooltip(tooltipOf(indicatie, expectedToelichting));
        expect(within(chip).getByText(expectedIcon)).toBeInTheDocument();
        expect(chip.classList.contains("mat-mdc-chip-highlighted")).toBe(
          isHighlighted,
        );
      },
    );

    it("replaces the indicaties when the documentZoekObject input changes", async () => {
      const { rerender } = await setup({
        layout: IndicatiesLayout.SEARCH,
        documentZoekObject: makeDocumentZoekObject(["VERGRENDELD"]),
      });

      await rerender({
        inputs: { documentZoekObject: makeDocumentZoekObject(["VERZONDEN"]) },
        partialUpdate: true,
      });

      await waitFor(() =>
        expect(
          chipWithTooltip(
            tooltipOf("VERZONDEN", dutchShortDate("15", "03", "2024")),
          ),
        ).toBeInTheDocument(),
      );
      expect(screen.getAllByRole("option")).toHaveLength(1);
    });
  });

  it("uses the documentZoekObject, not the document, when both are given", async () => {
    await setup({
      layout: IndicatiesLayout.COMPACT,
      document: makeDocument(["BESLUIT"]),
      documentZoekObject: makeDocumentZoekObject(["VERGRENDELD"]),
    });

    expect(screen.getAllByRole("option")).toHaveLength(1);
    expect(
      chipWithTooltip(
        "indicatie.vergrendeld: Vergrendeld door fakeVergrendeldDoor",
      ),
    ).toBeInTheDocument();
  });
});
