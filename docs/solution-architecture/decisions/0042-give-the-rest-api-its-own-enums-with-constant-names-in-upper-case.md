---
status: accepted
date: 2026-12-29
decision-makers: Team Genève
tags: [backend, frontend, rest, api]
---

# Give the REST API its own enums with constant names in upper case

## Context and Problem Statement

Some models of the ZAC REST API used an enum of a generated API client, such as the document status of the Documenten API or the pand status of the BAG API. Such an enum has a JSON-B serializer that writes the value of the external API: `definitief`, `Verblijfsobject` or `Pand in gebruik (niet ingemeten)`. SmallRye OpenAPI does not see that serializer and listed the names of the constants in the OpenAPI specification: `DEFINITIEF`, `VERBLIJFSOBJECT`. The generated frontend types were therefore wrong, the frontend compared with values that ZAC never sent, and the surface area and the purpose of a verblijfsobject were never shown ([PZ-13846](https://dimpact.atlassian.net/browse/PZ-13846)). Which enum values does the ZAC REST API send and accept, and how does the OpenAPI specification stay equal to them?

## Decision Drivers

* The OpenAPI specification lists exactly the values that ZAC sends and accepts, so that the generated frontend types are right.
* All enum values of the REST API have one form.
* A change in an external API does not change the ZAC REST API unnoticed.

## Considered Options

* Give the REST API its own enums, which write the name of the constant in upper case
* Keep the enums of the API clients in the REST models and list their external values in the OpenAPI specification

## Decision Outcome

Chosen option: "Give the REST API its own enums, which write the name of the constant in upper case", because it is the only option that gives all enum values of the REST API one form.

* A REST model never has an enum of a generated API client as the type of a field. It has a Kotlin enum of the REST layer, such as `RestInformatieobjectStatus`, without a serializer, so JSON-B writes and reads the name of the constant.
* A field with a fixed set of values has an enum as its type, never a string. `ArchitectureTest` cannot see such a string, so a reviewer checks this.
* There is one converter. The REST enum has the same constant names as the client enum, and `toEnumWithSameName()` in `nl.info.zac.app.shared` converts in both directions.
* The blank value of a ZGW enum (`EMPTY`, written as `""`) has no constant in the REST enum. `toNullableEnumWithSameName()` makes it `null`.
* The rule also holds for values that ZAC defines itself. The sort direction is `ASC` or `DESC` in the REST API and in the state of the frontend, and `null` when a list has no sort direction. The saved searches in the database hold that state, so a Flyway migration changes them.
* The frontend shows an enum value through its translation key, never as text. A text of an external API that ZAC shows as it is, such as `statusWeergave`, is a string.

### Consequences

* Good, because the frontend needs no workaround for the case of a value.
* Good, because a constant that an external API adds fails a unit test instead of reaching the frontend as an unknown value.
* Bad, because each enum of an external API that the REST API needs is declared twice.
* Bad, because the change of the existing values breaks every other client of the ZAC REST API that reads or sends them.

### Confirmation

`ArchitectureTest` fails when a field of a class in `nl.info.zac.app..` has in its type an enum of a generated API client, an enum with a JSON-B serializer or adapter, or an enum with a constant that is not in upper case. Detekt `EnumNaming` fails on a constant of a Kotlin enum that is not in upper case. `EnumConverterTest` fails when a REST enum and its client enum do not have the same constant names. In the frontend, the generated types make a comparison with a value that the REST API does not have a compile error.

`FixedScreenEventResourceId` is not an enum of constants but a list of resource ids in kebab-case, and is not covered by this decision.

## Pros and Cons of the Options

### Give the REST API its own enums, which write the name of the constant in upper case

* Good, because the OpenAPI specification is right without a change to the generated API clients.
* Good, because it is the form that `RestVertrouwelijkheidaanduiding` and the enums that ZAC declares itself already have.
* Bad, because the REST layer converts each value.

### Keep the enums of the API clients in the REST models and list their external values in the OpenAPI specification

* Good, because no enum is declared twice.
* Bad, because the REST API then has values in lower case, in upper case and as Dutch text.
* Bad, because the template of the generated API clients needs a Jackson annotation on each constant, only for SmallRye OpenAPI to read.

## More Information

* [End-to-end type safety](../../development/endToEndTypeSafety.md)
* [Architecture rules](../../development/architectureRules.md)
