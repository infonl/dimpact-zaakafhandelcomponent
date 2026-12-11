/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ExtendedComponentSchema, FormioForm } from "@formio/angular";
import { jsonLogic } from "@formio/core";
import { TranslateService } from "@ngx-translate/core";
import { testQueryClient } from "../../../../../setupJest";
import { fromPartial } from "../../../../test-helpers";
import { toApiDate, today } from "../../../date-time";
import { GeneratedType } from "../../../shared/utils/generated-types";
import {
  FormioSetupService,
  KNOWN_ZAC_FIELDS,
  ZAC_FIELD_ATTRIBUTE,
  ZAC_RESULTAATTYPE_ATTRIBUTE,
  ZAC_TOON_BRONDATUM_ATTRIBUTE,
} from "./formio-setup-service";
import {
  configureFormioSetupServiceTestBed,
  taak,
} from "./formio-setup-service.test-fixtures";

const FALLBACK_LABEL = "translated:zaak.brondatum";

const opgelegdEigenschap = fromPartial<GeneratedType<"RestResultaattype">>({
  naam: "Opgelegd - Eigenschap",
  isDatumKenmerkVerplicht: true,
  datumKenmerkOmschrijving: "Einddatum gebiedsverbod",
});
const opgelegdEigenschapWithoutDefinitie = fromPartial<
  GeneratedType<"RestResultaattype">
>({
  naam: "Opgelegd - Eigenschap zonder definitie",
  isDatumKenmerkVerplicht: true,
  datumKenmerkOmschrijving: undefined,
});
const nietOpgelegd = fromPartial<GeneratedType<"RestResultaattype">>({
  naam: "Niet opgelegd",
  isDatumKenmerkVerplicht: false,
});
const resultaattypes = [
  opgelegdEigenschap,
  opgelegdEigenschapWithoutDefinitie,
  nietOpgelegd,
];

function brondatumComponent(
  attributes: Record<string, string> = {},
): ExtendedComponentSchema {
  return {
    type: "datetime",
    key: "ZK_Brondatum",
    label: "Brondatum",
    input: true,
    attributes: {
      [ZAC_FIELD_ATTRIBUTE]: KNOWN_ZAC_FIELDS.BRONDATUM,
      ...attributes,
    },
  };
}

function isShownFor(
  component: ExtendedComponentSchema,
  chosenResultaattype: string,
) {
  return jsonLogic.apply(component.conditional.json, {
    data: { ZK_Result: chosenResultaattype },
  });
}

function labelFor(
  component: ExtendedComponentSchema,
  chosenResultaattype: string,
) {
  const matchingLogic = (
    component.logic as {
      trigger: { json: object };
      actions: { text: string }[];
    }[]
  ).find(({ trigger }) =>
    jsonLogic.apply(trigger.json, { data: { ZK_Result: chosenResultaattype } }),
  );
  return matchingLogic?.actions[0].text ?? component.label;
}

describe(FormioSetupService.name, () => {
  let formioSetupService: FormioSetupService;

  beforeEach(() => {
    ({ formioSetupService } = configureFormioSetupServiceTestBed());
    const translateService = formioSetupService[
      "translateService"
    ] as TranslateService;
    jest
      .spyOn(translateService, "instant")
      .mockImplementation((key) => `translated:${key}`);
  });

  // `testQueryClient` is shared by every test here, and the global `clearAllMocks` leaves
  // spy implementations in place: without this, one test's mocked resultaattypes feed the next.
  afterEach(() => jest.restoreAllMocks());

  async function setUp(component: ExtendedComponentSchema) {
    await formioSetupService.createFormioForm(
      { components: [component] } as FormioForm,
      taak,
    );
  }

  describe(
    (FormioSetupService.prototype as unknown as Record<string, () => unknown>)[
      "initializeBrondatumField"
    ].name,
    () => {
      it("should keep the date field and offer no date before today", async () => {
        const component = brondatumComponent();

        await setUp(component);

        expect(component.type).toBe("datetime");
        expect(component.datePicker.minDate).toBe(toApiDate(today()));
      });

      it("should show the field with the fallback label and read no resultaattypes without ZAC_TOON_BRONDATUM", async () => {
        const querySpy = jest.spyOn(testQueryClient, "query");
        const component = brondatumComponent();

        await setUp(component);

        expect(component.label).toBe(FALLBACK_LABEL);
        expect(component.conditional).toBeUndefined();
        expect(querySpy).not.toHaveBeenCalled();
      });

      describe("with a resultaattype chosen in the same form", () => {
        let component: ExtendedComponentSchema;

        beforeEach(async () => {
          jest
            .spyOn(testQueryClient, "query")
            .mockResolvedValue(resultaattypes);
          component = brondatumComponent({
            [ZAC_TOON_BRONDATUM_ATTRIBUTE]: "ZK_Result",
          });
          await setUp(component);
        });

        it("should hide the field while no resultaattype is chosen", () => {
          expect(isShownFor(component, "")).toBe(false);
        });

        it("should show the field with the definitie as label for a resultaattype with 'Eigenschap'", () => {
          expect(isShownFor(component, "Opgelegd - Eigenschap")).toBe(true);
          expect(labelFor(component, "Opgelegd - Eigenschap")).toBe(
            "Einddatum gebiedsverbod",
          );
        });

        it("should show the field with the fallback label for a resultaattype with 'Eigenschap' without a definitie", () => {
          expect(
            isShownFor(component, "Opgelegd - Eigenschap zonder definitie"),
          ).toBe(true);
          expect(
            labelFor(component, "Opgelegd - Eigenschap zonder definitie"),
          ).toBe(FALLBACK_LABEL);
        });

        it("should hide the field for a resultaattype with another afleidingswijze", () => {
          expect(isShownFor(component, "Niet opgelegd")).toBe(false);
        });
      });

      it("should replace the form's own clearOnHide and custom conditional, so that a hidden field sends no brondatum", async () => {
        jest.spyOn(testQueryClient, "query").mockResolvedValue(resultaattypes);
        const component = {
          ...brondatumComponent({
            [ZAC_TOON_BRONDATUM_ATTRIBUTE]: "ZK_Result",
          }),
          clearOnHide: false,
          customConditional: "show = true;",
        };

        await setUp(component);

        expect(component.clearOnHide).toBe(true);
        expect(component.customConditional).toBe("");
      });

      describe("with a resultaattype fixed in the process", () => {
        beforeEach(() => {
          jest
            .spyOn(testQueryClient, "query")
            .mockResolvedValue(resultaattypes);
        });

        it("should show the field with the definitie as label for a resultaattype with 'Eigenschap'", async () => {
          const component = brondatumComponent({
            [ZAC_RESULTAATTYPE_ATTRIBUTE]: "Opgelegd - Eigenschap",
          });

          await setUp(component);

          expect(component.label).toBe("Einddatum gebiedsverbod");
        });

        it("should leave showing and hiding to the form, so that a show/hide rule of the gemeente stays", async () => {
          const gemeenteConditional = {
            show: true,
            when: "beoordeling",
            eq: "positief",
          };
          const component = {
            ...brondatumComponent({
              [ZAC_RESULTAATTYPE_ATTRIBUTE]: "Opgelegd - Eigenschap",
            }),
            conditional: gemeenteConditional,
          };

          await setUp(component);

          expect(component.conditional).toEqual(gemeenteConditional);
          expect(component.logic).toBeUndefined();
        });

        it.each([
          [
            "has 'Eigenschap' without a definitie",
            "Opgelegd - Eigenschap zonder definitie",
          ],
          ["has another afleidingswijze", "Niet opgelegd"],
          [
            "is not a resultaattype of the zaaktype",
            "fakeUnknownResultaattype",
          ],
        ])(
          "should show the fallback label when the resultaattype %s",
          async (_, fixedResultaattype) => {
            const component = brondatumComponent({
              [ZAC_RESULTAATTYPE_ATTRIBUTE]: fixedResultaattype,
            });

            await setUp(component);

            expect(component.label).toBe(FALLBACK_LABEL);
          },
        );
      });

      it("should still show the field with the fallback label and minimum date when the resultaattypes cannot be loaded", async () => {
        jest
          .spyOn(testQueryClient, "query")
          .mockRejectedValue(new Error("fakeOpenZaakUnavailable"));
        const component = brondatumComponent({
          [ZAC_TOON_BRONDATUM_ATTRIBUTE]: "ZK_Result",
        });

        await setUp(component);

        expect(component.label).toBe(FALLBACK_LABEL);
        expect(component.datePicker.minDate).toBe(toApiDate(today()));
        expect(component.conditional).toBeUndefined();
      });
    },
  );
});
