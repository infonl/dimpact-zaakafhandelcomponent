/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { fromPartial } from "src/test-helpers";
import { GeneratedType } from "../../../../shared/utils/generated-types";
import {
  createZaakbeeindigingForm,
  createZaakbeeindigRedenForm,
  toZaakbeeindigParameters,
} from "./zaakbeeindiging-form";

describe(toZaakbeeindigParameters.name, () => {
  const resultaattype = fromPartial<GeneratedType<"RestResultaattype">>({
    id: "resultaattype-1",
  });

  function zaakbeeindigReden(id: string) {
    return fromPartial<GeneratedType<"RestZaakbeeindigReden">>({
      id,
      naam: `Reden ${id}`,
    });
  }

  it("puts a selected reden with a resultaattype in the payload", () => {
    const form = createZaakbeeindigingForm({});
    form.controls.redenen.push(
      createZaakbeeindigRedenForm({
        id: 7,
        zaakbeeindigReden: zaakbeeindigReden("reden-1"),
        resultaattype,
        selected: true,
      }),
    );

    expect(toZaakbeeindigParameters(form)).toEqual([
      { id: 7, zaakbeeindigReden: zaakbeeindigReden("reden-1"), resultaattype },
    ]);
  });

  it("leaves out a selected reden without a resultaattype", () => {
    const form = createZaakbeeindigingForm({});
    form.controls.redenen.push(
      createZaakbeeindigRedenForm({
        zaakbeeindigReden: zaakbeeindigReden("reden-1"),
        resultaattype: null,
        selected: true,
      }),
    );

    expect(toZaakbeeindigParameters(form)).toEqual([]);
  });

  it("leaves out a reden that is not selected, also when it has a resultaattype", () => {
    const form = createZaakbeeindigingForm({});
    form.controls.redenen.push(
      createZaakbeeindigRedenForm({
        zaakbeeindigReden: zaakbeeindigReden("reden-1"),
        resultaattype,
        selected: false,
      }),
    );

    expect(toZaakbeeindigParameters(form)).toEqual([]);
  });

  it("keeps the redenen in the order of the form", () => {
    const form = createZaakbeeindigingForm({});
    for (const id of ["reden-3", "reden-1", "reden-2"]) {
      form.controls.redenen.push(
        createZaakbeeindigRedenForm({
          zaakbeeindigReden: zaakbeeindigReden(id),
          resultaattype,
          selected: true,
        }),
      );
    }

    expect(
      toZaakbeeindigParameters(form).map(
        (parameter) => parameter.zaakbeeindigReden.id,
      ),
    ).toEqual(["reden-3", "reden-1", "reden-2"]);
  });
});
