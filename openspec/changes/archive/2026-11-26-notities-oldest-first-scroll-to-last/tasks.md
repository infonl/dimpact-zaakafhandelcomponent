## 1. Frontend: notes panel

- [x] 1.1 Sort the notes on `id`, ascending (`oldestFirst`), instead of on `tijdstipLaatsteWijziging`. Verify with a test in `notities.component.spec.ts`: notes with dates in the opposite order of their ids, two of them on the same day, show in id order.
- [x] 1.2 Make `.notitie-body` the only scroll container: the host is a flex column of the full drawer height, the toolbar, dividers and `.notitie-acties` do not shrink. Remove the `#scrollTarget` div.
- [x] 1.3 Replace the `scrollIntoView` after a create with a flag in `onSuccess` and an `afterRenderEffect` that scrolls `.notitie-body` to its `scrollHeight`. Verify with a test: after adding a note, only the element holding the new note and the field *Voeg een notitie toe* (not the heading) scrolls, to its full height, and `scrollIntoView` is not called.
- [x] 1.4 Update the add test: the new note shows at the bottom of the list.
- [x] 1.5 Run `npx ng test --test-path-patterns=src/app/notities`, ESLint and `tsc` for `tsconfig.json` and `tsconfig.spec.json`.
- [x] 1.6 Check on 4200 against the local stack with a real POST on a long list: after adding a note, the list is at its bottom, the field is in view, the heading and *Sluiten* stay in place, also after the websocket reload.

## 2. Frontend: form to add a note

- [x] 2.1 Move the field out of `.notitie-body` into a `form` below the list with `zac-textarea` (label *Notitie*, `Validators.required`, `Validators.maxLength(1000)`) and `zac-form-actions` (`submitLabel` *Voeg notitie toe*, the create mutation) in a `mat-action-row`; `(cancel)` closes the panel. Show `.notitie-acties` with *Sluiten* only to an employee who may only read notes. Disable the form while a note is edited.
- [x] 2.2 Replace the i18n key `actie.notitie.aanmaken` with `notitie` and `actie.notitie.toevoegen` in `nl.json` and `en.json`.
- [x] 2.3 Tests: the button *Voeg notitie toe* stands left of *Annuleren*; *Annuleren* closes the panel; the button is disabled for an empty text, a text of only spaces, while a note is edited and while the note is saved; a read-only employee sees *Sluiten* and no form; the field is outside the element that scrolls.
- [x] 2.4 Make the scroll test fail when the list scrolls before the new note is rendered (`scrollHeight` follows the notes, `autoDetectChanges`), and add a test that a reload of the list after adding does not scroll again.
- [x] 2.5 Run `npx ng test --test-path-patterns=src/app/notities`, ESLint (also the strict spec config) and `tsc` for `tsconfig.json` and `tsconfig.spec.json`.
- [ ] 2.6 Check on 4200 against the local stack: the form stands below the list, *Voeg notitie toe* left of *Annuleren*, the field and the buttons stay in place on a long list, and a read-only employee sees *Sluiten*.
