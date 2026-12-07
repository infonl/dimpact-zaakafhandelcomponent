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

  async function setUp(
    component: ExtendedComponentSchema,
    zaak?: GeneratedType<"RestZaak">,
  ) {
    await formioSetupService.createFormioForm(
      { components: [component] } as FormioForm,
      taak,
      zaak,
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
        expect(component.widget.minDate).toBe(toApiDate(today()));
      });

      it("should show the field with the fallback label and read no resultaattypes without a resultaattype attribute", async () => {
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

        it("should leave clearOnHide to form.io, so that a hidden field sends no brondatum", () => {
          expect(component.clearOnHide).toBeUndefined();
        });
      });

      it("should use the definitie of a fixed resultaattype as label and not hide the field", async () => {
        jest.spyOn(testQueryClient, "query").mockResolvedValue(resultaattypes);
        const component = brondatumComponent({
          [ZAC_RESULTAATTYPE_ATTRIBUTE]: "Opgelegd - Eigenschap",
        });

        await setUp(component);

        expect(component.label).toBe("Einddatum gebiedsverbod");
        expect(component.conditional).toBeUndefined();
      });

      it("should use the definitie of the resultaattype in the zaakdata as label", async () => {
        jest.spyOn(testQueryClient, "query").mockResolvedValue(resultaattypes);
        const component = brondatumComponent({
          [ZAC_RESULTAATTYPE_ATTRIBUTE]: "{{ zaak.zaakdata.ZK_Result }}",
        });

        await setUp(
          component,
          fromPartial<GeneratedType<"RestZaak">>({
            zaakdata: { ZK_Result: "Opgelegd - Eigenschap" },
          }),
        );

        expect(component.label).toBe("Einddatum gebiedsverbod");
      });

      it("should use the fallback label for a fixed resultaattype with another afleidingswijze", async () => {
        jest.spyOn(testQueryClient, "query").mockResolvedValue(resultaattypes);
        const component = brondatumComponent({
          [ZAC_RESULTAATTYPE_ATTRIBUTE]: "Niet opgelegd",
        });

        await setUp(component);

        expect(component.label).toBe(FALLBACK_LABEL);
      });

      it("should use the fallback label for a resultaattype that the zaaktype does not have", async () => {
        jest.spyOn(testQueryClient, "query").mockResolvedValue(resultaattypes);
        const component = brondatumComponent({
          [ZAC_RESULTAATTYPE_ATTRIBUTE]: "fakeUnknownResultaattype",
        });

        await setUp(component);

        expect(component.label).toBe(FALLBACK_LABEL);
      });

      it("should still show the field with the fallback label and minimum date when the resultaattypes cannot be loaded", async () => {
        jest
          .spyOn(testQueryClient, "query")
          .mockRejectedValue(new Error("fakeOpenZaakUnavailable"));
        const component = brondatumComponent({
          [ZAC_RESULTAATTYPE_ATTRIBUTE]: "Opgelegd - Eigenschap",
        });

        await setUp(component);

        expect(component.label).toBe(FALLBACK_LABEL);
        expect(component.datePicker.minDate).toBe(toApiDate(today()));
        expect(component.conditional).toBeUndefined();
      });
    },
  );
});
