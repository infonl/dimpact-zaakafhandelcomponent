# Inrichting Zaakafhandelcomponent


> **Colofon** <br>
> Datum : 13-10-2026 <br>
> Versie :   1.18 <br>
> Verandering : Zaakspecifieke autorisatie bij taken <br>
> Project referentie : ZAC <br>
> Toegangsrechten : Alleen lezen <br>
> Status : Definitief <br>
> Redacteur : Karin Masselink <br>
> Auteur(s) : Roy Buis, Edgar Vonk, John Bol, Hristo Iliev, Sander Boer, Camiel Braun, Michiel Schutler <br>


Versiegeschiedenis:

| 1.0  | Initiële versie    |
|------|--------------------|
| 1.13 | ZAC versie 4.8.0   |
| 1.14 | ZAC versie 5.0.0   |
| 1.15 | ZAC versie 5.5.0   |
| 1.16 | ZAC versie 5.9.0   |
| 1.17 | Zaakspecifieke autorisatie |

<div style="page-break-after: always"></div>

# Inhoud

<!-- START doctoc generated TOC please keep comment here to allow auto update -->
<!-- DON'T EDIT THIS SECTION, INSTEAD RE-RUN doctoc TO UPDATE -->

- [Inrichting Zaakafhandelcomponent](#inrichting-zaakafhandelcomponent)
  - [Zaakafhandelcomponent](#zaakafhandelcomponent)
- [Inrichting Algemeen](#inrichting-algemeen)
  - [Beheerinstellingen](#beheerinstellingen)
    - [Groepsignalering-instellingen](#groepsignalering-instellingen)
    - [Referentietabellen](#referentietabellen)
    - [Mailtemplates](#mailtemplates)
    - [Zaakafhandelparameters](#zaakafhandelparameters)
    - [BPMN-procesdefinities](#bpmn-procesdefinities)
    - [Inrichtingscheck](#inrichtingscheck)
  - [Identiteits- en toegangsbeheer](#identiteits--en-toegangsbeheer)
    - [IAM-architectuur](#iam-architectuur)
    - [BRP-autorisatie](#brp-autorisatie)
    - [Zaakspecifieke autorisatie](#zaakspecifieke-autorisatie)
    - [Migratie van de oude naar de nieuwe IAM-architectuur](#migratie-van-de-oude-naar-de-nieuwe-iam-architectuur)
    - [Groepen](#groepen)
  - [Zaakdata bekijken](#zaakdata-bekijken)
- [Inrichting zaakafhandel parameters (zaaktype)](#inrichting-zaakafhandel-parameters-zaaktype)
  - [Inrichten van een zaaktype](#inrichten-van-een-zaaktype)
    - [Procesmodel](#procesmodel)
    - [Gegevens](#gegevens)
    - [Taakgegevens](#taakgegevens)
    - [Actiegegevens](#actiegegevens)
    - [Mailgegevens](#mailgegevens)
    - [Zaakbeëindig gegevens](#zaakbe%C3%ABindig-gegevens)
    - [Koppelingen](#koppelingen)
- [Inrichting in OpenZaak - voor functionaliteiten in ZAC](#inrichting-in-openzaak---voor-functionaliteiten-in-zac)
  - [Procestermijnen](#procestermijnen)
    - [Procestermijn bekend – variabele periode](#procestermijn-bekend--variabele-periode)
    - [Procestermijn bekend – vaste periode](#procestermijn-bekend--vaste-periode)

<!-- END doctoc generated TOC please keep comment here to allow auto update -->





<div style="page-break-after: always"></div>

# Inrichting Zaakafhandelcomponent 

## Zaakafhandelcomponent
De Zaakafhandelcomponent (ZAC) is een applicatie bedoeld voor het behandelen van zaken en managen van de werkvoorraad van zaken. De applicatie is daarmee ook gepositioneerd in de interactielaag van het 5 lagen model van Common Ground. 
Om zaken te registreren en te behandelen maakt de applicatie gebruik van registratiecomponenten die zich in de datalaag bevinden. Een groot deel van de inrichting zal dan ook in deze componenten gebeuren, een belangrijke daarvan is de zaaktypecatalogus. Om de ZAC in gebruik te nemen en te werken met de ingerichte zaaktypecatalogus is configuratie in de ZAC noodzakelijk. Daarnaast is er een aantal instellingen in de ZAC beschikbaar om het werken met het component naar eigen wens in te richten. Alle benodigde inrichting is in deze handleiding beschreven.

<div style="page-break-after: always"></div>

# Inrichting Algemeen

## Beheerinstellingen
Het inrichten van de ZAC gaat via de beheermenu dat rechts in de werkbalk te openen is via het tandwiel-icoon. Het beheermenu bestaat 6 onderdelen, bij het openen van de beheerinstellingen is standaard ‘Inrichtingscheck’ geopend.

![image](images/beheerinstellingen.png)

In deze handleiding wordt de werking van de beheer-instellingen per onderdeel beschreven.

### Groepsignalering-instellingen

Het e-mailadres voor een groep moet in Keycloak worden ingesteld door een attribuut toe te voegen aan de groep met de naam `email` en als waarde het gewenste e-mailadres.
Hiervoor is het nodig om in te loggen in Keycloak met een account dat rechten heeft om groepen te mogen bewerken.

![E-mailadres groep instellen](images/keycloak_group_email.png)

#### Groepsignalering inschakelen
Stappen:
1. In het Beheer-instellingen menu kies je ‘Groepsignalering-instellingen’
2. Kies de groep uit de keuzelijst die je wilt instellen
3. Schakel een signalering per e-mail in door deze aan te vinken

![image](images/208075964-091b65fc-96f5-4351-be74-2aa0eb28b13b.png)

### Referentietabellen

Referentietabellen worden in de ZAC onder meer gebruikt om de keuzes in keuzelijsten te beheren. Een keuzelijst heeft een standaard referentietabel gekoppeld waarin de waarden bewerkt kunnen worden. Er kan een referentietabel toegevoegd worden om deze vervolgens via de zaakafhandelparameters te koppelen aan een zaaktype en zo te gebruiken. Hiermee is het mogelijk om voor een zaaktype een van de standaard afwijkende referentietabel te gebruiken.
ZAC maakt onderscheid tussen systeemreferentietabellen en zelf toegevoegde referentietabellen. De systeemreferentietabellen zijn standaard beschikbaar en kunnen niet verwijderd worden. De zelf toegevoegde referentietabellen kunnen wel verwijderd worden.
ZAC kent de volgende systeemreferentietabellen:

| Referentietabel                 | Inhoud                                                                                                                                                                                                                                                                                                                        | Meer informatie                                                    |
|---------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------|
| ADVIES                          | De keuzes voor de keuzelijst 'Advies'. De medewerker kiest een advies bij het afronden van de taak 'Intern advies'.                                                                                                                                                                                                         |                                                                    |
| AFZENDER                        | De afzenders waaruit de medewerker kiest bij het versturen van een e-mail.                                                                                                                                                                                                                                                 | [Afzenders referentietabel](#afzenders-referentietabel)            |
| BRP_DOELBINDING_RAADPLEEG_WAARDE | De keuzes voor de Raadpleegwaarde van de BRP-doelbinding van een zaaktype.                                                                                                                                                                                                                                                   | [Doelbinding en protocollering](#doelbinding-en-protocollering)    |
| BRP_DOELBINDING_ZOEK_WAARDE     | De keuzes voor de Zoekwaarde van de BRP-doelbinding van een zaaktype.                                                                                                                                                                                                                                                         | [Doelbinding en protocollering](#doelbinding-en-protocollering)    |
| BRP_VERWERKINGSREGISTER_WAARDE  | De keuzes voor de Verwerkingregisterwaarde van een zaaktype.                                                                                                                                                                                                                                                                  | [Doelbinding en protocollering](#doelbinding-en-protocollering)    |
| COMMUNICATIEKANAAL              | De keuzes voor de keuzelijst 'Communicatiekanaal'. De medewerker kiest een communicatiekanaal bij het aanmaken of wijzigen van een zaak.                                                                                                                                                                                    |                                                                    |
| SERVER_ERROR_ERROR_PAGINA_TEKST | Optionele tekstparagrafen voor de foutmelding bij een technische fout van de server of van een onderliggend systeem. ZAC toont elke waarde als een aparte paragraaf, onder de vorige waarde. Gebruik dit bijvoorbeeld voor een verwijzing naar de afdeling functioneel beheer van de gemeente: "Neem s.v.p. contact op met ...". |                                                                    |

#### Referentietabel bewerken

Een systeem- of zelf toegevoegde referentietabel kan als volgt bewerkt worden.
Stappen:
1. In het Beheer-instellingen menu kies je ‘Referentietabellen’

![image](images/referentietabellen1.png)

2. Om een tabel toe te voegen klik je op ‘Referentietabel toevoegen’
3. Open de tabel door op het potlood icoon te klikken
4. Om een waarde te bewerken open je de tabel en klik je op het potlood naast de waarde. Pas de waarde in het veld aan en klik op het vink icoon om deze op te slaan. Als je wilt annuleren klik je op het kruis en blijft de oude waarde bewaard.

![image](images/referentietabellen2.png)

5. Om een waarde aan de tabel toe te voegen open je de tabel en klik op ‘Waarde toevoegen’. Een dialoog verschijnt. Voer hier de nieuwe waarde in en klik op de knop 'Opslaan'. De dialoog kan gesloten worden door met knop 'Annuleer' of het kruis-icoon rechts bovenin de dialoog.

![image](images/referentietabellen3.png)

6. Om een tabel of waarde te verwijderen klik je in aan het eind van respectievelijke regel op het prullenbakicoon. Dan verschijnt er een 'Bevestig' dialoog. Als een prullenbakicoon grijs van kleur is betreft het een systeemtabel of systeemwaarde die niet verwijderd kan worden.

##### Afzenders referentietabel

###### Werking van de mailafzenders
Bij het verzenden van een mail kan de behandelaar kiezen wat de afzender van de e-mail wordt. De keuzes die de behandelaar te zien krijgt zijn is in dit tabblad in te stellen en gelden voor alle mails. Een mail heeft altijd de opties e-mailadres van de gemeente en het e-mailadres van de medewerker (de ingelogde gebruiker). Deze opties kunnen worden aangevuld met meer mailafzenders. Daarnaast kan een van deze opties als standaard ingevulde mailafzender worden ingesteld. Verder kan bij iedere mailafzender een eigen 'Antwoord aan' e-mailadres worden ingesteld, als dit niet wordt ingesteld dan is deze gelijk aan de afzender.
Let op, de 'Van' afzender mailadressen kunnen in veel gevallen niet vrij gekozen worden. Steeds vaker is namelijk in het DNS bij een domeinnaam vastgelegd welke mailservers exclusief mail mogen versturen met een Van-adres wat op de bewuste domeinnaam eindigt. Als dergelijke mail dan door een andere mailserver wordt verstuurd dan wordt dat in de meeste gevallen geweigerd, het hangt af van de ontvangende mailserver of daar naar gekeken wordt maar meestal wel. Het gevolg daarvan is dat het 'Van' e-mailadres een domein moet hebben (bijv. @example.com) wat toegestaan wordt door de betreffende mailserver.

###### Mailafzender bewerken
De mailafzenders kunnen in de ZAPs bij menukeuze 'Mailgegevens' ingesteld worden. Het e-mailadres van de gemeente, inclusief de daarbij weergegeven naam van de gemeente, is in een omgevingsvariabele ingesteld. Het e-mailadres van de medewerker wordt uit de gebruikersbeheer component opgehaald. Deze twee opties zijn altijd beschikbaar en hierbij kan voor beide een 'Antwoord aan' e-mailadres worden ingesteld. Aan deze opties kunnen mailafzenders worden toegevoegd, deze extra mailafzenders worden opgehaald uit een referentietabel.

Stappen:
1. In het Beheer-instellingen menu kies je ‘Zaakafhandelparameters’
2. Ga naar menukeuze 'Mailgegevens'
3. Kies een 'Antwoord aan' e-mailadres voor de opties e-mailadres van de gemeente en e-mailadres van de medewerker
4. Voeg optioneel een extra mailafzender toe door op het plus-icoon te klikken en op de keuze te klikken. De hier beschikbare keuzes komen uit de referentietabel 'AFZENDER' en kunnen aan deze tabel worden toegevoegd, zie de beschrijving onder het volgende kopje.
5. Selecteer een van de mailafzenders als default door de radiobutton aan te vinken
6. Klik op ‘Opslaan’ om de wijziging door te voeren

###### Mailafzender aan de referentietabel toevoegen
Extra mailafzenders kunnen aan de referentietabel worden toegevoegd om ze daarna te gebruiken bij het instellen van de mailgegevens. Ook 'Antwoord aan' e-mailadressen kunnen aan deze tabel worden toegevoegd.

Stappen:
1. In het Beheer-instellingen menu kies je ‘Referentie-tabellen’
2. Open de tabel 'AFZENDER' door op het oog icoon te klikken
3. Maak een nieuwe waarde aan door op de "Waarde Toevoegen" knop te klikken
4. Vul de nieuwe waarde van in
5. Klik op ‘Opslaan’ om de waarde toe te voegen, deze is daarna beschikbaar bij het instellen van de mailafzenders

### Mailtemplates

Tijdens de zaakbehandeling gebruikt de ZAC een aantal e-mails dat verstuurd wordt, voornamelijk aan de klant. Sommige van deze mails worden verplicht verstuurd en anderen zijn optioneel. Iedere e-mail heeft een eigen template dat de standaard inhoud van het bericht en het onderwerp bepaalt.

Er zijn drie categoriën mails die verstuurd kunnen worden tijdens de zaakbehandeling. Hieronder volgt een overzicht van de mails per categorie:

**Taak**
- Ontvangstbevestiging | deze mail wordt aan de klant verstuurd nadat de actie ‘Ontvangstbevestiging’ is uitgevoerd
- Taak formulierdefinitie: Aanvullende informatie | deze mail wordt aan de klant verstuurd nadat de taak is gestart
- Taak formulierdefinitie: Extern advies (met e-mail) | deze mail wordt aan de adviseur verstuurd nadat de taak is gestart
 
**Statusmail**
- Zaak ontvankelijk | deze mail wordt aan de klant verstuurd nadat de actie ‘Intake afronden’ is uitgevoerd en de gebruiker voor ontvankelijk = ‘Ja’ heeft gekozen en ‘Verzend mail’ heeft aangevinkt
- Zaak niet ontvankelijk | deze mail wordt aan de klant verstuurd nadat de actie ‘Intake afronden’ is uitgevoerd en de gebruiker voor ontvankelijk = ‘Nee’ heeft gekozen en ‘Verzend mail’ heeft aangevinkt
- Zaak afgehandeld | deze mail wordt aan de klant verstuurd nadat de actie ‘Zaak afhandelen’ is uitgevoerd en de gebruiker ‘Verzend mail’ heeft aangevinkt

**Signalering**
- Signalering zaak op naam | deze mail wordt verstuurd aan de gebruiker op wiens naam de zaak wordt gezet
- Signalering zaak document toegevoegd | deze mail wordt verstuurd aan de gebruiker op wiens naam de zaak de zaak staat waar het document aan toegevoegd is
- Signalering zaak verlopend (streefdatum) | deze mail wordt verstuurd aan de gebruiker op wiens naam de zaak staat
- Signalering zaak verlopend (fatale datum) | deze mail wordt verstuurd aan de gebruiker op wiens naam de zaak staat
- Signalering taak op naam | deze mail wordt verstuurd aan de gebruiker op wiens naam de taak wordt gezet
- Signalering taak verlopen | deze mail wordt verstuurd aan de gebruiker op wiens naam de taak staat
- Signalering taak afgerond | deze mail wordt verstuurd aan de gebruiker op wiens naam de zaak staat, wanneer een andere gebruiker een taak van die zaak afrondt

#### Werking van de mailtemplates
De mailtemplates kunnen vanuit menukeuze ‘Mailtemplates’ benaderd worden. Vanuit het overzicht kan een template ingezien en bewerkt worden. Iedere mail heeft een default template dat in het overzicht te herkennen is aan de vink in de 'default' kolom. Het is ook mogelijk om zelf een template voor een  mail aan te maken. Deze templates zijn daarna in het overzicht te herkennen door de X in de 'default' kolom.
Het gebruiken van de mailtemplates uit de categorie 'taak' en 'statusmail' gebeurt door deze te koppelen via de zaakafhandelparameters van een zaaktype, zie hoofdstuk Zaakafhandelparameters voor een beschrijving hiervan.
De mailtemplates voor de signaleringen zijn automatisch gekoppeld en kunnen direct gebruikt worden.

#### Mailtemplate bewerken
Nadat een template is geopend kan het onderwerp en het bericht bewerkt worden. Voor het bericht kan gebruik gemaakt worden van de editor waarmee het mogelijk is om opmaak toe te voegen of bijvoorbeeld een link of afbeelding aan het bericht toe te voegen. Voor zowel het onderwerp als het bericht kan gebruik gemaakt worden van variabelen. De variabelen bevatten gegevens over de zaak of taak die bij het verzenden van de e-mail geresolved worden. Afhankelijk van de categorie zijn alleen de relevante variabelen beschikbaar om te gebruiken. Variabelen die verplicht gevuld horen te zijn, zoals zaaktype, worden als variabele getoond wanneer deze niet gevuld zijn. Zo is het duidelijk dat er iets mis gaat. Variabelen die optioneel gevuld kunnen zijn worden leeg gelaten.
Het is ook mogelijk om de naam van de mailtemplate te wijzigen.

Stappen:
1. In het Beheer-instellingen menu kies je ‘Mailtemplates’
2. Open de template door op het oog icoon te klikken
3. Wijzig het onderwerp of het bericht. Gebruik eventueel variabelen door op het plus-icoon te klikken en ze te selecteren uit de lijst

![image](images/208075315-0b74d514-1baa-409a-883d-2891a81b2d55.png)

4. Klik op ‘Opslaan’ om de wijziging door te voeren

#### Mailtemplate aanmaken
Er kan voor de zaak- en taakmailtemplates een template worden toegevoegd om deze vervolgens via de zaakafhandelparameters te koppelen aan een zaaktype en te gebruiken. Hiermee is het mogelijk om voor een zaaktype een van de standaard afwijkende mailtemplate te gebruiken.
Zodra een zelf gemaakte template aan een zaaktype is gekoppeld dan is het niet meer mogelijk om deze te verwijderen.

Stappen:
1. In het Beheer-instellingen menu kies je ‘Mailtemplates’
2. Maak een nieuwe template aan door op het plus-icoon (Toevoegen) te klikken
3. Vul de naam van de mailtemplate in
4. Kies uit de lijst bij ‘Mail’ voor welke mail je het template wilt maken
5. Vul het onderwerp en het bericht in
6. Klik op ‘Opslaan’ om de mailtemplate toe te voegen. Het template is daarna beschikbaar in het overzicht.

### Zaakafhandelparameters  
De zaakafhandelparameters (hierna ‘ZAPs’) zijn bedoeld om een zaaktype dat in de ZAC gebruikt wordt in te richten.

#### Werking van de zaakafhandelparameters
Bij het openen van de ZAPs worden de zaaktypen uit de zaaktypecatalogus getoond, in pagina's van 25 zaaktypen. Ook de oudere versies met een einde geldigheid worden opgehaald. Met de filters en de sortering boven de kolommen wordt in alle zaaktypen gezocht, niet alleen in de getoonde pagina. Met de knoppen onder de lijst ga je naar een volgende of vorige pagina. Vanuit het overzicht kan een zaaktype geopend worden om deze in te richten. Wijzigingen in een actief zaaktype zijn na het opslaan direct zichtbaar in de ZAC.

### BPMN-procesdefinities

Voor het inrichten van BPMN-zaaktypes zijn verschillende definities nodig. Deze zijn toe te voegen via het beheerinstellingen menu.

![image](images/zaps_BPMN_definities.png)

- BPMN-procesdefinities - hier kunnen de met bijvoorbeeld Flowable aangemaakte proces definities toegevoegd worden. Deze zijn dan in de stap [Procesmodel](#procesmodel) van de zaakafhandelparameters te kiezen.
- Formulieren - door de procesdefinitie open te klappen is het mogelijk om de formulierdefinities te uploaden die bij de procesdefinitie horen.

Als een procesdefinitie eenmaal gebruikt is kan deze niet meer worden verwijderd.

Als een procesdefinitie niet goed is geconfigureerd is dit zichtbaar door middel van een rode cirkel met uitroepteken en is bij het openklappen zichtbaar wat het probleem is.

![image](images/zaps_BPMN_definities_2.png)

### Inrichtingscheck
Dit onderdeel is bedoeld als hulpmiddel om de inrichting van een zaaktype in zowel de ZAC als de zaaktypecatalogus te controleren op minimaal benodigde inrichting.

![Inrichtingscheck](images/beheer_instellingen_inrchtingscheck.png)

#### Zaaktype inrichtingscheck
Hier kan voor een zaaktype dat nog niet volledig en correct is ingericht worden gecheckt welke onderdelen nog inrichting nodig hebben. Als een CMMN-zaaktype niet in deze lijst voorkomt dan is de minimaal benodigde inrichting correct. Er wordt hier een validatie uitgevoerd op de ZAC zaakafhandelparameters en de zaaktypecatalogus implementatie.
Zaaktypes waarvan in de zaakafhandelparameters BPMN is gekozen, worden niet gecontroleerd en niet getoond.
De lijst toont 25 zaaktypes per pagina. Met de paginering onder de tabel ga je naar een volgende of vorige pagina; daar staat ook het totale aantal zaaktypes dat aan de filters voldoet.
Het filterveld boven de tabel zoekt in de omschrijving en het doel van het zaaktype. Een deel van de tekst is genoeg en hoofdletters maken niet uit. Met de schakelaar links van het filterveld kies je tussen de zaaktypes die aandacht nodig hebben (standaard), de zaaktypes die in orde zijn en alle zaaktypes. Klik op een kolomkop om op die kolom te sorteren. Na een wijziging van het filter, de schakelaar of de sortering toont de lijst weer de eerste pagina.
Om een zaaktype in deze lijst te controleren klik je op de regel. Daarna worden alle inrichtingsonderdelen die aandacht nodig hebben geopend en wordt per onderdeel vermeld wat er niet correct is ingericht.
Voor nu worden de volgende onderdelen gecheckt:
- Zaakafhandelparameters | er wordt gecheckt of deze volledig zijn ingericht
- Statustypen | er wordt gecheckt of voor de werking van de ZAC vereiste statustypen zijn toegevoegd aan het zaaktype. Dit zijn momenteel ‘Intake’, ‘In behandeling’, ‘Heropend’, ‘Wacht op aanvullende informatie’ en ‘Afgerond’ waarbij ‘Afgerond’ het hoogste volgnummer moet hebben zodat dit de eindstatus wordt.
- Rollen | er wordt gecheckt of de voor de werking van de ZAC vereiste rollen zijn toegevoegd aan het zaaktype. Dit zijn momenteel 'Initiator' en 'Behandelaar' die nodig zijn om de functionaliteit voor het toevoegen van een initiator aan een zaak en het op naam van een behandelaar zetten van een zaak mogelijk te maken. ZAC vereist precies één roltype 'Initiator' en één roltype 'Behandelaar'. Het roltype 'Behandelaar' moet de volgende eigenschappen hebben: Omschrijving generiek 'Behandelaar' én Omschrijving 'Behandelaar'. Daarnaast wordt gecheckt of er minimaal één andere rol is toegevoegd die gebruikt wordt bij de functionaliteit voor het toevoegen van betrokkenen aan een zaak.
- Informatieobjecttype | er wordt voor de werking van de ZAC gecheckt of het zaaktype aan de vereiste informatieobjecttypen is gekoppeld. Dit is momenteel ‘e-mail’ dat gebruikt wordt voor het als document toevoegen van vanuit de ZAC verzonden e-mails.
- Besluittype | er wordt gecheckt of aan het zaaktype een besluittype is gekoppeld. Dit gebeurt alleen als aan het zaaktype een resultaattype is toegevoegd dat als afleidingswijze de begin- of vervaldatum van een besluit heeft.
- Afhandelwijze brondatum | er wordt gecheckt of de resultaattypen van het zaaktype geen afhandelwijze brondatum 'Ander datumkenmerk' of 'Zaakobject' hebben. ZAC ondersteunt deze afhandelwijzen niet. Heeft een resultaattype er een van de twee, dan toont de check een foutmelding met de naam van het resultaattype en kan het zaaktype niet worden gebruikt om een zaak aan te maken. Zie sectie [Afhandelwijze brondatum](#afhandelwijze-brondatum---niet-ondersteund).
- Zaakspecifieke autorisatie | ZAC controleert of het zaaktype de eigenschap `ZAAK_GEAUTORISEERD` en het roltype 'Zaakspecifiek geautoriseerde medewerker' heeft. Heeft het zaaktype maar één van de twee, dan toont de check een waarschuwing. Het zaaktype blijft dan bruikbaar. Zie sectie [Zaakspecifieke autorisatie](#zaakspecifieke-autorisatie).
- BRP | ZAC controleert de referentietabellen BRP_DOELBINDING_ZOEK_WAARDE, BRP_DOELBINDING_RAADPLEEG_WAARDE en BRP_VERWERKINGSREGISTER_WAARDE. Elke tabel moet minimaal één waarde hebben. Elke waarde mag alleen ASCII-tekens bevatten. Anders toont de check 'Onjuiste BRP-headerwaarde' bij elk zaaktype. Zie sectie [Doelbinding en protocollering](#doelbinding-en-protocollering).

#### Roltypen
ZAC zoekt naar een roltype met behulp van één van deze velden:
- Omschrijving generiek | een set vooraf gedefinieerde waarden
- Omschrijving | beschrijving van de roltype

![OpenZaak roltype velden](images/90beb6d0-8b0e-4462-9f86-5cae079e602f.png)

ZAC zoekt eerst in `Omschrijving` en daarna in `Omschrijving generiek`. Als voor een roltype zowel het `Omschrijving` als het `Omschrijving generiek` veld gevuld is dan wordt het `Omschrijving` veld gebruikt.

Het roltype 'Zaakspecifiek geautoriseerde medewerker' heeft ook de omschrijving generiek 'Behandelaar'. ZAC beschouwt dit roltype echter niet als het roltype 'Behandelaar', omdat de omschrijving anders is. Zie sectie [Zaakspecifieke autorisatie](#zaakspecifieke-autorisatie).

**Let op:** voor het roltype 'Behandelaar' vereist ZAC dat zowel het veld `Omschrijving generiek` op 'Behandelaar' staat als het veld `Omschrijving` de exacte waarde 'Behandelaar' heeft. Als een gemeente een andere omschrijving gebruikt (bijv. 'Behandelaar domein X'), dan moet dit aangepast worden naar 'Behandelaar'.

## Identiteits- en toegangsbeheer

Identiteits- en toegangsbeheer (Identity and Access Management, IAM) maakt gebruik van het PABC (Platform Autorisatie Beheer Component) en Keycloak om (zaaktype) autorisaties te beheren.

### IAM-architectuur

Deze sectie beschrijft de werking van de IAM-architectuur in ZAC, vanaf versie 5.0. Voor eerdere versies, raadpleeg de handleiding voor versie 4.6.

De voornaamste kenmerken van de nieuwe IAM-architectuur zijn:
* Het is toekomstgericht en generiek ontworpen om in de toekomst meerdere 'entiteitstypes' te kunnen gaan autoriseren. 
Op dit moment worden alleen nog zaaktypes en gemeente als entiteitstype ondersteund.
* Het biedt meer flexibiliteit in het beheren van autorisaties, en het is bijvoorbeeld mogelijk om een medewerker 
verschillende applicatierollen toe te kennen voor verschillende domeinen.
* Het verlaagt de autorisatiebeheer-last met behulp van hoog-niveau abstracties zoals domeinen en functionele rollen. 
* Het vereist dat de PABC (Platform Autorisatie Beheer Component) is geïnstalleerd en geconfigureerd in de omgeving.

Om een zaaktype te autoriseren voor ZAC, moeten de volgende stappen doorlopen worden (per component):

#### Keycloak

#### Functionele rollen

Functionele rollen (`Realm Roles` in Keycloak) zijn hoog-niveau rollen die gebruikt worden om groepen medewerkers te autoriseren op functie.
Deze functionele rollen kunnen in de toekomst door meerdere applicaties gebruikt worden,
zodra ook andere applicaties zijn aangesloten op de nieuwe IAM-architectuur.
Functionele rollen worden beheerd in Keycloak, en worden in de PABC gebruikt voor autorisatie-koppelingen.

1. Selecteer het realm waarin de `zaakafhandelcomponent` client zich bevindt.
2. Maak één of meerdere functionele rollen aan op het niveau van het realm (`Realm Roles` in Keycloak). 
Bijvoorbeeld: 'behandelaar_domein_test_1' en 'raadpleger_domein_test_2'. 
In werkelijkheid zal dit iets zijn als 'behandelaar_vergunningen' of 'raadpleger_fysieke_leefomgeving'.

  ![Keycloak functionele rollen](images/keycloak_functionele_rollen.png)

##### Groepen

In de nieuwe IAM-architectuur worden de `functionele rollen` (`Realm Roles` in Keycloak) toegekend aan groepen.
De ZAC-applicatierollen bestaan niet meer in Keycloak in de nieuwe IAM-architectuur.
Het concept 'domein-rollen' bestaat helemaal niet meer in de nieuwe IAM-architectuur.

ZAC maakt gebruik van autorisaties op groep-niveau, bijvoorbeeld bij het toekennen van een zaak aan een groep.
Daarom is het van belang om rollen altijd toe te kennen aan groepen, en niet direct aan medewerkers.

![Keycloak group](images/keycloak_group.png)

##### Medewerkers

Een medewerker zit in één of meerdere groepen en krijgt de autorisaties die aan deze groep(en) is/zijn toegekend,
via de functionele rollen (`Realm Roles`) die aan de groep(en) zijn toegekend.

  ![Keycloak medewerker die in 1 groep zit](images/keycloak_employee_1.png)

###### Een medewerker in meerdere groepen

Indien een medewerker in meerdere groepen zit waarbij elke groep verschillende autorisaties heeft binnen verschillende domeinen, 
dan krijgt de medewerker verschillende autorisaties per domein via de groepen.

Bijvoorbeeld, als een medewerker zowel in groep A en in groep B zit, en deze groepen zijn als volgt ingericht:
- Groep A heeft de functionele rol 'Functionele rol A', en deze functionele rol heeft in de PABC de
  autorisatie-mapping: 'Applicatie rol X' in 'Domein 1'.
- Groep B heeft de functionele rol 'Functionele rol B', en deze functionele rol heeft in de PABC de
  autorisatie-mapping: 'Applicatie rol Y' in 'Domein 2'.

In dit geval krijgt de medewerker de applicatie rol 'Applicatie rol X' voor het domein 'Domein 1',
en de applicatie rol 'Applicatie rol Y' voor het domein 'Domein 2'.

Indien een medewerker in meerdere groepen zit waarbij elke groep verschillende autorisaties heeft binnen één en hetzelfde domein, 
dan worden deze autorisaties samengevoegd binnen dat domein.

Bijvoorbeeld, als een medewerker zowel in groep A en in groep B zit, en deze groepen zijn als volgt ingericht:
- Groep A heeft de functionele rol 'Functionele rol A', en deze functionele rol heeft in de PABC de 
autorisatie-mapping: 'Applicatie rol X' in 'Domein 1'.
- Groep B heeft de functionele rol 'Functionele rol B', en deze functionele rol heeft in de PABC de 
autorisatie-mapping: 'Applicatie rol Y' in 'Domein 1'.

In dit geval krijgt de medewerker beide applicatierollen 'Applicatie rol X' en 'Applicatie rol Y' voor het domein 'Domein 1'.

![Keycloak medewerker die in 2 groepen zit](images/keycloak_employee_2.png)

#### PABC

De PABC wordt gebruikt voor het beheer van zogenaamde 'autorisatie-koppelingen'. 
ZAC gebruikt deze autorisatie-koppelingen voor het autoriseren groepen en medewerkers.

##### Beheer - beheer van de lijsten

Voordat de autorisatie-koppelingen kunnen worden beheerd, moeten een aantal lijsten in de PABC worden ingericht.

###### Applicatierollen

Applicatierollen zijn laag-niveau applicatie-specifieke rollen.
Ze worden gedefinieerd door de specifieke applicatie (in dit geval ZAC) en kunnen niet worden aangepast.
Ze moeten ook geconfigureerd worden in de PABC voor de ZAC-applicatie.

ZAC kent op dit moment de volgende applicatierollen:
* `raadpleger`
* `behandelaar`
* `coordinator`
* `recordmanager`
* `beheerder`
* `brp_zoeken`
* `zaakspecifiek_geautoriseerd`

De applicatierollen `brp_zoeken` en `zaakspecifiek_geautoriseerd` geven geen toegang tot ZAC zonder (minstens) één van de andere basis applicatierollen.
Zie de secties [BRP-autorisatie](#brp-autorisatie) en [Zaakspecifieke autorisatie](#zaakspecifieke-autorisatie).

De PABC wordt gebruikt om functionele rollen te autoriseren door vanuit functionele rollen koppelingen
te maken naar combinaties van entiteitstypes (zoals zaaktypen) en applicatierollen.

  ![PABC applicatierollen](images/pabc_applicatierollen.png)

###### Domeinen

Domeinen zijn in de nieuwe IAM-architectuur een nieuw en geheel ander concept dan in de oude IAM-architectuur.
Domeinen worden uitsluitend in de PABC beheerd en zijn simpelweg verzamelingen van entiteitstypes (zoals zaaktypen of gemeenten).

Autorisaties worden in de PABC beheerd op het niveau van domeinen, waardoor het mogelijk is om eenvoudig een hele verzameling
van entiteitstypes (zoals zaaktypes of gemeenten) te autoriseren.

  ![PABC domeinen](images/pabc_domeinen.png)

###### Functionele rollen

De functionele rollen waarop geautoriseerd moet worden moeten in de PABC worden ingericht.
De namen van deze functionele rollen moet exact overeen komen met `Realm Roles` in Keycloak.

  ![PABC functionele rollen](images/pabc_functionele_rollen.png)

###### Applicaties

De ZAC-applicatie moet worden ingericht in de PABC.
Voor ZAC moet dit zijn: `zaakafhandelcomponent`.

  ![PABC applicaties](images/pabc_applicaties.png)

###### Entiteitstypes

Dit zijn de zaaktypes en de gemeenten waarop geautoriseerd moet worden.
ZAC gebruikt gemeenten alleen voor het zoeken in het BRP. Zie sectie [BRP-autorisatie](#brp-autorisatie).

  ![PABC entiteitstypes](images/pabc_entiteitstypes.png)

Elk zaaktype heeft de volgende velden:
- `Entiteitstype`: dit moet `ZAAKTYPE` zijn (in hoofdletters).
- `Entiteitstype ID`: de waarde van het `Omschrijving` veld van het zaaktype in het zaakregister (zoals Open Zaak)
- `Entiteitstype naam`: gelijk aan het `Entiteitstype ID` veld. Dit veld wordt niet gebruikt door ZAC, maar is verplicht in de PABC.
- `Entiteitstype URL`: leeg laten. Dit veld wordt niet gebruikt door ZAC.

  ![PABC entiteitstype velden voor zaaktype](images/pabc_entiteitstype_velden.png)


Elke gemeente heeft de volgende velden:
- `Entiteitstype`: dit moet `GEMEENTE` zijn (in hoofdletters).
- `Entiteitstype ID`: de viercijferige code van de gemeente zoals deze in het BRP gehanteerd wordt. 
- `Entiteitstype naam`: De naam van de gemeente. Dit veld wordt getoond in ZAC in de dropdownlijst van gemeenten waaruit gekozen moet worden als een medewerker alleen binnengemeentelijk mag zoeken in het BRP.
- `Entiteitstype URL`: leeg laten. Dit veld wordt niet gebruikt door ZAC.

  ![PABC entiteitstype velden voor gemeente](images/pabc_entiteitstype_velden_gemeente.png)

##### Dashboard - beheer van de domeinen en autorisatie-koppelingen

###### Domeinen

Een domein is een verzameling van entiteitstypes (zoals zaaktypes of gemeenten), en vormen het 
abstractieniveau waarop geautoriseerd wordt.

  ![PABC dashboard domeinen](images/pabc_dashboard_domeinen.png)

###### Autorisatie-koppelingen (middels functionele rollen)

Autorisatie-koppelingen zijn de combinaties van applicatie rollen en domeinen die zijn 
gekoppeld aan een functionele rol.
Hiermee wordt geregeld welke applicatierol(len) een functionele rol heeft binnen welk domein.

Verreweg de meeste autorisatie-koppelingen zijn van het type `entiteitstype van een specifiek domein`. 
Hiermee wordt een functionele rol gekoppeld aan applicatierollen voor een specifiek domein.

  ![PABC autorisatie-koppeling voor een specifiek domein](images/pabc_autorisatie_koppeling_1.png)

  ![PABC autorisatie-koppelingen 1](images/pabc_autorisatie_koppelingen_1.png)

  ![PABC autorisatie-koppelingen 2](images/pabc_autorisatie_koppelingen_2.png)

Voor (functioneel) beheerders in ZAC geldt dat ze toegang moeten hebben tot alle entiteitstypes (zoals zaaktypes) in alle domeinen. 
Dit is bijvoorbeeld nodig voor het inrichten van zaakafhandelparameters waar je moet kunnen kiezen uit alle 
(in de PABC beschikbaar gemaakte) zaaktypen.
In dit geval kan er gekozen worden voor het type `Alle entiteitstypes`.

  ![PABC autorisatie-koppeling voor alle entiteitstypes](images/pabc_autorisatie_koppeling_2.png)

  ![PABC autorisatie-koppelingen 3](images/pabc_autorisatie_koppelingen_3.png)

Het derde type autorisatie-koppeling, `Geen enkel entiteitstype`, is bedoeld voor rollen waar entiteitstypes niet voor van toepassing zijn.
ZAC gebruikt dit type alleen voor de applicatierol `brp_zoeken`. Zie sectie [BRP-autorisatie](#brp-autorisatie).

### BRP-autorisatie

ZAC zoekt en toont personen uit de Basisregistratie Personen (BRP).
Deze sectie beschrijft wie dat mag, en welke gegevens ZAC aan het BRP meestuurt.

Twee lagen bepalen wat een medewerker in het BRP kan doen:

| Laag                          | Vraag                                                                   | Waar ingericht                                                      | Door wie                                        |
|-------------------------------|-------------------------------------------------------------------------|---------------------------------------------------------------------|-------------------------------------------------|
| ZAC-autorisatie               | Welke medewerker mag personen zoeken, en in welke gemeenten?            | Keycloak en de PABC                                                 | Functioneel beheerder                           |
| Doelbinding en protocollering | Met welk doel vraagt ZAC gegevens op, en hoe legt het BRP de vraag vast? | Omgevingsvariabelen van ZAC, zaakafhandelparameters en referentietabellen | Technisch beheerder en functioneel beheerder |

#### De applicatierol `brp_zoeken`

De applicatierol `brp_zoeken` geeft een medewerker het recht om personen te zoeken in het BRP.
De rol werkt los van de zaaktype-autorisaties. Een medewerker kan dus `behandelaar` zijn zonder `brp_zoeken`, en omgekeerd.

Met de rol `brp_zoeken` ziet de medewerker:
- de knop 'Persoon zoeken' in de zoekbalk
- het tabblad 'Persoon zoeken' bij het toevoegen van een initiator of een betrokkene aan een zaak

Zonder de rol `brp_zoeken` ziet de medewerker deze functies niet.
ZAC controleert de rol ook bij elke zoekopdracht. Een zoekopdracht zonder de juiste autorisatie weigert ZAC.

De rol `brp_zoeken` is niet nodig om de gegevens te tonen van een persoon die al aan een zaak gekoppeld is.
De zaaktype-autorisaties bepalen of de medewerker die zaak mag zien.

De rol `brp_zoeken` geldt alleen voor personen in het BRP. De rol geldt niet voor bedrijven in het Handelsregister van de KVK.
Voor het zoeken van bedrijven is geen applicatierol nodig. Elke medewerker ziet de knop 'Bedrijf zoeken' in de zoekbalk.
Of een medewerker een bedrijf als initiator of betrokkene aan een zaak mag koppelen, bepalen de zaaktype-autorisaties
en de schakelaar 'KvK (bedrijfsgegevens) koppelen'. Zie sectie [Landelijke registratie koppelingen](#landelijke-registratie-koppelingen).

ZAC kent twee vormen van de rol `brp_zoeken`:

| Vorm                      | Wat de medewerker mag                                                              | Type autorisatie-koppeling in de PABC                                   |
|---------------------------|------------------------------------------------------------------------------------|-------------------------------------------------------------------------|
| Landelijk zoeken          | Personen zoeken in het hele BRP, ongeacht de gemeente van inschrijving              | `Geen enkel entiteitstype`                                              |
| Binnengemeentelijk zoeken | Alleen personen zoeken die ingeschreven zijn in één of meer opgegeven gemeenten     | `Entiteitstype van een specifiek domein`, met een domein van gemeenten |

ZAC negeert de rol `brp_zoeken` in een domein met zaaktypes. Zo'n autorisatie-koppeling geeft geen recht om te zoeken.
ZAC negeert ook alle andere applicatierollen in een domein met gemeenten.

Geef een medewerker één van de twee vormen, niet allebei.
Met beide vormen mag de medewerker landelijk zoeken, maar toont het zoekscherm bij sommige zoekopdrachten alleen de eigen gemeenten.

#### Landelijk zoeken inrichten

Voorwaarde: de functionele rol bestaat in Keycloak en in de PABC. Zie sectie [Functionele rollen](#functionele-rollen).

1. Open het dashboard van de PABC.
2. Kies de functionele rol die landelijk mag zoeken.
3. Voeg een autorisatie-koppeling toe van het type `Geen enkel entiteitstype`.
4. Kies de applicatierol `brp_zoeken` van de applicatie `zaakafhandelcomponent`.
5. Sla de autorisatie-koppeling op.
6. Ken in Keycloak de functionele rol toe aan de groepen van de medewerkers.

  ![PABC autorisatie-koppelingen BRP geen enkel entiteitstype](images/pabc_autorisatie_koppelingen_brp_geen_enkel_entiteitstype.png)

#### Binnengemeentelijk zoeken inrichten

Voor binnengemeentelijk zoeken richt u in de PABC drie dingen in: de gemeenten, een domein en een autorisatie-koppeling.

Voorwaarde: de functionele rol bestaat in Keycloak en in de PABC. Zie sectie [Functionele rollen](#functionele-rollen).

Voeg de gemeenten toe als entiteitstype:

1. Open in de PABC de lijst met entiteitstypes.
2. Voeg per gemeente een entiteitstype toe.
3. Vul in het veld `Entiteitstype` de waarde `GEMEENTE` in, in hoofdletters.
4. Vul in het veld `Entiteitstype ID` de viercijferige gemeentecode van het BRP in, met voorloopnullen. Bijvoorbeeld: `0626` voor Voorschoten.
5. Vul in het veld `Entiteitstype naam` de naam van de gemeente in. ZAC toont deze naam in de keuzelijst van gemeenten.
6. Laat het veld `Entiteitstype URL` leeg.

  ![PABC entiteitstype velden voor gemeente](images/pabc_entiteitstype_velden_gemeente.png)

Maak een domein met de gemeenten:

1. Maak in de PABC een domein. Bijvoorbeeld: `brp_binnengemeentelijk_leiden`.
2. Voeg de gemeenten toe aan het domein. Bijvoorbeeld: Leidschendam-Voorburg (`1916`) en Voorschoten (`0626`).
3. Voeg geen zaaktypes toe aan dit domein. Een domein met alleen gemeenten maakt de autorisaties beter leesbaar.

Maak de autorisatie-koppeling:

1. Open het dashboard van de PABC.
2. Kies de functionele rol die binnengemeentelijk mag zoeken.
3. Voeg een autorisatie-koppeling toe van het type `Entiteitstype van een specifiek domein`.
4. Kies het domein met de gemeenten.
5. Kies de applicatierol `brp_zoeken` van de applicatie `zaakafhandelcomponent`.
6. Sla de autorisatie-koppeling op.
7. Ken in Keycloak de functionele rol toe aan de groepen van de medewerkers.

Een medewerker kan via meerdere groepen meerdere domeinen met gemeenten krijgen. ZAC voegt de gemeenten van alle domeinen samen.

#### Wat de medewerker ziet

ZAC leest de autorisaties van een medewerker uit de PABC als de medewerker zich aanmeldt.
Een wijziging in Keycloak of de PABC werkt pas nadat de medewerker zich afmeldt en opnieuw aanmeldt.

Het BRP ondersteunt vijf zoekopdrachten.
Bij sommige zoekopdrachten is de gemeente van inschrijving verplicht:

| Zoekopdracht                                                          | Landelijk zoeken         | Binnengemeentelijk zoeken |
|-----------------------------------------------------------------------|--------------------------|---------------------------|
| BSN                                                                   | Gemeente niet mogelijk   | Gemeente verplicht        |
| Geslachtsnaam en geboortedatum (voornamen en voorvoegsel optioneel)   | Gemeente niet mogelijk   | Gemeente verplicht        |
| Geslachtsnaam en voornamen (voorvoegsel optioneel)                    | Gemeente verplicht       | Gemeente verplicht        |
| Postcode en huisnummer                                                | Gemeente niet mogelijk   | Gemeente verplicht        |
| Straat en huisnummer                                                  | Gemeente verplicht       | Gemeente verplicht        |

Bij landelijk zoeken typt de medewerker de gemeentecode zelf in.
De knop 'Mijn gemeentecode' vult de gemeentecode van de eigen gemeente in. De technisch beheerder stelt deze code in met de omgevingsvariabele `GEMEENTE_CODE`.

Bij binnengemeentelijk zoeken kiest de medewerker de gemeente uit een keuzelijst.
De keuzelijst toont alleen de gemeenten waarvoor de medewerker geautoriseerd is.
Heeft de medewerker maar één gemeente, dan vult ZAC die gemeente zelf in.

Bij binnengemeentelijk zoeken vindt ZAC alleen personen die ingeschreven zijn in de gekozen gemeente.
Dat geldt ook voor zoeken op BSN. Een persoon die in een andere gemeente ingeschreven is, vindt ZAC niet.

#### Doelbinding en protocollering

De BRP-proxy van de BRP-leverancier controleert elke vraag van ZAC en legt die vast. Dit heet protocollering.
Voorbeelden van BRP-leveranciers zijn iConnect (PinkRoccade), 2Secure en eServices.

Voor de protocollering stuurt ZAC bij elke vraag deze gegevens mee:
- de medewerker die de vraag stelt
- de doelbinding: het doel van de vraag
- de verwerkingregisterwaarde: de verwerking in het register van verwerkingen van de gemeente
- de naam van de applicatie, bijvoorbeeld `ZAC`
- het OIN van de gemeente

De technisch beheerder stelt de protocollering in met omgevingsvariabelen van ZAC.
Zie de [BRP protocollering configuration](../brp-guide/README.md) (alleen in het Engels) voor de variabelen per BRP-leverancier.

ZAC kent drie waarden voor de doelbinding en de verwerking:

| Waarde in de zaakafhandelparameters | Referentietabel                  | ZAC gebruikt de waarde bij                                     |
|-------------------------------------|----------------------------------|----------------------------------------------------------------|
| Zoekwaarde                          | BRP_DOELBINDING_ZOEK_WAARDE      | zoeken van personen op naam, geboortedatum of adres            |
| Raadpleegwaarde                     | BRP_DOELBINDING_RAADPLEEG_WAARDE | opvragen van één persoon met een BSN, ook bij zoeken op BSN    |
| Verwerkingregisterwaarde            | BRP_VERWERKINGSREGISTER_WAARDE   | elke vraag                                                     |

Bij sommige BRP-leveranciers verschilt de doelbinding per zaaktype.
Dan zet de technisch beheerder de omgevingsvariabele `BRP_DOELBINDING_PER_ZAAKTYPE` op `true`.
Daarna kiest de functioneel beheerder de drie waarden per zaaktype. Zie sectie [Landelijke registratie koppelingen](#landelijke-registratie-koppelingen).

In deze gevallen gebruikt ZAC de standaardwaarden uit de omgevingsvariabelen:
- De doelbinding per zaaktype staat uit.
- Het zaaktype heeft geen waarde.
- De vraag hoort niet bij een zaak. Bijvoorbeeld: de medewerker zoekt een persoon via de zoekbalk.

Richt de drie referentietabellen als volgt in:

1. Vraag de geldige waarden op bij de BRP-leverancier. Bijvoorbeeld: `BRPACT-ZoekenAlgemeen` of `BRPACT-Totaal`.
2. Open in de beheerinstellingen de referentietabellen.
3. Voeg de waarden toe aan de juiste referentietabel. Gebruik alleen ASCII-tekens, dus geen letters als 'ë' of 'é'.
4. Verwijder de standaardwaarden die de BRP-leverancier niet kent.
5. Open de inrichtingscheck en controleer dat er geen melding 'Onjuiste BRP-headerwaarde' is.

> Let op! ZAC stuurt de waarden mee in HTTP-headers. Een header mag alleen ASCII-tekens bevatten.

#### Problemen oplossen

| Probleem                                                                    | Mogelijke oorzaak                                                                                                         |
|-----------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------|
| De medewerker ziet de knop 'Persoon zoeken' niet.                           | De medewerker heeft geen autorisatie-koppeling met `brp_zoeken`, of meldde zich niet opnieuw aan na de wijziging.           |
| De medewerker moet binnengemeentelijk zoeken, maar ziet geen keuzelijst.    | Het veld `Entiteitstype` is niet `GEMEENTE`, of de autorisatie-koppeling heeft niet de applicatierol `brp_zoeken`.         |
| ZAC vindt een persoon niet bij zoeken op BSN.                               | De medewerker zoekt binnengemeentelijk en de persoon is ingeschreven in een andere gemeente.                               |
| De inrichtingscheck toont 'Onjuiste BRP-headerwaarde'.                      | Een van de drie BRP-referentietabellen is leeg, of een waarde bevat een teken dat geen ASCII-teken is.                     |
| De zaakafhandelparameters tonen geen keuzes voor de doelbinding.            | De doelbinding per zaaktype staat uit, of 'Basisregistratie personen (persoonsgegevens) koppelen' staat uit bij het zaaktype. |

### Zaakspecifieke autorisatie

Een behandelaar kan een zaak zaakspecifiek autoriseren.
Alleen een beperkte groep medewerkers heeft toegang tot een zaakspecifiek geautoriseerde zaak.
Andere medewerkers met een applicatierol voor het zaaktype hebben geen toegang.
Gebruik dit bijvoorbeeld voor een zaak met gevoelige informatie.
De gebruikershandleiding beschrijft hoe een medewerker een zaak zaakspecifiek autoriseert.
Deze sectie beschrijft wat een beheerder moet inrichten.

De inrichting heeft twee delen:

| Deel                          | Wat wordt ingericht                                                                                          | Verplicht?                                                                                                  |
|-------------------------------|--------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------|
| Zaaktypecatalogus (Open Zaak) | De zaakeigenschap `ZAAK_GEAUTORISEERD` en het roltype 'Zaakspecifiek geautoriseerde medewerker' per zaaktype | Ja. Zonder dit deel kan niemand een zaak van het zaaktype zaakspecifiek autoriseren.                        |
| PABC (en alleen soms Keycloak) | Welke functionele rollen de applicatierol `zaakspecifiek_geautoriseerd` hebben, en voor welke zaaktypen     | Nee. Alleen nodig als een vaste groep alle zaakspecifiek geautoriseerde zaken van een zaaktype moet zien.   |

Keycloak is alleen nodig als de medewerkers die toegang moeten krijgen nog geen eigen functionele rol hebben.
Zie [Voorbeelden](#voorbeelden).

#### Wie heeft toegang tot een zaakspecifiek geautoriseerde zaak

Een medewerker heeft toegang tot een zaakspecifiek geautoriseerde zaak als minimaal één van deze voorwaarden geldt:

1. De medewerker heeft de applicatierol `zaakspecifiek_geautoriseerd` voor het zaaktype van de zaak.
   Deze medewerker heeft toegang tot alle zaakspecifiek geautoriseerde zaken van dat zaaktype.
2. De medewerker is de huidige behandelaar van de zaak.
3. De medewerker heeft op de zaak de rol 'Zaakspecifiek geautoriseerde medewerker'.
   ZAC geeft deze rol aan de vorige behandelaar als een zaakspecifiek geautoriseerde zaak een andere behandelaar krijgt.
   ZAC geeft deze rol ook aan een medewerker die door een medewerker met bewerkrechten handmatig aan de zaak is toegevoegd.
   De toegevoegde medewerker komt uit een groep met de applicatierol `behandelaar` voor het zaaktype.
   ZAC geeft deze rol ook aan een medewerker die een taak van de zaak toegekend krijgt, tenzij die medewerker de huidige behandelaar is of deze rol al heeft.
   Dat geldt ook voor de taakbehandelaar van een open taak op het moment dat de zaak zaakspecifiek geautoriseerd wordt.
   Een medewerker die deze rol als taakbehandelaar kreeg, houdt de rol ook na het vrijgeven of afronden van de taak, of als de taak een andere taakbehandelaar krijgt.

De voorwaarden 2 en 3 gelden alleen voor die ene zaak, niet voor andere zaakspecifiek geautoriseerde zaken van hetzelfde zaaktype.

De toegang geeft zelf geen rechten.
De medewerker heeft altijd ook een basis-applicatierol voor het zaaktype nodig: `raadpleger`, `behandelaar`, `coordinator`, `recordmanager` of `beheerder`.
De rechten van die basisrol gelden dan ook voor de zaakspecifiek geautoriseerde zaak.
Bijvoorbeeld: een medewerker met `raadpleger` en `zaakspecifiek_geautoriseerd` mag de zaak raadplegen, maar niet wijzigen.

De toegang geldt ook voor de taken en documenten van de zaak, en voor de werklijsten en de zoekresultaten.
Een medewerker zonder toegang ziet de zaak, de taken en de documenten van de zaak nergens in ZAC.

> Let op! Ook een `beheerder` of `recordmanager` heeft de applicatierol `zaakspecifiek_geautoriseerd` nodig om zaakspecifiek geautoriseerde zaken te zien.

#### Zaaktypecatalogus inrichten

Een zaaktype is zaakspecifiek autoriseerbaar als het zaaktype in de zaaktypecatalogus beide onderdelen heeft:

- Een eigenschap met de naam `ZAAK_GEAUTORISEERD`.
  ZAC slaat bij een zaakspecifiek geautoriseerde zaak de waarde `true` op in deze zaakeigenschap.
  Gebruik als formaat `tekst`, met lengte 5 en de waardenverzameling `true` en `false`.
- Een roltype met deze eigenschappen:
  - Omschrijving: exact `Zaakspecifiek geautoriseerde medewerker`
  - Omschrijving generiek: `Behandelaar`

Om in Open Zaak het `ZAAK_GEAUTORISEERD` eigenschap te kunnen zetten op een zaak, moet er eerst een 'eigenschap specificatie' worden aangemaakt in de zaaktypecatalogus:

![Open Zaak - 'ZAAK_GEAUTORISEERD' eigenschap specificatie](images/open-zaak-boolean-eigenschap-specificatie.png)

Vervolgens moet er in Open Zaak voor zaaktypes die zaakspecifiek geautoriseerd moeten kunnen worden, een zaaktype eigenschap met eigenschapsnaam `ZAAK_GEAUTORISEERD` worden toegevoegd. 
Deze moet gelinkt worden aan de eerder aangemaakte eigenschap specificatie. 
Gebruik als definitie: `Zaakspecifiek geautoriseerd` en als toelichting: `Bepaalt of een zaak zaakspecifiek geautoriseerd is.`

![Open Zaak - 'ZAAK_GEAUTORISEERD' zaaktype eigenschap](images/open-zaak-zaak-geautoriseerd-zaaktype-eigenschap.png)

In Open Zaak ziet het `Zaakspecifiek geautoriseerde medewerker` roltype er als volgt uit:

![Open Zaak - 'Zaakspecifiek geautoriseerde medewerker' roltype](images/open-zaak-zaakspecifiek-roltype.png)

ZAC gebruikt het roltype voor de medewerkers die toegang houden tot de zaak, zoals de vorige behandelaar.
Medewerkers met dit roltype verschijnen niet in het tabblad 'Betrokkenen' van de zaak, en een medewerker kan ze daar niet ontkoppelen.

ZAC haalt de gewijzigde gegevens op zodra Open Zaak een notificatie over het gewijzigde zaaktype stuurt.
Wil je de gegevens direct ophalen, open dan als functioneel beheerder `https://<zac-host>/rest/admin/util/cache/ztc/clear` in de browser.

In de zaakafhandelparameters van het zaaktype toont het veld 'Zaakspecifiek autoriseerbaar' of het zaaktype zaakspecifiek autoriseerbaar is ('Ja' of 'Nee').
De beheerder kan dit veld niet wijzigen. ZAC bepaalt de waarde uit de zaaktypecatalogus.

![Zaakafhandelparameters zaakspecifiek autoriseerbaar](images/zaps_zaakspecifiek_autoriseerbaar.png)

##### Waarschuwing in de inrichtingscheck

Als het zaaktype maar één van de twee onderdelen heeft, dan toont de [inrichtingscheck](#zaaktype-inrichtingscheck) een waarschuwing.
Het zaaktype blijft bruikbaar, maar de zaakspecifieke autorisatie werkt niet volledig:

| Ontbreekt                                          | Gevolg                                                                                                   |
|----------------------------------------------------|----------------------------------------------------------------------------------------------------------|
| Roltype 'Zaakspecifiek geautoriseerde medewerker'  | Een medewerker kan een zaakspecifiek geautoriseerde zaak niet aan een andere behandelaar overdragen, en kan een taak van zo'n zaak niet aan een medewerker toekennen. |
| Eigenschap `ZAAK_GEAUTORISEERD`                    | Een medewerker kan zaken van dit zaaktype niet zaakspecifiek autoriseren.                                |

![Inrichtingscheck waarschuwing zaakspecifieke autorisatie](images/inrichtingscheck_zaakspecifieke_autorisatie.png)

#### PABC inrichten

Richt deze stap eenmalig in:

1. Voeg in de PABC de applicatierol `zaakspecifiek_geautoriseerd` toe aan de applicatie `zaakafhandelcomponent`, als deze nog niet bestaat.
   Zie sectie [Applicatierollen](#applicatierollen).

Richt daarna deze stappen in voor elke groep medewerkers die alle zaakspecifiek geautoriseerde zaken van een zaaktype moet zien:

1. Open het dashboard van de PABC.
2. Kies de functionele rol van de groep.
3. Voeg de applicatierol `zaakspecifiek_geautoriseerd` toe aan de autorisatie-koppeling voor het domein met de zaaktypen.
   Gebruik hetzelfde domein als de basis-applicatierol van de groep.
4. Sla de autorisatie-koppeling op.

Gebruik zo veel mogelijk een functionele rol die al bestaat. Dan hoeft u niets in Keycloak te wijzigen.
Maak alleen een nieuwe functionele rol als de medewerkers die toegang moeten krijgen nog geen functionele rol hebben die past.
Zie [Voorbeeld 3](#voorbeeld-3-een-aparte-groep-ziet-alle-zaakspecifiek-geautoriseerde-zaken).

Een medewerker moet zich opnieuw aanmelden in ZAC na een wijziging in de PABC of in Keycloak.

> Let op! Een medewerker die alleen de applicatierol `zaakspecifiek_geautoriseerd` heeft, en geen basis-applicatierol, kan zich niet aanmelden in ZAC.

#### Voorbeelden

De voorbeelden gebruiken het domein 'Vergunningen' met het zaaktype 'Omgevingsvergunning'.
Het zaaktype is zaakspecifiek autoriseerbaar. Zie sectie [Zaaktypecatalogus inrichten](#zaaktypecatalogus-inrichten).
In Keycloak en de PABC bestaan al deze functionele rollen:

| Functionele rol            | Groep in Keycloak        | Autorisatie-koppeling in de PABC            |
|----------------------------|--------------------------|---------------------------------------------|
| `behandelaar_vergunningen` | Team Vergunningen        | `behandelaar` in het domein 'Vergunningen'  |
| `coordinator_vergunningen` | Teamleiders Vergunningen | `coordinator` in het domein 'Vergunningen'  |
| `beheerder_zac`            | Functioneel beheer       | `beheerder` voor `Alle entiteitstypes`      |

| Voorbeeld                                                                                                   | Zaaktypecatalogus | PABC | Keycloak |
|-------------------------------------------------------------------------------------------------------------|-------------------|------|----------|
| [1. Alleen de behandelaar en gekozen collega's](#voorbeeld-1-alleen-de-behandelaar-en-gekozen-collegas)     | Ja                | Nee  | Nee      |
| [2. De teamleiders zien alles](#voorbeeld-2-de-teamleiders-zien-alle-zaakspecifiek-geautoriseerde-zaken)     | Ja                | Ja   | Nee      |
| [3. Een aparte groep ziet alles](#voorbeeld-3-een-aparte-groep-ziet-alle-zaakspecifiek-geautoriseerde-zaken) | Ja                | Ja   | Ja       |
| [4. De functioneel beheerder ziet alles](#voorbeeld-4-de-functioneel-beheerder-ziet-alle-zaakspecifiek-geautoriseerde-zaken) | Ja | Ja | Nee |

##### Voorbeeld 1: alleen de behandelaar en gekozen collega's

Een behandelaar van Team Vergunningen krijgt een zaak over een collega van de gemeente.
De behandelaar autoriseert de zaak zaakspecifiek.
Daarna ziet alleen de behandelaar de zaak. De andere medewerkers van Team Vergunningen zien de zaak niet meer.
De behandelaar voegt een collega aan de zaak toe, of kent de zaak toe aan een andere behandelaar.
Die collega en de vorige behandelaar houden toegang tot deze ene zaak.

Inrichting: alleen de zaaktypecatalogus. Niets in de PABC, niets in Keycloak.

##### Voorbeeld 2: de teamleiders zien alle zaakspecifiek geautoriseerde zaken

De teamleiders van Vergunningen moeten alle zaakspecifiek geautoriseerde zaken van hun domein zien en verdelen.
De groep Teamleiders Vergunningen heeft al de functionele rol `coordinator_vergunningen`.

Inrichting:
- PABC: voeg de applicatierol `zaakspecifiek_geautoriseerd` toe aan de autorisatie-koppeling van `coordinator_vergunningen` voor het domein 'Vergunningen'.
- Keycloak: niets.

De teamleiders zien nu alle zaakspecifiek geautoriseerde zaken van het domein 'Vergunningen', met de rechten van `coordinator`.

##### Voorbeeld 3: een aparte groep ziet alle zaakspecifiek geautoriseerde zaken

De medewerkers van het team Integriteit moeten alle zaakspecifiek geautoriseerde zaken van het domein 'Vergunningen' raadplegen.
Ze hebben nog geen functionele rol voor het domein 'Vergunningen'.

Inrichting:
- Keycloak: maak de functionele rol `integriteit_vergunningen` aan. Ken de functionele rol toe aan de groep Integriteit.
- PABC: voeg de functionele rol `integriteit_vergunningen` toe. Maak een autorisatie-koppeling met de applicatierollen `raadpleger` en `zaakspecifiek_geautoriseerd` voor het domein 'Vergunningen'.

De medewerkers van Integriteit zien nu alle zaakspecifiek geautoriseerde zaken van het domein 'Vergunningen'. Ze mogen deze zaken alleen raadplegen.
Door de rol `raadpleger` zien ze ook de andere zaken van het domein.

##### Voorbeeld 4: de functioneel beheerder ziet alle zaakspecifiek geautoriseerde zaken

Een functioneel beheerder met de rol `beheerder` ziet zaakspecifiek geautoriseerde zaken niet automatisch.

Inrichting:
- PABC: voeg de applicatierol `zaakspecifiek_geautoriseerd` toe aan de autorisatie-koppeling van `beheerder_zac`.
- Keycloak: niets.

Doe dit alleen als de beheerder de inhoud van deze zaken echt moet zien.

#### Problemen oplossen

| Probleem                                                                                   | Mogelijke oorzaak                                                                                                                  |
|--------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------|
| De medewerker ziet het vinkje 'Zaak zaakspecifiek autoriseren' niet.                        | Het zaaktype heeft niet zowel de eigenschap `ZAAK_GEAUTORISEERD` als het roltype 'Zaakspecifiek geautoriseerde medewerker', of Open Zaak heeft nog geen notificatie over het gewijzigde zaaktype gestuurd. |
| De medewerker kan een zaak niet aan een andere behandelaar overdragen.                     | Het roltype 'Zaakspecifiek geautoriseerde medewerker' ontbreekt in de catalogus van het zaaktype.                                  |
| De medewerker kan een taak niet aan een medewerker toekennen, of taken verdelen slaat een taak over. | Het roltype 'Zaakspecifiek geautoriseerde medewerker' ontbreekt in de catalogus van het zaaktype.                       |
| Een medewerker met de applicatierol `zaakspecifiek_geautoriseerd` ziet de zaak niet.        | De medewerker heeft geen basis-applicatierol voor het zaaktype, de koppeling geldt voor een ander domein, of de medewerker meldde zich niet opnieuw aan na de wijziging. |

### Migratie van de oude naar de nieuwe IAM-architectuur

Om te migreren van de oude naar de nieuwe IAM-architectuur, moeten de volgende stappen worden doorlopen:

#### Keycloak

- Applicatierollen: deze moeten worden verwijderd. In de nieuwe IAM-architectuur bestaan applicatierollen niet meer in Keycloak.
- Domein-rollen: deze moeten worden verwijderd. Domein-rollen bestaan niet meer in de nieuwe IAM-architectuur.
- Functionele rollen (`Realm Roles` in Keycloak): deze moeten worden ingericht. Functionele rollen bestaan niet in de oude IAM-architectuur.
- Groepen: groepen uit de oude IAM-architectuur kunnen in principe worden gebruikt voor de nieuwe IAM-architectuur. 
Wel is het zo dat groepen in de nieuwe IAM-architectuur functionele rollen bevatten, terwijl ze in de oude
IAM-architectuur applicatierollen en domein-rollen bevatten.
Daarom is het, indien mogelijk, aan te bevelen om te starten met nieuwe groepen voor de nieuwe IAM-architectuur.

#### PABC

Aangezien de PABC niet bestaat in de oude IAM-architectuur moet deze ingericht worden volgens de instructies hierboven
beschreven.

#### ZAC

De `Domein` referentietabel in ZAC wordt niet meer gebruikt.
Deze zal in de toekomst worden verwijderd.

De nieuwe IAM-architectuur kent ook geen koppeling meer van de zaakafhandelparameters naar een domein.
Het `Domein` veld in de zaakafhandelparameters is er daarom ook niet meer in de nieuwe IAM-architectuur.

### Groepen

Groepen van medewerkers worden beheerd in Keycloak. 
In ZAC worden deze groepen, met behulp van de PABC, vervolgens gebruikt om bijvoorbeeld zaken en taken aan toe te wijzen.
Dit gebeurt via zogenaamde groep-autorisaties op zaaktypes. Zie eerdere secties in dit document voor specifieke details.

#### Beheer van groepen

Het beheer van groepen, het toekennen van rollen aan groepen en het toekennen van medewerkers aan groepen vindt plaats in Keycloak.

In Keycloak is het ook mogelijk om 'subgroepen' aan te maken, oftewel groepen binnen groepen.
Dergelijke subgroepen worden niet ondersteund.

> Let op! Als er data (zoals een zaak) aan een groep is gekoppeld dan kan deze groep niet meer hernoemd of verwijderd worden. Dit koppelen gebeurt namelijk op basis van de groepsnaam.
> Wordt de groepsnaam toch aangepast, dan zal de betreffende data niet meer gekoppeld zijn aan deze groep, en zal de ZGW API blijven uitgaan van de oude, niet meer bestaande, groepsnaam. 
> Hier wordt geen foutmelding van getoond. 

## Zaakdata bekijken

Bij een zaak die zaakdata bevat (variabelen uit het onderliggende proces of de zaakbehandeling) is in het zaakmenu de actie *Zaakdata* beschikbaar waarmee deze gegevens ingezien kunnen worden. De velden zijn alleen-lezen; met het kopieer-icoon naast een veld kan de naam ervan gekopieerd worden.

>Deze actie is alleen zichtbaar voor medewerkers met de rol `beheerder`, en alleen als er zaakdata aanwezig is.

Zolang het onderliggende proces of de zaakbehandeling nog actief is, heet deze actie ‘Zaakdata’. Is het proces of de zaakbehandeling afgerond, dan heet de actie ‘Zaakdata archief’ en wordt bovenaan het geopende paneel een toelichting getoond dat de getoonde zaakdata gearchiveerd is en kan afwijken van de actuele zaakgegevens, bijvoorbeeld het communicatiekanaal.

**Stappen:**

1 In een zaak kies je actie *Zaakdata* (of *Zaakdata archief* als de onderliggende zaakbehandeling is afgerond)

2 Bekijk de zaakdata in het geopende paneel

<div style="page-break-after: always"></div>

# Inrichting zaakafhandel parameters (zaaktype)

## Inrichten van een zaaktype
Om de ZAPs te benaderen ga je door op het tandwiel-icoon te klikken naar de Beheer-instellingen. Open in het menu de ‘Zaakafhandelparameters’. Het overzicht toont de zaaktypen in pagina's van 25, zie [Werking van de zaakafhandelparameters](#werking-van-de-zaakafhandelparameters). Het is mogelijk om in dit overzicht te filteren en sorteren.

![image](images/207916618-434d6cbc-d8f1-4522-aeec-7556d11b8e27.png)

Boven de tabel staan twee schakelfilters:
- Het icoon links van de kolom Zaaktype filtert op een volledige inrichting: er is een groep en een procesmodel gekozen, en bij een CMMN-model ook het resultaat voor ‘Zaak is niet ontvankelijk’. Een rood uitroepteken betekent dat de inrichting nog niet volledig is.
- Het icoon in de kolom Geldig filtert op zaaktypeversies die vandaag geldig zijn.

Klik op een schakelfilter om te wisselen tussen ja, nee en alle. Standaard staan beide filters op ja.

Stappen:
Klik in het overzicht op het oog icoon van het zaaktype dat je wilt inrichten

Afhankelijk van het gekozen procesmodel krijg je een aantal stappen die je moet inrichten, deze worden hier behandeld.

### Procesmodel
Hier kies je het procesmodel van de zaaktypeversie: een CMMN-model of een BPMN-procesdefinitie.

![Zaakafhandelparameters procesmodel](images/zaps_cmmn.png)

Na de keuze van het procesmodel verschijnen de stappen die bij dat procesmodel horen:
- Gegevens, Zaakbeëindig gegevens en Koppelingen verschijnen bij elk procesmodel.
- Mailgegevens verschijnt bij elk CMMN-model.
- Taakgegevens verschijnt bij een CMMN-model met taken, Actiegegevens bij een CMMN-model met acties.

![Zaakafhandelparameters met een CMMN-model](images/zaps_cmmn_cmmn.png)

Zolang er nog geen zaken van deze versie zijn, kun je het procesmodel nog wijzigen, zie [Procesmodel wijzigen](#procesmodel-wijzigen).

#### Procesmodel wijzigen
Het procesmodel geldt per versie van het zaaktype. Bovenaan de stap staat daarom de geldigheid van de zaaktypeversie die je inricht. Zo zie je in stap 4 hieronder of je de nieuwe versie inricht of de huidige.

Zolang er nog geen zaken van een zaaktypeversie zijn, kun je een ander procesmodel kiezen: een ander CMMN-model, een andere BPMN-procesdefinitie, of een wissel tussen CMMN en BPMN. Is het procesmodel opgeslagen, dan staat onder het keuzeveld dat het vastligt zodra de eerste zaak van deze versie is aangemaakt. Kies je een ander CMMN-model of wissel je naar CMMN, dan richt je de taken en acties van het CMMN-model opnieuw in.

![Procesmodel nog te wijzigen](images/zaps_cmmn_bpmn.png)

Zodra er een zaak van de zaaktypeversie bestaat, ligt het procesmodel vast. De stap legt dan uit dat je voor een ander procesmodel een nieuwe versie van het zaaktype nodig hebt. Wordt er een zaak aangemaakt terwijl je de inrichting nog aan het wijzigen bent, dan wordt bij het opslaan niets opgeslagen en toont de stap het vastgelegde procesmodel. Bestaande zaken lopen verder met het procesmodel waarmee ze zijn gestart.

![Procesmodel vastgelegd](images/zaps_procesmodel_vastgelegd.png)

Een nieuwe versie van een zaaktype neemt bij publicatie de inrichting van de vorige versie over, ook het procesmodel, en is meteen te gebruiken. Om een zaaktype met zaken een ander procesmodel te geven, voorkom je dat er zaken met het oude procesmodel worden aangemaakt voordat je het nieuwe kiest:

1. Wissel je van BPMN naar CMMN, richt dan in de nieuwe versie in de zaaktypecatalogus eerst de statussen, rollen en andere onderdelen in die een CMMN-zaaktype nodig heeft. Controleer de versie na de publicatie in de [Zaaktype inrichtingscheck](#zaaktype-inrichtingscheck).
2. Heeft het zaaktype een productaanvraagtype, stop dan vóór de publicatie de intake van productaanvragen voor dit zaaktype. ZAC maakt een zaak uit een productaanvraag aan bij de nieuwste versie van het zaaktype, ook als die nog niet geldig is, en die eerste zaak legt het procesmodel vast.
3. Publiceer de nieuwe versie met een begin geldigheid in de toekomst. Geef de huidige versie als einde geldigheid dezelfde datum als de begin geldigheid van de nieuwe versie. ZAC biedt een versie aan tot de dag van haar einde geldigheid, dus zo blijft de huidige versie te gebruiken tot de nieuwe ingaat.
4. Open de nieuwe versie in de zaakafhandelparameters, kies het procesmodel en sla de inrichting op.
5. Laat de begin geldigheid ingaan en start daarna de intake van productaanvragen weer.


### Gegevens
De stap "Gegevens" is voor een CMMN-model en een BPMN-procesdefinitie gelijk. Bovenaan staan de gegevens van het zaaktype die je niet kunt wijzigen: Zaaktype, Doel, Identificatie, uuid en Zaakspecifiek autoriseerbaar (ja/nee). Daaronder staan de volgende invulvelden:

- Standaard behandelaarsgroep (v) | de groep die standaard bij zaaktoewijzing wordt ingevuld als een gebruiker de zaak aanmaakt. Als de zaak op een andere wijze wordt aangemaakt, bijvoorbeeld via een productaanvraag, dan is dit de groep waar een nieuwe zaak initieel op gezet wordt. Je kiest uit de groepen die dit zaaktype mogen behandelen. Staat een eerder gekozen groep niet meer in die lijst, bijvoorbeeld omdat de groep is gedeactiveerd, dan is het veld leeg en kies je een nieuwe groep.
- Standaard behandelaar | de behandelaar die standaard bij zaaktoewijzing wordt ingevuld als een gebruiker de zaak aanmaakt. Als de zaak op een andere wijze wordt aangemaakt, bijvoorbeeld via een productaanvraag, dan is dit de behandelaar waar een nieuwe zaak initieel op gezet wordt. Je kiest uit de medewerkers van de standaard behandelaarsgroep.
- Streefdatum waarschuwingsvenster | alleen bij een zaaktype met een servicenorm. Het aantal kalenderdagen (maximaal 31) voordat de streefdatum van de zaak wordt bereikt dat bepaalt:
  - wanneer zaken een waarschuwingsindicatie (rode driehoek) krijgen
  - wanneer de signalering ‘Mijn zaak nadert de streefdatum’ wordt verstuurd
  - wanneer een zaak in de dashboardkaart ‘Mijn binnenkort verlopende zaken’ verschijnt
- Fatale datum waarschuwingsvenster | het aantal kalenderdagen voordat de fatale datum van de zaak wordt bereikt dat bepaalt:
  - wanneer zaken een waarschuwingsindicatie (rode driehoek) krijgen
  - wanneer de signalering ‘Mijn zaak nadert de fatale datum’ wordt verstuurd
  - wanneer een zaak in de dashboardkaart ‘Mijn binnenkort verlopende zaken’ verschijnt
- Productaanvraagtype | het id van de productaanvraag zoals deze in Overige Registraties is ingericht. Deze instelling bepaalt dus voor een in Open Formulieren ingevuld formulier dat in Overige Registraties is geregistreerd van welk zaaktype door de ZAC een zaak aangemaakt moet worden. Een productaanvraagtype mag maar bij één zaaktype voorkomen.

![image](images/zaps_gegevens.png)

### Taakgegevens
Hier worden alle beschikbare taken van het CMMN-model getoond. Standaard staan alle taken aan, maar het is mogelijk om een taak via het schuifje uit te zetten waardoor deze tijdens de zaakbehandeling niet beschikbaar is.

![image](images/zaps_taakgegevens.png)
 
Klik op een taak om de instellingen te openen. Iedere taak heeft standaard 3 instellingen:
- Formulierdefinitie (v) | welk formulier voor het taakbehandelformulier wordt gebruikt
- Groep | de groep die standaard bij taaktoewijzing wordt ingevuld als een gebruiker de taak start
- Doorlooptijd | bepaalt de fatale datum van de taak

  In sommige taakbehandelformulieren komen keuzelijsten voor waarvan de opties via een referentietabel aangepast kunnen worden. Welke referentietabel in dat taakbehandelformulier gebruikt wordt is dan te zien bij de instelling ‘Referentietabel voor ...’. Om de opties aan te passen kun je later naar de menukeuze ‘Referentietabellen’ gaan en daar de juiste tabel te kiezen, dit wordt elders in deze handleiding omschreven. Het is ook mogelijk om zelf een referentietabel aan te maken en deze in het taakbehandelformulier te gebruiken. Na het aanmaken van de tabel kan deze in de lijst bij de instelling ‘Referentietabel voor ...’ gekozen worden.

  ![image](images/zaps_advies_intern.png)

### Actiegegevens
Bij de acties waarmee een gebruiker een fase afrondt is het mogelijk om een toelichting te tonen, denk aan een herinnering aan een belangrijke handeling die in die fase moet zijn uitgevoerd. Klik op een fase om de toelichting in het veld in te vullen.

![image](images/zaps_actiegegevens.png)

### Mailgegevens
Het volgende tabblad is ‘Mailgegevens’. Tijdens de zaakbehandeling gebruikt de ZAC een aantal e-mails dat verstuurd wordt, voornamelijk aan de klant. Sommige van deze mails worden verplicht verstuurd en anderen zijn optioneel. De beschikbare opties bij alle mails kunnen in 'Mailgegevens' ingesteld worden. Deze stap verschijnt alleen bij een CMMN-model.
- Voor de statusmails kan bepaald worden of deze beschikbaar zijn en wat de standaard geselecteerde keuze is:
  - Statusmail intake fase (v) | alleen als het CMMN-model de actie ‘Intake afronden’ heeft. Bepaalt of bij het afronden van de fase ‘Intake’ de optie voor het versturen van een e-mail beschikbaar is en of deze standaard aangevinkt is
  - Statusmail afronden fase (v) | alleen als het CMMN-model de actie ‘Zaak afhandelen’ heeft. Bepaalt of bij het afronden van de fase ‘In behandeling’ de optie voor het versturen van een e-mail beschikbaar is en of deze standaard aangevinkt is
  
  ![image](images/zaps_mailgegevens.png)

**Mailafzenders** Bij het verzenden van een mail kan de behandelaar kiezen wat de afzender van de e-mail wordt. De keuzes die de behandelaar te zien krijgt zijn in dit tabblad in te stellen en gelden voor alle mails. Een mail heeft altijd de opties e-mailadres van de gemeente en het e-mailadres van de medewerker (de ingelogde gebruiker). Deze opties kunnen worden aangevuld met meer mailafzenders. Daarnaast kan een van deze opties als standaard ingevulde mailafzender worden ingesteld. Verder kan bij iedere mailafzender een eigen 'Antwoord aan' e-mailadres worden ingesteld, als dit niet wordt ingesteld dan is deze gelijk aan de afzender. Een uitgebreide beschrijving van de mailafzenders is te vinden in de sectie 'Afzenders referentietabel'.

- Stel de lijst van mogelijke mailafzenders op en kies de 'Antwoord aan' bij iedere mailafzender. Selecteer daarna welke mailafzender als default wordt getoond aan de behandelaar.

**Mailtemplates** Iedere e-mail heeft een eigen template dat de standaard inhoud van het bericht en het onderwerp bepaalt. In dit overzicht stel je in welke e-mail welke mailtemplate gebruikt. Iedere e-mail heeft een standaard mailtemplate. Om deze te bekijken of te bewerken kun je later naar de menukeuze ‘Mailtemplates’ gaan. Het is ook mogelijk om zelf een mailtemplate aan te maken en deze in een van de e-mails te gebruiken. Na het aanmaken van de template kan deze in de lijst bij de instelling ‘mailtemplate’ gekozen worden. Open een e-mail door er op te klikken en stel bij iedere e-mail het gewenste template in.

**Automatische ontvangstbevestiging** Als een zaak direct vanuit een productaanvraag wordt aangemaakt, bijvoorbeeld vanuit een formulier, en het e-mailadres van de initiator bekend is, kan hiervoor een automatische ontvangstbevestiging worden verstuurd vanuit ZAC. Op deze plek kan dit aan of uit worden gezet en gekozen worden voor:

- De mailtemplate (Mailtemplate)
- Het verzendadres (Mail van)
- Het retouradres (Antwoord aan)

  ![image](images/zaps_mailgegevens-2.png)

### Zaakbeëindig gegevens
In dit tabblad kan voor een aantal situaties waarin de zaak wordt beëindigd het resultaat dat de zaak krijgt bepaald worden. De mogelijke resultaten zijn ingesteld bij het zaaktype. Stel voor de volgende situaties het resultaat in:
- Zaak is niet ontvankelijk (v) | bepaalt het resultaat wanneer een gebruiker bij de actie ‘Intake afronden’ deze optie kiest.
- Verzoek is bij verkeerde organisatie ingediend | dit is een van de opties wanneer een gebruiker de [Zaak afbreken] actie gebruikt. Om de optie te activeren vink je deze aan en stel je het resultaat in dat de zaak krijgt wanneer deze optie gekozen wordt. 
- Verzoek is door initiator ingetrokken | dit is een van de opties wanneer een gebruiker de [Zaak afbreken] actie gebruikt. Om de optie te activeren vink je deze aan en stel je het resultaat in dat de zaak krijgt wanneer deze optie gekozen wordt.
- Zaak is een duplicaat | dit is een van de opties wanneer een gebruiker de [Zaak afbreken] actie gebruikt. Om de optie te activeren vink je deze aan en stel je het resultaat in dat de zaak krijgt wanneer deze optie gekozen wordt.

    ![image](images/zaps_zaakgegevens_gegevens.png)

### Koppelingen

Hier kunt u Landelijke registratie koppelingen aan of uit zetten en het documenttype selecteren dat door elk SmartDocuments sjabloon moet worden verwerkt.

#### Landelijke registratie koppelingen

Met twee schakelaars zet u de koppelingen met landelijke registraties per zaaktype aan of uit:
- Basisregistratie personen (persoonsgegevens) koppelen
- KvK (bedrijfsgegevens) koppelen

Staat 'Basisregistratie personen (persoonsgegevens) koppelen' uit, dan kan een medewerker geen persoon als initiator of betrokkene aan een zaak van dit zaaktype koppelen.
Bij een productaanvraag koppelt ZAC dan ook geen persoon aan de zaak.

Staat 'KvK (bedrijfsgegevens) koppelen' uit, dan kan een medewerker geen bedrijf als initiator of betrokkene aan een zaak van dit zaaktype koppelen.
Bij een productaanvraag koppelt ZAC dan ook geen bedrijf aan de zaak.

Staat de doelbinding per zaaktype aan, dan toont ZAC onder de schakelaar drie keuzelijsten. Zie sectie [Doelbinding en protocollering](#doelbinding-en-protocollering).

1. Zet 'Basisregistratie personen (persoonsgegevens) koppelen' aan.
2. Kies een Zoekwaarde.
3. Kies een Raadpleegwaarde.
4. Kies een Verwerkingregisterwaarde.

De drie keuzelijsten zijn verplicht. De keuzes komen uit de referentietabellen BRP_DOELBINDING_ZOEK_WAARDE, BRP_DOELBINDING_RAADPLEEG_WAARDE en BRP_VERWERKINGSREGISTER_WAARDE.

De schakelaar regelt niet wie personen mag zoeken. Dat regelt de applicatierol `brp_zoeken`. Zie sectie [BRP-autorisatie](#brp-autorisatie).

#### SmartDocuments

SmartDocuments wordt gebruikt om Word-documenten te maken van sjablonen en elk SmartDocuments-sjabloon moet de plug-in "RedirectURL" ingeschakeld hebben.

- SmartDocuments inschakelen voor het huidige zaaktype aanzetten
- Sjabloongroep uitvouwen
- Documenttype selecteren

  ![image](images/zaps_koppelingen.png)

- Het documenttype deselecteren kan door het vinkje te verwijderen of in de dropdown "Geen documenttype" te selecteren.

Klik op ‘Opslaan’ om de ZAPs voor het zaaktype te bewaren. Het zaaktype is hierna actief te gebruiken in de ZAC.

**LET OP: het kan tot 5 minuten duren voordat gewijzigde sjabloongroepnamen of sjabloonnamen in ZAC zichtbaar zijn.**

<div style="page-break-after: always"></div>

# Inrichting in OpenZaak - voor functionaliteiten in ZAC

## Procestermijnen

Een procestermijn is de periode tussen het afsluiten van een zaak en het moment waarop de archieftermijn (vernietigen of blijvend bewaren) daadwerkelijk start. De procestermijn wordt gebruikt wanneer de geldigheid of levensduur van een procesobject nog doorloopt nadat de zaak administratief is afgehandeld. Zie ook: [Selectielijsten ter inzage - Nationaal Archief](https://www.nationaalarchief.nl/archiveren/kennisbank/selectielijsten-ter-inzage) en [Handreiking Selectielijst - GEMMA Online](https://www.gemmaonline.nl/wiki/Bijlage_2._Uitleg_procestermijn,_bewaartermijn_en_relatie_met_procesobject).

De archiefactiedatum wordt bepaald door de combinatie van:

1. De juridische einddatum van de zaak.
2. De eventuele procestermijn.
3. De bewaartermijn uit de selectielijst.

Wanneer geen procestermijn van toepassing is, begint de bewaartermijn direct na het afsluiten van de zaak. Wanneer wel een procestermijn geldt, wordt eerst gewacht tot de procestermijn is verstreken. Pas daarna start de archieftermijn.

**Typen procestermijnen**

| **Type**                     | **Omschrijving**                                                                                       | **Start archieftermijn**                                                                 | **Voorbeeld**                                                                                                                              |
| ---------------------------- | ------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------ |
| Nihil                        | Er is geen procestermijn.                                                                              | Direct na afsluiting van de zaak.                                                        | Aansprakelijk stellen van gemeente door derden.                                                                                            |
| Bekende variabele periode    | De procestermijn is afhankelijk van de vooraf bekende werkelijke geldigheidsduur van het procesobject. | Nadat het object zijn geldigheid verliest.                                               | Gebiedsverbod opleggen - wordt opgelegd voor soms 1 maand, 6 maanden of 1 jaar.                                                              |
| Bekende - vaste periode      | Er wordt vooraf een maximale geldigheidsduur vastgesteld.                                              | Na afloop van de vooraf bepaalde periode.                                                | Gehandicaptenparkeerkaart - wordt altijd verstrekt voor een vaste periode.                                                                  |
| Onbekende - variabele periode | De duur van het procesobject is nog onbekend.                                                          | Archieftermijn begint in de toekomst en wordt later toegevoegd door een handmatige actie. | Automatische incasso WOZ - blijft net zo lang geldig tot er een trigger is (bijv. intrekken incasso, verhuizen buiten gemeente, overlijden). |

\
**Verwerking van procestermijnen in relatie tot resultaattypen en afleidingswijzen**

In Open Zaak wordt aan ieder resultaattype een selectielijstitem gekoppeld uit de geselecteerde selectielijst. Op basis van dit selectielijstitem is bekend of een procestermijn van toepassing is.

Om de juiste einddatum van de procestermijn (de brondatum in Open Zaak) vast te stellen, moet een passende afleidingswijze worden gekozen. De afleidingswijze bepaalt vanuit welk gegeven de brondatum wordt afgeleid. Welke afleidingswijzen kunnen worden toegepast bij de verschillende typen procestermijnen, is hieronder beschreven.

**Let op:** wanneer er een procestermijn van toepassing is, mag de afleidingswijze **'Afgehandeld'** niet worden gebruikt. Deze afleidingswijze is uitsluitend toegestaan wanneer de procestermijn van het gekoppelde selectielijstitem **nihil** is. In dat geval start de bewaartermijn direct na het afhandelen van de zaak.


### Procestermijn bekend – variabele periode

In Open Zaak kunnen bij een resultaattype onderstaande afhandelwijzes worden gekozen waarbij de procestermijn variabel is.

#### Afhandelwijze brondatum - Eigenschap

Bij deze afhandelwijze wordt bij het afhandelen van de zaak aan de behandelaar gevraagd om een brondatum in te vullen. Het veld `Datumkenmerk` wordt gevuld met de eigenschapsnaam van de hieronder toe te voegen eigenschap.

![image](images/open_zaak_bepaling_brondatum_archiefprocedure_eigenschap.png)

Om dit in Open Zaak in te richten, moet er aan het zaaktype een eigenschap worden toegevoegd:

![image](images/open_zaak_eigenschap_toevoegen.png)

De naam van de eigenschap is vrij te kiezen, maar het is aan te raden om altijd bij `Eigenschapsnaam` de waarde `brondatum` in te vullen. In het veld `Definitie` vul je vervolgens in hoe het datumveld aan de behandelaar wordt getoond.

Bij het veld `Specificatie van de eigenschap` kies je de waarde `datum`. Als deze nog niet bestaat, moet deze als eigenschap specificatie worden toegevoegd. Vul hierbij precies onderstaande waarden in:

![image](images/open_zaak_eigenschap_specificatie_toevoegen.png)

Voorbeeldscherm voor de behandelaar:

![image](images/zac_afhandelen_zaak_brondatum_eigenschap.png)

**Zaaktype met een BPMN-proces**

Bij een BPMN-proces sluit de servicetaak `UpdateZaakJavaDelegate` de zaak af. Heeft het resultaattype de afleidingswijze
'Eigenschap', geef die taak dan ook een brondatum mee in het veld `brondatum`. ZAC controleert niet of je dat doet:
zonder brondatum wordt de zaak afgesloten zonder vernietigingsdatum, en moet de recordmanager later de actie
'Brondatum zetten' gebruiken.

Je kunt de brondatum op twee manieren inrichten:

- **Via een formulier**: de behandelaar kiest het resultaat en vult de brondatum in. Zet in het form.io-formulier
  naast het `ZAC_resultaat`-veld een datumveld met de attributen `ZAC_TYPE` = `ZAC_brondatum` en
  `ZAC_TOON_BRONDATUM` = de key van het `ZAC_resultaat`-veld. ZAC toont het datumveld alleen bij een resultaattype met
  de afleidingswijze 'Eigenschap', met de `Definitie` van de eigenschap als label, en laat geen datum vóór vandaag
  kiezen. Is de `Definitie` leeg, dan is het label 'Zaak archivering brondatum'. In plaats van een
  `ZAC_resultaat`-veld mag `ZAC_TOON_BRONDATUM` ook een gewone keuzelijst of een veld uit een eerdere taak noemen,
  zolang de waarde de omschrijving van het resultaattype is, precies zoals in het zaaktype (bijvoorbeeld
  `Opgelegd - Eigenschap`). Een code zoals `opgelegdEigenschap` herkent ZAC niet: het datumveld blijft dan verborgen.
- **Vast in het BPMN-proces**: het proces bepaalt de brondatum zelf, zonder formulier. Zet de datum direct in het
  veld `brondatum` van de servicetaak, of zet hem eerst in een procesvariabele en geef die variabele mee.

De datum mag niet vóór de einddatum van de zaak (vandaag) liggen. Is de datum ongeldig of te vroeg, dan blijft de
zaak open en ziet de behandelaar een foutmelding. Een brondatum bij een resultaattype met een andere afleidingswijze
dan 'Eigenschap' gebruikt ZAC niet.

De voorbeelden van het formulierveld en de servicetaak staan in de
[BPMN-handleiding](../bpmn-guide/README.md#brondatum).

#### Afhandelwijze brondatum - Ingangsdatum besluit

Bij deze afhandelwijze wordt de brondatum gezet aan de hand van de ingangsdatum van het aan de zaak gekoppelde besluit.

![image](images/open_zaak_bepaling_brondatum_archiefprocedure_ingangsdatum_besluit.png)

#### Afhandelwijze brondatum - Vervaldatum besluit

Bij deze afhandelwijze wordt de brondatum gezet aan de hand van de vervaldatum van het aan de zaak gekoppelde besluit.

![image](images/open_zaak_bepaling_brondatum_archiefprocedure_vervaldatum_besluit.png)

#### Afhandelwijze brondatum - Hoofdzaak

Deze afhandelwijze wordt met zaken die aan elkaar zijn gerelateerd als hoofd- en deelzaak. Als je deze afhandelwijze kiest bij het zaaktype van de deelzaak, dan wordt de brondatum gezet op de brondatum van de hoofdzaak zodra die is afgesloten.

![image](images/open_zaak_bepaling_brondatum_archiefprocedure_hoofdzaak.png)

### Procestermijn bekend – vaste periode

In Open Zaak kan bij een resultaattype onderstaande afhandelwijze worden gekozen waarbij de procestermijn vast is.

#### Afhandelwijze brondatum - Termijn

Bij het afhandelen van de zaak wordt de brondatum gezet op de einddatum van de zaak plus de ingestelde procestermijn. In het onderste veld moet de procestermijn worden ingevuld.

![image](images/open_zaak_bepaling_brondatum_archiefprocedure_termijn.png)

#### Afhandelwijze brondatum - Niet ondersteund

ZAC ondersteunt de afhandelwijzen *Ander datumkenmerk* en *Zaakobject* niet. Kies deze niet bij een resultaattype van een CMMN-zaaktype. De [inrichtingscheck](#zaaktype-inrichtingscheck) toont een foutmelding voor een zaaktype met zo'n resultaattype en dat zaaktype kan niet worden gebruikt om een zaak aan te maken.
