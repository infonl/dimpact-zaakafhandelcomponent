---
status: accepted
date: 2026-12-22
decision-makers: Team Genève
tags: [frontend, angular, dependency-injection, linting]
---

# Declare an application-wide frontend service with @Service()

## Context and Problem Statement

The frontend declares its application-wide services with `@Injectable({ providedIn: "root" })`. Angular 22 adds the
`@Service()` decorator, which means the same thing: one instance for the whole application, created when it is first
injected, and left out of the bundle when nothing injects it. angular-eslint 22.8 adds the rule
`@angular-eslint/prefer-service-decorator`, which reports each `@Injectable({ providedIn: "root" })` and has an autofix
([PZ-13835](https://dimpact.atlassian.net/browse/PZ-13835)). Which decorator does ZAC use for such a service?

## Decision Drivers

* One way to declare an application-wide service, so that a reviewer does not have to choose between two.
* A linter enforces the convention, so that a review does not have to.
* The change does not change behaviour.

## Considered Options

* `@Service()` for every application-wide service
* `@Injectable({ providedIn: "root" })`, as before

## Decision Outcome

Chosen option: "`@Service()` for every application-wide service", because it says the same with less code, and the lint
rule moves the existing services and keeps new ones in line.

* A service that has one instance for the whole application uses `@Service()`, without metadata.
* A service that a component or a route provides keeps `@Injectable()`, without `providedIn`. An example is the three
  zaak-view services, which `ZaakViewComponent` provides, so that each zaak view has its own instance.
* An `InjectionToken` keeps its `providedIn: "root"` factory. `@Service()` applies to classes only.

### Consequences

* Good, because the decorator states the intent without metadata.
* Good, because all application-wide services look the same.
* Bad, because `@Service()` does not support `useClass`, `useExisting`, `useValue` or `deps`. A service that needs one of
  these keeps `@Injectable()`; none does today.

### Confirmation

The ESLint rule `@angular-eslint/prefer-service-decorator` reports each `@Injectable({ providedIn: "root" })`. The
frontend lint in CI fails on it.

## More Information

* [Angular: Creating and using services](https://angular.dev/guide/di/creating-and-using-services)
* [angular-eslint: prefer-service-decorator](https://github.com/angular-eslint/angular-eslint/blob/main/packages/eslint-plugin/docs/rules/prefer-service-decorator.md)
