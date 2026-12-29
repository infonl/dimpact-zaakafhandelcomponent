/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { TranslateService, provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import userEvent from "@testing-library/user-event";
import { ZaakIdentificatieComponent } from "./zaak-identificatie.component";

describe(ZaakIdentificatieComponent.name, () => {
  const setup = async (
    identificatie: string | null,
    isZaakspecifiekGeautoriseerd: boolean,
  ) => {
    await render(ZaakIdentificatieComponent, {
      inputs: { identificatie, isZaakspecifiekGeautoriseerd },
      providers: [provideTranslateService()],
      configureTestBed: (testBed) => {
        const translateService = testBed.inject(TranslateService);
        translateService.setTranslation("nl", {
          "zaak.is-zaakspecifiek-geautoriseerd": "Zaakspecifiek geautoriseerd",
        });
        translateService.use("nl");
      },
    });
  };

  it("shows the zaaknummer with a lock that screen readers announce as zaakspecifiek geautoriseerd", async () => {
    await setup("ZAAK-2026-0000000001", true);

    expect(screen.getByText("ZAAK-2026-0000000001")).toBeInTheDocument();
    expect(
      screen.getByRole("img", { name: "Zaakspecifiek geautoriseerd" }),
    ).toHaveTextContent("lock");
  });

  it("shows a zaakspecifiek geautoriseerd tooltip when hovering the lock", async () => {
    const user = userEvent.setup();
    await setup("ZAAK-2026-0000000001", true);
    expect(
      screen.queryByText("Zaakspecifiek geautoriseerd"),
    ).not.toBeInTheDocument();

    await user.hover(
      screen.getByRole("img", { name: "Zaakspecifiek geautoriseerd" }),
    );

    expect(
      await screen.findByText("Zaakspecifiek geautoriseerd"),
    ).toBeInTheDocument();
  });

  it("shows only the zaaknummer for a zaak that is not zaakspecifiek geautoriseerd", async () => {
    await setup("ZAAK-2026-0000000001", false);

    expect(screen.getByText("ZAAK-2026-0000000001")).toBeInTheDocument();
    expect(
      screen.queryByRole("img", { name: "Zaakspecifiek geautoriseerd" }),
    ).not.toBeInTheDocument();
  });

  it("shows a dash when there is no zaaknummer", async () => {
    await setup(null, false);

    expect(screen.getByText("-")).toBeInTheDocument();
  });
});
