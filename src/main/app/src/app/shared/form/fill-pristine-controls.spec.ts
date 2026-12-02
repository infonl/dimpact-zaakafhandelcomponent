/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FormControl, FormGroup } from "@angular/forms";
import { fillPristineControls } from "./fill-pristine-controls";

describe(fillPristineControls.name, () => {
  function setup() {
    return new FormGroup({
      naam: new FormControl<string | null>("oud"),
      omschrijving: new FormControl<string | null>("oud"),
      adres: new FormGroup({
        straat: new FormControl<string | null>("oud"),
        plaats: new FormControl<string | null>("oud"),
      }),
    });
  }

  it("fills every control the user has not changed", () => {
    const form = setup();

    fillPristineControls(form, {
      naam: "nieuw",
      omschrijving: "nieuw",
      adres: { straat: "nieuw", plaats: "nieuw" },
    });

    expect(form.getRawValue()).toEqual({
      naam: "nieuw",
      omschrijving: "nieuw",
      adres: { straat: "nieuw", plaats: "nieuw" },
    });
  });

  it("keeps the value of a control the user changed", () => {
    const form = setup();
    form.controls.naam.setValue("getypt");
    form.controls.naam.markAsDirty();

    fillPristineControls(form, { naam: "nieuw", omschrijving: "nieuw" });

    expect(form.controls.naam.value).toBe("getypt");
    expect(form.controls.omschrijving.value).toBe("nieuw");
  });

  it("keeps a changed control inside a nested group and fills its pristine neighbours", () => {
    const form = setup();
    form.controls.adres.controls.straat.setValue("getypt");
    form.controls.adres.controls.straat.markAsDirty();

    fillPristineControls(form, { adres: { straat: "nieuw", plaats: "nieuw" } });

    expect(form.controls.adres.getRawValue()).toEqual({
      straat: "getypt",
      plaats: "nieuw",
    });
  });

  it("leaves controls that the data does not mention alone", () => {
    const form = setup();

    fillPristineControls(form, { naam: "nieuw" });

    expect(form.controls.omschrijving.value).toBe("oud");
  });

  it("keeps the filled controls pristine, so a later fill updates them again", () => {
    const form = setup();

    fillPristineControls(form, { naam: "nieuw" });
    fillPristineControls(form, { naam: "nieuwer" });

    expect(form.controls.naam.value).toBe("nieuwer");
    expect(form.controls.naam.pristine).toBe(true);
  });
});
