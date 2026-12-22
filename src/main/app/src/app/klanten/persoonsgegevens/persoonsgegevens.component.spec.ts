/*
 * SPDX-FileCopyrightText:  2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TestbedHarnessEnvironment } from "@angular/cdk/testing/testbed";
import { provideHttpClient, withXhr } from "@angular/common/http";
import { provideHttpClientTesting } from "@angular/common/http/testing";
import { outputBinding } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MatExpansionPanelHarness } from "@angular/material/expansion/testing";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { RouterModule } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { provideTanStackQuery, queryOptions } from "@tanstack/angular-query";
import { within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { randomUUID } from "crypto";
import { of, throwError } from "rxjs";
import { fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { PolicyService } from "../../policy/policy.service";
import { GeneratedType } from "../../shared/utils/generated-types";
import { KlantenService } from "../klanten.service";
import { PersoonsgegevensComponent } from "./persoonsgegevens.component";

const testPerson: GeneratedType<"RestPersoon"> = {
  bsn: "123456789",
  temporaryPersonId: randomUUID(),
  indicaties: [],
};

const testZaak = fromPartial<GeneratedType<"RestZaak">>({
  zaaktype: { uuid: "test-zaaktype-uuid" },
  initiatorIdentificatie: {
    temporaryPersonId: "f31b38f2-d336-431f-a045-2ce4240c6c7e",
  },
  rechten: {
    canToevoegenInitiatorPersoon: false,
    canVerwijderenInitiator: false,
  },
});

describe(PersoonsgegevensComponent.name, () => {
  let klantenServiceMock: Partial<KlantenService>;

  beforeEach(async () => {
    klantenServiceMock = {
      readPersoon: jest.fn().mockReturnValue(of(testPerson)),
    };

    await TestBed.configureTestingModule({
      imports: [
        PersoonsgegevensComponent,
        NoopAnimationsModule,
        RouterModule.forRoot([]),
      ],
      providers: [
        provideTranslateService(),
        { provide: KlantenService, useValue: klantenServiceMock },
        provideTanStackQuery(() => testQueryClient),
        provideHttpClient(withXhr()),
        provideHttpClientTesting(),
      ],
    }).compileComponents();
    testQueryClient.setQueryData(
      TestBed.inject(PolicyService).readBrpRechten().queryKey,
      fromPartial<GeneratedType<"RestBrpRechten">>({ canZoeken: true }),
    );
  });

  it("should call service method just once", () => {
    const fixture = TestBed.createComponent(PersoonsgegevensComponent);
    fixture.componentRef.setInput("zaak", testZaak);
    fixture.detectChanges();

    expect(klantenServiceMock.readPersoon).toHaveBeenCalledTimes(1);
  });

  it("should disable expansion panel on error", async () => {
    klantenServiceMock.readPersoon = jest
      .fn()
      .mockReturnValue(throwError(() => new Error("Person not found")));

    const fixture = TestBed.createComponent(PersoonsgegevensComponent);
    fixture.componentRef.setInput(
      "zaak",
      fromPartial<GeneratedType<"RestZaak">>({
        zaaktype: { uuid: "test-zaaktype-uuid" },
        initiatorIdentificatie: { temporaryPersonId: "invalid-id" },
        rechten: {
          canToevoegenInitiatorPersoon: false,
          canVerwijderenInitiator: false,
        },
      }),
    );
    fixture.autoDetectChanges();

    const testLoader = TestbedHarnessEnvironment.loader(fixture);
    await fixture.whenStable();

    const panel = await testLoader.getHarness(MatExpansionPanelHarness);
    expect(await panel.isDisabled()).toBe(true);
  });

  it("should show warning icon on error", async () => {
    klantenServiceMock.readPersoon = jest.fn().mockReturnValue(
      queryOptions({
        queryKey: ["fakeUnknownPersoon"],
        queryFn: async () => {
          throw new Error("Person not found");
        },
      }),
    );

    const fixture = TestBed.createComponent(PersoonsgegevensComponent);
    fixture.componentRef.setInput(
      "zaak",
      fromPartial<GeneratedType<"RestZaak">>({
        zaaktype: { uuid: "test-zaaktype-uuid" },
        initiatorIdentificatie: { temporaryPersonId: "invalid-id" },
        rechten: {
          canToevoegenInitiatorPersoon: false,
          canVerwijderenInitiator: false,
        },
      }),
    );
    fixture.detectChanges();
    await sleep();
    fixture.detectChanges();

    expect(
      within(fixture.nativeElement as HTMLElement).getByText("warning"),
    ).toBeInTheDocument();
  });

  describe("zaakSpecificContactDetails prevails over persoon contact info", () => {
    const personWithContactInfo: GeneratedType<"RestPersoon"> = {
      bsn: "123456789",
      temporaryPersonId: randomUUID(),
      indicaties: [],
      telefoonnummer: "0201234567",
      emailadres: "persoon@example.com",
    };

    const personQueryKey = ["test-person-with-contact"];

    beforeEach(async () => {
      klantenServiceMock.readPersoon = jest.fn().mockReturnValue(
        queryOptions({
          queryKey: personQueryKey,
          queryFn: async () => personWithContactInfo,
        }),
      );
      await testQueryClient.query({
        queryKey: personQueryKey,
        queryFn: async () => personWithContactInfo,
      });
    });

    async function createExpandedFixture(
      zaakSpecificContactDetails: GeneratedType<"ContactDetails">,
    ) {
      const fixture = TestBed.createComponent(PersoonsgegevensComponent);
      fixture.componentRef.setInput(
        "zaak",
        fromPartial<GeneratedType<"RestZaak">>({
          ...testZaak,
          zaakSpecificContactDetails,
        }),
      );
      fixture.detectChanges();
      await sleep();
      fixture.detectChanges();

      const loader = TestbedHarnessEnvironment.loader(fixture);
      const panel = await loader.getHarness(MatExpansionPanelHarness);
      await panel.expand();
      fixture.detectChanges();

      return fixture;
    }

    it("should show telephoneNumber from contact details instead of persoon telefoonnummer", async () => {
      const fixture = await createExpandedFixture({
        telephoneNumber: "0612345678",
        emailAddress: null,
      });

      const content = fixture.nativeElement.textContent;
      expect(content).toContain("0612345678");
      expect(content).not.toContain("0201234567");
    });

    it("should show hint when telephoneNumber comes from contact details", async () => {
      const fixture = await createExpandedFixture({
        telephoneNumber: "0612345678",
        emailAddress: null,
      });

      expect(
        within(fixture.nativeElement as HTMLElement).getByText(
          "initiator.aanvraagspecifiek-telefoonnummer",
        ),
      ).toBeInTheDocument();
    });

    it("should show emailAddress from contact details instead of persoon emailadres", async () => {
      const fixture = await createExpandedFixture({
        telephoneNumber: null,
        emailAddress: "contact@example.com",
      });

      const content = fixture.nativeElement.textContent;
      expect(content).toContain("contact@example.com");
      expect(content).not.toContain("persoon@example.com");
    });

    it("should show hint when emailAddress comes from contact details", async () => {
      const fixture = await createExpandedFixture({
        telephoneNumber: null,
        emailAddress: "contact@example.com",
      });

      expect(
        within(fixture.nativeElement as HTMLElement).getByText(
          "initiator.aanvraagspecifiek-emailadres",
        ),
      ).toBeInTheDocument();
    });
  });

  describe("the actions on the initiator", () => {
    const user = userEvent.setup();
    const onDelete = jest.fn();

    beforeEach(() => {
      klantenServiceMock.readPersoon = jest.fn().mockReturnValue(
        queryOptions({
          queryKey: ["fakePersoonKey"],
          queryFn: async () => testPerson,
        }),
      );
    });

    async function createFixture({
      rechten = {},
      koppelingen = { isBrpKoppelenEnabled: true },
      canZoeken = true,
    }: {
      rechten?: Partial<GeneratedType<"RestZaak">["rechten"]>;
      koppelingen?: Partial<GeneratedType<"RestBetrokkeneKoppelingen">>;
      canZoeken?: boolean;
    }) {
      testQueryClient.setQueryData(
        TestBed.inject(PolicyService).readBrpRechten().queryKey,
        fromPartial<GeneratedType<"RestBrpRechten">>({ canZoeken }),
      );
      const fixture = TestBed.createComponent(PersoonsgegevensComponent, {
        bindings: [outputBinding("delete", onDelete)],
      });
      fixture.componentRef.setInput(
        "zaak",
        fromPartial<GeneratedType<"RestZaak">>({
          initiatorIdentificatie: testZaak.initiatorIdentificatie,
          zaaktype: {
            uuid: "test-zaaktype-uuid",
            zaakafhandelparameters: fromPartial<
              GeneratedType<"RestZaaktypeConfiguration">
            >({ betrokkeneKoppelingen: fromPartial(koppelingen) }),
          },
          rechten,
        }),
      );
      fixture.detectChanges();
      await sleep();
      fixture.detectChanges();

      return fixture.nativeElement as HTMLElement;
    }

    it("offers to change the initiator to a user who may add and search a persoon", async () => {
      const panel = await createFixture({
        rechten: { canToevoegenInitiatorPersoon: true },
      });

      expect(
        within(panel).getByTitle("actie.initiator.wijzigen"),
      ).toBeInTheDocument();
    });

    it("offers to change the initiator to a user who may add a bedrijf but not search the BRP", async () => {
      const panel = await createFixture({
        rechten: { canToevoegenInitiatorBedrijf: true },
        koppelingen: { isKvkKoppelenEnabled: true },
        canZoeken: false,
      });

      expect(
        within(panel).getByTitle("actie.initiator.wijzigen"),
      ).toBeInTheDocument();
    });

    it.each([
      {
        reason: "may not add a persoon",
        rechten: { canToevoegenInitiatorPersoon: false },
        canZoeken: true,
      },
      {
        reason: "may not search the BRP",
        rechten: { canToevoegenInitiatorPersoon: true },
        canZoeken: false,
      },
    ])(
      "does not offer to change the initiator to a user who $reason",
      async ({ rechten, canZoeken }) => {
        const panel = await createFixture({ rechten, canZoeken });

        expect(
          within(panel).queryByTitle("actie.initiator.wijzigen"),
        ).not.toBeInTheDocument();
      },
    );

    it("emits delete when a user who may remove the initiator unlinks it", async () => {
      const panel = await createFixture({
        rechten: { canVerwijderenInitiator: true },
      });

      await user.click(within(panel).getByTitle("actie.ontkoppelen"));

      expect(onDelete).toHaveBeenCalledTimes(1);
    });

    it("does not offer to unlink the initiator to a user who may not remove it", async () => {
      const panel = await createFixture({
        rechten: { canVerwijderenInitiator: false },
      });

      expect(
        within(panel).queryByTitle("actie.ontkoppelen"),
      ).not.toBeInTheDocument();
    });
  });
});
