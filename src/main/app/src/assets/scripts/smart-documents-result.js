/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
// Font injection with cache busting
function injectFonts() {
  const fontHash = "FONT_HASH"; // This will be replaced during build

  // Inject font preloads
  const fonts = [
    `/assets/fonts/Roboto/300.woff2?v=${fontHash}`,
    `/assets/fonts/Roboto/400.woff2?v=${fontHash}`,
    `/assets/fonts/Roboto/500.woff2?v=${fontHash}`,
  ];

  fonts.forEach((href) => {
    // Check if link already exists
    if (!document.querySelector(`link[href="${href}"]`)) {
      const link = document.createElement("link");
      link.rel = "preload";
      link.href = href;
      link.as = "font";
      link.type = "font/woff2";
      link.crossOrigin = "anonymous";

      // Insert at the beginning of head for optimal loading
      document.head.insertBefore(link, document.head.firstChild);
    }
  });

  // Inject @font-face rules
  const fontFaceCSS = `
    @font-face {
      font-family: 'Roboto';
      font-style: normal;
      font-weight: 300;
      font-display: swap;
      src: url('/assets/fonts/Roboto/300.woff2?v=${fontHash}') format('woff2');
    }
    @font-face {
      font-family: 'Roboto';
      font-style: normal;
      font-weight: 400;
      font-display: swap;
      src: url('/assets/fonts/Roboto/400.woff2?v=${fontHash}') format('woff2');
    }
    @font-face {
      font-family: 'Roboto';
      font-style: normal;
      font-weight: 500;
      font-display: swap;
      src: url('/assets/fonts/Roboto/500.woff2?v=${fontHash}') format('woff2');
    }
  `;

  // Check if font-face rules already exist
  if (!document.querySelector("style[data-font-face-injected]")) {
    const style = document.createElement("style");
    style.setAttribute("data-font-face-injected", "true");
    style.textContent = fontFaceCSS;
    document.head.appendChild(style);
  }
}

// Inject fonts immediately
injectFonts();

(function () {
  function executePageLogic() {
    const urlParams = new URLSearchParams(window.location.search);

    // Sanitize all query parameters
    const zaakValue = sanitizeInput(urlParams.get("zaak"));
    const taakValue = sanitizeInput(urlParams.get("taak"));
    const docValue = sanitizeInput(urlParams.get("doc"));
    let resultValue = sanitizeInput(urlParams.get("result"));
    resultValue = resultValue.toLowerCase();

    const language = getBrowserLanguage();

    // When document is added to a task, 'taak' AND 'zaak' query vars are both in, but task should be mentioned. So let 'taak' prevail
    const nameValue = taakValue || zaakValue;

    const typeValue = getTypeValue(zaakValue, taakValue, language);

    // Validate and set finalResultValue
    const VALID_RESULTS = [
      "success",
      "failure",
      "cancelled",
      "unsupported-output-format",
    ];
    const finalResultValue = VALID_RESULTS.includes(resultValue)
      ? resultValue
      : "unknown";

    // Set the document and layout title
    if (typeValue) {
      const pageTitle = `${capitalize(typeValue)} | ${nameValue}`;
      document.title = pageTitle;
      document.getElementById("layout-title").textContent = pageTitle;
    } else {
      return displayError(language);
    }

    // set waiting text before handling language labels
    document.getElementById("wizard-result-test").textContent =
      language === "nl" ? "Wachten op resultaat..." : "Waiting for result...";

    // Fetch the labels and update content based on language
    fetchLabels(language, typeValue, nameValue, docValue)
      .then((fetchedLabels) => {
        if (
          fetchedLabels?.result[finalResultValue] &&
          fetchedLabels?.subText[finalResultValue]
        ) {
          updatePageContent(
            finalResultValue,
            fetchedLabels.result[finalResultValue],
            fetchedLabels.subText[finalResultValue],
          );
        } else {
          displayError(language);
        }
      })
      .catch(() => {
        displayError(language);
      });
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", executePageLogic);
  } else {
    executePageLogic();
  }
})();

// Sanitize inputs for safety
function sanitizeInput(input) {
  const div = document.createElement("div");
  div.innerText = input || ""; // Handle null values
  return div.innerHTML; // This ensures that the input is sanitized
}

function getBrowserLanguage() {
  const lang = navigator.language.split("-")[0];
  return ["en", "nl"].includes(lang) ? lang : "nl"; // Default to Dutch if language is unsupported
}

async function fetchLabels(language, typeValue, nameValue, docValue) {
  try {
    const response = await fetch(`/assets/i18n/${language}.json`);
    if (!response.ok) throw new Error("Failed to fetch labels");
    const data = await response.json();

    // Replace placeholder values in result and subtext
    const result = processLabels(
      data,
      "msg.smartdocuments.wizard.result.",
      typeValue,
      nameValue,
      docValue,
    );
    const subText = processLabels(
      data,
      "msg.smartdocuments.wizard.subtext.",
      typeValue,
      nameValue,
      docValue,
    );

    return { result, subText };
  } catch (error) {
    console.error("Error fetching the JSON file:", error);
    throw error;
  }
}

function processLabels(data, prefix, typeValue, nameValue, docValue) {
  return Object.entries(data)
    .filter(([key]) => key.startsWith(prefix))
    .reduce((acc, [key, value]) => {
      // Replace placeholders with actual values
      acc[key.replace(prefix, "")] = value
        .replace("{{typeValue}}", typeValue || "")
        .replace("{{nameValue}}", nameValue || "")
        .replace("{{docValue}}", docValue || "");
      return acc;
    }, {});
}

function updatePageContent(resultVal, resultText, subText) {
  document.getElementById("wizard-result").classList.add(resultVal);
  document.getElementById("wizard-result-test").textContent = resultText;
  document.getElementById("sub-text").textContent = subText;
}

function getTypeValue(zaakValue, taakValue, language) {
  const typeMap = {
    en: { zaak: "case", taak: "task" },
    nl: { zaak: "zaak", taak: "taak" },
  };

  if (taakValue) return typeMap[language].taak;
  if (zaakValue) return typeMap[language].zaak;
  return null;
}

function displayError(language) {
  const errorMessage =
    language === "nl" ? "Er is iets fout gegaan" : "Something went wrong";
  document.getElementById("wizard-result-test").textContent = errorMessage;
}

function capitalize(str) {
  return str.charAt(0).toUpperCase() + str.slice(1);
}
