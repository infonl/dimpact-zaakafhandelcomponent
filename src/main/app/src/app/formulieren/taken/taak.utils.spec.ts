/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { FormControl, FormGroup } from "@angular/forms";
import { fromPartial } from "../../../test-helpers";
import { toPickedDate } from "../../date-time";
import { GeneratedType } from "../../shared/utils/generated-types";
import {
  mapFormGroupToTaskData,
  mapTaskdataToTaskInformation,
} from "./taak.utils";

describe("mapTaskdataToTaskInformation", () => {
  const ALL_UITKOMST_VALUES = {
    afhandeling: "waarde voor afhandeling",
    goedkeuren: "waarde voor goedkeuren",
    aanvullendeInformatie: "waarde voor aanvullendeInformatie",
    advies: "waarde voor advies",
    externAdvies: "waarde voor externAdvies",
    verzonden: "waarde voor verzonden",
  } as const;

  it.each([
    {
      formulierDefinitieId: "DEFAULT_TAAKFORMULIER",
      uitkomstKey: "afhandeling",
    },
    { formulierDefinitieId: "GOEDKEUREN", uitkomstKey: "goedkeuren" },
    {
      formulierDefinitieId: "AANVULLENDE_INFORMATIE",
      uitkomstKey: "aanvullendeInformatie",
    },
    { formulierDefinitieId: "ADVIES", uitkomstKey: "advies" },
    {
      formulierDefinitieId: "EXTERN_ADVIES_VASTLEGGEN",
      uitkomstKey: "externAdvies",
    },
    { formulierDefinitieId: "EXTERN_ADVIES_MAIL", uitkomstKey: "externAdvies" },
    {
      formulierDefinitieId: "DOCUMENT_VERZENDEN_POST",
      uitkomstKey: "verzonden",
    },
  ] as const)(
    "maps uitkomst from the '$uitkomstKey' taakdata key for $formulierDefinitieId",
    ({ formulierDefinitieId, uitkomstKey }) => {
      const taak = fromPartial<GeneratedType<"RestTask">>({
        formulierDefinitieId,
      });

      expect(
        mapTaskdataToTaskInformation(
          {
            ...ALL_UITKOMST_VALUES,
            toelichting: "extra context",
            bijlagen: "doc-uuid-1",
          },
          taak,
        ),
      ).toEqual({
        uitkomst: ALL_UITKOMST_VALUES[uitkomstKey],
        bijlagen: "doc-uuid-1",
        opmerking: "extra context",
      });
    },
  );

  it("throws for an unknown formulierDefinitieId", () => {
    const taak = fromPartial<GeneratedType<"RestTask">>({
      formulierDefinitieId: "UNKNOWN",
    });

    expect(() => mapTaskdataToTaskInformation({}, taak)).toThrow(
      "Unknown formulierDefinitie: UNKNOWN",
    );
  });

  it.each([undefined, null])(
    "names the missing form in the error when formulierDefinitieId is %s",
    (formulierDefinitieId) => {
      const taak = fromPartial<GeneratedType<"RestTask">>({
        formulierDefinitieId,
      });

      expect(() => mapTaskdataToTaskInformation({}, taak)).toThrow(
        `Unknown formulierDefinitie: ${String(formulierDefinitieId)}`,
      );
    },
  );

  it("gives empty texts when the task data has no uitkomst, bijlagen or toelichting", () => {
    const taak = fromPartial<GeneratedType<"RestTask">>({
      formulierDefinitieId: "GOEDKEUREN",
    });

    expect(mapTaskdataToTaskInformation({}, taak)).toEqual({
      uitkomst: "",
      bijlagen: "",
      opmerking: "",
    });
  });
});

describe("mapFormGroupToTaskData", () => {
  it("puts a picked date in the task data as a date without a time", () => {
    const formGroup = new FormGroup({
      verzenddatum: new FormControl(toPickedDate("2026-01-30")),
      datumGeleverd: new FormControl(new Date(2026, 0, 31)),
    });

    expect(mapFormGroupToTaskData(formGroup, {})).toEqual({
      verzenddatum: "2026-01-30",
      datumGeleverd: "2026-01-31",
    });
  });

  it("keeps a date that the task data already held as text", () => {
    const formGroup = new FormGroup({
      datumGevraagd: new FormControl("2026-01-30T10:15:00.000+01:00"),
    });

    expect(mapFormGroupToTaskData(formGroup, {})).toEqual({
      datumGevraagd: "2026-01-30T10:15:00.000+01:00",
    });
  });

  it.each([
    { documentKey: undefined, expected: "fakeUuid1;fakeUuid2" },
    { documentKey: "titel" as const, expected: "fakeTitel1;fakeTitel2" },
  ])(
    "puts the selected documents in the task data as $expected",
    ({ documentKey, expected }) => {
      const formGroup = new FormGroup({
        bijlagen: new FormControl([
          { uuid: "fakeUuid1", titel: "fakeTitel1" },
          { uuid: "fakeUuid2", titel: "fakeTitel2" },
        ]),
      });

      expect(
        mapFormGroupToTaskData(formGroup, {
          mapControlOptions: documentKey && { documentKey },
        }),
      ).toEqual({ bijlagen: expected });
    },
  );

  it("puts the value of a selected option in the task data", () => {
    const formGroup = new FormGroup({
      advies: new FormControl({ key: "fakeKey", value: "fakeValue" }),
    });

    expect(mapFormGroupToTaskData(formGroup, {})).toEqual({
      advies: "fakeValue",
    });
  });

  it("puts a boolean in the task data as text", () => {
    const formGroup = new FormGroup({
      akkoord: new FormControl(true),
      verzonden: new FormControl(false),
    });

    expect(mapFormGroupToTaskData(formGroup, {})).toEqual({
      akkoord: "true",
      verzonden: "false",
    });
  });

  it.each([
    { description: "null", value: null, expected: "" },
    { description: "undefined", value: undefined, expected: "" },
    { description: "an empty text", value: "", expected: "" },
    { description: "a text", value: "fakeText", expected: "fakeText" },
    { description: "a text with spaces", value: " a  b ", expected: " a  b " },
    { description: "the text false", value: "false", expected: "false" },
    { description: "zero", value: 0, expected: "0" },
    { description: "a negative number", value: -1, expected: "-1" },
    { description: "a decimal number", value: 1.5, expected: "1.5" },
    { description: "a bigint", value: BigInt(12), expected: "12" },
    { description: "no documents", value: [], expected: "" },
    {
      description: "the content of the text editor",
      value: { body: "<p>fakeBody</p>" },
      expected: "<p>fakeBody</p>",
    },
    {
      description: "an option with a boolean value",
      value: { key: "fakeKey", value: false },
      expected: "false",
    },
    {
      description: "any other object",
      value: { id: "fakeId", naam: "fakeNaam" },
      expected: '{"id":"fakeId","naam":"fakeNaam"}',
    },
  ])(
    "puts $description in the task data as '$expected'",
    ({ value, expected }) => {
      const formGroup = new FormGroup({ veld: new FormControl(value) });

      expect(mapFormGroupToTaskData(formGroup, {})).toEqual({ veld: expected });
    },
  );

  it("puts a disabled control in the task data", () => {
    const formGroup = new FormGroup({
      akkoord: new FormControl({ value: true, disabled: true }),
    });

    expect(mapFormGroupToTaskData(formGroup, {})).toEqual({ akkoord: "true" });
  });

  it("leaves the ignored keys out of the task data", () => {
    const formGroup = new FormGroup({
      toelichting: new FormControl("fakeToelichting"),
      taakStuurGegevens: new FormControl("fakeValue"),
    });

    expect(
      mapFormGroupToTaskData(formGroup, {
        ignoreKeys: ["taakStuurGegevens"],
      }),
    ).toEqual({ toelichting: "fakeToelichting" });
  });
});
