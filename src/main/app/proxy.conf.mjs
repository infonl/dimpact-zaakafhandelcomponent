/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import { readFileSync } from "node:fs";

const ZAC_URL = "http://127.0.0.1:8080";

/**
 * Reads the names of the security headers that WildFly adds to every response, so the pages of
 * the development server get the same headers as ZAC on TEST.
 */
export function readSecurityHeaderNames(configureWildflyCli) {
  const names = [
    ...configureWildflyCli.matchAll(
      /response-header=[^:]+:add\(header-name="([^"]+)"/g,
    ),
  ].map(([, name]) => name);
  if (names.length === 0) {
    throw new Error(
      "configure-wildfly.cli adds no security headers, so the development server cannot copy them",
    );
  }
  return names;
}

const SECURITY_HEADER_NAMES = readSecurityHeaderNames(
  readFileSync(
    new URL("../resources/wildfly/configure-wildfly.cli", import.meta.url),
    "utf-8",
  ),
);

/**
 * ZAC keeps the login in a server-side session and logs the user in when the browser opens a page.
 * The development server serves the pages itself, so ZAC never sees them. A page that is opened
 * without a ZAC session, and the Keycloak callback that follows, therefore go to ZAC, which keeps
 * the `Host` header of the development server and so returns the browser to it after the login.
 */
async function serveUnlessLoginIsNeeded(request, response) {
  if (!isPageNavigation(request)) return request.url;
  if (isOidcCallback(request)) return undefined;
  const sessionCheck = await checkZacSession(request);
  // Without a running ZAC there is nothing to log in to, so the app is served as it is.
  if (!sessionCheck) return request.url;
  if (needsLogin(sessionCheck.status)) return undefined;
  copySecurityHeaders(sessionCheck.headers, response);
  return request.url;
}

function isPageNavigation(request) {
  return (
    request.method === "GET" && request.headers["sec-fetch-dest"] === "document"
  );
}

function isOidcCallback(request) {
  const { searchParams } = new URL(request.url, ZAC_URL);
  return searchParams.has("code") && searchParams.has("state");
}

async function checkZacSession(request) {
  try {
    return await fetch(`${ZAC_URL}/rest/identity/loggedInUser`, {
      headers: { cookie: request.headers.cookie ?? "" },
      redirect: "manual",
    });
  } catch {
    return undefined;
  }
}

function needsLogin(status) {
  return status === 401 || (status >= 300 && status < 400);
}

function copySecurityHeaders(zacHeaders, response) {
  for (const name of SECURITY_HEADER_NAMES) {
    const value = zacHeaders.get(name);
    if (value !== null) response.setHeader(name, value);
  }
}

export default {
  "/rest": { target: ZAC_URL, secure: false },
  "/sign-out": { target: ZAC_URL, secure: false },
  "/websocket": { target: ZAC_URL, secure: false, ws: true },
  "^/": { target: ZAC_URL, secure: false, bypass: serveUnlessLoginIsNeeded },
};
