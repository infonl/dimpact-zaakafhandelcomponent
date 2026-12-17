---
status: accepted
date: 2026-12-12
decision-makers: Team Genève
tags: [security, wildfly, undertow, helm, backend]
---

# Set the HTTP security headers in WildFly

## Context and Problem Statement

The nginx of the ZAC Helm chart adds the HTTP security headers `Feature-Policy`, `Referrer-Policy`,
`X-Content-Type-Options`, `X-XSS-Protection` and `Strict-Transport-Security`. That nginx is disabled by default
(`nginx.enabled: false`), and the ingress of the chart sends its requests to ZAC directly, so a default installation
of ZAC sends none of these headers. Where the nginx is enabled, ZAC sends no `Content-Security-Policy` and no
`X-Frame-Options`, so any other site can show ZAC in a frame
([PZ-13758](https://dimpact.atlassian.net/browse/PZ-13758)). Where do we set the security headers, so that every
installation of ZAC sends them?

## Decision Drivers

* Every installation of ZAC sends the same security headers, whatever runs in front of it.
* The headers are on every response, also on the responses that ZAC does not write in its own code, such as the
  redirect to the login page and error pages.
* An integration test confirms the headers against the ZAC Docker image.
* An installation can adapt the Content Security Policy to its own sources without a new ZAC image.

## Considered Options

* Response-header filters of the Undertow subsystem in `configure-wildfly.cli`
* Keep the headers in the nginx of the Helm chart
* A servlet filter in ZAC
* Handler rules in `undertow-handlers.conf` of the WAR

## Decision Outcome

Chosen option: "Response-header filters of the Undertow subsystem in `configure-wildfly.cli`", because it is the
only option that adds the headers to every response of ZAC in every installation.

`configure-wildfly.cli` adds a `response-header` filter per header and refers to it from the `default-host`:

| Header                                | Value                                                                    |
|---------------------------------------|--------------------------------------------------------------------------|
| `Content-Security-Policy`             | `default-src 'self'` and the sources that the frontend needs, see below  |
| `X-Frame-Options`                     | `SAMEORIGIN`                                                             |
| `X-Content-Type-Options`              | `nosniff`                                                                |
| `Referrer-Policy`                     | `same-origin`                                                            |
| `Strict-Transport-Security`           | `max-age=31536000`                                                       |
| `Permissions-Policy`                  | `autoplay=(), camera=(), geolocation=(), microphone=(), payment=(), usb=()` |
| `X-XSS-Protection`                    | `0`                                                                      |
| `Cross-Origin-Opener-Policy`          | `same-origin`                                                            |
| `Cross-Origin-Resource-Policy`        | `same-origin`                                                            |
| `X-Permitted-Cross-Domain-Policies`   | `none`                                                                   |

* ZAC may be framed by ZAC itself (`SAMEORIGIN`, `frame-ancestors 'self'`), because the document viewer shows the
  PDF preview of ZAC in an `<object>`.
* The Content Security Policy allows `'unsafe-eval'` for the scripts, because Form.io evaluates the logic of a form
  with `new Function`, and `'unsafe-inline'` for the styles, which Angular adds to the page. It allows the PDOK
  location server (`https://api.pdok.nl`) for the address search and the tiles of the background map
  (`https://service.pdok.nl`), and `data:` images for the icons of Bootstrap and Form.io. Every other directive falls
  back to `default-src 'self'`; only `frame-ancestors`, `base-uri` and `form-action` are set, because they have no
  fallback. The PDF preview loads from ZAC, and downloads of a `blob:` URL are navigations, which the policy does not
  govern.
* The Content Security Policy allows no inline scripts. The static pages of ZAC load their scripts from
  `/assets/scripts`, and the production build of Angular does not inline the critical CSS, because Angular then adds
  an inline script that switches the stylesheets to their media.
* `Strict-Transport-Security` has neither `includeSubDomains` nor `preload`. Those bind every subdomain of the domain
  of a municipality, which is the decision of the owner of that domain, in the layer that terminates TLS for it.
* `X-XSS-Protection: 0` turns off the XSS filter of older browsers, which could itself be abused. `Permissions-Policy`
  replaces the outdated `Feature-Policy`, which ZAC no longer sends.
* `X-Permitted-Cross-Domain-Policies: none` forbids Flash and PDF clients to load data of ZAC through a cross-domain
  policy file.

An installation can replace the Content Security Policy as a whole, and only that header. The filter takes its value
from the expression `${env.CONTENT_SECURITY_POLICY:<default policy>}`, and the Helm value `contentSecurityPolicy`
sets that environment variable. When the value is empty, ZAC sends the default policy above. The Content Security
Policy is the only header whose sources differ per installation, for example another map service; the other headers
are the same baseline for every installation, so they cannot be changed.

The nginx of the Helm chart no longer adds security headers. A reverse proxy or ingress in front of ZAC must not add
these headers again: a browser that receives two Content Security Policies enforces both, and treats two
`X-Frame-Options` headers as invalid.

The filters apply to the `default-server` of Undertow, which serves ZAC. The management interface of WildFly, with
the health endpoints `/health`, `/health/live` and `/health/ready`, is a separate listener without these headers. It
is not exposed to browsers: only the probes of Kubernetes call it from inside the cluster.

### Consequences

* Good, because every installation of ZAC sends the same security headers, also without the nginx of the chart.
* Good, because the headers are also on the responses that Undertow and the OIDC client write.
* Good, because an integration test confirms the headers.
* Good, because an installation can adapt the Content Security Policy, for example to another map service, without a
  new ZAC image.
* Bad, because the browser blocks every source that the Content Security Policy does not allow, so a frontend
  feature that needs a source the policy lacks fails until the policy allows it.
* Bad, because the frontend cannot use inline scripts, and the first page loads its CSS without the critical CSS
  inlined in `index.html`.
* Bad, because the Content Security Policy must change with the frontend: a new external host, such as a new map
  service, must be added to it.
* Bad, because an installation that replaces the Content Security Policy must keep it in step with every new version
  of ZAC, and a policy that allows more sources protects less against cross-site scripting.
* Bad, because an installation cannot change the other headers without a new ZAC image.
* Bad, because an installation that adds security headers in its own proxy or ingress must remove them.

### Confirmation

The integration test `SecurityHeadersTest` confirms, against the ZAC Docker image, that ZAC sends each header once
with its value on the start page, on a REST endpoint and on the redirect to the login page. Every end-to-end journey
fails when the browser reports a violation of the Content Security Policy on a page of ZAC. A unit test of the Helm
chart confirms that the value `contentSecurityPolicy` sets `CONTENT_SECURITY_POLICY` only when it is not empty.

## Pros and Cons of the Options

### Response-header filters of the Undertow subsystem in `configure-wildfly.cli`

* Good, because a filter on the host applies to every response of the server.
* Good, because `configure-wildfly.cli` already holds the other Undertow settings of ZAC.
* Good, because a WildFly expression with a default lets an installation replace a value through an environment
  variable.
* Bad, because the values are in the server configuration, not in the Kotlin code that they protect.

### Keep the headers in the nginx of the Helm chart

* Good, because it needs no change to ZAC.
* Good, because an operator can change the headers without a new ZAC image.
* Bad, because the nginx is disabled by default, so a default installation sends no security headers.
* Bad, because an installation with its own nginx configuration (`nginx.existingConfigmap`) or another proxy sends
  other headers.
* Bad, because no test confirms the headers.

### A servlet filter in ZAC

* Good, because it is Kotlin code with unit tests, which can set a different header per path.
* Bad, because it does not see the responses that are written before the servlet filters run, such as the redirect
  of the OIDC client to the login page.

### Handler rules in `undertow-handlers.conf` of the WAR

* Good, because the rules ship with the WAR.
* Bad, because the file holds the request handling for the OIDC callback, and the predicate language of Undertow is
  harder to read than the CLI commands.

## More Information

* [PZ-13758](https://dimpact.atlassian.net/browse/PZ-13758): tighten the HTTP security headers of ZAC.
* [OWASP HTTP Headers Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/HTTP_Headers_Cheat_Sheet.html)
