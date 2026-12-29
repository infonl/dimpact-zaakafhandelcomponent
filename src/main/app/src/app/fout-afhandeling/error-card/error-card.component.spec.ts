/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { ActivatedRoute, Data } from "@angular/router";
import { provideTranslateService } from "@ngx-translate/core";
import { render, screen } from "@testing-library/angular";
import { BehaviorSubject } from "rxjs";
import { ErrorCardComponent } from "./error-card.component";

describe(ErrorCardComponent.name, () => {
  async function renderErrorCard(
    inputs: { iconName?: string; title?: string; text?: string } = {},
    initialRouteData: Data = {},
  ) {
    const routeData = new BehaviorSubject(initialRouteData);
    await render(ErrorCardComponent, {
      inputs,
      providers: [
        provideTranslateService(),
        { provide: ActivatedRoute, useValue: { data: routeData } },
      ],
    });
    return { routeData };
  }

  const icon = () => screen.getByRole("img", { hidden: true });
  const title = (name: string) =>
    screen.getByRole("heading", { level: 2, name });

  describe("without inputs or route data", () => {
    it("shows the default icon", async () => {
      await renderErrorCard();

      expect(icon()).toHaveTextContent("indeterminate_question_box");
    });

    it("shows the default title", async () => {
      await renderErrorCard();

      expect(title("error-card.title.default")).toBeVisible();
    });

    it("shows no text", async () => {
      await renderErrorCard();

      expect(screen.queryByRole("paragraph")).not.toBeInTheDocument();
    });
  });

  it("shows the icon, title and text it is given", async () => {
    await renderErrorCard({
      iconName: "error",
      title: "fake.title",
      text: "fake.text",
    });

    expect(icon()).toHaveTextContent("error");
    expect(title("fake.title")).toBeVisible();
    expect(screen.getByRole("paragraph")).toHaveTextContent("fake.text");
  });

  it.each([undefined, ""])(
    "shows the default title when the title is %p",
    async (value) => {
      await renderErrorCard({ title: value });

      expect(title("error-card.title.default")).toBeVisible();
    },
  );

  it("shows no text when the text is explicitly undefined", async () => {
    await renderErrorCard({ text: undefined });

    expect(screen.queryByRole("paragraph")).not.toBeInTheDocument();
  });

  it("shows an empty icon, not the default icon, when the icon name is explicitly undefined", async () => {
    await renderErrorCard({ iconName: undefined });

    expect(icon()).toHaveTextContent(/^$/);
  });

  it("shows the icon, title and text of the route data", async () => {
    await renderErrorCard(
      {},
      {
        iconName: "person_off",
        title: "fake.route.title",
        text: "fake.route.text",
      },
    );

    expect(icon()).toHaveTextContent("person_off");
    expect(title("fake.route.title")).toBeVisible();
    expect(screen.getByRole("paragraph")).toHaveTextContent("fake.route.text");
  });

  it("keeps the defaults for what the route data does not set", async () => {
    await renderErrorCard({}, { title: "fake.route.title" });

    expect(icon()).toHaveTextContent("indeterminate_question_box");
    expect(title("fake.route.title")).toBeVisible();
    expect(screen.queryByRole("paragraph")).not.toBeInTheDocument();
  });

  it("shows route data that arrives after it has been rendered", async () => {
    const { routeData } = await renderErrorCard();

    routeData.next({
      iconName: "warning",
      title: "fake.route.title",
      text: "fake.route.text",
    });

    expect(
      await screen.findByRole("heading", {
        level: 2,
        name: "fake.route.title",
      }),
    ).toBeVisible();
    expect(icon()).toHaveTextContent("warning");
    expect(screen.getByRole("paragraph")).toHaveTextContent("fake.route.text");
  });
});
