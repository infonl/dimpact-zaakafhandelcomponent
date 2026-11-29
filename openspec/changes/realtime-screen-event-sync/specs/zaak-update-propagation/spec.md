## MODIFIED Requirements

### Requirement: A user's own change is not announced back to them
The system SHALL NOT announce a websocket zaak event that ZAC marks as `byYou`. For any other event it SHALL decide
whether to announce it by comparing content, not by elapsed time: an event whose refetched zaak is unchanged from
what is already cached SHALL be absorbed silently.

#### Scenario: The echo of your own edit is silent
- **WHEN** the webhook for a change the user just made arrives, 5–20 seconds after the screen already updated from the save response
- **THEN** no "zaak is gewijzigd" notification is shown and the screen does not visibly change

#### Scenario: Your own change in another tab is silent
- **WHEN** the user changes a zaak in one tab and the event reaches another tab of the same user marked as `byYou`
- **THEN** the other tab updates and shows no "zaak is gewijzigd" notification

#### Scenario: Another user's change is announced
- **WHEN** a websocket event arrives and the refetched zaak differs from what is cached
- **THEN** the screen updates and the change is announced, with the same wording as before this capability existed

#### Scenario: A failed refetch is not mistaken for an echo
- **WHEN** the refetch triggered by a websocket event fails
- **THEN** the change is still announced, rather than the unchanged cache entry being read as "nothing happened"

#### Scenario: Role changes are always announced
- **WHEN** a websocket event that is not marked as `byYou` reports changed roles on the zaak
- **THEN** the betrokkenen list is invalidated and the change is announced unconditionally, because the zaak payload does not carry the betrokkenen list and comparing it would suppress every such change

## REMOVED Requirements

### Requirement: Search-backed screens keep their notification-driven refresh
**Reason**: ZAC now commits the search index itself and sends a `ZOEKINDEX` event once the change is visible in
Solr, so search-backed screens no longer wait for the notification.
**Migration**: See *Lists refresh when the search index shows the change* in `realtime-screen-events`. Writing the
mutation response into a search-backed screen stays out of scope: the screen reads again on the `ZOEKINDEX` event.
