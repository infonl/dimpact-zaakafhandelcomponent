# zoeken-vrije-tekst Specification

## Purpose
Defines how a searched text matches the free-text fields of zaken, taken and documenten: as whole words, in any
word form, or as part of a longer word.

## Requirements

### Requirement: A searched word also finds the words that it is part of

When a user searches a free-text field, ZAC SHALL find a row when each searched word occurs in the field as a
whole word, in any word form, or as part of a longer word. The free-text fields are the omschrijving and toelichting
of a zaak, the toelichting of a taak, the titel and beschrijving of a document, and all text.

#### Scenario: A word that is part of a compound word
- **GIVEN** a zaak with the omschrijving 'Regressietest'
- **WHEN** the user searches the omschrijving for 'regressie'
- **THEN** ZAC finds the zaak

#### Scenario: The end of a word that Dutch stemming shortens
- **GIVEN** a zaak with the omschrijving 'Aanvraag bouwvergunning'
- **WHEN** the user searches the omschrijving for 'vergunning'
- **THEN** ZAC finds the zaak

#### Scenario: More than one word
- **GIVEN** a zaak with the omschrijving 'Regressietest bouwvergunning'
- **WHEN** the user searches the omschrijving for 'regressie omgevingsvergunning'
- **THEN** ZAC does not find the zaak, because 'omgevingsvergunning' does not occur in it

### Requirement: The words of a searched text are its letters and digits, in any case

ZAC SHALL ignore the case of a searched text, and SHALL treat every character that is not a letter or a digit as a
separator between the searched words. Fields that hold an identificatie or another whole value keep their own
matching.

#### Scenario: A searched word in capitals
- **GIVEN** a zaak with the omschrijving 'Regressietest'
- **WHEN** the user searches all text for 'REGRESSIE'
- **THEN** ZAC finds the zaak

#### Scenario: Searched words joined by a hyphen
- **GIVEN** a zaak with the omschrijving 'Regressietest bouwvergunning'
- **WHEN** the user searches the omschrijving for 'regressie-vergunning'
- **THEN** ZAC finds the zaak

### Requirement: A search finds every row that a search on whole words finds

ZAC SHALL find every row that a search on whole words finds, also when the searched text holds a word that the
search on whole words ignores, such as 'de' or 'van'.

#### Scenario: A searched text with a stop word
- **GIVEN** a zaak with the omschrijving 'Regressie test'
- **WHEN** the user searches the omschrijving for 'de regressie'
- **THEN** ZAC finds the zaak

### Requirement: Rows indexed before schema version 10 match on whole words until they are reindexed

A row that was indexed before Solr schema version 10 has no unstemmed copy of its free-text fields. ZAC SHALL find
such a row on whole words, as before, until the row is reindexed.

#### Scenario: A zaak indexed before schema version 10
- **GIVEN** a zaak with the omschrijving 'Regressietest', indexed before Solr schema version 10 and not reindexed
- **WHEN** the user searches the omschrijving for 'regressietest'
- **THEN** ZAC finds the zaak
- **AND WHEN** the user searches the omschrijving for 'regressie'
- **THEN** ZAC does not find the zaak until it is reindexed
