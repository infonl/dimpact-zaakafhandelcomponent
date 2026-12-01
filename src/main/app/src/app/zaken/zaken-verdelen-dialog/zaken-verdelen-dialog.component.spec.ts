/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TestbedHarnessEnvironment } from "@angular/cdk/testing/testbed";
import {
  provideHttpClient,
  withInterceptorsFromDi,
  withXhr,
} from "@angular/common/http";
import {
  HttpTestingController,
  provideHttpClientTesting,
} from "@angular/common/http/testing";
import { provideZoneChangeDetection } from "@angular/core";
import { ComponentFixture, TestBed } from "@angular/core/testing";
import { MatButtonHarness } from "@angular/material/button/testing";
import { MAT_DIALOG_DATA, MatDialogRef } from "@angular/material/dialog";
import { MatToolbarHarness } from "@angular/material/toolbar/testing";
import { NoopAnimationsModule } from "@angular/platform-browser/animations";
import { provideRouter } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { provideTanStackQuery } from "@tanstack/angular-query-experimental";
import { screen, within } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { clearQueryClient, fromPartial } from "src/test-helpers";
import { sleep, testQueryClient } from "../../../../setupJest";
import { GeneratedType } from "../../shared/utils/generated-types";
import { ZaakZoekObject } from "../../zoeken/model/zaken/zaak-zoek-object";
import { ZakenVerdelenDialogComponent } from "./zaken-verdelen-dialog.component";

const makeZaakZoekObject = (fields: Partial<ZaakZoekObject> = {}) =>
  fromPartial<ZaakZoekObject>({
    id: "uuid-1",
    identificatie: "ZAAK-001",
    zaaktypeOmschrijving: "fakeZaaktypeOmschrijving",
    ...fields,
  });

const mockGroups: GeneratedType<"RestGroup">[] = [
  { id: "groep-1", naam: "Groep Een" },
];

const setup = async (
  data: ZaakZoekObject[],
  groups: GeneratedType<"RestGroup">[] = mockGroups,
) => {
  clearQueryClient();
  const dialogRefMock = { close: jest.fn(), disableClose: false };
  TestBed.resetTestingModule();
  TestBed.configureTestingModule({
    imports: [ZakenVerdelenDialogComponent, NoopAnimationsModule],
    providers: [
      provideTranslateService(),
      provideZoneChangeDetection(),
      provideHttpClient(withXhr(), withInterceptorsFromDi()),
      provideHttpClientTesting(),
      provideTanStackQuery(testQueryClient),
      provideRouter([]),
      {
        provide: MAT_DIALOG_DATA,
        useValue: { zaken: data, screenEventResourceId: "screen-event-1" },
      },
      { provide: MatDialogRef, useValue: dialogRefMock },
    ],
  });
  const httpTestingController = TestBed.inject(HttpTestingController);
  const fixture: ComponentFixture<ZakenVerdelenDialogComponent> =
    TestBed.createComponent(ZakenVerdelenDialogComponent);
  fixture.detectChanges();
  await sleep();
  httpTestingController
    .expectOne("/rest/identity/behandelaar-groups")
    .flush(groups);
  await sleep();
  fixture.detectChanges();
  return {
    fixture,
    component: fixture.componentInstance,
    httpTestingController,
    dialogRefMock,
  };
};

describe(ZakenVerdelenDialogComponent.name, () => {
  it("shows singular title when one zaak is selected", async () => {
    const { fixture } = await setup([makeZaakZoekObject()]);
    const loader = TestbedHarnessEnvironment.loader(fixture);
    const toolbar = await loader.getHarness(MatToolbarHarness);
    expect(await (await toolbar.host()).text()).toContain(
      "title.zaak.verdelen",
    );
  });

  it("shows plural title when multiple zaken are selected", async () => {
    const { fixture } = await setup([
      makeZaakZoekObject({ id: "a" }),
      makeZaakZoekObject({ id: "b" }),
    ]);
    const loader = TestbedHarnessEnvironment.loader(fixture);
    const toolbar = await loader.getHarness(MatToolbarHarness);
    expect(await (await toolbar.host()).text()).toContain(
      "title.zaken.verdelen",
    );
  });

  it("disables verdelen button when form is invalid (no groep selected)", async () => {
    const { fixture } = await setup([makeZaakZoekObject()]);
    const loader = TestbedHarnessEnvironment.loader(fixture);
    const button = await loader.getHarness(
      MatButtonHarness.with({ selector: "#zakenVerdelen_button" }),
    );
    expect(await button.isDisabled()).toBe(true);
  });

  it("disables verdelen button when data is empty", async () => {
    const { fixture } = await setup([]);
    const loader = TestbedHarnessEnvironment.loader(fixture);
    const button = await loader.getHarness(
      MatButtonHarness.with({ selector: "#zakenVerdelen_button" }),
    );
    expect(await button.isDisabled()).toBe(true);
  });

  it("disables verdelen button when loading", async () => {
    const { component, httpTestingController } = await setup([
      makeZaakZoekObject(),
    ]);
    component["form"].controls.groep.setValue(mockGroups[0]);
    component["verdeel"]();
    await sleep();
    expect(component["isDisabled"]()).toBe(true);
    httpTestingController.expectOne("/rest/zaken/lijst/verdelen").flush({});
  });

  it("shows spinner when loading", async () => {
    const { fixture, component, httpTestingController } = await setup([
      makeZaakZoekObject(),
    ]);
    component["form"].controls.groep.setValue(mockGroups[0]);
    component["verdeel"]();
    await sleep();
    fixture.detectChanges();
    expect(
      screen.getByRole("progressbar", { hidden: true }),
    ).toBeInTheDocument();
    httpTestingController.expectOne("/rest/zaken/lijst/verdelen").flush({});
  });

  it("closes dialog with false when cancel is clicked", async () => {
    const { component, dialogRefMock } = await setup([makeZaakZoekObject()]);
    component["close"]();
    expect(dialogRefMock.close).toHaveBeenCalledWith(false);
  });

  it("sends PUT request with correct args and closes dialog on success", async () => {
    const { component, dialogRefMock, httpTestingController } = await setup([
      makeZaakZoekObject({ id: "uuid-1" }),
    ]);
    component["form"].controls.groep.setValue(mockGroups[0]);
    component["verdeel"]();
    await sleep();
    const req = httpTestingController.expectOne("/rest/zaken/lijst/verdelen");
    expect(req.request.method).toBe("PUT");
    expect(req.request.body).toEqual(
      expect.objectContaining({
        uuids: ["uuid-1"],
        groepId: "groep-1",
        screenEventResourceId: "screen-event-1",
      }),
    );
    req.flush({});
    await sleep();
    expect(dialogRefMock.close).toHaveBeenCalledWith(component["form"].value);
  });

  describe("with a zaakspecifiek geautoriseerde zaak in the selection", () => {
    const gewoneZaak = makeZaakZoekObject({
      id: "uuid-1",
      identificatie: "ZAAK-001",
    });
    const geautoriseerdeZaak = makeZaakZoekObject({
      id: "uuid-2",
      identificatie: "ZAAK-002",
      isZaakspecifiekGeautoriseerd: true,
    });
    const medewerker = fromPartial<GeneratedType<"RestUser">>({
      username: "user-1",
      naam: "Gebruiker Een",
    });

    const verdelenButton = () =>
      screen.getByRole("button", { name: /actie.verdelen/ });

    it("keeps verdelen disabled when only a groep is chosen, so that the zaak is never distributed without a behandelaar", async () => {
      const { fixture, component } = await setup([
        gewoneZaak,
        geautoriseerdeZaak,
      ]);

      component["form"].controls.groep.setValue(mockGroups[0]);
      fixture.detectChanges();

      expect(verdelenButton()).toBeDisabled();
    });

    it("enables verdelen once a behandelaar is chosen", async () => {
      const { fixture, component } = await setup([
        gewoneZaak,
        geautoriseerdeZaak,
      ]);

      component["form"].controls.groep.setValue(mockGroups[0]);
      component["form"].controls.medewerker.setValue(medewerker);
      fixture.detectChanges();

      expect(verdelenButton()).toBeEnabled();
    });

    it("keeps verdelen disabled when a medewerker name is typed but not chosen from the list", async () => {
      const user = userEvent.setup();
      const { fixture, component } = await setup([geautoriseerdeZaak]);
      component["form"].controls.groep.setValue(mockGroups[0]);
      fixture.detectChanges();

      await user.type(
        screen.getByRole("combobox", { name: /medewerker/i }),
        "Gebruiker",
      );
      fixture.detectChanges();

      expect(verdelenButton()).toBeDisabled();
    });

    it("marks the behandelaar as required and says why", async () => {
      const { fixture, component } = await setup([geautoriseerdeZaak]);

      component["form"].controls.groep.setValue(mockGroups[0]);
      fixture.detectChanges();

      expect(
        screen.getByRole("combobox", { name: /medewerker/i }),
      ).toBeRequired();
      expect(
        screen.getByText("msg.zaken-verdelen.behandelaar-verplicht"),
      ).toBeInTheDocument();
    });

    it("lists only the zaakspecifiek geautoriseerde zaken", async () => {
      await setup([gewoneZaak, geautoriseerdeZaak]);

      const list = screen.getByRole("list", {
        name: "zaken.zaakspecifiek-geautoriseerd",
      });
      expect(within(list).getByText("ZAAK-002")).toBeInTheDocument();
      expect(within(list).queryByText("ZAAK-001")).not.toBeInTheDocument();
    });
  });

  describe("without a zaakspecifiek geautoriseerde zaak in the selection", () => {
    it("enables verdelen with only a groep chosen", async () => {
      const { fixture, component } = await setup([makeZaakZoekObject()]);

      component["form"].controls.groep.setValue(mockGroups[0]);
      fixture.detectChanges();

      expect(
        screen.getByRole("button", { name: /actie.verdelen/ }),
      ).toBeEnabled();
    });

    it("shows neither the behandelaar notice nor a list of zaken", async () => {
      await setup([makeZaakZoekObject()]);

      expect(
        screen.queryByText("msg.zaken-verdelen.behandelaar-verplicht"),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole("list", {
          name: "zaken.zaakspecifiek-geautoriseerd",
        }),
      ).not.toBeInTheDocument();
    });
  });

  describe("picking a groep", () => {
    const mockUser: GeneratedType<"RestUser"> = {
      username: "user-1",
      naam: "Gebruiker Een",
    };

    it("offers the users of the picked groep as medewerker", async () => {
      const { fixture, component, httpTestingController } = await setup([
        makeZaakZoekObject(),
      ]);
      expect(component["form"].controls.medewerker.disabled).toBe(true);

      component["form"].controls.groep.setValue(mockGroups[0]);
      fixture.detectChanges();
      await sleep();
      httpTestingController
        .expectOne("/rest/identity/groups/groep-1/users")
        .flush([mockUser]);
      await sleep();
      fixture.detectChanges();
      await sleep();
      fixture.detectChanges();

      expect(component["form"].controls.medewerker.enabled).toBe(true);
      expect(component["users"]()).toEqual([mockUser]);
    });

    it("does not read users while the user types in the groep field", async () => {
      const { fixture, component, httpTestingController } = await setup([
        makeZaakZoekObject(),
      ]);

      component["form"].controls.groep.setValue(
        "Groep" as unknown as GeneratedType<"RestGroup">,
      );
      fixture.detectChanges();
      await sleep();

      httpTestingController.expectNone((request) =>
        request.url.endsWith("/users"),
      );
      expect(component["form"].controls.medewerker.disabled).toBe(true);
    });
  });
});
