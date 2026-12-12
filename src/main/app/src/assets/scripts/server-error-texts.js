/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
fetch("/rest/referentietabellen/server-error-text", {
  redirect: "manual",
  cache: "no-store",
})
  .then((response) => (response.ok ? response.json() : []))
  .then((serverErrorTexts) => {
    const container = document.getElementById("server-error-texts");
    for (const serverErrorText of serverErrorTexts) {
      const paragraph = document.createElement("p");
      paragraph.textContent = serverErrorText;
      container.appendChild(paragraph);
    }
  })
  .catch(() => {});
