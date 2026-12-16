/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { expect, type Page } from "@playwright/test";
import { findDialog } from "./dialog";
import { chooseOption } from "./select";
import { WRITE_TIMEOUT_MILLISECONDS } from "./timeouts";

/** A row of the historie of a zaak. ZAC cuts long values short and ends them with "...". */
export type HistorieRegel = {
  gegeven: string;
  actie: string;
  oudeWaarde: string;
  nieuweWaarde: string;
  reden: string;
};

/** The page of one zaak. */
export function zaakPage(page: Page) {
  // A besluit of the zaak has tabs with the same names, outside this region.
  const zaak = page.getByRole("region", { name: "Zaak", exact: true });

  async function tab(name: string) {
    await zaak.getByRole("tab", { name }).click();
    return zaak.getByRole("tabpanel", { name });
  }

  return {
    /**
     * Opens the zaak. The browser now and then aborts the page load right after a task form of a BPMN process is
     * submitted (net::ERR_ABORTED), so it tries again until the page loads.
     */
    async open(identificatie: string) {
      await expect(async () => {
        await page.goto(`/zaken/${identificatie}`);
      }).toPass({ timeout: 30_000 });
      await this.expectOpened(identificatie);
    },

    async expectOpened(identificatie: string) {
      await expect(
        page.getByRole("heading", { name: identificatie, level: 1 }),
      ).toBeVisible();
    },

    /** Expects the page of the zaak to open after a write to ZAC, such as the completion of a task. */
    async expectOpenedAfterWrite(identificatie: string) {
      await expect(
        page.getByRole("heading", { name: identificatie, level: 1 }),
      ).toBeVisible({ timeout: WRITE_TIMEOUT_MILLISECONDS });
    },

    /** Expects the field of the Gegevens tab, such as "Status" or "Groep", to have the value. */
    async expectGegeven(field: string, value: string) {
      await expect(await tab("Gegevens")).toContainText(
        new RegExp(`${field}\\s*${value}`),
      );
    },

    /** Opens the tab of the zaak, such as "Gerelateerde zaken", and returns its panel. */
    openTab: tab,

    async expectInitiator(naam: string) {
      await expect(
        page.getByRole("button", { name: `Initiator ${naam}` }),
      ).toBeVisible();
    },

    async expectBagObject(adres: string) {
      await expect(await tab("BAG objecten")).toContainText(adres);
    },

    /** Clicks an item of the menu of the zaak, such as an action or a task to start. */
    async chooseFromMenu(item: string) {
      await page
        .getByRole("navigation")
        .getByRole("button", { name: item })
        .click();
    },

    /** Chooses "Zaak afhandelen" with the resultaat, and returns the dialog, which stays open when ZAC refuses. */
    async afhandelen(resultaat: string) {
      await this.chooseFromMenu("Zaak afhandelen");
      const dialog = findDialog(page, "Zaak afhandelen");
      await chooseOption(page, "Resultaat", resultaat);
      await dialog.getByRole("button", { name: "Afhandelen" }).click();
      return dialog;
    },

    indicatie(indicatie: string) {
      return page.getByRole("option", { name: indicatie });
    },

    /** The task in the list of tasks of the zaak. */
    taak(naam: string) {
      return page.getByRole("row", { name: new RegExp(`^${naam} `) });
    },

    /** The document in the list of documents of the zaak. */
    document(titel: string) {
      return page
        .getByRole("row")
        .filter({ hasText: titel })
        .filter({ has: page.getByRole("link", { name: "Document bekijken" }) });
    },

    /** The rows of the historie, the newest first. */
    async historie(): Promise<HistorieRegel[]> {
      const rows = (await tab("Historie")).getByRole("row");
      await expect(rows.getByRole("cell")).not.toHaveCount(0);
      const regels: HistorieRegel[] = [];
      for (const row of await rows.all()) {
        const cells = await row.getByRole("cell").allInnerTexts();
        if (cells.length < 7) continue;
        const [, , gegeven, actie, oudeWaarde, nieuweWaarde, reden] = cells;
        regels.push({ gegeven, actie, oudeWaarde, nieuweWaarde, reden });
      }
      return regels;
    },

    async expectNoOntvangstbevestiging() {
      await expect(
        page.getByRole("option", { name: "Geen bevestiging verstuurd" }),
      ).toBeVisible();
    },
  };
}
