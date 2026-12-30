/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { HttpTestingController } from "@angular/common/http/testing";
import {
  Component,
  input,
  provideZonelessChangeDetection,
} from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { provideTranslateService } from "@ngx-translate/core";
import { render, waitFor } from "@testing-library/angular";
import { fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../setupJest";
import { GeneratedType } from "../shared/utils/generated-types";
import { injectContactEmail } from "./inject-contact-email";

@Component({
  template: "{{ contactEmail() }}",
})
class TestHostComponent {
  readonly zaak = input<GeneratedType<"RestZaak">>();
  readonly contactEmail = injectContactEmail(this.zaak);
}

describe(injectContactEmail.name, () => {
  const contactDetailsUrl = "/rest/klanten/contactdetails/person/";

  async function renderContactEmail(zaak: Partial<GeneratedType<"RestZaak">>) {
    const { fixture } = await render(TestHostComponent, {
      inputs: { zaak: fromPartial<GeneratedType<"RestZaak">>(zaak) },
      providers: [provideZonelessChangeDetection(), provideTranslateService()],
    });
    return { contactEmail: fixture.componentInstance.contactEmail };
  }

  const initiatorIdentificatie = fromPartial<
    GeneratedType<"BetrokkeneIdentificatie">
  >({ temporaryPersonId: "person-1" });

  function contactDetailsRequest() {
    return waitFor(() =>
      TestBed.inject(HttpTestingController).expectOne((request) =>
        request.url.includes(`${contactDetailsUrl}person-1`),
      ),
    );
  }

  async function expectNoLookup() {
    await sleep();
    TestBed.inject(HttpTestingController).expectNone((request) =>
      request.url.includes(contactDetailsUrl),
    );
  }

  it("returns the zaak-specific email and performs no lookup when it is present", async () => {
    const { contactEmail } = await renderContactEmail({
      zaakSpecificContactDetails: fromPartial({
        emailAddress: "contact@example.com",
      }),
      initiatorIdentificatie,
    });

    expect(contactEmail()).toBe("contact@example.com");
    await expectNoLookup();
  });

  it("falls back to the initiator email when there is no zaak-specific email", async () => {
    const { contactEmail } = await renderContactEmail({
      initiatorIdentificatie,
    });

    (await contactDetailsRequest()).flush(
      fromPartial<GeneratedType<"RestContactDetails">>({
        emailadres: "initiator@example.com",
      }),
    );

    await waitFor(() => expect(contactEmail()).toBe("initiator@example.com"));
  });

  it("returns null when there is neither a zaak-specific email nor an initiator", async () => {
    const { contactEmail } = await renderContactEmail({
      initiatorIdentificatie: undefined,
    });

    expect(contactEmail()).toBeNull();
    await expectNoLookup();
  });

  it("returns null when the initiator has no contact email address", async () => {
    const { contactEmail } = await renderContactEmail({
      initiatorIdentificatie,
    });

    (await contactDetailsRequest()).flush(
      fromPartial<GeneratedType<"RestContactDetails">>({}),
    );
    await waitFor(() => expect(testQueryClient.isFetching()).toBe(0));
    await sleep();

    expect(contactEmail()).toBeNull();
  });

  it("returns null and logs an error when the contact details lookup fails", async () => {
    const consoleError = jest.spyOn(console, "error").mockImplementation();
    const { contactEmail } = await renderContactEmail({
      initiatorIdentificatie,
    });

    (await contactDetailsRequest()).flush("Not found", {
      status: 404,
      statusText: "Not Found",
    });

    await waitFor(() =>
      expect(consoleError).toHaveBeenCalledWith(
        "Failed to resolve contact email address",
        expect.anything(),
      ),
    );
    expect(contactEmail()).toBeNull();

    consoleError.mockRestore();
  });
});
