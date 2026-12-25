/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
import assert from "node:assert/strict";
import { afterEach, beforeEach, describe, it } from "node:test";
import proxyConfiguration, { readSecurityHeaderNames } from "./proxy.conf.mjs";

const serveUnlessLoginIsNeeded = proxyConfiguration["^/"].bypass;

const pageNavigation = {
  method: "GET",
  url: "/zaken/werkvoorraad",
  headers: { "sec-fetch-dest": "document", cookie: "JSESSIONID=1" },
};

function fakeResponse() {
  const headers = {};
  return { headers, setHeader: (name, value) => (headers[name] = value) };
}

describe("the development server proxy", () => {
  const originalFetch = globalThis.fetch;
  let zacResponse;

  beforeEach(() => {
    globalThis.fetch = async () => zacResponse;
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
  });

  it("should give a page the security headers of ZAC, so it breaks on them as it does on TEST", async () => {
    zacResponse = new Response(null, {
      status: 200,
      headers: {
        "Content-Security-Policy": "default-src 'self'",
        "X-Frame-Options": "SAMEORIGIN",
        "X-Powered-By": "WildFly",
      },
    });
    const response = fakeResponse();

    const url = await serveUnlessLoginIsNeeded(pageNavigation, response);

    assert.equal(url, pageNavigation.url);
    assert.deepEqual(response.headers, {
      "Content-Security-Policy": "default-src 'self'",
      "X-Frame-Options": "SAMEORIGIN",
    });
  });

  it("should send a page without a ZAC session to ZAC to log in", async () => {
    zacResponse = new Response(null, { status: 401 });

    const url = await serveUnlessLoginIsNeeded(pageNavigation, fakeResponse());

    assert.equal(url, undefined);
  });

  it("should send a page that ZAC redirects to the login to ZAC to log in", async () => {
    zacResponse = new Response(null, {
      status: 302,
      headers: { Location: "/login" },
    });

    const url = await serveUnlessLoginIsNeeded(pageNavigation, fakeResponse());

    assert.equal(url, undefined);
  });

  it("should serve a page as it is when ZAC is not running, because there is nothing to log in to", async () => {
    globalThis.fetch = async () => {
      throw new TypeError("fetch failed");
    };
    const response = fakeResponse();

    const url = await serveUnlessLoginIsNeeded(pageNavigation, response);

    assert.equal(url, pageNavigation.url);
    assert.deepEqual(response.headers, {});
  });

  it("should pass the websocket of ZAC on, so screen events arrive on the page of the development server", () => {
    assert.equal(proxyConfiguration["/websocket"].ws, true);
  });

  it("should not start when configure-wildfly.cli adds no security headers", () => {
    assert.throws(() => readSecurityHeaderNames("embed-server"));
  });
});
