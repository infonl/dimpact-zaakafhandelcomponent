/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { provideHttpClient, withXhr } from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { provideZonelessChangeDetection } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { fromPartial, required } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { addDays, toApiDate, toApiDateTime, today } from "../../date-time";
import { KlantenService } from "../../klanten/klanten.service";
import { MailtemplateService } from "../../mailtemplate/mailtemplate.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { CustomValidators } from "../../shared/validators/customValidators";
import { ZakenService } from "../zaken.service";
import { ZaakAfhandelenDialogComponent } from "./zaak-afhandelen-dialog.component";

const zaak = fromPartial<GeneratedType<"RestZaak">>({
  uuid: "fakeZaakUuid",
  zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
    uuid: "fakeZaaktypeUuid",
    omschrijving: "fakeZaaktypeOmschrijving",
    zaakafhandelparameters: { afrondenMail: "BESCHIKBAAR_UIT" },
  }),
  initiatorIdentificatie: fromPartial<GeneratedType<"BetrokkeneIdentificatie">>(
    {
      type: "BSN",
      temporaryPersonId: "fakeTemporaryPersonId",
    },
  ),
  resultaat: null,
  besluiten: [],
});

const planItem = fromPartial<GeneratedType<"RestPlanItem">>({
  id: "fakePlanItemId",
  userEventListenerActie: "ZAAK_AFHANDELEN",
  toelichting: "fakePlanItemToelichting",
});

const resultaattypeMetBrondatum = fromPartial<
  GeneratedType<"RestResultaattype">
>({
  id: "fakeResultaattypeId1",
  naam: "fakeResultaatMetBrondatum",
  isBesluitVerplicht: false,
  isDatumKenmerkVerplicht: true,
});

const resultaattypeMetBesluit = fromPartial<GeneratedType<"RestResultaattype">>(
  {
    id: "fakeResultaattypeId2",
    naam: "fakeResultaatMetBesluit",
    isBesluitVerplicht: true,
    isDatumKenmerkVerplicht: false,
  },
);

const resultaattypeZonderVerplichtingen = fromPartial<
  GeneratedType<"RestResultaattype">
>({
  id: "fakeResultaattypeId3",
  naam: "fakeResultaatZonderVerplichtingen",
  isBesluitVerplicht: false,
  isDatumKenmerkVerplicht: false,
});

const resultaattypes = [
  resultaattypeMetBrondatum,
  resultaattypeMetBesluit,
  resultaattypeZonderVerplichtingen,
];

const afzenders = [
  fromPartial<GeneratedType<"RestZaakAfzender">>({
    mail: "fakeAfzender@example.com",
    suffix: "gegevens.mail.afzender.GEMEENTE",
    replyTo: "fakeReplyTo@example.com",
  }),
];

const afzendersKey = (uuid: string) => [
  "/rest/zaken/zaak/{uuid}/afzender",
  { path: { uuid } },
];

const mailtemplate = fromPartial<GeneratedType<"RestMailtemplate">>({
  onderwerp: "fakeOnderwerp",
  body: "fakeMailBody",
});

const besluit = fromPartial<GeneratedType<"RestBesluit">>({
  uuid: "fakeBesluitUuid",
  url: "https://example.com/besluit",
});

describe(ZaakAfhandelenDialogComponent.name, () => {
  let httpTestingController: HttpTestingController;
  let dialogRef: MatDialogRef<ZaakAfhandelenDialogComponent>;

  let user: ReturnType<typeof userEvent.setup>;

  beforeEach(() => {
    user = userEvent.setup();
  });

  async function setup({
    zaakToHandle = zaak,
    planItemToHandle = planItem,
  }: {
    zaakToHandle?: GeneratedType<"RestZaak">;
    planItemToHandle?: GeneratedType<"RestPlanItem"> | null;
  } = {}) {
    dialogRef = fromPartial<MatDialogRef<ZaakAfhandelenDialogComponent>>({
      close: jest.fn(),
      disableClose: false,
    });

    const view = await render(ZaakAfhandelenDialogComponent, {
      providers: [
        provideTranslateService(),
        provideZonelessChangeDetection(),
        provideHttpClient(withXhr()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
        { provide: MatDialogRef, useValue: dialogRef },
        {
          provide: MAT_DIALOG_DATA,
          useValue: { zaak: zaakToHandle, planItem: planItemToHandle },
        },
        CustomValidators,
        ZakenService,
        MailtemplateService,
        KlantenService,
      ],
    });

    httpTestingController = TestBed.inject(HttpTestingController);

    return view;
  }

  function seedQueries(zaakToHandle: GeneratedType<"RestZaak">) {
    testQueryClient.setQueryData(
      [
        "/rest/zaken/resultaattypes/{zaaktypeUUID}",
        { path: { zaaktypeUUID: zaakToHandle.zaaktype.uuid } },
      ],
      resultaattypes,
    );
    testQueryClient.setQueryData(afzendersKey(zaakToHandle.uuid), afzenders);
    testQueryClient.setQueryData(
      [
        "/rest/mailtemplates/{mailtemplateEnum}/{zaakUUID}",
        {
          path: {
            mailtemplateEnum: "ZAAK_AFGEHANDELD",
            zaakUUID: zaakToHandle.uuid,
          },
        },
      ],
      mailtemplate,
    );

    const temporaryPersonId =
      zaakToHandle.initiatorIdentificatie?.temporaryPersonId;
    if (temporaryPersonId) {
      testQueryClient.setQueryData(
        [
          "/rest/klanten/contactdetails/person/{temporaryPersonId}",
          { path: { temporaryPersonId } },
        ],
        fromPartial<GeneratedType<"RestContactDetails">>({
          emailadres: "fakeInitiator@example.com",
        }),
      );
    }
  }

  function submitButton() {
    return screen.queryByRole("button", { name: "actie.zaak.afhandelen" });
  }

  function sendMailCheckbox() {
    return screen.queryByRole("checkbox", { name: "send-mail" });
  }

  function verzenderSelect() {
    return screen.queryByRole("combobox", { name: /Verzender/ });
  }

  function ontvangerField() {
    return screen.queryByRole("textbox", { name: /Ontvanger/ });
  }

  function brondatumField() {
    return screen.getByLabelText("zaak.brondatum");
  }

  async function chooseResultaattype(naam: string) {
    await user.click(screen.getByRole("combobox", { name: /Resultaat/ }));
    await user.click(screen.getByRole("option", { name: new RegExp(naam) }));
  }

  async function toggleSendMail() {
    await user.click(screen.getByRole("checkbox", { name: "send-mail" }));
  }

  async function openVerzenderOptions() {
    await user.click(screen.getByRole("combobox", { name: /Verzender/ }));
  }

  async function submit() {
    await user.click(
      screen.getByRole("button", { name: "actie.zaak.afhandelen" }),
    );
  }

  describe("the mail fields", () => {
    it("shows the verzender and ontvanger fields once sending a mail is checked", async () => {
      seedQueries(zaak);
      await setup();

      await toggleSendMail();

      expect(verzenderSelect()).toBeVisible();
      expect(ontvangerField()).toBeVisible();
    });

    it("hides the verzender and ontvanger fields again once sending a mail is unchecked", async () => {
      seedQueries(zaak);
      await setup();

      await toggleSendMail();
      await toggleSendMail();

      expect(verzenderSelect()).toBeNull();
      expect(ontvangerField()).toBeNull();
    });

    it("shows the mail body in the expandable panel", async () => {
      seedQueries(zaak);
      await setup();

      await toggleSendMail();
      await user.click(screen.getByRole("button", { name: "body" }));

      expect(screen.getByText("fakeMailBody")).toBeVisible();
    });

    it("shows the suffix of an afzender in the dropdown options", async () => {
      seedQueries(zaak);
      await setup();

      await toggleSendMail();
      await openVerzenderOptions();

      expect(
        screen.getByRole("option", {
          name: /gegevens\.mail\.afzender\.gemeente/,
        }),
      ).toHaveTextContent(
        "fakeAfzender@example.com gegevens.mail.afzender.gemeente",
      );
    });

    it("shows only the mail address of the afzender once it is selected", async () => {
      seedQueries(zaak);
      await setup();

      await toggleSendMail();
      await openVerzenderOptions();
      await user.click(
        screen.getByRole("option", {
          name: /gegevens\.mail\.afzender\.gemeente/,
        }),
      );

      expect(verzenderSelect()).toHaveTextContent("fakeAfzender@example.com");
      expect(verzenderSelect()).not.toHaveTextContent("gegevens.mail.afzender");
    });
  });

  describe("a resultaattype that requires a besluit", () => {
    it("offers to record a besluit instead of afhandelen the zaak", async () => {
      seedQueries(zaak);
      await setup();

      await chooseResultaattype("fakeResultaatMetBesluit");

      expect(
        screen.getByRole("button", { name: "actie.besluit.vastleggen" }),
      ).toBeEnabled();
      expect(submitButton()).toBeNull();
    });

    it("closes the dialog to record a besluit when the besluit-vastleggen button is clicked", async () => {
      seedQueries(zaak);
      await setup();

      await chooseResultaattype("fakeResultaatMetBesluit");
      await user.click(
        screen.getByRole("button", { name: "actie.besluit.vastleggen" }),
      );

      expect(dialogRef.close).toHaveBeenCalledWith("openBesluitVastleggen");
    });

    it("offers to afhandelen the zaak when it already has a besluit", async () => {
      const zaakMetBesluit = fromPartial<GeneratedType<"RestZaak">>({
        ...zaak,
        besluiten: [besluit],
      });
      seedQueries(zaakMetBesluit);
      await setup({ zaakToHandle: zaakMetBesluit });

      await chooseResultaattype("fakeResultaatMetBesluit");

      expect(submitButton()).toBeVisible();
    });
  });

  it("closes the dialog when the cancel button is clicked", async () => {
    seedQueries(zaak);
    await setup();

    await user.click(screen.getByRole("button", { name: "actie.annuleren" }));

    expect(dialogRef.close).toHaveBeenCalled();
  });

  describe("afhandelen a plan item", () => {
    it("refuses to submit while no resultaattype has been chosen", async () => {
      seedQueries(zaak);
      await setup();

      expect(submitButton()).toBeDisabled();
    });

    it("allows submitting once a resultaattype has been chosen", async () => {
      seedQueries(zaak);
      await setup();

      await chooseResultaattype("fakeResultaatZonderVerplichtingen");

      expect(submitButton()).toBeEnabled();
    });

    it("afhandelt the plan item with the chosen resultaattype", async () => {
      seedQueries(zaak);
      await setup();

      await chooseResultaattype("fakeResultaatZonderVerplichtingen");
      await submit();
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/planitems/doUserEventListenerPlanItem",
      );
      expect(request.request.method).toBe("POST");
      expect(request.request.body).toEqual(
        expect.objectContaining({
          actie: "ZAAK_AFHANDELEN",
          planItemInstanceId: "fakePlanItemId",
          zaakUuid: "fakeZaakUuid",
          resultaattypeUuid: "fakeResultaattypeId3",
        }),
      );
      request.flush({});
    });

    it("sends a fixed Openbaar vertrouwelijkheidaanduiding in restMailGegevens, since this flow does not expose a confidentiality choice", async () => {
      seedQueries(zaak);
      await setup();

      await chooseResultaattype("fakeResultaatZonderVerplichtingen");
      await toggleSendMail();
      await openVerzenderOptions();
      await user.click(
        screen.getByRole("option", {
          name: /gegevens\.mail\.afzender\.gemeente/,
        }),
      );
      await user.type(
        screen.getByRole("textbox", { name: /Ontvanger/ }),
        "recipient@example.com",
      );
      await submit();
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/planitems/doUserEventListenerPlanItem",
      );
      const { restMailGegevens } = request.request
        .body as GeneratedType<"RestUserEventListenerData">;
      expect(restMailGegevens).toMatchObject({
        verzender: afzenders[0].mail,
        replyTo: afzenders[0].replyTo,
        ontvanger: "recipient@example.com",
        onderwerp: mailtemplate.onderwerp,
        body: mailtemplate.body,
        shouldCreateDocumentFromMail: true,
        vertrouwelijkheidaanduiding: "OPENBAAR",
      });

      request.flush({});
    });

    it("refuses another submit once the zaak has been afgehandeld", async () => {
      seedQueries(zaak);
      await setup();

      await chooseResultaattype("fakeResultaatZonderVerplichtingen");
      await submit();
      await sleep();

      httpTestingController
        .expectOne("/rest/planitems/doUserEventListenerPlanItem")
        .flush({});

      await waitFor(() => expect(submitButton()).toBeDisabled());
    });
  });

  describe("the brondatum of a resultaattype that requires one", () => {
    it("sends the brondatum along on submit as a date without a time", async () => {
      seedQueries(zaak);
      await setup();

      await chooseResultaattype("fakeResultaatMetBrondatum");
      await user.type(
        screen.getByRole("textbox", { name: /Toelichting/ }),
        "fakeToelichting",
      );
      await user.type(brondatumField(), "2099-12-31");
      await submit();
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/planitems/doUserEventListenerPlanItem",
      );
      expect(request.request.body).toEqual(
        expect.objectContaining({
          actie: "ZAAK_AFHANDELEN",
          planItemInstanceId: "fakePlanItemId",
          zaakUuid: "fakeZaakUuid",
          resultaattypeUuid: "fakeResultaattypeId1",
          resultaatToelichting: "fakeToelichting",
          brondatum: "2099-12-31",
        }),
      );
      request.flush({});
    });

    it("refuses a brondatum before today", async () => {
      seedQueries(zaak);
      await setup();

      await chooseResultaattype("fakeResultaatMetBrondatum");
      await user.type(
        brondatumField(),
        required(toApiDate(addDays(today(), -1)), "date"),
      );

      expect(submitButton()).toBeDisabled();
    });

    it("accepts a brondatum of today", async () => {
      seedQueries(zaak);
      await setup();

      await chooseResultaattype("fakeResultaatMetBrondatum");
      await user.type(brondatumField(), required(toApiDate(today()), "date"));

      expect(submitButton()).toBeEnabled();
    });

    it("accepts an empty brondatum", async () => {
      seedQueries(zaak);
      await setup();

      await chooseResultaattype("fakeResultaatMetBrondatum");

      expect(submitButton()).toBeEnabled();
    });

    it("offers no date before today", async () => {
      seedQueries(zaak);
      await setup();

      await chooseResultaattype("fakeResultaatMetBrondatum");

      expect(brondatumField()).toHaveAttribute("min", toApiDateTime(today()));
    });
  });

  describe("the contact email address", () => {
    it("fills the ontvanger with the initiator email address", async () => {
      seedQueries(zaak);
      await setup();

      await toggleSendMail();
      await user.click(
        screen.getByRole("button", { name: "actie.contact.email.toevoegen" }),
      );

      expect(ontvangerField()).toHaveValue("fakeInitiator@example.com");
    });

    it("prefers the zaak specific contact email address over the initiator", async () => {
      const zaakMetContactgegevens = fromPartial<GeneratedType<"RestZaak">>({
        ...zaak,
        zaakSpecificContactDetails: fromPartial({
          emailAddress: "fakeContact@example.com",
        }),
      });
      seedQueries(zaakMetContactgegevens);
      await setup({ zaakToHandle: zaakMetContactgegevens });

      await toggleSendMail();
      await user.click(
        screen.getByRole("button", { name: "actie.contact.email.toevoegen" }),
      );

      expect(ontvangerField()).toHaveValue("fakeContact@example.com");
    });

    it("fills the ontvanger with the zaak specific contact email address when there is no initiator", async () => {
      const zaakZonderInitiator = fromPartial<GeneratedType<"RestZaak">>({
        ...zaak,
        initiatorIdentificatie: undefined,
        zaakSpecificContactDetails: fromPartial({
          emailAddress: "fakeContact@example.com",
        }),
        zaaktype: {
          ...zaak.zaaktype,
          zaakafhandelparameters: { afrondenMail: "BESCHIKBAAR_AAN" },
        },
      });
      seedQueries(zaakZonderInitiator);
      await setup({ zaakToHandle: zaakZonderInitiator });

      await user.click(
        screen.getByRole("button", { name: "actie.contact.email.toevoegen" }),
      );

      expect(ontvangerField()).toHaveValue("fakeContact@example.com");
    });
  });

  describe("a zaaktype that sends a mail on afronden by default", () => {
    const zaakMetAfrondenMailAan = fromPartial<GeneratedType<"RestZaak">>({
      ...zaak,
      zaaktype: {
        ...zaak.zaaktype,
        zaakafhandelparameters: { afrondenMail: "BESCHIKBAAR_AAN" },
      },
    });

    it("checks sending a mail and shows the verzender field upfront", async () => {
      seedQueries(zaakMetAfrondenMailAan);
      await setup({ zaakToHandle: zaakMetAfrondenMailAan });

      expect(sendMailCheckbox()).toBeChecked();
      expect(verzenderSelect()).toBeVisible();
    });
  });

  describe("a zaaktype that cannot send a mail on afronden", () => {
    const zaakZonderAfrondenMail = fromPartial<GeneratedType<"RestZaak">>({
      ...zaak,
      zaaktype: {
        ...zaak.zaaktype,
        zaakafhandelparameters: { afrondenMail: "NIET_BESCHIKBAAR" },
      },
    });

    it("offers no mail fields at all", async () => {
      seedQueries(zaakZonderAfrondenMail);
      await setup({ zaakToHandle: zaakZonderAfrondenMail });

      expect(sendMailCheckbox()).toBeNull();
      expect(verzenderSelect()).toBeNull();
    });
  });

  describe("afsluiten a zaak without a plan item", () => {
    it("closes the zaak with the chosen resultaattype", async () => {
      seedQueries(zaak);
      await setup({ planItemToHandle: null });

      await chooseResultaattype("fakeResultaatZonderVerplichtingen");
      await submit();
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/zaken/zaak/fakeZaakUuid/afsluiten",
      );
      expect(request.request.method).toBe("PATCH");
      expect(request.request.body).toEqual(
        expect.objectContaining({
          resultaattypeUuid: "fakeResultaattypeId3",
        }),
      );
      request.flush({});
    });

    it("closes the zaak with the brondatum as a date without a time", async () => {
      seedQueries(zaak);
      await setup({ planItemToHandle: null });

      await chooseResultaattype("fakeResultaatMetBrondatum");
      await user.type(brondatumField(), "2099-12-31");
      await submit();
      await sleep();

      const request = httpTestingController.expectOne(
        "/rest/zaken/zaak/fakeZaakUuid/afsluiten",
      );
      expect(request.request.body).toEqual(
        expect.objectContaining({
          resultaattypeUuid: "fakeResultaattypeId1",
          brondatum: "2099-12-31",
        }),
      );
      request.flush({});
    });

    it("caches the closed zaak returned by the afsluiten mutation and closes the dialog", async () => {
      seedQueries(zaak);
      await setup({ planItemToHandle: null });
      const cacheZaak = jest.spyOn(TestBed.inject(ZakenService), "cacheZaak");
      const fakeClosedZaak = fromPartial<GeneratedType<"RestZaak">>({
        uuid: "fakeZaakUuid",
      });

      await chooseResultaattype("fakeResultaatZonderVerplichtingen");
      await submit();
      await sleep();

      httpTestingController
        .expectOne("/rest/zaken/zaak/fakeZaakUuid/afsluiten")
        .flush(fakeClosedZaak);
      await sleep();

      expect(cacheZaak).toHaveBeenCalledWith(fakeClosedZaak);
      expect(dialogRef.close).toHaveBeenCalledWith(true);
    });
  });

  describe("the verzender", () => {
    const defaultAfzender = fromPartial<GeneratedType<"RestZaakAfzender">>({
      mail: "fakeDefaultAfzender@example.com",
      isDefaultMail: true,
    });
    const andereAfzender = fromPartial<GeneratedType<"RestZaakAfzender">>({
      mail: "fakeAndereAfzender@example.com",
      isDefaultMail: false,
    });

    async function setupWithAfzenders() {
      seedQueries(zaak);
      testQueryClient.setQueryData(afzendersKey(zaak.uuid), [
        defaultAfzender,
        andereAfzender,
      ]);
      await setup();
      await chooseResultaattype("fakeResultaatZonderVerplichtingen");
      await toggleSendMail();
    }

    it("preselects the default afzender from the cached afzenders, without reading them again", async () => {
      await setupWithAfzenders();

      httpTestingController.expectNone(
        `/rest/zaken/zaak/${zaak.uuid}/afzender`,
      );
      expect(verzenderSelect()).toHaveTextContent(
        required(defaultAfzender.mail, "mail"),
      );
    });

    it("keeps the verzender the user chose when a re-read of the afzenders arrives", async () => {
      await setupWithAfzenders();
      await openVerzenderOptions();
      await user.click(
        screen.getByRole("option", { name: /fakeAndereAfzender@example.com/ }),
      );

      testQueryClient.setQueryData(afzendersKey(zaak.uuid), [
        { ...defaultAfzender, mail: "fakeNieuweDefault@example.com" },
        andereAfzender,
      ]);
      await openVerzenderOptions();
      expect(
        await screen.findByRole("option", {
          name: /fakeNieuweDefault@example.com/,
        }),
      ).toBeVisible();

      expect(verzenderSelect()).toHaveTextContent(
        required(andereAfzender.mail, "mail"),
      );
    });
  });
});
