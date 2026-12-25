# Zaakafhandelcomponent frontend application

This project was generated with [Angular CLI](https://github.com/angular/angular-cli) version 9.0.7.

## Type safety

Please read about our [end-to-end type safety](../../../docs/development/endToEndTypeSafety.md) in this Angular app with openapi-typescript, aligning frontend and backend. The typed `HttpClient` and `ZacQueryClient` ensure type-safe requests and responses for better debugging.

## Development server

Run `npm run dev` for a dev server. Navigate to `http://localhost:4200/`. The app will automatically reload if you change any of the source files.

The dev server needs ZAC on `http://localhost:8080`. You log in on `http://localhost:4200/` itself: `proxy.conf.mjs` sends a page that is opened without a ZAC session to ZAC, which logs you in with Keycloak and returns you to the dev server. Use `localhost` and not `127.0.0.1`, because Keycloak only accepts `http://localhost:4200` as the address to return to. The proxy itself calls ZAC on `127.0.0.1` and not on `localhost`, because Node.js can resolve `localhost` to the IPv6 address `::1`, and the local kind stack publishes ZAC on `127.0.0.1` only. This does not change the address in your browser: the proxy keeps the `Host` header of the dev server.

The dev server gives its pages the security headers of ZAC, such as the Content-Security-Policy, so code that ZAC
blocks on the TEST environment is blocked on `http://localhost:4200/` too. `proxy.conf.mjs` copies them from the
response of ZAC to the session check, and reads their names from `configure-wildfly.cli`. A WildFly that was installed
before these headers were added sends none: run `scripts/wildfly/install-wildfly.sh` again. The proxy also passes the
websocket of ZAC on, so screen events arrive on the dev server as well.

## Code scaffolding

From the folder you want the scaffolding done, run `ng generate component component-name` to generate a new component. You can also use `ng generate directive|pipe|service|class|guard|interface|enum|module`.

## Build

Run `npm run build` to build the project. The build artifacts will be stored in the `dist/` directory. Use the `--prod` flag for a production build. Run `npm run start` to run the built version.

## Running unit tests

Run `npm run test` or `npm run test:watch` to execute the unit tests via [Jest](https://jestjs.io/).

## Further help

To get more help on the Angular CLI use `ng help` or go check out the [Angular CLI README](https://github.com/angular/angular-cli/blob/master/README.md).
