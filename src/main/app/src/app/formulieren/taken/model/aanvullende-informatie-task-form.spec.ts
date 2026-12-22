/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import { DestroyRef } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { FormGroup } from "@angular/forms";
import { provideTranslateService } from "@ngx-translate/core";
import { sleep } from "../../../../../setupJest";
import {
  createQueryOptions,
  fromPartial,
  reconnectWebsocket,
} from "../../../../test-helpers";
import { isPickedDate, toApiDate, toPickedDate } from "../../../date-time";
import { InformatieObjectenService } from "../../../informatie-objecten/informatie-objecten.service";
import { GeneratedType } from "../../../shared/utils/generated-types";
import { ZakenService } from "../../../zaken/zaken.service";
import { mapFormGroupToTaskData } from "../taak.utils";
import { AanvullendeInformatieTaskForm } from "./aanvullende-informatie-task-form";

function afzendersQuery(afzenders: GeneratedType<"RestZaakAfzender">[]) {
  return {
    ...createQueryOptions(afzenders),
    queryKey: ["fakeAfzenders"],
  } as never;
}

describe(AanvullendeInformatieTaskForm.name, () => {
  let formulier: AanvullendeInformatieTaskForm;
  let listAfzendersVoorZaakSpy: jest.SpyInstance;
  let httpTestingController: HttpTestingController;
  let mailtemplate: GeneratedType<"RestMailtemplate"> | null;
  let listEnkelvoudigInformatieobjectenSpy: jest.SpyInstance;

  const mockZaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "zaak-uuid",
    zaaktype: { isOpschortingMogelijk: false },
    rechten: { canBehandelen: true },
  });

  const mockAfzender = fromPartial<
    GeneratedType<"RestZaakAfzender"> & { key: string; value: string }
  >({
    mail: "afzender@example.com",
    isDefaultMail: false,
    replyTo: "reply@example.com",
  });

  const mockDefaultAfzender = fromPartial<
    GeneratedType<"RestZaakAfzender"> & { key: string; value: string }
  >({
    mail: "default@example.com",
    isDefaultMail: true,
    replyTo: "default-reply@example.com",
  });

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService()],
    });
    httpTestingController = TestBed.inject(HttpTestingController);
    mailtemplate = fromPartial<GeneratedType<"RestMailtemplate">>({
      body: "template body",
      variabelen: [],
    });

    listAfzendersVoorZaakSpy = jest
      .spyOn(TestBed.inject(ZakenService), "listAfzendersVoorZaak")
      .mockReturnValue(afzendersQuery([]));
    listEnkelvoudigInformatieobjectenSpy = jest
      .spyOn(
        TestBed.inject(InformatieObjectenService),
        "listEnkelvoudigInformatieobjecten",
      )
      .mockReturnValue(createQueryOptions([]) as never);

    formulier = TestBed.inject(AanvullendeInformatieTaskForm);
  });

  async function requestForm(
    ...[zaak, planItem]: Parameters<
      AanvullendeInformatieTaskForm["requestForm"]
    >
  ) {
    const fields = formulier.requestForm(zaak, planItem);
    await sleep();
    httpTestingController
      .expectOne(`/rest/mailtemplates/TAAK_AANVULLENDE_INFORMATIE/${zaak.uuid}`)
      .flush(mailtemplate);
    const formFields = await fields;
    TestBed.tick();
    return formFields;
  }

  async function respondWithContactDetails(
    temporaryPersonId: string,
    contactDetails: GeneratedType<"RestContactDetails">,
  ) {
    await sleep();
    httpTestingController
      .expectOne(`/rest/klanten/contactdetails/person/${temporaryPersonId}`)
      .flush(contactDetails);
    await sleep();
    TestBed.tick();
    await sleep();
    TestBed.tick();
  }

  describe("requestForm", () => {
    describe("field structure", () => {
      it("should not add zaakOpschorten for a non-suspendable zaak", async () => {
        const fields = await requestForm(mockZaak);

        expect(fields.map((f) => f.key)).not.toContain("zaakOpschorten");
      });

      it("should add zaakOpschorten for a suspendable zaak", async () => {
        const suspendableZaak = fromPartial<GeneratedType<"RestZaak">>({
          uuid: "zaak-uuid",
          zaaktype: { isOpschortingMogelijk: true },
          rechten: { canBehandelen: true },
          redenOpschorting: undefined,
          isHeropend: false,
          hasEerdereOpschorting: false,
        });

        const fields = await requestForm(suspendableZaak);

        expect(fields.map((f) => f.key)).toContain("zaakOpschorten");
      });

      it("ties none of its subscriptions to the application, so they end with the form", async () => {
        const onApplicationDestroy = jest.spyOn(
          TestBed.inject(DestroyRef),
          "onDestroy",
        );

        await requestForm(
          fromPartial<GeneratedType<"RestZaak">>({
            uuid: "zaak-uuid",
            zaaktype: { isOpschortingMogelijk: true },
            rechten: { canBehandelen: true },
            isHeropend: false,
            hasEerdereOpschorting: false,
          }),
        );

        expect(onApplicationDestroy).not.toHaveBeenCalled();
      });

      it("should return fields in the expected order", async () => {
        const fields = await requestForm(mockZaak);

        expect(fields.map((f) => f.key)).toEqual([
          "verzender",
          "replyTo",
          "emailadres",
          "body",
          "bijlagen",
          "taakFataledatum",
          "messageField",
        ]);
      });

      it("should set replyTo as hidden", async () => {
        const fields = await requestForm(mockZaak);

        const field = fields.find((f) => f.key === "replyTo");
        expect(field?.hidden).toBe(true);
      });

      it("leaves datumGevraagd to the backend and puts taakFataledatum in the task data as a date without a time", async () => {
        const fields = await requestForm(
          mockZaak,
          fromPartial<GeneratedType<"RestPlanItem">>({
            fataleDatum: "2026-06-01",
          }),
        );
        const formGroup = new FormGroup(
          Object.fromEntries(
            fields.flatMap(({ key, control }) =>
              control ? [[key, control]] : [],
            ),
          ),
        );

        const taskData = mapFormGroupToTaskData(formGroup, {});
        expect(taskData).toEqual(
          expect.objectContaining({ taakFataledatum: "2026-06-01" }),
        );
        expect(taskData).not.toHaveProperty("datumGevraagd");
      });

      it("should set body control value to mail template body", async () => {
        const fields = await requestForm(mockZaak);

        const field = fields.find((f) => f.key === "body");
        expect(field?.control?.value).toBe("template body");
      });

      it("should call listEnkelvoudigInformatieobjecten with zaak uuid for bijlagen", async () => {
        await requestForm(mockZaak);

        expect(listEnkelvoudigInformatieobjectenSpy).toHaveBeenCalledWith({
          zaakUUID: "zaak-uuid",
        });
      });

      it("opens with an empty body when there is no mail template", async () => {
        mailtemplate = null;

        const fields = await requestForm(mockZaak);

        const field = fields.find((f) => f.key === "body");
        expect(field?.control?.value).toBe("");
      });

      it("should use empty array for body variables when mailtemplate variabelen is null", async () => {
        mailtemplate = fromPartial<GeneratedType<"RestMailtemplate">>({
          body: "template body",
          variabelen: null,
        });

        const fields = await requestForm(mockZaak);

        const field = fields.find((f) => f.key === "body");
        expect("variables" in field! ? field.variables : undefined).toEqual([]);
      });
    });

    describe("verzender", () => {
      it("should set verzender options from listAfzendersVoorZaak", async () => {
        listAfzendersVoorZaakSpy.mockReturnValue(
          afzendersQuery([mockAfzender, mockDefaultAfzender]),
        );

        const fields = await requestForm(mockZaak);

        const field = fields.find((f) => f.key === "verzender");
        expect(
          ("options" in field! ? (field.options as unknown[]) : []).length,
        ).toBe(2);
      });

      it("should pre-select the default afzender", async () => {
        listAfzendersVoorZaakSpy.mockReturnValue(
          afzendersQuery([mockAfzender, mockDefaultAfzender]),
        );

        const fields = await requestForm(mockZaak);

        const field = fields.find((f) => f.key === "verzender");
        expect((field?.control?.value as { mail: string }).mail).toBe(
          "default@example.com",
        );
      });

      it("should set verzender to null when no default afzender exists", async () => {
        listAfzendersVoorZaakSpy.mockReturnValue(
          afzendersQuery([mockAfzender]),
        );

        const fields = await requestForm(mockZaak);

        const field = fields.find((f) => f.key === "verzender");
        expect(field?.control?.value).toBeNull();
      });

      it("should update replyTo when verzender changes", async () => {
        listAfzendersVoorZaakSpy.mockReturnValue(
          afzendersQuery([mockAfzender, mockDefaultAfzender]),
        );

        const fields = await requestForm(mockZaak);

        const verzenderField = fields.find((f) => f.key === "verzender");
        const replyToField = fields.find((f) => f.key === "replyTo");

        verzenderField?.control?.setValue({
          ...mockAfzender,
          key: mockAfzender.mail,
          value: mockAfzender.mail,
        });

        expect(replyToField?.control?.value).toBe("reply@example.com");
      });

      it("should set replyTo to null when verzender is cleared", async () => {
        listAfzendersVoorZaakSpy.mockReturnValue(
          afzendersQuery([mockDefaultAfzender]),
        );

        const fields = await requestForm(mockZaak);

        const verzenderField = fields.find((f) => f.key === "verzender");
        const replyToField = fields.find((f) => f.key === "replyTo");

        verzenderField?.control?.setValue(null);

        expect(replyToField?.control?.value).toBeNull();
      });
    });

    describe("taakFataleDatum", () => {
      it("should not pre-fill taakFataleDatum when planItem has no fataleDatum", async () => {
        const planItem = fromPartial<GeneratedType<"RestPlanItem">>({});

        const fields = await requestForm(mockZaak, planItem);

        const datumField = fields.find((f) => f.key === "taakFataledatum");
        expect(datumField?.control?.value).toBeNull();
      });

      it("should not pre-fill taakFataleDatum when planItem is undefined", async () => {
        const fields = await requestForm(mockZaak, undefined);

        const datumField = fields.find((f) => f.key === "taakFataledatum");
        expect(datumField?.control?.value).toBeNull();
      });

      it("should pre-fill taakFataleDatum from planItem.fataleDatum", async () => {
        const fataleDatum = "2026-06-01";
        const planItem = fromPartial<GeneratedType<"RestPlanItem">>({
          fataleDatum,
        });

        const fields = await requestForm(mockZaak, planItem);

        const datumField = fields.find((f) => f.key === "taakFataledatum");
        const value = datumField?.control?.value;
        expect(isPickedDate(value) && toApiDate(value)).toBe(fataleDatum);
      });
    });

    describe("messageField", () => {
      it("should return leeg message key when zaak has no uiterlijkeEinddatumAfdoening", async () => {
        const fields = await requestForm(mockZaak);

        const field = fields.find((f) => f.key === "messageField");
        expect(field?.control?.value).toBe(
          "msg.taak.aanvullende-informatie.fatale-datum-zaak.leeg",
        );
      });

      it("should return overig.opgeschort message key when zaak has fataleDatum but no taak fataleDatum and zaak is not suspendable", async () => {
        const zaakWithFatalDatum = fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          uiterlijkeEinddatumAfdoening: "2026-12-31",
          zaaktype: { isOpschortingMogelijk: false },
        });

        const fields = await requestForm(zaakWithFatalDatum);

        const field = fields.find((f) => f.key === "messageField");
        expect(field?.control?.value).toBe(
          "msg.taak.aanvullende-informatie.fatale-datum-taak.overig.opgeschort",
        );
      });

      it("should return overig message key when zaak has fataleDatum but no taak fataleDatum and zaak is suspendable", async () => {
        const zaakWithFatalDatum = fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          uiterlijkeEinddatumAfdoening: "2026-12-31",
          zaaktype: { isOpschortingMogelijk: true },
          rechten: { canBehandelen: true },
        });

        const fields = await requestForm(zaakWithFatalDatum);

        const field = fields.find((f) => f.key === "messageField");
        expect(field?.control?.value).toBe(
          "msg.taak.aanvullende-informatie.fatale-datum-taak.overig",
        );
      });

      it("should update messageField when taakFataleDatum changes to a date after zaak fataleDatum", async () => {
        const zaakWithFatalDatum = fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          uiterlijkeEinddatumAfdoening: "2026-06-01",
          zaaktype: { isOpschortingMogelijk: false },
        });

        const fields = await requestForm(zaakWithFatalDatum);

        const taakFataledatumField = fields.find(
          (f) => f.key === "taakFataledatum",
        );
        const messageField = fields.find((f) => f.key === "messageField");

        taakFataledatumField?.control?.setValue(toPickedDate("2026-12-31"));

        expect(messageField?.control?.value).toBe(
          "msg.taak.aanvullende-informatie.fatale-datum-taak.overschreden.opgeschort",
        );
      });

      it("should update messageField to overig when taakFataleDatum changes to a date before zaak fataleDatum", async () => {
        const zaakWithFatalDatum = fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          uiterlijkeEinddatumAfdoening: "2026-12-31",
          zaaktype: { isOpschortingMogelijk: false },
        });

        const fields = await requestForm(zaakWithFatalDatum);

        const taakFataledatumField = fields.find(
          (f) => f.key === "taakFataledatum",
        );
        const messageField = fields.find((f) => f.key === "messageField");

        taakFataledatumField?.control?.setValue(toPickedDate("2026-06-01"));

        expect(messageField?.control?.value).toBe(
          "msg.taak.aanvullende-informatie.fatale-datum-taak.overig.opgeschort",
        );
      });
    });

    describe("emailadres", () => {
      it("should pre-fill the email from zaakSpecificContactDetails when present", async () => {
        const zaakWithEmail = fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          zaakSpecificContactDetails: { emailAddress: "specific@example.com" },
        });

        const fields = await requestForm(zaakWithEmail);

        const emailField = fields.find((f) => f.key === "emailadres");
        expect(emailField?.control?.value).toBe("specific@example.com");
      });

      it("should pre-fill the email from initiatorIdentificatie when both type and temporaryPersonId are set", async () => {
        const zaakWithInitiator = fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          initiatorIdentificatie: {
            type: "BSN",
            temporaryPersonId: "person-123",
          },
        });

        const fields = await requestForm(zaakWithInitiator);
        await respondWithContactDetails(
          "person-123",
          fromPartial<GeneratedType<"RestContactDetails">>({
            emailadres: "test@example.com",
          }),
        );

        const emailField = fields.find((f) => f.key === "emailadres");
        expect(emailField?.control?.value).toBe("test@example.com");
      });

      it("should not overwrite an email that the user typed when the contact details are fetched again", async () => {
        const zaakWithInitiator = fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          initiatorIdentificatie: {
            type: "BSN",
            temporaryPersonId: "person-123",
          },
        });
        const fields = await requestForm(zaakWithInitiator);
        await respondWithContactDetails(
          "person-123",
          fromPartial<GeneratedType<"RestContactDetails">>({
            emailadres: "test@example.com",
          }),
        );
        const emailField = fields.find((f) => f.key === "emailadres");
        emailField?.control?.setValue("typed@example.com");

        reconnectWebsocket();
        await respondWithContactDetails(
          "person-123",
          fromPartial<GeneratedType<"RestContactDetails">>({
            emailadres: "refetched@example.com",
          }),
        );

        expect(emailField?.control?.value).toBe("typed@example.com");
      });

      it("should not request the contact details when initiatorIdentificatie is absent", async () => {
        await requestForm(mockZaak);
        await sleep();

        httpTestingController.expectNone((request) =>
          request.url.startsWith("/rest/klanten/contactdetails/person/"),
        );
      });

      it("should not set email when the contact details have no emailadres", async () => {
        const zaakWithInitiator = fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          initiatorIdentificatie: {
            type: "BSN",
            temporaryPersonId: "person-123",
          },
        });

        const fields = await requestForm(zaakWithInitiator);
        await respondWithContactDetails(
          "person-123",
          fromPartial<GeneratedType<"RestContactDetails">>({}),
        );

        const emailField = fields.find((f) => f.key === "emailadres");
        expect(emailField?.control?.value).toBeNull();
      });
    });

    describe("zaakOpschorten", () => {
      const suspendableZaak = fromPartial<GeneratedType<"RestZaak">>({
        uuid: "zaak-uuid",
        zaaktype: { isOpschortingMogelijk: true },
        rechten: { canBehandelen: true },
        redenOpschorting: undefined,
        isHeropend: false,
        hasEerdereOpschorting: false,
      });

      it("should not include zaakOpschorten field when zaak is not suspendable", async () => {
        const fields = await requestForm(mockZaak);

        expect(fields.find((f) => f.key === "zaakOpschorten")).toBeUndefined();
      });

      it("should not include zaakOpschorten when zaak has redenOpschorting", async () => {
        const zaak = fromPartial<GeneratedType<"RestZaak">>({
          ...suspendableZaak,
          redenOpschorting: "already suspended",
        });

        const fields = await requestForm(zaak);

        expect(fields.find((f) => f.key === "zaakOpschorten")).toBeUndefined();
      });

      it("should not include zaakOpschorten when zaak isHeropend", async () => {
        const zaak = fromPartial<GeneratedType<"RestZaak">>({
          ...suspendableZaak,
          isHeropend: true,
        });

        const fields = await requestForm(zaak);

        expect(fields.find((f) => f.key === "zaakOpschorten")).toBeUndefined();
      });

      it("should not include zaakOpschorten when zaak rechten.behandelen is false", async () => {
        const zaak = fromPartial<GeneratedType<"RestZaak">>({
          ...suspendableZaak,
          rechten: { canBehandelen: false },
        });

        const fields = await requestForm(zaak);

        expect(fields.find((f) => f.key === "zaakOpschorten")).toBeUndefined();
      });

      it("should not include zaakOpschorten when zaak has eerdereOpschorting", async () => {
        const zaak = fromPartial<GeneratedType<"RestZaak">>({
          ...suspendableZaak,
          hasEerdereOpschorting: true,
        });

        const fields = await requestForm(zaak);

        expect(fields.find((f) => f.key === "zaakOpschorten")).toBeUndefined();
      });

      it("should include zaakOpschorten field when zaak is suspendable", async () => {
        const fields = await requestForm(suspendableZaak);

        expect(fields.find((f) => f.key === "zaakOpschorten")).toBeDefined();
      });

      it("should initialize zaakOpschorten as false", async () => {
        const fields = await requestForm(suspendableZaak);

        const field = fields.find((f) => f.key === "zaakOpschorten");
        expect(field?.control?.value).toBe(false);
      });

      it("should add required validator to taakFataleDatum when zaakOpschorten is checked", async () => {
        const fields = await requestForm(suspendableZaak);

        const zaakOpschortenField = fields.find(
          (f) => f.key === "zaakOpschorten",
        );
        const taakFataledatumField = fields.find(
          (f) => f.key === "taakFataledatum",
        );

        zaakOpschortenField?.control?.setValue(true);

        expect(taakFataledatumField?.control?.hasValidator).toBeDefined();
        expect(taakFataledatumField?.control?.errors?.required).toBeDefined();
      });

      it("should remove required validator from taakFataleDatum when zaakOpschorten is unchecked", async () => {
        const fields = await requestForm(suspendableZaak);

        const zaakOpschortenField = fields.find(
          (f) => f.key === "zaakOpschorten",
        );
        const taakFataledatumField = fields.find(
          (f) => f.key === "taakFataledatum",
        );

        zaakOpschortenField?.control?.setValue(true);
        zaakOpschortenField?.control?.setValue(false);

        expect(taakFataledatumField?.control?.errors?.required).toBeUndefined();
      });
    });
  });

  describe("handleForm", () => {
    const mockTaak = fromPartial<GeneratedType<"RestTask">>({
      status: "TOEGEKEND",
      rechten: { canWijzigen: true },
      taakdata: {},
    });

    describe("field structure", () => {
      it("should return fields in the expected order", async () => {
        const fields = await formulier.handleForm(mockTaak, mockZaak);

        expect(fields.map((f) => f.key)).toEqual([
          "verzender",
          "emailadres",
          "body",
          "datumGevraagd",
          "datumGeleverd",
          "aanvullendeInformatie",
        ]);
      });

      it("should render verzender, emailadres and body as plain-text", async () => {
        const fields = await formulier.handleForm(mockTaak, mockZaak);

        expect(fields.find((f) => f.key === "verzender")?.type).toBe(
          "plain-text",
        );
        expect(fields.find((f) => f.key === "emailadres")?.type).toBe(
          "plain-text",
        );
        expect(fields.find((f) => f.key === "body")?.type).toBe("plain-text");
      });

      it("should render datumGevraagd as readonly date", async () => {
        const fields = await formulier.handleForm(mockTaak, mockZaak);

        const field = fields.find((f) => f.key === "datumGevraagd");
        expect(field?.type).toBe("date");
        expect(field?.readonly).toBe(true);
        expect(field?.control?.disabled).toBe(true);
      });

      it("should pre-fill datumGevraagd from taakdata", async () => {
        const taakWithData = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: { datumGevraagd: "2026-01-15" },
        });

        const fields = await formulier.handleForm(taakWithData, mockZaak);

        const field = fields.find((f) => f.key === "datumGevraagd");
        expect(field?.control?.value).toBe("2026-01-15");
      });

      it("should pre-fill datumGeleverd from taakdata", async () => {
        const taakWithData = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: { datumGeleverd: "2026-02-01" },
        });

        const fields = await formulier.handleForm(taakWithData, mockZaak);

        const field = fields.find((f) => f.key === "datumGeleverd");
        expect(field?.control?.value).toBe("2026-02-01");
      });

      it("should render aanvullendeInformatie as required radio with the 3 expected options", async () => {
        const fields = await formulier.handleForm(mockTaak, mockZaak);

        const field = fields.find((f) => f.key === "aanvullendeInformatie");
        expect(field?.type).toBe("radio");
        expect("options" in field! ? field.options : []).toEqual([
          "aanvullende-informatie.geleverd-akkoord",
          "aanvullende-informatie.geleverd-niet-akkoord",
          "aanvullende-informatie.niet-geleverd",
        ]);
        field?.control?.setValue(null);
        field?.control?.markAsTouched();
        expect(field?.control?.errors?.required).toBeDefined();
      });

      it("should handle undefined taakdata gracefully", async () => {
        const taakWithoutData = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: undefined,
        });

        const fields = await formulier.handleForm(taakWithoutData, mockZaak);

        const datumGevraagd = fields.find((f) => f.key === "datumGevraagd");
        const datumGeleverd = fields.find((f) => f.key === "datumGeleverd");
        const aanvullendeInformatie = fields.find(
          (f) => f.key === "aanvullendeInformatie",
        );
        expect(datumGevraagd?.control?.value).toBeFalsy();
        expect(datumGeleverd?.control?.value).toBeFalsy();
        expect(aanvullendeInformatie?.control?.value).toBeFalsy();
      });

      it("should pre-fill aanvullendeInformatie from taakdata", async () => {
        const taakWithData = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: {
            aanvullendeInformatie: "aanvullende-informatie.geleverd-akkoord",
          },
        });

        const fields = await formulier.handleForm(taakWithData, mockZaak);

        const field = fields.find((f) => f.key === "aanvullendeInformatie");
        expect(field?.control?.value).toBe(
          "aanvullende-informatie.geleverd-akkoord",
        );
      });
    });

    describe("zaakHervatten", () => {
      it("should not include zaakHervatten when zaak is not opgeschort", async () => {
        const fields = await formulier.handleForm(mockTaak, mockZaak);

        expect(fields.find((f) => f.key === "zaakHervatten")).toBeUndefined();
      });

      it("should include zaakHervatten when zaak is opgeschort and taak can be changed", async () => {
        const opgeschortZaak = fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          isOpgeschort: true,
          rechten: { canBehandelen: true },
        });

        const fields = await formulier.handleForm(mockTaak, opgeschortZaak);

        expect(fields.find((f) => f.key === "zaakHervatten")).toBeDefined();
      });

      it("should pre-fill zaakHervatten from taakdata", async () => {
        const opgeschortZaak = fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          isOpgeschort: true,
          rechten: { canBehandelen: true },
        });
        const taakWithData = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: { zaakHervatten: "true" },
        });

        const fields = await formulier.handleForm(taakWithData, opgeschortZaak);

        const field = fields.find((f) => f.key === "zaakHervatten");
        expect((field?.control?.value as { value: string }).value).toBe("true");
      });

      it("should show zaakHervatten on AFGEROND taak when taakdata zaakHervatten is true", async () => {
        const afgerondTaak = fromPartial<GeneratedType<"RestTask">>({
          status: "AFGEROND",
          rechten: { canWijzigen: true },
          taakdata: { zaakHervatten: "true" },
        });

        const fields = await formulier.handleForm(afgerondTaak, mockZaak);

        expect(fields.find((f) => f.key === "zaakHervatten")).toBeDefined();
      });

      it("should set zaakHervatten control to null when taakdata value does not match any option", async () => {
        const opgeschortZaak = fromPartial<GeneratedType<"RestZaak">>({
          ...mockZaak,
          isOpgeschort: true,
          rechten: { canBehandelen: true },
        });
        const taakWithUnknownValue = fromPartial<GeneratedType<"RestTask">>({
          ...mockTaak,
          taakdata: { zaakHervatten: "unknown-value" },
        });

        const fields = await formulier.handleForm(
          taakWithUnknownValue,
          opgeschortZaak,
        );

        const field = fields.find((f) => f.key === "zaakHervatten");
        expect(field?.control?.value).toBeNull();
      });

      it("should show zaakHervatten when taak rechten.wijzigen is false and zaakHervatten taakdata is true", async () => {
        const taakZonderWijzigen = fromPartial<GeneratedType<"RestTask">>({
          status: "TOEGEKEND",
          rechten: { canWijzigen: false },
          taakdata: { zaakHervatten: "true" },
        });

        const fields = await formulier.handleForm(taakZonderWijzigen, mockZaak);

        expect(fields.find((f) => f.key === "zaakHervatten")).toBeDefined();
      });

      it("should not show zaakHervatten when taak rechten.wijzigen is false and zaakHervatten taakdata is not true", async () => {
        const taakZonderWijzigen = fromPartial<GeneratedType<"RestTask">>({
          status: "TOEGEKEND",
          rechten: { canWijzigen: false },
          taakdata: { zaakHervatten: "false" },
        });

        const fields = await formulier.handleForm(taakZonderWijzigen, mockZaak);

        expect(fields.find((f) => f.key === "zaakHervatten")).toBeUndefined();
      });

      it("should not show zaakHervatten on AFGEROND taak when taakdata zaakHervatten is not true", async () => {
        const afgerondTaak = fromPartial<GeneratedType<"RestTask">>({
          status: "AFGEROND",
          rechten: { canWijzigen: true },
          taakdata: { zaakHervatten: "false" },
        });

        const fields = await formulier.handleForm(afgerondTaak, mockZaak);

        expect(fields.find((f) => f.key === "zaakHervatten")).toBeUndefined();
      });
    });
  });
});
