/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

const ZAC_URL = "http://127.0.0.1:8080";

/**
 * ZAC keeps the login in a server-side session and logs the user in when the browser opens a page.
 * The development server serves the pages itself, so ZAC never sees them. A page that is opened
 * without a ZAC session, and the Keycloak callback that follows, therefore go to ZAC, which keeps
 * the `Host` header of the development server and so returns the browser to it after the login.
 */
async function serveUnlessLoginIsNeeded(request) {
  if (!isPageNavigation(request)) return request.url;
  if (isOidcCallback(request)) return undefined;
  return (await hasNoZacSession(request)) ? undefined : request.url;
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

async function hasNoZacSession(request) {
  try {
    const { status } = await fetch(`${ZAC_URL}/rest/identity/loggedInUser`, {
      headers: { cookie: request.headers.cookie ?? "" },
      redirect: "manual",
    });
    return status === 401 || (status >= 300 && status < 400);
  } catch {
    // Without a running ZAC there is nothing to log in to, so the app is served as it is.
    return false;
  }
}

export default {
  "/rest": { target: ZAC_URL, secure: false },
  "/sign-out": { target: ZAC_URL, secure: false },
  "^/": { target: ZAC_URL, secure: false, bypass: serveUnlessLoginIsNeeded },
};
