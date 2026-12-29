---
paths:
  - "src/main/app/src/**/*.spec.ts"
---

# Angular spec conventions

An Angular spec owns what the screen shows and allows, not server rules. See
[testing-strategy.md](../../docs/development/testing-strategy.md).

Use `fromPartial` from `src/test-helpers` to create partial mocks of generated types.

## Query by role
Prefer `getByRole` with an accessible name; fall back to `getByLabelText` and `getByText` only when no role fits. A spec
that queries by role fails when the markup stops being accessible, which is behaviour worth testing on its own.

Where a third-party widget renders nothing queryable — `ngx-editor` sets no role on its
ProseMirror element, OpenLayers draws to a canvas, a file input is `display: none` —
disable the rule on that line with a comment saying which widget forces it.

## Prove that something stays absent
`waitFor` accepts a condition that already holds. Before a check that something is not shown, first await something that
shows that the update was processed.

`rerender()` drops every `on` listener that is not passed again. Pass `on` along with the new inputs; otherwise a check
that an output did not emit passes without testing anything.
