/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { screen } from "@testing-library/angular";
import { readFileSync } from "node:fs";
import { join } from "node:path";

// Lives outside src/static, because every file in that folder is shipped as-is.
const pageHtml = readFileSync(
  join(__dirname, "static", "smart-documents-result.html"),
  "utf-8",
);
const pageScript = join(
  __dirname,
  "assets",
  "scripts",
  "smart-documents-result.js",
);
const labelsByLanguage: Record<string, unknown> = {
  nl: JSON.parse(
    readFileSync(join(__dirname, "assets", "i18n", "nl.json"), "utf-8"),
  ),
  en: JSON.parse(
    readFileSync(join(__dirname, "assets", "i18n", "en.json"), "utf-8"),
  ),
};

describe("smart-documents-result.html", () => {
  const fetchMock = jest.fn();
  const innerText = Object.getOwnPropertyDescriptor(
    HTMLElement.prototype,
    "innerText",
  );

  beforeAll(() => {
    // jsdom does not implement innerText, which the page uses to escape the query parameters
    Object.defineProperty(HTMLElement.prototype, "innerText", {
      configurable: true,
      set(this: HTMLElement, value: string) {
        this.textContent = value;
      },
    });
  });

  afterAll(() => {
    if (innerText) {
      Object.defineProperty(HTMLElement.prototype, "innerText", innerText);
    } else {
      delete (HTMLElement.prototype as { innerText?: string }).innerText;
    }
  });

  beforeEach(() => {
    global.fetch = fetchMock;
    fetchMock.mockImplementation((url: string) => {
      const language = /\/assets\/i18n\/(\w+)\.json$/.exec(url)?.[1] ?? "";
      return Promise.resolve({
        ok: true,
        json: () => Promise.resolve(labelsByLanguage[language]),
      });
    });
  });

  afterEach(() => {
    document.body.innerHTML = "";
    document.title = "";
    window.history.replaceState({}, "", "/");
    fetchMock.mockReset();
    jest.restoreAllMocks();
  });

  async function openPage(query: string, browserLanguage = "nl-NL") {
    jest.spyOn(navigator, "language", "get").mockReturnValue(browserLanguage);
    window.history.replaceState(
      {},
      "",
      `/static/smart-documents-result.html?${query}`,
    );
    const page = new DOMParser().parseFromString(pageHtml, "text/html");
    document.body.innerHTML = page.body.innerHTML;
    await jest.isolateModulesAsync(() => import(pageScript));
  }

  it("shows that the document was added to the zaak", async () => {
    await openPage("zaak=fakeZaak&doc=fakeDocument&result=success");

    expect(
      await screen.findByText(
        'Document "fakeDocument" is succesvol toegevoegd aan zaak "fakeZaak".',
      ),
    ).toBeVisible();
    expect(
      screen.getByText(
        "Sluit het tabblad om verder te gaan waar je gebleven bent",
      ),
    ).toBeVisible();
    expect(screen.getByRole("status")).toHaveClass("success");
    expect(document.title).toBe("Zaak | fakeZaak");
    expect(fetchMock).toHaveBeenCalledWith("/assets/i18n/nl.json");
  });

  it("names the taak when the document was added to a taak of a zaak", async () => {
    await openPage(
      "zaak=fakeZaak&taak=fakeTaak&doc=fakeDocument&result=success",
    );

    expect(
      await screen.findByText(
        'Document "fakeDocument" is succesvol toegevoegd aan taak "fakeTaak".',
      ),
    ).toBeVisible();
    expect(screen.getByText("Taak | fakeTaak")).toBeVisible();
  });

  it("shows the texts in English for an English browser", async () => {
    await openPage("zaak=fakeZaak&result=failure", "en-GB");

    expect(
      await screen.findByText('Failed to add document to case "fakeZaak".'),
    ).toBeVisible();
    expect(
      screen.getByText("Close the tab and try again please"),
    ).toBeVisible();
    expect(document.title).toBe("Case | fakeZaak");
  });

  it("shows the texts in Dutch for a browser language that ZAC does not support", async () => {
    await openPage("zaak=fakeZaak&result=cancelled", "de-DE");

    expect(
      await screen.findByText(
        'Toevoegen van document aan zaak "fakeZaak" is afgebroken.',
      ),
    ).toBeVisible();
  });

  it("shows that the output format is not supported", async () => {
    await openPage("zaak=fakeZaak&result=UNSUPPORTED-OUTPUT-FORMAT");

    expect(
      await screen.findByText(
        'Toevoegen van document aan zaak "fakeZaak" is afgebroken. Het uitvoerformaat van dit document wordt niet ondersteund.',
      ),
    ).toBeVisible();
  });

  it("shows an unknown error for a result that it does not know", async () => {
    await openPage("zaak=fakeZaak&result=fakeResult");

    expect(
      await screen.findByText(
        "Onbekende fout opgetreden bij het laden van deze pagina.",
      ),
    ).toBeVisible();
  });

  it("shows an error without reading the labels when it names no zaak and no taak", async () => {
    await openPage("result=success", "en-US");

    expect(screen.getByText("Something went wrong")).toBeVisible();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("shows an error when the labels cannot be read", async () => {
    jest.spyOn(console, "error").mockImplementation(() => {});
    fetchMock.mockResolvedValue({ ok: false, status: 404 });

    await openPage("zaak=fakeZaak&result=success");

    expect(await screen.findByText("Er is iets fout gegaan")).toBeVisible();
  });

  it("shows an error when the labels have no text for the result", async () => {
    fetchMock.mockResolvedValue({ ok: true, json: () => Promise.resolve({}) });

    await openPage("zaak=fakeZaak&result=success");

    expect(await screen.findByText("Er is iets fout gegaan")).toBeVisible();
  });

  it("shows the query parameters as text and not as HTML", async () => {
    await openPage(
      `zaak=fakeZaak&doc=${encodeURIComponent('<img src="x" alt="fakeImage">')}&result=success`,
    );

    expect(
      await screen.findByText(/is succesvol toegevoegd aan zaak "fakeZaak"/),
    ).toBeVisible();
    expect(screen.queryByRole("img", { name: "fakeImage" })).toBeNull();
  });

  it("waits for the result while it reads the labels", async () => {
    fetchMock.mockReturnValue(new Promise(() => {}));

    await openPage("zaak=fakeZaak&result=success");

    expect(screen.getByText("Wachten op resultaat...")).toBeVisible();
  });
});
