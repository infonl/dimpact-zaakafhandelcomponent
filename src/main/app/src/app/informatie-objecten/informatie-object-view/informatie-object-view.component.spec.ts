/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 *
 */

import { Location } from "@angular/common";
import { HttpTestingController } from "@angular/common/http/testing";
import { Component, input } from "@angular/core";
import { TestBed } from "@angular/core/testing";
import { MatDialog, MatDialogRef } from "@angular/material/dialog";
import { MatDrawer } from "@angular/material/sidenav";
import { ActivatedRoute, Router } from "@angular/router";
import { provideTranslateService, TranslateService } from "@ngx-translate/core";
import { render, screen, waitFor, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { of, ReplaySubject } from "rxjs";
import { fromPartial, receiveScreenEvent, required } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { FoutAfhandelingService } from "../../fout-afhandeling/fout-afhandeling.service";
import { ConfirmDialogData } from "../../shared/confirm-dialog/confirm-dialog.component";
import { RedenDialogData } from "../../shared/dialog/reden-dialog-form/reden-dialog-form.component";
import { MenuMode } from "../../shared/side-nav/side-nav.component";
import { SideNavUtil } from "../../shared/side-nav/side-nav.util";
import { GeneratedType } from "../../shared/utils/generated-types";
import { InformatieObjectEditComponent } from "../informatie-object-edit/informatie-object-edit.component";
import { InformatieObjectenService } from "../informatie-objecten.service";
import { FileFormat } from "../model/file-format";
import { InformatieObjectViewComponent } from "./informatie-object-view.component";

@Component({
  selector: "zac-informatie-object-edit",
  standalone: true,
  template: "",
})
class InformatieObjectEditStubComponent {
  readonly infoObject =
    input<GeneratedType<"RestEnkelvoudigInformatieObjectVersieGegevens">>();
  readonly sideNav = input.required<MatDrawer>();
  readonly zaakUuid = input.required<string>();
}

describe(InformatieObjectViewComponent.name, () => {
  const user = userEvent.setup();

  let httpTestingController: HttpTestingController;

  const mockActivatedRoute = {
    data: new ReplaySubject<{
      informatieObject: GeneratedType<"RestEnkelvoudigInformatieobject">;
    }>(1),
  };

  const zaak = fromPartial<GeneratedType<"RestZaak">>({
    uuid: "zaak-001",
    identificatie: "test",
    indicaties: [],
    omschrijving: "test omschrijving",
    vertrouwelijkheidaanduiding: "OPENBAAR",
    rechten: fromPartial<GeneratedType<"RestZaakRechten">>({}),
    zaaktype: fromPartial<GeneratedType<"RestZaaktype">>({
      uuid: "zaaktype-001",
    }),
  });

  const zaakInformatieobject = fromPartial<
    GeneratedType<"RestZaakInformatieobject">
  >({
    zaakIdentificatie: zaak.identificatie,
  });

  const enkelvoudigInformatieobject = fromPartial<
    GeneratedType<"RestEnkelvoudigInformatieobject">
  >({
    uuid: "enkelvoudig-informatieobject-001",
    informatieobjectTypeUUID: "test-uuid",
    indicaties: [],
    titel: "test informatieobject",
    vertrouwelijkheidaanduiding: "OPENBAAR",
    rechten: fromPartial<GeneratedType<"RestDocumentRechten">>({}),
    formaat: FileFormat.DOCX,
  });

  const documentUrl = `/rest/informatieobjecten/informatieobject/${enkelvoudigInformatieobject.uuid}`;

  type Reads = {
    laatsteVersie?: GeneratedType<"RestEnkelvoudigInformatieobject">;
    zaakInformatieobjecten?: GeneratedType<"RestZaakInformatieobject">[];
    historie?: GeneratedType<"HistoryLine">[];
  };

  function withRechten(
    rechten: Partial<GeneratedType<"RestDocumentRechten">>,
    document: Partial<GeneratedType<"RestEnkelvoudigInformatieobject">> = {},
  ) {
    return fromPartial<GeneratedType<"RestEnkelvoudigInformatieobject">>({
      ...enkelvoudigInformatieobject,
      ...document,
      rechten: fromPartial<GeneratedType<"RestDocumentRechten">>(rechten),
    });
  }

  const expectRequest = (
    match: Parameters<HttpTestingController["expectOne"]>[0],
  ) => waitFor(() => httpTestingController.expectOne(match));

  // The menu gets its header once the document and its zaak are read; a closed menu shows an icon instead.
  const menuHeader = () =>
    within(screen.getByRole("navigation")).getByText(
      /^(informatieobject|more_horiz)$/,
    );

  async function answerReads({
    laatsteVersie = enkelvoudigInformatieobject,
    zaakInformatieobjecten = [zaakInformatieobject],
    historie = [],
  }: Reads = {}) {
    (await expectRequest(documentUrl)).flush(laatsteVersie);
    (await expectRequest(`${documentUrl}/zaakinformatieobjecten`)).flush(
      zaakInformatieobjecten,
    );
    (await expectRequest(`${documentUrl}/historie`)).flush(historie);
    await waitFor(() => {
      httpTestingController
        .match(`/rest/zaken/zaak/id/${zaak.identificatie}`)
        .forEach((request) => request.flush(zaak));
      expect(testQueryClient.isFetching()).toBe(0);
      expect(menuHeader()).toBeInTheDocument();
    });
  }

  async function openView(
    reads: Reads = {},
    routeInformatieObject = enkelvoudigInformatieobject,
  ) {
    mockActivatedRoute.data.next({ informatieObject: routeInformatieObject });
    const { fixture } = await render(InformatieObjectViewComponent, {
      providers: [
        provideTranslateService(),
        { provide: ActivatedRoute, useValue: mockActivatedRoute },
      ],
      importOverrides: [
        {
          replace: InformatieObjectEditComponent,
          with: InformatieObjectEditStubComponent,
        },
      ],
    });
    httpTestingController = TestBed.inject(HttpTestingController);

    await answerReads(reads);
    return fixture.componentInstance;
  }

  function sendDocumentUpdate() {
    void receiveScreenEvent(
      "ENKELVOUDIG_INFORMATIEOBJECT",
      enkelvoudigInformatieobject.uuid,
    );
  }

  it("resizes the content along with the menu, so that the document card does not end up behind a menu that renders after the page", async () => {
    const component = await openView();

    expect(component.sideNavContainer().autosize).toBe(true);
  });

  describe("side panels", () => {
    function closestInertElement() {
      // Material sets inert on mat-drawer-content, an ancestor that Testing Library cannot query.
      // eslint-disable-next-line testing-library/no-node-access
      return screen.getByRole("tab", { name: /historie/ }).closest("[inert]");
    }

    afterEach(() => SideNavUtil.store(MenuMode.OPEN));

    it("keeps the document usable when the menu switches to auto mode, so that the menu never blocks the page", async () => {
      SideNavUtil.store(MenuMode.CLOSED);
      await openView();

      await user.click(
        screen.getByRole("button", { name: "actie.menu.aanpassen" }),
      );
      await sleep(100);

      expect(closestInertElement()).toBeNull();
    });

    it("blocks the document while the actions panel is open", async () => {
      const component = await openView();

      await component.actionsSidenav().open();

      await waitFor(() => expect(closestInertElement()).not.toBeNull());
    });

    it("makes the document usable again once the actions panel closes, also with the menu in auto mode", async () => {
      SideNavUtil.store(MenuMode.CLOSED);
      const component = await openView();
      await user.click(
        screen.getByRole("button", { name: "actie.menu.aanpassen" }),
      );
      await component.actionsSidenav().open();
      await waitFor(() => expect(closestInertElement()).not.toBeNull());

      await component.actionsSidenav().close();

      await waitFor(() => expect(closestInertElement()).toBeNull());
    });
  });

  describe("when the document changes on the server", () => {
    it("reads the document, its zaak koppelingen and its historie again, and keeps showing the latest version", async () => {
      await openView();

      sendDocumentUpdate();
      await answerReads({
        laatsteVersie: { ...enkelvoudigInformatieobject, titel: "fakeTitel" },
        historie: [
          fromPartial<GeneratedType<"HistoryLine">>({ door: "fakeUserName" }),
        ],
      });

      expect((await screen.findAllByText("fakeTitel")).length).toBeGreaterThan(
        0,
      );
      await user.click(screen.getByRole("tab", { name: /historie/ }));
      expect(await screen.findByText("fakeUserName")).toBeInTheDocument();
    });

    it("keeps showing the older version that the user opened", async () => {
      const component = await openView(
        { laatsteVersie: { ...enkelvoudigInformatieobject, versie: 2 } },
        { ...enkelvoudigInformatieobject, versie: 1, titel: "fakeOudeTitel" },
      );
      expect(screen.getAllByText("fakeOudeTitel").length).toBeGreaterThan(0);

      sendDocumentUpdate();
      await answerReads({
        laatsteVersie: {
          ...enkelvoudigInformatieobject,
          versie: 2,
          titel: "fakeNieuweTitel",
        },
      });

      await waitFor(() =>
        expect(component.laatsteVersieInfoObject()?.titel).toBe(
          "fakeNieuweTitel",
        ),
      );
      expect(screen.getAllByText("fakeOudeTitel").length).toBeGreaterThan(0);
    });
  });

  describe("when the user goes to an older version of the document", () => {
    const laatsteVersie = withRechten({ canLezen: true }, { versie: 2 });
    const oudereVersie = withRechten({ canLezen: true }, { versie: 1 });

    async function goToOlderVersionWithLatestArrivingFirst() {
      await openView({ laatsteVersie }, laatsteVersie);
      TestBed.inject(TranslateService).setTranslation("nl", {
        "versie.x.van": "versie {{versie}} van {{laatsteVersie}}",
      });
      TestBed.inject(TranslateService).use("nl");

      void receiveScreenEvent(
        "ENKELVOUDIG_INFORMATIEOBJECT",
        enkelvoudigInformatieobject.uuid,
      );
      await answerReads({ laatsteVersie });

      mockActivatedRoute.data.next({ informatieObject: oudereVersie });
    }

    it("names that version in the label, also when the re-read of the latest version arrives before the route", async () => {
      await goToOlderVersionWithLatestArrivingFirst();

      expect(await screen.findByText("versie 1 van 2")).toBeInTheDocument();
    });

    it("downloads that version, also when the re-read of the latest version arrives before the route", async () => {
      await goToOlderVersionWithLatestArrivingFirst();

      await waitFor(() =>
        expect(
          screen.getByRole("link", { name: /actie\.downloaden/ }),
        ).toHaveAttribute(
          "href",
          TestBed.inject(InformatieObjectenService).getDownloadURL(
            enkelvoudigInformatieobject.uuid,
            1,
          ),
        ),
      );
    });
  });

  describe("actie.nieuwe.versie.toevoegen", () => {
    it("reads the current version once and answers the next click from the cache, because the maps keep it current", async () => {
      const component = await openView({
        laatsteVersie: withRechten({ canToevoegenNieuweVersie: true }),
      });
      const gegevens = fromPartial<
        GeneratedType<"RestEnkelvoudigInformatieObjectVersieGegevens">
      >({ uuid: enkelvoudigInformatieobject.uuid });

      const clickNieuweVersie = () =>
        user.click(
          screen.getByRole("button", { name: "actie.nieuwe.versie.toevoegen" }),
        );

      await clickNieuweVersie();
      (await expectRequest(`${documentUrl}/huidigeversie`)).flush(gegevens);
      await waitFor(() => expect(component.actionsSidenav().opened).toBe(true));
      await component.actionsSidenav().close();
      await clickNieuweVersie();
      await waitFor(() => expect(component.actionsSidenav().opened).toBe(true));

      httpTestingController.expectNone(`${documentUrl}/huidigeversie`);
    });

    it("should not have a button when the user does not have the right to add a new version", async () => {
      await openView({
        laatsteVersie: withRechten({ canToevoegenNieuweVersie: false }),
      });

      expect(
        screen.queryByRole("button", { name: "actie.nieuwe.versie.toevoegen" }),
      ).not.toBeInTheDocument();
    });

    it("should open the sidebar with the current version once it is read", async () => {
      const component = await openView({
        laatsteVersie: withRechten({ canToevoegenNieuweVersie: true }),
      });

      await user.click(
        screen.getByRole("button", { name: "actie.nieuwe.versie.toevoegen" }),
      );
      (await expectRequest(`${documentUrl}/huidigeversie`)).flush(
        fromPartial<
          GeneratedType<"RestEnkelvoudigInformatieObjectVersieGegevens">
        >({
          uuid: enkelvoudigInformatieobject.uuid,
          titel: enkelvoudigInformatieobject.titel,
        }),
      );

      await waitFor(() => expect(component.actionsSidenav().opened).toBe(true));
    });
  });

  describe("actie.bewerken", () => {
    it("opens the office editor with the link that the server gives for this click", async () => {
      await openView({
        laatsteVersie: withRechten({ canWijzigen: true }),
      });
      const windowOpen = jest.spyOn(window, "open").mockImplementation();

      await user.click(screen.getByRole("button", { name: "actie.bewerken" }));
      (await expectRequest(`${documentUrl}/edit?zaak=${zaak.uuid}`)).flush(
        "https://edit-url",
      );

      await waitFor(() =>
        expect(windowOpen).toHaveBeenCalledWith("https://edit-url"),
      );
    });
  });

  describe("actie.converteren", () => {
    it("should have a button when the document is of format DOCX and the user has the right to convert a document", async () => {
      await openView({
        laatsteVersie: withRechten({ canConverteren: true }),
      });

      expect(
        screen.getByRole("button", { name: "actie.converteren" }),
      ).toBeInTheDocument();
    });

    it("should not have a button when the document is of format DOCX and the user does not have the right to convert a document", async () => {
      await openView({
        laatsteVersie: withRechten({ canConverteren: false }),
      });

      expect(
        screen.queryByRole("button", { name: "actie.converteren" }),
      ).not.toBeInTheDocument();
    });

    it("should not have a button when the document is of format TEXT and the user has the right to convert a document", async () => {
      await openView(
        { laatsteVersie: withRechten({ canConverteren: true }) },
        { ...enkelvoudigInformatieobject, formaat: FileFormat.TEXT },
      );

      expect(
        screen.queryByRole("button", { name: "actie.converteren" }),
      ).not.toBeInTheDocument();
    });

    it("converts the document within its zaak to PDF", async () => {
      await openView({
        laatsteVersie: withRechten({ canConverteren: true }),
      });

      await user.click(
        screen.getByRole("button", { name: "actie.converteren" }),
      );
      const request = await expectRequest(
        `${documentUrl}/convert?zaak=${zaak.uuid}`,
      );
      expect(request.request.method).toBe("POST");
      request.flush(null);
    });
  });

  describe("actie.unlock", () => {
    it("should not have a button when the document is not locked", async () => {
      await openView({
        laatsteVersie: withRechten(
          { canOntgrendelen: true },
          { gelockedDoor: undefined },
        ),
      });

      expect(
        screen.queryByRole("button", { name: "actie.unlock" }),
      ).not.toBeInTheDocument();
    });

    it("should not have a button when the document is locked but the user does not have the right to unlock", async () => {
      await openView({
        laatsteVersie: withRechten(
          { canOntgrendelen: false },
          { gelockedDoor: { username: "user-001", naam: "Test User" } },
        ),
      });

      expect(
        screen.queryByRole("button", { name: "actie.unlock" }),
      ).not.toBeInTheDocument();
    });

    it("unlocks the document within its zaak when clicked and a zaak is present", async () => {
      await openView({
        laatsteVersie: withRechten(
          { canOntgrendelen: true },
          { gelockedDoor: { username: "user-001", naam: "Test User" } },
        ),
      });

      await user.click(screen.getByRole("button", { name: "actie.unlock" }));
      const request = await expectRequest(
        `${documentUrl}/unlock?zaak=${zaak.uuid}`,
      );
      expect(request.request.method).toBe("POST");
      request.flush(null);
      await answerReads();
    });

    it("unlocks the document without a zaak when clicked and no zaak is present", async () => {
      await openView({
        laatsteVersie: withRechten(
          { canOntgrendelen: true },
          { gelockedDoor: { username: "user-001", naam: "Test User" } },
        ),
        zaakInformatieobjecten: [],
      });

      await user.click(screen.getByRole("button", { name: "actie.unlock" }));
      const request = await expectRequest(({ url }) =>
        url.startsWith(`${documentUrl}/unlock`),
      );
      expect(request.request.url).not.toContain("zaak=");
      request.flush(null);
      await answerReads({ zaakInformatieobjecten: [] });
    });

    it("reads the document again once it is unlocked, so that the lock button replaces the unlock button", async () => {
      await openView({
        laatsteVersie: withRechten(
          { canOntgrendelen: true, canVergrendelen: true },
          { gelockedDoor: { username: "user-001", naam: "Test User" } },
        ),
      });

      await user.click(screen.getByRole("button", { name: "actie.unlock" }));
      (await expectRequest(`${documentUrl}/unlock?zaak=${zaak.uuid}`)).flush(
        null,
      );
      await answerReads({
        laatsteVersie: withRechten(
          { canOntgrendelen: true, canVergrendelen: true },
          { gelockedDoor: undefined },
        ),
      });

      expect(
        await screen.findByRole("button", { name: "actie.lock" }),
      ).toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "actie.unlock" }),
      ).not.toBeInTheDocument();
    });
  });

  describe("actie.lock", () => {
    const openUnlockedDocument = () =>
      openView({
        laatsteVersie: withRechten(
          { canVergrendelen: true, canOntgrendelen: true },
          { gelockedDoor: undefined },
        ),
      });

    it("locks the document within its zaak and keeps the button disabled until the updated document replaces it", async () => {
      await openUnlockedDocument();
      await user.click(screen.getByRole("button", { name: "actie.lock" }));
      const request = await expectRequest(
        `${documentUrl}/lock?zaak=${zaak.uuid}`,
      );
      expect(request.request.method).toBe("POST");
      request.flush(null);

      await waitFor(() =>
        expect(
          screen.getByRole("button", { name: "actie.lock" }),
        ).toBeDisabled(),
      );

      await answerReads({
        laatsteVersie: withRechten(
          { canVergrendelen: true, canOntgrendelen: true },
          { gelockedDoor: { username: "user-001", naam: "Test User" } },
        ),
      });

      expect(
        await screen.findByRole("button", { name: "actie.unlock" }),
      ).toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "actie.lock" }),
      ).not.toBeInTheDocument();
    });

    it("enables the button again when locking fails", async () => {
      await openUnlockedDocument();
      jest
        .spyOn(TestBed.inject(FoutAfhandelingService), "foutAfhandelen")
        .mockReturnValue(of());
      await user.click(screen.getByRole("button", { name: "actie.lock" }));
      const request = await expectRequest(
        `${documentUrl}/lock?zaak=${zaak.uuid}`,
      );
      await waitFor(() =>
        expect(
          screen.getByRole("button", { name: "actie.lock" }),
        ).toBeDisabled(),
      );
      request.flush(null, { status: 500, statusText: "Server Error" });

      await waitFor(() =>
        expect(
          screen.getByRole("button", { name: "actie.lock" }),
        ).toBeEnabled(),
      );
      httpTestingController.expectNone(documentUrl);
    });
  });

  describe("actie.ondertekenen", () => {
    async function openSignableDocument() {
      await openView({
        laatsteVersie: withRechten({ canOndertekenen: true }),
      });
      const dialog = TestBed.inject(MatDialog);
      jest
        .spyOn(dialog, "open")
        .mockReturnValue(fromPartial<MatDialogRef<unknown>>({}));
      return dialog;
    }

    it("does not sign the document while the confirmation dialog is still open", async () => {
      const dialog = await openSignableDocument();
      await user.click(
        screen.getByRole("button", { name: "actie.ondertekenen" }),
      );
      await sleep();

      expect(dialog.open).toHaveBeenCalled();
      httpTestingController.expectNone(
        `${documentUrl}/onderteken?zaak=${zaak.uuid}`,
      );
    });

    it("signs the document within its zaak once confirmed, so that the dialog can close", async () => {
      const dialog = await openSignableDocument();
      await user.click(
        screen.getByRole("button", { name: "actie.ondertekenen" }),
      );
      const { write } = required(
        jest.mocked(dialog.open).mock.calls.at(-1)?.[1],
        "dialog call",
      ).data as ConfirmDialogData;
      const onSigned = jest.fn();
      void required(write, "write").mutateAsync(undefined).then(onSigned);
      const request = await expectRequest(
        `${documentUrl}/onderteken?zaak=${zaak.uuid}`,
      );
      expect(request.request.method).toBe("POST");
      request.flush(null);

      await waitFor(() => expect(onSigned).toHaveBeenCalled());
    });
  });

  describe("actie.verwijderen", () => {
    async function openDeletableDocument(reads: Reads = {}) {
      await openView({
        laatsteVersie: withRechten({ canVerwijderen: true }),
        ...reads,
      });
      const dialog = TestBed.inject(MatDialog);
      jest
        .spyOn(dialog, "open")
        .mockReturnValue(
          fromPartial<MatDialogRef<unknown>>({ afterClosed: () => of(false) }),
        );
      return dialog;
    }

    const clickVerwijderen = () =>
      user.click(screen.getByRole("button", { name: "actie.verwijderen" }));

    describe("a document without a zaak", () => {
      it("does not delete it while the confirmation dialog is still open", async () => {
        const dialog = await openDeletableDocument({
          zaakInformatieobjecten: [],
        });

        await clickVerwijderen();
        await sleep();

        expect(dialog.open).toHaveBeenCalled();
        httpTestingController.expectNone(documentUrl);
      });
    });

    describe("a document belonging to a zaak", () => {
      it("reports a failing delete through the error handler", async () => {
        const dialog = await openDeletableDocument();
        const foutAfhandelingService = TestBed.inject(FoutAfhandelingService);
        const foutAfhandelen = jest
          .spyOn(foutAfhandelingService, "foutAfhandelen")
          .mockReturnValue(of());
        await clickVerwijderen();
        const { write } = required(
          jest.mocked(dialog.open).mock.calls.at(-1)?.[1],
          "dialog call",
        ).data as RedenDialogData;
        required(write, "write")
          .mutateAsync("fakeReden")
          .catch(() => undefined);
        const request = await waitFor(() =>
          httpTestingController.expectOne(documentUrl),
        );
        request.flush(null, { status: 500, statusText: "Server Error" });

        await waitFor(() => expect(foutAfhandelen).toHaveBeenCalled());
      });
    });

    describe("once the document is deleted", () => {
      it("leaves the page for the zaak of the document", async () => {
        const dialog = await openDeletableDocument();
        const router = TestBed.inject(Router);
        jest.spyOn(router, "navigateByUrl").mockResolvedValue(true);
        TestBed.inject(Location).replaceState(
          `/informatie-objecten/${enkelvoudigInformatieobject.uuid}`,
          "",
          { navigationTrail: [] },
        );
        await clickVerwijderen();
        const { write } = required(
          jest.mocked(dialog.open).mock.calls.at(-1)?.[1],
          "dialog call",
        ).data as RedenDialogData;
        const deleted = required(write, "write").mutateAsync("fakeReden");
        const request = await waitFor(() =>
          httpTestingController.expectOne(documentUrl),
        );
        request.flush(null);
        await deleted;

        expect(router.navigateByUrl).toHaveBeenCalledWith(
          `/zaken/${zaak.identificatie}`,
        );
      });
    });
  });
});
