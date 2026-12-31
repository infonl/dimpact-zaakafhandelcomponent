/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { inputBinding, outputBinding } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MatDrawer } from "@angular/material/sidenav";
import { provideTranslateService } from "@ngx-translate/core";
import { provideQueryClient } from "@tanstack/angular-query-experimental";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { EMPTY } from "rxjs";
import { deepFreeze, fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { UtilService } from "../../core/service/util.service";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { MailCreateComponent } from "./mail-create.component";

const ZAAK_UUID = "test-zaak-uuid";
const TEMPORARY_PERSON_ID = "person-123";

const afzendersUrl = `/rest/zaken/zaak/${ZAAK_UUID}/afzender`;
const mailtemplateUrl = `/rest/mailtemplates/ZAAK_ALGEMEEN/${ZAAK_UUID}`;
const documentsUrl = "/rest/informatieobjecten/informatieobjectenList";
const contactDetailsUrl = `/rest/klanten/contactdetails/person/${TEMPORARY_PERSON_ID}`;
const sendMailUrl = `/rest/mail/send/${ZAAK_UUID}`;

const zaakMetInitiator = fromPartial<GeneratedType<"RestZaak">>({
  uuid: ZAAK_UUID,
  identificatie: "ZAAK-2025-001",
  initiatorIdentificatie: {
    type: "BSN",
    temporaryPersonId: TEMPORARY_PERSON_ID,
  },
});

const afzenders = [
  fromPartial<GeneratedType<"RestZaakAfzender">>({
    isDefaultMail: true,
    id: 1,
    mail: "beheerder@example.com",
    isSpeciaal: true,
    suffix: "gegevens.mail.afzender.MEDEWERKER",
  }),
  fromPartial<GeneratedType<"RestZaakAfzender">>({
    isDefaultMail: false,
    mail: "gemeente@example.com",
    isSpeciaal: true,
    suffix: "gegevens.mail.afzender.GEMEENTE",
  }),
];

const mailtemplate = fromPartial<GeneratedType<"RestMailtemplate">>({
  onderwerp: "<p>Bevestiging ontvangst</p>",
  body: "<p>Geachte,</p>",
  variabelen: ["ZAAK_NUMMER", "ZAAKTYPE_OMSCHRIJVING"],
});

const documents = [
  fromPartial<GeneratedType<"RestEnkelvoudigInformatieobject">>({
    uuid: "doc-1",
    titel: "Document 1",
  }),
  fromPartial<GeneratedType<"RestEnkelvoudigInformatieobject">>({
    uuid: "doc-2",
    titel: "Document 2",
  }),
];

const contactDetails = fromPartial<GeneratedType<"RestContactDetails">>({
  emailadres: "initiator@example.com",
});

describe(MailCreateComponent.name, () => {
  let httpTestingController: HttpTestingController;
  let mailVerstuurd: jest.Mock;
  let openSnackbar: jest.SpyInstance;
  let foutAfhandelen: jest.SpyInstance;

  const sideNav = fromPartial<MatDrawer>({ close: jest.fn() });

  const user = userEvent.setup({ delay: null });

  async function setup(zaak: GeneratedType<"RestZaak"> = zaakMetInitiator) {
    mailVerstuurd = jest.fn();

    await render(MailCreateComponent, {
      bindings: [
        inputBinding("zaak", () => zaak),
        inputBinding("sideNav", () => sideNav),
        outputBinding<boolean>("mailVerstuurd", (verstuurd) =>
          mailVerstuurd(verstuurd),
        ),
      ],
      providers: [
        provideTranslateService(),
        provideHttpClient(withXhr(), withInterceptorsFromDi()),
        provideHttpClientTesting(),
        provideQueryClient(testQueryClient),
      ],
    });

    httpTestingController = TestBed.inject(HttpTestingController);
    openSnackbar = jest
      .spyOn(TestBed.inject(UtilService), "openSnackbar")
      .mockImplementation(() => undefined);
    foutAfhandelen = jest
      .spyOn(TestBed.inject(FoutAfhandelingService), "foutAfhandelen")
      .mockReturnValue(EMPTY);
  }

  async function respondToInitialRequests({
    withContactDetails = true,
  }: { withContactDetails?: boolean } = {}) {
    await sleep();

    httpTestingController.expectOne(afzendersUrl).flush(afzenders);
    httpTestingController.expectOne(mailtemplateUrl).flush(mailtemplate);
    httpTestingController.expectOne(documentsUrl).flush(documents);

    if (withContactDetails) {
      httpTestingController.expectOne(contactDetailsUrl).flush(contactDetails);
    } else {
      httpTestingController.expectNone((request) =>
        request.url.includes("/rest/klanten/contactdetails/person/"),
      );
    }

    await waitForPrefilledForm();
    await waitFor(() =>
      expect(verzenderSelect()).toHaveTextContent("beheerder@example.com"),
    );
    if (withContactDetails) {
      expect(
        await screen.findByRole("button", {
          name: "actie.contact.email.toevoegen",
        }),
      ).toBeVisible();
    }
  }

  async function waitForPrefilledForm() {
    expect(await screen.findByText("Geachte,")).toBeVisible();
    expect(
      await screen.findByRole("row", { name: /Document 1/ }),
    ).toBeVisible();
  }

  function verzenderSelect() {
    return screen.getByRole("combobox", { name: "Verzender" });
  }

  function ontvangerField() {
    return screen.getByRole("textbox", { name: "Ontvanger" });
  }

  function documentCheckbox(titel: string) {
    const row = screen.getByRole("row", { name: new RegExp(titel) });
    return within(row).getByRole("checkbox");
  }

  function vertrouwelijkheidaanduidingField() {
    return screen.getByRole("combobox", {
      name: "Vertrouwelijkheidaanduiding",
    });
  }

  function submitButton() {
    return screen.getByRole("button", { name: "actie.verstuur" });
  }

  async function selectVertrouwelijkheidaanduiding(
    optionText = "vertrouwelijkheidaanduiding.openbaar",
  ) {
    await user.click(vertrouwelijkheidaanduidingField());
    await user.click(screen.getByRole("option", { name: optionText }));
  }

  async function fillInAMail(...attachments: string[]) {
    await user.click(ontvangerField());
    await user.paste("recipient@example.com");
    await selectVertrouwelijkheidaanduiding();

    for (const attachment of attachments) {
      await user.click(documentCheckbox(attachment));
    }
  }

  it("closes the side navigation when the close button is clicked", async () => {
    await setup();
    await respondToInitialRequests();

    await user.click(screen.getByRole("button", { name: "actie.sluiten" }));

    expect(sideNav.close).toHaveBeenCalled();
  });

  it("offers every afzender of the zaak as sender", async () => {
    await setup();
    await respondToInitialRequests();

    await user.click(screen.getByRole("combobox", { name: "Verzender" }));

    expect(
      screen.getByRole("option", { name: /beheerder@example.com/ }),
    ).toBeVisible();
    expect(
      screen.getByRole("option", { name: /gemeente@example.com/ }),
    ).toBeVisible();
  });

  it("preselects the default afzender of the zaak", async () => {
    await setup();
    await respondToInitialRequests();

    expect(
      screen.getByRole("combobox", { name: "Verzender" }),
    ).toHaveTextContent("beheerder@example.com");
  });

  it("prefills the subject and the body from the mailtemplate", async () => {
    await setup();
    await respondToInitialRequests();

    expect(screen.getByText("Bevestiging ontvangst")).toBeVisible();
    expect(screen.getByText("Geachte,")).toBeVisible();
  });

  it("offers every document of the zaak as attachment", async () => {
    await setup();
    await respondToInitialRequests();

    expect(screen.getByText("Document 1")).toBeVisible();
    expect(screen.getByText("Document 2")).toBeVisible();
  });

  it("offers every vertrouwelijkheidaanduiding option", async () => {
    await setup();
    await respondToInitialRequests();

    await user.click(vertrouwelijkheidaanduidingField());

    expect(screen.getAllByRole("option")).toHaveLength(8);
  });

  it("keeps the mail unsendable until a vertrouwelijkheidaanduiding is selected", async () => {
    await setup();
    await respondToInitialRequests();

    await user.click(ontvangerField());
    await user.paste("recipient@example.com");

    expect(submitButton()).toBeDisabled();

    await selectVertrouwelijkheidaanduiding();

    expect(submitButton()).toBeEnabled();
  });

  it("fills the recipient with the contact e-mail address of the initiator", async () => {
    await setup();
    await respondToInitialRequests();

    await user.click(
      screen.getByRole("button", { name: "actie.contact.email.toevoegen" }),
    );

    expect(ontvangerField()).toHaveValue(contactDetails.emailadres);
  });

  it("prefers the zaak specific contact e-mail address over the initiator's", async () => {
    await setup(
      fromPartial<GeneratedType<"RestZaak">>({
        uuid: ZAAK_UUID,
        zaakSpecificContactDetails: { emailAddress: "zaak@example.com" },
      }),
    );
    await respondToInitialRequests({ withContactDetails: false });

    await user.click(
      screen.getByRole("button", { name: "actie.contact.email.toevoegen" }),
    );

    expect(ontvangerField()).toHaveValue("zaak@example.com");
  });

  it("offers no contact e-mail address when the zaak has no initiator", async () => {
    await setup(
      fromPartial<GeneratedType<"RestZaak">>({
        uuid: ZAAK_UUID,
        initiatorIdentificatie: null,
      }),
    );
    await respondToInitialRequests({ withContactDetails: false });

    expect(
      screen.queryByRole("button", { name: "actie.contact.email.toevoegen" }),
    ).not.toBeInTheDocument();
  });

  it("sends the mail that was filled in", async () => {
    await setup();
    await respondToInitialRequests();

    await fillInAMail("Document 1");
    await user.click(submitButton());
    await sleep();

    const request = httpTestingController.expectOne(sendMailUrl);

    expect(request.request.method).toBe("POST");
    expect(request.request.body).toMatchObject({
      verzender: afzenders[0].mail,
      ontvanger: "recipient@example.com",
      vertrouwelijkheidaanduiding: "OPENBAAR",
      onderwerp: "Bevestiging ontvangst",
      body: mailtemplate.body,
      bijlagen: "doc-1",
      shouldCreateDocumentFromMail: true,
    });

    request.flush({});
    await sleep();
  });

  it("joins the attachments of the mail with a semicolon", async () => {
    await setup();
    await respondToInitialRequests();

    await fillInAMail("Document 1", "Document 2");
    await user.click(submitButton());
    await sleep();

    const request = httpTestingController.expectOne(sendMailUrl);

    expect(request.request.body).toMatchObject({ bijlagen: "doc-1;doc-2" });

    request.flush({});
    await sleep();
  });

  it("reports the mail as sent once the request succeeds", async () => {
    await setup();
    await respondToInitialRequests();

    await fillInAMail();
    await user.click(submitButton());
    await sleep();

    httpTestingController.expectOne(sendMailUrl).flush({});
    await sleep();

    expect(openSnackbar).toHaveBeenCalledWith("msg.email.verstuurd");
    expect(mailVerstuurd).toHaveBeenCalledWith(true);
  });

  it("reports the failure when the mail could not be sent", async () => {
    await setup();
    await respondToInitialRequests();

    await fillInAMail();
    await user.click(submitButton());
    await sleep();

    httpTestingController
      .expectOne(sendMailUrl)
      .flush({}, { status: 500, statusText: "Internal Server Error" });
    await sleep();

    expect(foutAfhandelen).toHaveBeenCalled();
    expect(mailVerstuurd).toHaveBeenCalledWith(false);
  });

  describe("the verzender on a filled cache", () => {
    const afzendersKey = [
      "/rest/zaken/zaak/{uuid}/afzender",
      { path: { uuid: ZAAK_UUID } },
    ];

    async function respondToRemainingRequests() {
      const mailtemplateRequest = await waitFor(() =>
        httpTestingController.expectOne(mailtemplateUrl),
      );
      mailtemplateRequest.flush(mailtemplate);
      httpTestingController.expectOne(documentsUrl).flush(documents);
      httpTestingController.expectOne(contactDetailsUrl).flush(contactDetails);
      await waitForPrefilledForm();
    }

    function withoutDefault(afzender: GeneratedType<"RestZaakAfzender">) {
      return { ...afzender, isDefaultMail: false };
    }

    async function setupOnFilledCache(cachedAfzenders = afzenders) {
      testQueryClient.setQueryData(afzendersKey, deepFreeze(cachedAfzenders));
      await setup();
      await respondToRemainingRequests();
    }

    function arriveReRead(mail: string) {
      const nieuweDefault = fromPartial<GeneratedType<"RestZaakAfzender">>({
        isDefaultMail: true,
        mail,
      });
      testQueryClient.setQueryData(afzendersKey, [
        ...afzenders.map(withoutDefault),
        nieuweDefault,
      ]);
    }

    it("offers the cached afzenders and preselects the default without reading them again, so that opening the form again is immediate", async () => {
      await setupOnFilledCache();

      httpTestingController.expectNone(afzendersUrl);
      await waitFor(() =>
        expect(verzenderSelect()).toHaveTextContent("beheerder@example.com"),
      );

      await user.click(verzenderSelect());
      expect(
        screen.getByRole("option", { name: /gemeente@example.com/ }),
      ).toBeVisible();
    });

    it("selects nothing when the zaak has no default afzender", async () => {
      await setupOnFilledCache(afzenders.map(withoutDefault));

      expect(verzenderSelect()).not.toHaveTextContent("beheerder@example.com");
    });

    it("keeps the verzender the user chose when a re-read of the afzenders arrives", async () => {
      await setupOnFilledCache();

      await user.click(verzenderSelect());
      await user.click(
        screen.getByRole("option", { name: /gemeente@example.com/ }),
      );
      arriveReRead("nieuwe-default@example.com");
      await user.click(verzenderSelect());
      expect(
        await screen.findByRole("option", {
          name: /nieuwe-default@example.com/,
        }),
      ).toBeVisible();

      expect(verzenderSelect()).toHaveTextContent("gemeente@example.com");
    });

    it("follows a re-read of the afzenders while the user has not chosen a verzender", async () => {
      await setupOnFilledCache();

      arriveReRead("nieuwe-default@example.com");

      await waitFor(() =>
        expect(verzenderSelect()).toHaveTextContent(
          "nieuwe-default@example.com",
        ),
      );
    });
  });
});
