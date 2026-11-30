## MODIFIED Requirements

### Requirement: The batch ends on ZAC's final event

When ZAC has handled every zaak of a batch, it SHALL send one final `ZAKEN_VERDELEN` or `ZAKEN_VRIJGEVEN`
`UPDATED` event with the `screenEventResourceId` of the request as resource and the number of failed zaken as
detail, also when it skipped every zaak. The zaken werkvoorraad SHALL send a `screenEventResourceId` with both
requests and SHALL end the progress when the final event arrives. It SHALL NOT commit the search index itself; it
SHALL read the list again on the `ZOEKINDEX` event that ZAC sends after it has committed the indexed zaken.

#### Scenario: Open Notificaties is unavailable
- **WHEN** Open Notificaties is unavailable and an employee distributes or releases a selection of zaken
- **THEN** the werkvoorraad finishes the progress when ZAC's final event arrives
- **AND** shows no "Het proces duurde te lang en is afgebroken." message

#### Scenario: The final event arrives before the last per-zaak event
- **WHEN** the final event of a batch without failed zaken reaches the werkvoorraad before the per-zaak event of
  the last zaak
- **THEN** the werkvoorraad shows no error message
- **AND** the list, read again on the `ZOEKINDEX` event, shows the last zaak with its new groep and behandelaar

#### Scenario: The final event never arrives
- **WHEN** no event of the batch arrives for 5 minutes, for example because ZAC restarted
- **THEN** the werkvoorraad ends the progress with "Het proces duurde te lang en is afgebroken.", as today
- **AND** shows no message about zaken that could not be distributed or released
