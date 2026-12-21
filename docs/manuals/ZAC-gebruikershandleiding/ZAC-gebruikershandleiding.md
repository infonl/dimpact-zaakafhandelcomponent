![Dimpact](./images/pic.svg)

<div style="page-break-after: always"></div>


> **Colofon** <br>
> Datum :22-10-2026 <br>
> Versie :   1.10.6 <br>
> Verandering : Behandelaar verplicht bij zaakspecifiek geautoriseerde zaken <br>
> Project referentie : ZAC <br>
> Toegangsrechten : Alleen lezen <br>
> Status : Definitief <br>
> Redacteur : Karin Masselink <br>
> Auteur(s) : Roy Buis, Camiel Braun <br>


Versiegeschiedenis:

| 0.1    | Initiële versie                                                                                                                            |
|--------|--------------------------------------------------------------------------------------------------------------------------------------------|
| 0.2    | Update nav sprints opgeleverd op 30-11-2022, 14-12-2022, 11-1-2023, 25-1-2023                                                              |
| 1.0    | Update nav sprints opgeleverd op 9-2-2023 en 23-2-2023<br><br>Heropenen zaak, Zaak koppelen, Werking van de taak: Advies extern toegevoegd |
| 1.1    | Update nav sprints opgeleverd op 8-3-2023 en 22-3-2023                                                                                     |
| 1.2    | Update nav sprints opgeleverd op 5-4-2023 en 19-4-2023                                                                                     |
| 1.3    | Update nav sprints opgeleverd op 3-5-2023 en 31-5-2023                                                                                     |
| 1.4    | Update format wijziging en redigeerwerk van 29-8-2023                                                                                      |
| 1.5    | Update nav sprints opgeleverd van 10-2023 tot 27-05-2024                                                                                   |
| 1.5.1  | Update zoekfunctie bedrijf en rechtspersoon                                                                                                |
| 1.6.0  | Gebruikershandleiding geconverteerd naar Markdown                                                                                          |
| 1.6.1  | Toevoeging indicaties voor personen                                                                                                        |
| 1.6.2  | Laatste veranderingen tekstueel verwerkt; opschorten, verlengen en andere kleine aanpassingen                                              |
| 1.6.3  | Screendumps vernieuwd naar aanleiding van menu en detailveld, en kleine tekstuele aanpassingen                                             |
| 1.6.4  | Nieuwe screendumps, koppeling aanpassingen tekstueel verwerkt                                                                              |
| 1.6.5  | Aanpassingen locatie scherm en werking verwerkt                                                                                            |
| 1.6.6  | ZAC v3.8 Handleiding                                                                                                                       |
| 1.6.7  | ZAC v3.9 Handleiding                                                                                                                       |
| 1.6.8  | ZAC v3.11 Handleiding                                                                                                                      |
| 1.6.9  | ZAC v3.12 Handleiding                                                                                                                      |
| 1.7    | ZAC v4.10 Handleiding                                                                                                                      |
| 1.7.1  | ZAC v5.2 Handleiding, toevoeging gerelateerde zaken                                                                                        |
| 1.8    | ZAC v5.5 Handleiding, verwijderen impliciete applicatierol hiërarchie                                                                      |
| 1.9    | ZAC v5.6 Handleiding, toevoeging voor brondatum zetten                                                                                     |
| 1.9.1  | ZAC v5.6 Handleiding, toevoeging vertrouwelijkheidaanduiding bij versturen van e-mails                                                     |
| 1.9.2  | ZAC v5.6 Handleiding, toevoeging 'Ken aan mij toe' in zaken- en taken-werkvoorraad                                                         |
| 1.10   | Toevoeging zaakspecifieke autorisatie                                                                                                      |
| 1.10.1 | Toevoeging tabblad Medewerkers bij zaakspecifieke autorisatie                                                                              |
| 1.10.2 | Toevoeging zaakspecifieke autorisatie bij taken                                                                                            |
| 1.10.3 | Toevoeging medewerker ontkoppelen bij zaakspecifieke autorisatie                                                                           |
| 1.10.4 | Toevoeging zaakspecifieke autorisatie opheffen                                                                                             |
| 1.10.5 | Toevoeging slot-icoon bij zaakspecifiek geautoriseerde zaken in alle lijsten                                                               |
| 1.10.6 | Behandelaar verplicht bij verdelen en wijzigen van zaakspecifiek geautoriseerde zaken                                                      |

<div style="page-break-after: always"></div>

# Inhoud

<!-- START doctoc generated TOC please keep comment here to allow auto update -->
<!-- DON'T EDIT THIS SECTION, INSTEAD RE-RUN doctoc TO UPDATE -->

- [Zaakafhandelcomponent](#zaakafhandelcomponent)
  - [Wat is de Zaakafhandelcomponent?](#wat-is-de-zaakafhandelcomponent)
  - [Indeling van ZAC](#indeling-van-zac)
  - [Rollen en rechten](#rollen-en-rechten)
- [Profiel](#profiel)
  - [Uitloggen](#uitloggen)
  - [Versie software](#versie-software)
  - [Signaleringen](#signaleringen)
- [Werklijsten](#werklijsten)
  - [Werking van de werklijsten](#werking-van-de-werklijsten)
  - [Gegevenskolommen aanpassen](#gegevenskolommen-aanpassen)
  - [Filteren en sorteren](#filteren-en-sorteren)
  - [Overzicht werklijsten](#overzicht-werklijsten)
- [Werk verdelen](#werk-verdelen)
  - [Werking van verdelen](#werking-van-verdelen)
  - [Werk vrijgeven](#werk-vrijgeven)
- [Dashboard](#dashboard)
  - [Werking dashboard](#werking-dashboard)
  - [Overzicht kaarten](#overzicht-kaarten)
    - [Werklijstkaarten](#werklijstkaarten)
    - [Signaleringskaarten](#signaleringskaarten)
  - [Dashboard instellen](#dashboard-instellen)
- [Zaak aanmaken](#zaak-aanmaken)
- [Zaak behandelen](#zaak-behandelen)
  - [Overzicht](#overzicht)
  - [Zaakgegevens bewerken](#zaakgegevens-bewerken)
  - [Zaak zaakspecifiek autoriseren](#zaak-zaakspecifiek-autoriseren)
    - [Werken met een zaakspecifiek geautoriseerde zaak](#werken-met-een-zaakspecifiek-geautoriseerde-zaak)
    - [Medewerkers](#medewerkers)
    - [Medewerker toevoegen](#medewerker-toevoegen)
    - [Medewerker ontkoppelen](#medewerker-ontkoppelen)
    - [Zaakspecifieke autorisatie opheffen](#zaakspecifieke-autorisatie-opheffen)
  - [Locatie koppelen](#locatie-koppelen)
  - [Locatie wijzigen](#locatie-wijzigen)
  - [Locatie ontkoppelen](#locatie-ontkoppelen)
  - [Zaak opschorten](#zaak-opschorten)
  - [Zaak verlengen](#zaak-verlengen)
  - [Brondatum zetten](#brondatum-zetten)
  - [Verdere acties](#verdere-acties)
    - [Ontvangstbevestiging sturen](#ontvangstbevestiging-sturen)
    - [E-mail versturen](#e-mail-versturen)
    - [Document maken](#document-maken)
    - [Document toevoegen](#document-toevoegen)
    - [Document verzenden](#document-verzenden)
    - [Zaak afbreken](#zaak-afbreken)
    - [Intake afronden](#intake-afronden)
    - [Initiator koppelen](#initiator-koppelen)
    - [Betrokkene koppelen](#betrokkene-koppelen)
    - [BAG-object toevoegen](#bag-object-toevoegen)
  - [Taken](#taken)
    - [Werking van taken](#werking-van-taken)
    - [Starten van taken](#starten-van-taken)
    - [Inzien en behandelen van taken](#inzien-en-behandelen-van-taken)
    - [Werking van de Taak: Aanvullende informatie](#werking-van-de-taak-aanvullende-informatie)
    - [Werking van de Taak: Advies intern](#werking-van-de-taak-advies-intern)
    - [Werking van de Taak: Goedkeuren](#werking-van-de-taak-goedkeuren)
    - [Werking van de Taak: Advies extern](#werking-van-de-taak-advies-extern)
    - [Werking van de Taak: Document verzenden](#werking-van-de-taak-document-verzenden)
  - [Zaak koppelen](#zaak-koppelen)
    - [Werking van zaakrelaties](#werking-van-zaakrelaties)
    - [Zaak koppelen om een zaakrelatie te leggen](#zaak-koppelen-om-een-zaakrelatie-te-leggen)
    - [Inzien gekoppelde zaken](#inzien-gekoppelde-zaken)
    - [Ontkoppelen zaken](#ontkoppelen-zaken)
  - [Zaak afhandelen](#zaak-afhandelen)
    - [Besluit vastleggen](#besluit-vastleggen)
    - [Besluit wijzigen](#besluit-wijzigen)
    - [Besluit intrekken](#besluit-intrekken)
  - [Zaak afhandelen](#zaak-afhandelen-1)
  - [Zaak heropenen](#zaak-heropenen)
- [Persoons-/bedrijfspagina](#persoons-bedrijfspagina)
- [BAG-object pagina](#bag-object-pagina)
- [Documenten](#documenten)
  - [Overzicht](#overzicht-1)
  - [Document verplaatsen](#document-verplaatsen)
  - [Document ontkoppelen](#document-ontkoppelen)
  - [Documenten raadplegen](#documenten-raadplegen)
  - [Document bewerken](#document-bewerken)
  - [Metadata bewerken](#metadata-bewerken)
  - [Document ondertekenen](#document-ondertekenen)
  - [Document converteren naar PDF](#document-converteren-naar-pdf)
  - [Document verwijderen](#document-verwijderen)
    - [Meerdere ontkoppelde documenten tegelijk verwijderen of koppelen](#meerdere-ontkoppelde-documenten-tegelijk-verwijderen-of-koppelen)
- [Notities](#notities)
  - [Notitie aanmaken](#notitie-aanmaken)
  - [Notitie bewerken](#notitie-bewerken)
  - [Notitie verwijderen](#notitie-verwijderen)
- [Zoeken](#zoeken)
  - [Werking van zoeken op zaken](#werking-van-zoeken-op-zaken)
  - [Werking zoeken van personen](#werking-zoeken-van-personen)
  - [Werking zoeken van bedrijven](#werking-zoeken-van-bedrijven)
  - [Werking zoeken van BAG-objecten](#werking-zoeken-van-bag-objecten)
- [Goed om te weten](#goed-om-te-weten)
  - [Begrippenlijst](#begrippenlijst)
  - [Indicaties](#indicaties)

<!-- END doctoc generated TOC please keep comment here to allow auto update -->

<div style="page-break-after: always"></div>

# Zaakafhandelcomponent

## Wat is de Zaakafhandelcomponent?

Deze handleiding beschrijft het gebruik van de Zaakafhandelcomponent (ZAC) voor gebruikers die een rol hebben bij het behandelen van zaken en het beheer van de werkvoorraad.

De ZAC is een applicatie waarmee zaken volledig behandeld kunnen worden, van registratie tot en met afhandeling. De applicatie bevat functionaliteit en procesflow voor medewerkers en wordt gebruikt in een moderne architectuur waarin het gebruik maakt van centrale registers en authentieke bronnen. De ZAC slaat daarbij geen gegevens over zaken, documenten, besluiten en basisregistraties als personen en bedrijven zelf op, maar gebruikt hiervoor altijd de bijbehorende bron.

De behandeling van zaken wordt voor een deel bepaald door parameters die in de ZAC per zaaktype zijn ingesteld zoals de doorlooptijd van de zaak en de taken en standaard ingevulde waarden in bepaalde velden. Deze instellingen worden gedaan in de Zaakafhandel-parameters waar in deze handleiding soms naar verwezen wordt met de verkorte naam ‘ZAPs’.

## Indeling van ZAC

Na het inloggen wordt standaard het persoonlijke dashboard van de gebruiker geopend. Vanuit het dashboard kan een zaak of een taak geopend worden.

![Indeling van ZAC](./images/Indeling-van-de-ZAC.png)

Een andere manier om een zaak, taak of document te openen is vanuit een werklijst. Alle werklijsten zijn vanuit de blauwe werkbalk bovenin te openen.

![Openen vanuit de werklijst](./images/openen-vanuit-werklijst.png)

Het is ook mogelijk om vanuit de zoekfunctie een zaak, taak of document te openen. Deze functie bevindt zich rechts in de werkbalk.

![Openen vanuit de zoekfunctie](./images/openen-vanuit-zoekfunctie.png)

Om naar het dashboard te gaan kan de thuis knop links in de werkbalk gebruikt worden.

![Dashboard openen](./images/dashboard-openen.png)

Zodra een werklijst, zaak, taak of document geopend is, dan verschijnt deze in het hoofdscherm. Later in deze handleiding wordt de hoofdindeling van een zaak en de werking van de werklijsten, een zaak, een taak en een document verder beschreven.

> Het menu item Inbox is alleen zichtbaar voor rollen die hier rechten op hebben.

## Rollen en rechten

De beschikbaarheid van functionaliteit voor een gebruiker in het ZAC is verbonden aan rechten. Er wordt momenteel gewerkt met vijf rollen voor gebruikers, hieronder volgt een korte omschrijving. Deze rollen zijn nog in ontwikkeling. Het komt dus voor dat functionaliteit, zoals beschreven in deze handleiding, niet beschikbaar voor jou is omdat een rol niet aan jou is toegewezen.

* Raadpleger: heeft rechten om zaken, taken, notities en documenten te raadplegen, maar niet om deze te wijzigen.

* Behandelaar: heeft alle rechten om met de werklijsten, zaken, taken en documenten te werken. Er zijn enkele beperkingen op het gebied van werk verdelen, definitieve documenten en beëindigde zaken.

* Coördinator: heeft rechten om vanuit werklijsten werk te verdelen, en om zaken, taken, documenten en notities te raadplegen en te wijzigen. Er gelden dezelfde beperkingen op het gebied van definitieve documenten en beëindigde zaken als voor de behandelaar.

* Recordmanager: mag zaken en taken raadplegen, wijzigen en toekennen, en een zaak heropenen. Daarnaast mag de recordmanager documenten raadplegen, wijzigen, verwijderen, (ont)vergrendelen, van een nieuwe versie voorzien, verplaatsen, ontkoppelen en converteren (ook als de zaak beëindigd of het document definitief is).

* Beheerder: heeft toegang tot de beheerschermen van ZAC om instellingen aan te maken en te wijzigen, en heeft daarnaast ook alle rechten van de hierboven genoemde rollen. Deze beheerfunctionaliteit wordt beschreven in het document: "Inrichting Zaakafhandelcomponent". 

Daarnaast zijn er twee aanvullende rollen. Deze rollen geven geen toegang tot ZAC zonder één van de vijf rollen hierboven.

* BRP zoeken: heeft rechten om personen te zoeken in de Basisregistratie Personen (BRP).

* Zaakspecifiek geautoriseerd: geeft zelf geen rechten. Met deze rol gelden de rechten van jouw andere rol ook voor zaakspecifiek geautoriseerde zaken van een zaaktype. Zie [Zaak zaakspecifiek autoriseren](#zaak-zaakspecifiek-autoriseren).

<div style="page-break-after: always"></div>

# Profiel

## Uitloggen

Een gebruiker kan uit de applicatie loggen via het profiel icoon. Deze bevindt zich recht bovenin de werkbalk en toont de initialen en naam van de ingelogde gebruiker.

![Ingelogde gebruiker](./images/ingelogde-gebruiker.png)

## Versie software

De informatie over de software versie van de ZAC is te zien onder het profiel.
>Zweef met de muisaanwijzer over de versie heen om verdere informatie over de huidige versie te zien!

## Signaleringen

Met signaleringen houdt de ZAC je op de hoogte van gebeurtenissen bij jouw zaken en taken. Een signalering verschijnt als kaart op het dashboard, als e-mail aan je ingestelde e-mailadres, of allebei. De werking van het dashboard wordt later in een apart hoofdstuk beschreven.

Je bepaalt zelf welke signaleringen je ontvangt. Klik op ‘Signalering instellingen’ om het overzicht te openen en vink per signalering aan of je een dashboardkaart en/of een e-mail wilt. Ontbreekt een selectievakje in een kolom, dan is dat kanaal voor die signalering niet beschikbaar. Een leeg selectievakje betekent dat je het kanaal kunt inschakelen.

![Signaleringen](./images/signaleringen.png)

De signaleringen worden in de volgende situaties verstuurd:

- Er is een document aan mijn zaak toegevoegd: een andere gebruiker heeft een document toegevoegd aan een zaak die op jouw naam staat
- Er is een zaak op mijn naam gezet: er is een zaak op jouw naam gezet
- Mijn zaak nadert de streef- of fatale datum: een zaak op jouw naam nadert de streef- of fatale datum; hoeveel kalenderdagen van tevoren is per zaaktype ingesteld
- Er is een taak op mijn naam gezet: een andere gebruiker heeft een taak op jouw naam gezet
- Mijn taak heeft de fatale datum bereikt: een taak op jouw naam heeft de fatale datum bereikt; deze signalering wordt alleen per e-mail verstuurd
- Een taak van mijn zaak is door iemand anders afgerond: een andere gebruiker heeft een taak afgerond van een zaak die op jouw naam staat. Deze signalering wordt alleen per e-mail verstuurd en staat standaard aan

<div style="page-break-after: always"></div>

# Werklijsten

## Werking van de werklijsten

De werklijsten geven inzicht in de zaken, taken en documenten die in de ZAC behandeld worden. In een werklijst kan de gebruiker een overzicht maken dat de gewenste gegevens bevat en vanuit het overzicht een item (zaak, taak of document) openen.

De gegevens die in een overzicht worden weergegeven zijn per gebruiker in te stellen. Zo kan een gebruiker bijvoorbeeld zelf gegevenskolommen toevoegen en verwijderen uit het overzicht. In alle werklijsten zijn er sorteer- en filteropties beschikbaar op de verschillende gegevenskolommen. De sorteer- en filteropties kunnen in combinatie met elkaar gebruikt worden om zo een gewenst overzicht te maken. Een gebruiker heeft ook de mogelijkheid om de toegepaste filters als zoekopdracht te bewaren.

Het aantal items dat per pagina getoond wordt is ook door de gebruiker in te stellen. Dit kan per werklijst gedaan worden en deze instellingen blijven na het sluiten van de browsersessie bewaard.

Alle werklijsten worden gegenereerd op basis van indexering.

De werklijsten zijn vanuit de werkbalk te openen.

![Werking van werklijst](./images/werking-van-werklijst.png)

## Gegevenskolommen aanpassen

Een gebruiker kan per werklijst instellen welke kolommen worden weergegeven door in een werklijst rechtsboven op het kolommen icoon te klikken. De kolommen kunnen van plek gewisseld worden door de kolomkop te slepen met de muisaanwijzer. Om de werklijst weer terug naar de standaardindeling te zetten kan het ronde pijl icoon gebruikt worden. De aangepaste kolommen blijven tijdens de browsersessie onthouden, bij het sluiten van de browser worden ze terug naar de standaardindeling gezet.

![Gegevenskolommen aanpassen](./images/gegevenskolommen-aanpassen.png)


## Filteren en sorteren

In alle werklijsten zijn er sorteer- en filteropties beschikbaar op de verschillende gegevenskolommen. De verschillende opties kunnen in combinatie met elkaar gebruikt worden om zo een gewenst overzicht te maken.

Een gebruiker kan door op de kolomnaam te klikken in het geopende overzicht sorteren op basis van de gegevens in een kolom. Door nog een keer op de kolomnaam te klikken wordt de andere kant op gesorteerd, bij de derde keer kom je weer terug bij de standaard sortering.

![Sorteren](./images/filteren-en-sorteren-1.png)

Een gebruiker kan filters op meerdere gegevenskolommen toepassen. Door te klikken op het vergrootglas in de kolomkop kan gefilterd worden op trefwoorden, met de keuzelijst kan gefilterd worden op één keuze en door te klikken op de kalender kan een datumbereik worden ingevuld.

Zodra er een filter is toegepast dan wordt het trechter icoon naast de filters gevuld. Door op dit icoon te klikken kunnen alle toegepaste filters gewist worden.

![Filter wissen](./images/filteren-en-sorteren-2.png)

Een gebruiker heeft ook de mogelijkheid om een zoekopdracht te bewaren door met het ster-icoon de toegepaste sortering en filters als zoekopdracht op te slaan. Door in een ongefilterd overzicht op het trechter icoon te klikken kan een bewaarde zoekopdracht worden geopend. Een zoekopdracht kan met een klik op de prullenbak worden gewist.

![Zoekopdracht bewaren](./images/filteren-en-sorteren-3.png)

Door te klikken op het oog icoon kan een item geopend worden, Ctrl + oog icoon opent het item in een nieuw tabblad.

## Overzicht werklijsten

**_Zaken_**
**_Zaken-werkvoorraad_**

Met de werklijst 'Werkvoorraad-zaken' zijn alle lopende zaken van de gehele organisatie in een overzicht in te zien.

Een behandelaar kan een zaak die is toegekend aan een groep waar de medewerker zelf in zit, en die of nog helemaal niet is toegekend aan een medewerker of is toegekend aan een andere medewerker in deze groep, aan zichzelf toekennen m.b.v. de 'Ken aan mij toe' knop in de zaken-werkvoorraad.

**_Afgehandelde zaken_**

Deze werklijst geeft inzicht in alle afgehandelde zaken van de organisatie. Een extra gegevenskolom waarin het resultaat wordt weergegeven is beschikbaar bij deze werklijst.

**_Mijn zaken_**

Met de werklijst 'Mijn zaken' zijn alle lopende zaken die op naam van de ingelogde gebruiker staan in een overzicht in te zien.

Alle door een gebruiker afgehandelde zaken zijn in te zien door de werklijst ‘Afgehandelde zaken’ te gebruiken met daarin een filter op Behandelaar.

**_Taken_**
**_Taken-werkvoorraad_**

Met de werklijst 'Werkvoorraad-taken' zijn alle lopende taken van de organisatie in een overzicht in te zien. Van iedere taak is het zaaknummer en -informatie te zien van de zaak waar deze bij hoort.

Een behandelaar kan een taak die is toegekend aan een groep waar de medewerker zelf in zit, en die of nog helemaal niet is toegekend aan een medewerker of is toegekend aan een andere medewerker in deze groep, aan zichzelf toekennen m.b.v. de 'Ken aan mij toe' knop in de taken-werkvoorraad.

**_Mijn taken_**

Deze werklijst bevat alle lopende taken die op naam van de ingelogde gebruiker staan.

**_Inbox_**
> Inbox is alleen zichtbaar voor bepaalde rollen

**_Ontkoppelde documenten (Coördinator)_**

Alle documenten die in de ZAC bij een zaak zijn ontkoppeld komen in deze werklijst terecht.

Vanuit de werklijst kunnen de documenten met het 'Document koppelen' formulier gekoppeld worden aan een zaak. Dit kan door vanuit het overzicht op het koppel icoon te klikken.

Het is ook mogelijk om een document te openen.

**_Inbox documenten (Coördinator)_**

Alle documenten die nog niet bij een zaak hebben gehoord, maar wel aan een zaak toegevoegd moeten worden zijn te vinden in de Inbox documenten.

Vanuit de werklijst kunnen de documenten met het 'Document koppelen' formulier gekoppeld worden aan een zaak. Dit kan door vanuit het overzicht op het koppel icoon te klikken.

Het is ook mogelijk om een document te openen.

**_Inbox productaanvragen (Coördinator)_**

Productaanvragen die niet tot een zaak hebben geleid komen in deze Inbox terecht. Vanuit de werklijst kan het bijbehorende aanvraagdocument bekeken worden.

Vanuit de werklijst kan met de productaanvraag via de ‘Zaak aanmaken’ functie alsnog handmatig een zaak worden aangemaakt. Deze functie wordt gestart door in de regel van de productaanvraag op de ‘Zaak aanmaken’ map icoon te klikken. Voor de werking van de ‘Zaak aanmaken’ functie zie het hoofdstuk daarvoor in deze handleiding.

<div style="page-break-after: always"></div>

# Werk verdelen

Vanuit de Zaken-werkvoorraad en Taken-werkvoorraad kunnen items verdeeld worden naar een groep en eventueel ook een behandelaar. Op deze manier kan alleen een Coördinator de werkvoorraad managen en het werk verdelen binnen de organisatie.

## Werking van verdelen

Als de Zaken-werkvoorraad of Taken-werkvoorraad geopend is dan kan de verdeelfunctie geactiveerd worden door een of meerdere van de items te selecteren. Met de Verdeel knop kan aangegeven worden aan welke groep en/of behandelaar de gekozen items toegekend moeten worden.  

**Stappen:**

1 Open de Zaken-werkvoorraad of Taken-werkvoorraad

2 Selecteer minimaal één item om te verdelen door deze links aan te vinken

![Selecteer minimaal een item](./images/selecteer-minimaal-een-item.png)

3 Klik op 'Verdelen' onderaan het scherm

4 Kies de groep en/of de behandelaar aan wie de items toegekend moeten worden. Er kan alleen een behandelaar gekozen worden die bij de gekozen groep hoort.

![Kies groep en / of behandelaar](./images/kies-groep-en-of-behandelaar.png)
> De telling in de verdelen of vrijgeven keuzekoppen geven een realistisch getal van de te verdelen of vrij te geven zaken of taken.

5 Vul eventueel een reden in, deze wordt als toelichting gebruikt in de historie van de zaak

6 Klik op ‘Verdelen’ om de actie uit te voeren
> Let op! <br>Als eenmaal 'Verdelen' is gestart, is dit niet meer te onderbreken.

> Een zaakspecifiek geautoriseerde zaak moet altijd een behandelaar hebben. Zit er zo'n zaak tussen de geselecteerde zaken, dan is het veld Medewerker verplicht. Het scherm toont welke geselecteerde zaken zaakspecifiek geautoriseerd zijn. De knop 'Verdelen' blijft uitgeschakeld tot je een behandelaar kiest.

> Kan ZAC een zaak niet verdelen, bijvoorbeeld door een storing in Open Zaak, dan gaat ZAC door met de andere zaken. Na afloop toont een melding hoeveel zaken ZAC niet kon verdelen. De melding noemt niet welke zaken dat zijn. Zoek in de werkvoorraad welke zaken uit je selectie niet de gekozen groep en behandelaar hebben. Een zaak kan ook zonder behandelaar achterblijven.

## Werk vrijgeven

Met de 'Vrijgeven' knop kan een item van de behandelaar afgehaald worden. Deze functie, die bijvoorbeeld handig is als iemand uit dienst of op vakantie gaat, werkt op een soortgelijke manier als de Verdeel functie en kan ook alleen door de Coördinator gedaan worden.  

**Stappen:**

1 Open de Zaken-werkvoorraad of Taken-werkvoorraad

2 Selecteer minimaal één item om vrij te geven door deze links aan te vinken

3 Vul een reden in, deze wordt als toelichting gebruikt in de historie van de zaak

4 Klik op ‘Vrijgeven’ om de actie uit te voeren
> Let op! <br>Als eenmaal 'Vrijgeven' is gestart, is dit niet meer te onderbreken.

> Een zaakspecifiek geautoriseerde zaak moet altijd een behandelaar hebben. ZAC geeft deze zaak niet vrij. Een melding toont hoeveel zaken ZAC niet vrijgaf.

> Kan ZAC een zaak niet vrijgeven, bijvoorbeeld door een storing in Open Zaak, dan gaat ZAC door met de andere zaken. Na afloop toont een melding hoeveel zaken ZAC niet kon vrijgeven. De melding noemt niet welke zaken dat zijn. Zoek in de werkvoorraad welke zaken uit je selectie nog een behandelaar hebben.

<div style="page-break-after: always"></div>

# Dashboard

## Werking dashboard

Iedere gebruiker van ZAC heeft een persoonlijk dashboard tot beschikking. In dit dashboard kan een gebruiker de gegevens over de zaken in de ZAC naar eigen wens en belang in één overzicht organiseren. Dit gebeurt aan de hand van kaarten. In iedere kaart worden gegevens van een bepaalde soort die voor de gebruiker belangrijk zijn in een compact overzicht getoond.

Het dashboard wordt geopend via de thuis knop in de werkbalk. Het dashboard is ook het standaard beginscherm na het inloggen in de ZAC.

![Dashboard](./images/dashboard.png)

>Een rood bolletje op de thuis knop geeft aan dat er een nieuw item in een van de signaleringskaarten is!

## Overzicht kaarten

Er zijn twee soorten kaarten: compacte weergaven van werklijsten en overzichten van zaken en taken waar een signalering op afgegeven is.

### Werklijstkaarten

Aan mij toegewezen zaken: een compacte weergave van de werklijst ‘Mijn zaken’.

![Mijn zaken](./images/mijn-zaken.png)

Aan mij toegewezen taken: een compacte weergave van de werklijst ‘Mijn taken’

![Mijn taken](./images/mijn-taken.png)

### Signaleringskaarten

**Recent aan mij toegewezen zaken**

Een zaak verschijnt in deze kaart als die nieuw op jouw naam wordt gezet. De zaak blijft in de kaart staan totdat deze geopend is, de zaak verdwijnt dus ook als je deze vanuit een werklijst of de zoekfunctie opent.

![Recent aan mij toegewezen zaken](./images/recent-aan-mij-toegewezen-zaken.png)

**Mijn zaken met recent toegevoegde documenten**  
Een zaak verschijnt in deze kaart als er door een andere gebruiker een nieuw document aan wordt toegevoegd. De zaak blijft staan totdat de zaak of het document zelf geopend is, de zaak verdwijnt dus ook als je deze vanuit een werklijst of de zoekfunctie opent.

![Recent aan mij toegewezen documenten](./images/recent-aan-mij-toegewezen-documenten.png)

**Mijn binnenkort verlopende zaken**  
Een zaak verschijnt in deze kaart als de streef- of fatale datum binnen het voor dat zaaktype geldende aantal kalenderdagen wordt bereikt.

![Binnenkort verlopende zaken](./images/binnenkort-verlopende-zaken.png)

>De gele driehoek geeft aan dat de streefdatum is bereikt!
>De rode driehoek geeft aan dat de fatale datum is bereikt!

**Recent aan mij toegewezen taken**

Een taak verschijnt in deze kaart als deze door een andere gebruiker op jouw naam wordt gezet. De taak blijft in de kaart staan totdat deze geopend is, de taak verdwijnt dus ook als je deze vanuit een werklijst of de zoekfunctie opent.

![Recent aan mij toegewezen taken](./images/recent-aan-mij-toegewezen-taken.png)

## Dashboard instellen

Om je dashboard in te stellen klik je in het dashboard op het schuifje ‘Pas uw dashboard aan’ om de bewerkingsmodus te activeren. 

![Pas uw dashboard aan](./images/pas-uw-dashboard-aan.png)

Het is in het dashboard mogelijk om met drie kolommen te werken waarin kaarten geplaatst kunnen worden. In de bewerkingsmodus kunnen de kaarten tussen de kolommen verschoven worden. Waarna bij het terugschakelen naar de gebruiksmodus de kaarten automatisch over de beschikbare ruimte van de gehele pagina verdeeld worden.

Klik op het Dashboardcard toevoegen icoon om de beschikbare kaarten te zien. Door op een kaart te klikken wordt deze aan het dashboard toegevoegd. Kaarten die op het dashboard staan kunnen verwijderd worden door op het kruis in de kaart te klikken.

![Verwijder dashboardkaart](./images/verwijder-dashboardkaart.png)

Om een kaart van plek te verwisselen kan je deze verschuiven door deze met het cursor-handje op te pakken en te verplaatsen naar de gewenste plek. De kaart kan op een plek geplaatst worden als het aanwijsvlak verschijnt.

![Verwisselen dashboardkaart](./images/verwisselen-dashboardkaart.png)

Als je klaar bent met aanpassen dan sluit je het schuifje weer om de aanpassingen vast te zetten

<div style="page-break-after: always"></div>

# Zaak aanmaken

ZAC heeft de mogelijkheid om een nieuwe zaak aan te maken. De zaak wordt daarna beschikbaar om te behandelen.

Een nieuwe zaak starten kan door op de ‘Zaak aanmaken’ map icoon boven in de werkbalk te klikken. In het scherm dat opent worden alle verplichte zaakgegevens ingevuld. Bij het aanmaken van een nieuwe zaak kan de persoon of het bedrijf die de initiator van de zaak is direct aan de zaak toegevoegd worden.  
> De initiator is niet altijd toe te voegen, dit is per zaaktype.

**Stappen**


1 Klik op de ‘Zaak aanmaken’ knop in de werkbalk

![Zaak aanmaken](./images/zaak-aanmaken.png)

2 Voeg eventueel direct de initiator toe. Een initiator zoeken kan door in het initiatorveld op het poppetje icoon te klikken. Vervolgens kan bovenin gekozen worden voor een persoon of bedrijf.

Een persoon kan gezocht worden op een aantal velden, dit zijn:

- bsn
- geslachtsnaam en geboortedatum
- geslachtsnaam, voornamen en gemeentecode
- postcode en huisnummer
- gemeentecode, huisnummer en straat

Een bedrijf of rechtspersoon kan gezocht worden op de volgende velden:

- KvK-nummer
- vestigingsnummer
- RSIN (rechtspersoon)
- handelsnaam
- postcode en huisnummer

Na het invullen van een zoekveld geeft het zoekscherm aan welke andere velden ingevuld moeten worden. De knop ‘Zoek’ wordt pas actief als een juiste combinatie van velden is ingevuld.

Voeg de initiator toe door in de lijst van zoekresultaten op het poppetje icoon te klikken.

3 Voeg eventueel een BAG-object aan de zaak. Zoek op (een combinatie van) straatnaam, postcode, huisnummer en woonplaats. De lijst van zoekresultaten bevat gevonden adressen. Om de bijbehorende BAG-objecten van een adres te zien klap je het adres uit door op het pijltje te klikken. De typen BAG-objecten die nu getoond worden zijn nummeraanduiding, openbare ruimte, woonplaats en pand. Klik in de lijst van zoekresultaten op het huis icoon om het BAG-object aan de zaak toe te voegen.

4 Kies de groep en eventueel de behandelaar aan wie de zaak initieel toegekend moet worden.

Nadat een zaaktype voor de nieuwe zaak gekozen is wordt de standaard groep die deze zal behandelen ingevuld. Het is mogelijk om deze groep te wijzigen of om zelf een behandelaar te kiezen. Er kan alleen een behandelaar gekozen worden die bij de gekozen groep hoort.

5 Vul de overige gegevens in

6 Klik op ‘Aanmaken’ om de actie af te ronden

<div style="page-break-after: always"></div>

# Zaak behandelen

## Overzicht

Een zaak bevat vaak verschillende gegevens zoals documenten, taken, notities en betrokkenen. Als een zaak in de ZAC geopend is dan zijn de diverse gegevens als volgt ingedeeld.

![Zaak overzicht](./images/zaak-overzicht.png)

>**A** Zaakgegevens | Dit blok bestaat uit meerdere tabbladen. De tab ‘Gegevens’ bevat de belangrijkste kenmerken van de zaak. In het tabblad ‘Historie’ zijn alle wijzigingen die bij de zaak zijn aangebracht te vinden. De tabbladen ‘Betrokkenen’, ‘Gerelateerde zaken’ en ‘BAG-objecten’ zijn alleen aanwezig als aan een zaak een betrokkene, gerelateerde zaak of een BAG-object is toegevoegd.
>**B** Documenten | Dit overzicht bevat alle documenten die aan de zaak zijn toegevoegd.
>**C** Initiator | Dit blok bevat de gegevens van de initiator van de zaak. De initiator kan een persoon of bedrijf zijn en is de klant voor wie de zaak aangemaakt is en behandeld wordt.
>**D** Handelingen | In dit menu staan de handelingen die een behandelaar tot de beschikking heeft bij het behandelen en afhandelen van een zaak. Ook de beschikbare taken en koppelingen zijn via dit menu aan te maken.
>**E** Taken | In dit blok zijn de aangemaakte taken voor de zaak in te zien.
>**F** Notities | Deze handeling in het menu opent de notities van de zaak. Tussen haakjes staat hoeveel notities de zaak heeft.
>**G** Besluiten | In dit blok zijn de vastgelegde besluiten te zien.

## Zaakgegevens bewerken

De zaakgegevens hebben in sommige gevallen een aanpassing nodig, bijvoorbeeld als de omschrijving moet worden aangepast.

De datums, de groep, de behandelaar, het communicatiekanaal, de vertwouwelijkheidsaanduiding,de omschrijving en de toelichting van een zaak zijn als geheel aan te passen door op het potlood te drukken. Als het streefdatum-veld leeg is, dan betekent dit dat voor een zaak van dit zaaktype niet met een streefdatum wordt gewerkt. Een zaak heeft wel altijd een fatale datum.

![Zaakgegevens bewerken](./images/zaakgegevens-bewerken.png)

**Stappen**

1 In een zaak in het tabblad ‘Gegevens’ klik je op het potlood

2 Het veld is nu geactiveerd. Pas de waarde aan die je wilt aanpassen in en geef de verplichte reden voor de aanpassing(en) op.

3 Klik op Opslaan om de wijziging op te slaan. As je wilt annuleren dan klik je op het kruis icoon of Annuleren, dan blijft de huidige waarde staan.

## Zaak zaakspecifiek autoriseren

Een zaak kan gevoelige informatie bevatten.
Autoriseer zo'n zaak zaakspecifiek. Dan heeft alleen een beperkte groep medewerkers toegang tot de zaak.
Andere medewerkers zien de zaak, de taken en de documenten van de zaak nergens in ZAC. Ook niet in de werklijsten en de zoekresultaten.

Deze medewerkers hebben toegang tot een zaakspecifiek geautoriseerde zaak:

- de behandelaar van de zaak
- de vorige behandelaars van de zaak, vanaf het moment van de zaakspecifieke autorisatie
- de taakbehandelaars van open taken op het moment van autoriseren, en medewerkers die daarna een taak van de zaak toegekend krijgen. Zij houden daarna toegang.
- medewerkers met de rol Zaakspecifiek geautoriseerd voor het zaaktype. De beheerder richt deze rol in.
- medewerkers die door een medewerker met bewerkrechten handmatig aan de zaak zijn toegevoegd. Zie [Medewerker toevoegen](#medewerker-toevoegen).

Ook deze medewerkers hebben altijd een andere rol voor het zaaktype nodig, bijvoorbeeld Raadpleger of Behandelaar.
Die rol bepaalt wat de medewerker met de zaak mag doen.

> De optie is alleen beschikbaar als de beheerder het zaaktype heeft ingericht voor zaakspecifieke autorisatie.

**Stappen**

1 Ken de zaak toe aan een behandelaar, als de zaak nog geen behandelaar heeft

2 In een zaak in het tabblad ‘Gegevens’ klik je op het potlood

3 Zet het vinkje bij ‘Zaak zaakspecifiek autoriseren’ aan

4 Geef de verplichte reden voor de aanpassing op

5 Klik op Opslaan

![Zaak zaakspecifiek autoriseren](./images/zaak-zaakspecifiek-autoriseren.png)

Je kunt de zaakspecifieke autorisatie later weer opheffen. Zie [Zaakspecifieke autorisatie opheffen](#zaakspecifieke-autorisatie-opheffen).

Alleen de behandelaar van de zaak en medewerkers met de rol Zaakspecifiek geautoriseerd kunnen een zaak zaakspecifiek autoriseren.
Je kunt in dezelfde stap ook een andere behandelaar kiezen. Dan geldt de nieuwe behandelaar als behandelaar.

Een zaakspecifiek geautoriseerde zaak toont een slot-icoon voor het zaaknummer. Ga met de muis over het icoon voor de tekst ‘Zaak is zaakspecifiek geautoriseerd’.

![Zaakspecifiek geautoriseerde zaak](./images/zaak-zaakspecifiek-geautoriseerd-icoon.png)

Het slot-icoon staat overal waar ZAC het zaaknummer van een zaakspecifiek geautoriseerde zaak toont. Bijvoorbeeld:

- op de zaakdetailpagina, en bij de zaak op de taak- en documentdetailpagina
- in de werkvoorraden van zaken en taken
- op de dashboardkaarten en in de zoekresultaten

### Werken met een zaakspecifiek geautoriseerde zaak

- Een zaakspecifiek geautoriseerde zaak heeft altijd een behandelaar. Je kunt de zaak niet vrijgeven.
- Als je de zaak wijzigt, dan is het veld Behandelaar verplicht. De knop Opslaan blijft uitgeschakeld tot je een behandelaar kiest.
- Je kunt de zaak aan een andere behandelaar toekennen. De vorige behandelaar houdt dan toegang tot de zaak. ZAC registreert de vorige behandelaar als Zaakspecifiek geautoriseerde medewerker op de zaak.
- Als je een taak start en een medewerker als taakbehandelaar kiest, dan krijgt deze medewerker toegang tot de zaak.
- Als je een taak aan een andere medewerker toekent, dan krijgt de nieuwe taakbehandelaar toegang. De vorige taakbehandelaar houdt toegang. Dit geldt ook voor ‘Aan mij toekennen’ en voor taken verdelen.
- Een taakbehandelaar houdt toegang als de taak is vrijgegeven of afgerond.
- Als een zaak met een open taak zaakspecifiek geautoriseerd wordt, dan krijgt de taakbehandelaar van die taak toegang tot de zaak.
- ZAC registreert een taakbehandelaar als Zaakspecifiek geautoriseerde medewerker op de zaak. De taakhistorie toont dan een regel ‘Zaakspecifiek geautoriseerde medewerker’ met de naam van de taakbehandelaar. Die regel staat er alleen als de medewerker nog geen Zaakspecifiek geautoriseerde medewerker was en niet de behandelaar van de zaak is.
- Zaakspecifiek geautoriseerde medewerkers staan niet in het tabblad ‘Betrokkenen’ van de zaak. Je ziet ze in het tabblad ‘Medewerkers’.

### Medewerkers

Het tabblad ‘Medewerkers’ toont welke medewerkers specifiek toegang hebben tot de zaak. Van elke medewerker toont het tabblad de rol op de zaak:

- Behandelaar: de huidige behandelaar van de zaak
- Zaakspecifiek geautoriseerde medewerker: de vorige behandelaars, de behandelaars van taken van de zaak en de medewerkers die handmatig aan de zaak zijn toegevoegd. Zie [Medewerker toevoegen](#medewerker-toevoegen).

Het tabblad toont geen medewerkers die toegang hebben via de rol Zaakspecifiek geautoriseerd.

> Het tabblad is alleen beschikbaar bij een zaakspecifiek geautoriseerde zaak.

![Tabblad Medewerkers](./images/zaak-tabblad-medewerkers.png)

### Medewerker toevoegen

Bij een zaakspecifiek geautoriseerde zaak kun je extra medewerkers toegang geven tot de zaak.

> De optie is alleen beschikbaar bij een zaakspecifiek geautoriseerde zaak, en alleen als je de zaak mag wijzigen.

**Stappen**

1 Kies in het menu onder ‘Koppelingen’ voor ‘Medewerker toevoegen’

2 Kies een groep. De lijst toont alleen groepen met de rol Behandelaar voor het zaaktype.

3 Kies een medewerker uit de groep. Medewerkers die al toegang hebben tot de zaak, staan niet in de lijst. Hebben alle medewerkers van de groep al toegang, dan toont ZAC een melding.

4 Klik op Toevoegen

![Medewerker toevoegen](./images/medewerker-toevoegen.png)

De toegevoegde medewerker heeft vanaf dan toegang tot de zaak, met de rechten van de eigen rol voor het zaaktype.
De zaakhistorie toont dat de medewerker is toegevoegd als Zaakspecifiek geautoriseerde medewerker. Het tabblad ‘Medewerkers’ toont de medewerker ook.
Een toegevoegde medewerker die de zaak mag wijzigen, kan zelf ook medewerkers toevoegen.

### Medewerker ontkoppelen

Bij een zaakspecifiek geautoriseerde zaak kun je de toegang van een Zaakspecifiek geautoriseerde medewerker weer intrekken.
Bijvoorbeeld als per ongeluk de verkeerde medewerker is toegevoegd.

Je kunt deze medewerkers ontkoppelen: handmatig toegevoegde medewerkers, vorige behandelaars en vorige taakbehandelaars.
De behandelaar van de zaak en de behandelaars van open taken van de zaak kun je niet ontkoppelen. Je kunt ook jezelf ontkoppelen: je hebt daarna meestal geen toegang meer tot de zaak, en ZAC brengt je naar het dashboard.

> De optie is alleen beschikbaar bij een zaakspecifiek geautoriseerde zaak, en alleen als je de zaak mag wijzigen.

**Stappen**

1 Ga in de zaak naar het tabblad ‘Medewerkers’

2 Klik bij de medewerker op het ontkoppel-icoon. Alleen medewerkers die je kunt ontkoppelen hebben dit icoon.

![Tabblad Medewerkers met ontkoppel-icoon](./images/zaak-tabblad-medewerkers-ontkoppelen.png)

3 Geef de verplichte reden op

4 Klik op Medewerker ontkoppelen

![Medewerker ontkoppelen](./images/medewerker-ontkoppelen.png)

De medewerker heeft vanaf dan geen toegang meer tot de zaak. De medewerker ziet de zaak, de taken en de documenten van de zaak niet meer in de werklijsten en de zoekresultaten.
Het tabblad ‘Medewerkers’ toont de medewerker niet meer. De zaakhistorie toont dat de Zaakspecifiek geautoriseerde medewerker is ontkoppeld, met de reden.

Heeft de medewerker de rol Zaakspecifiek geautoriseerd voor het zaaktype, dan houdt de medewerker via die rol wel toegang. Deze medewerkers staan niet in het tabblad ‘Medewerkers’.

### Zaakspecifieke autorisatie opheffen

Heeft een zaak geen zaakspecifieke autorisatie meer nodig, dan kun je deze opheffen. De zaak is daarna weer een gewone zaak.

> De optie is alleen beschikbaar als je de zaak mag wijzigen.

**Stappen**

1 In een zaak in het tabblad ‘Gegevens’ klik je op het potlood

2 Zet het vinkje bij ‘Zaak zaakspecifiek autoriseren’ uit

3 Geef de verplichte reden voor de aanpassing op

4 Klik op Opslaan

5 ZAC vraagt of je de zaakspecifieke autorisatie wilt opheffen. Klik op Opheffen. Klik je op Sluiten, dan slaat ZAC niets op.

Na het opheffen:

- hebben alle medewerkers met een rol voor het zaaktype weer toegang tot de zaak, met de rechten van die rol
- verdwijnen het slot-icoon en het tabblad ‘Medewerkers’
- kun je de zaak weer vrijgeven
- haalt ZAC alle Zaakspecifiek geautoriseerde medewerkers van de zaak. De zaakhistorie toont dit, met de reden.

Autoriseer je de zaak later opnieuw zaakspecifiek, dan hebben de eerder toegevoegde medewerkers geen toegang meer. Voeg ze zo nodig opnieuw toe.

## Locatie koppelen

Met het menu item 'Locatie koppelen' is het mogelijk om een locatie bij een zaak vast te leggen. Van de gekozen locatie worden de coördinaten vastgelegd. Deze locatie kan op de kaart bekeken worden door met de muisaanwijzer op de locatie te klikken. Door de vastgelegde locatie tab te openen in de kaart kan ook het dichtstbijzijnde adres bij die locatie bekeken worden.

**Stappen:**

1 In een zaak met het menu item 'Locatie koppelen' kies je een locatie:
- een locatie kan gezocht worden op straatnaam, huisnummer, postcode of plaatsnaam. Het is ook mogelijk om de locatie in de kaart met een muisklik te selecteren.

2 Vul de verplichte reden voor het vastleggen van de locatie in

3 Klik op ‘Opslaan’ om de locatie te koppelen

![Locatie koppelen](./images/locatie-vastleggen-wijzigen-1.png)

## Locatie wijzigen

**Stappen**

1 In de tab 'Locatie' kan je de locatie bekijken en aanpassen door op het potloodje te klikken. Hiermee opent weer hetzelfde formulier als bij 'Locatie koppelen'

![Locatie wijzigen ](./images/locatie-vastleggen-wijzigen-2.png)

2 Kies de nieuwe locatie en vul het verplichte reden-veld in

3 Klik op opslaan om de nieuwe locatie vast te leggen

## Locatie ontkoppelen

Het is ook mogelijk een locatie te ontkoppelen.

**Stappen:**

1 In een zaak in het tabblad ‘Locatie’ klik je op het ontkoppelicoon

2 Vul de verplichte reden voor het ontkoppelen van de locatie in

3 Klik op ‘Opslaan’ om de locatie te ontkoppelen

![Locatie verwijderen](./images/locatie-verwijderen.png)

## Zaak opschorten

Als de streef- en fatale datum van een zaak aanwezig zijn, kunnen deze eenmalig vanuit de zaakgegevenspagina opgeschort worden. De behandelaar kan zelf de verwachte duur (in kalenderdagen) van de opschorting invullen waarmee het systeem de nieuwe verwachte streef- en fatale datum berekent. De zaak kan daarna door de behandelaar hervat worden waarna het werkelijke aantal dagen dat de opschorting heeft geduurd bij de oorspronkelijke streef- en fatale datum wordt opgeteld.

Merk op: een zaak kan ook opgeschort worden via het starten van de ‘Aanvullende informatie opvragen’ taak, als niet eerder een opschortingsactie is uitgevoerd.

De zaak opschorten-knop bevindt zich in het linker menu onder Actie en is herkenbaar aan het pauze knop icooen.

![Zaak opschorten](./images/zaak-opschorten.png)

**Stappen:**

1 In een zaak in het linker menu onder Actie ga naar Zaak opschorten en klik hier op.

2 Vul de opschortduur in kalenderdagen in óf kies de nieuwe streef- en/of fatale datum die de zaak moet krijgen. Als een van de velden wordt ingevuld dan berekent het systeem automatisch de waarde van de andere.

![Opschortduur](./images/opschortduur.png)

3 Vul het verplichte reden veld in en Klik op ‘Zaak opschorten’ om de opschorting door te voeren

Een opgeschorte zaak kan door een behandelaar hervat worden vanaf dezelfde plek in het linker menu onder Actie als Zaak opschorten, met Zaak hervatten. Een opgeschorte zaak is te herkennen aan een indicatie en aan het pauze icoon dat bij het datumblok zichtbaar is en aangeeft dat de zaak ‘gepauzeerd’ is. De verwachte duur van de opschorting wordt ook aangegeven onder de startdatum.

Merk op: een zaak kan ook hervat worden bij het afronden van de ‘Aanvullende informatie opvragen’ taak. Nadat de hervatting is uitgevoerd dan wordt de daadwerkelijke duur van de opschorting berekend en opgeteld bij de oorspronkelijke fatale datum.

![Zaak hervatten](./images/zaak-hervatten.png)

**Stappen:**

1 In een zaak in het linker menu onder Actie kies Zaak hervatten.

2 Vul de reden voor het hervatten in.

3 Klik op ‘Zaak hervatten’ om de opschorting te beëindigen

## Zaak verlengen

>Zaak verlengen moet wel in het zaaktype zijn ingesteld.

Als de streef- en fatale datum van een zaak aanwezig zijn, kunnen deze eenmalig vanuit de zaakgegevenspagina verlengd worden. De behandelaar kan zelf de duur (in kalenderdagen) van de verlenging invullen waarmee het systeem de nieuwe streef- en fatale datum berekent. De maximaal toegestane duur van de verlenging is afhankelijk van het zaaktype.

De Zaak verlengen knop bevindt zichin het linker menu onder Actie en is herkenbaar aan het klok icoon met de pijl eromheen.

![Zaak verlengen](./images/zaak-verlengen.png)

**Stappen:**

1 Kies in een zaak in het linker menu onder Actie voor 'Zaak verlengen'.

2 Vul de verlengingsduur in kalenderdagen in óf kies de nieuwe streef- en/of fatale datum die de zaak moet krijgen. Als een van de velden wordt ingevuld dan berekent het systeem automatisch de waarde van de andere. De maximale verlengduur is per zaaktype ingesteld en kan niet overschreden worden, deze is aangegeven onder het Verlengduur veld.

3 Geef aan of de streefdatum van de openstaande taken ook verlengd moeten worden

![Streefdatum ook verlengen](./images/streefdatum-ook-verlengen.png)

4 Klik op ‘Zaak verlengen’ om de verlenging door te voeren

## Brondatum zetten

Als een zaak is afgehandeld met een resultaattype waarbij de afleidingswijze brondatum is ingesteld op 'Eigenschap', kan de behandelaar de zaak afsluiten zonder de brondatum in te vullen.
In dat geval kan de recordmanager bij een afgesloten zaak alsnog de brondatum zetten.

De 'Brondatum zetten' knop bevindt zich in dat geval in het linker menu onder Actie en is herkenbaar aan het kalender-icoon.

![Brondatum zetten](./images/menuitem-brondatum-zetten.png)

**Stappen:**

1 Kies in een zaak in het linker menu onder Actie voor 'Brondatum zetten'.

2 Vul de brondatum in:

![Brondatum zetten](./images/brondatum-zetten.png)

Het getoonde label voor de datum komt overeen met de waarde van het veld 'Definitie' van de gekoppelde eigenschap bij het zaaktype.

3 Klik op 'Brondatum zetten'.

## Verdere acties

Een zaak is te behandelen met behulp van de verdere acties die onder Zaak in het linker menu beschikbaar zijn. Een groot deel van de acties zijn standaard en altijd beschikbaar. Per fase van het afhandelproces is een aantal extra acties beschikbaar, dit zijn met name de taken, te vinden onder Taak starten in het linker menu.

Het afhandelproces bestaat uit twee fases, in het volgende schema zijn de taken en acties die in de fases te gebruiken zijn te zien. Een actie die niet in een fase zit is altijd beschikbaar.

![Generiek afhandelproces](./images/generiek-afhandelproces.png)

### Ontvangstbevestiging sturen

Met deze actie kan een ontvangstbevestiging per e-mail naar de initiator of een betrokkene gestuurd worden. De mail wordt als document aan de zaak toegevoegd.

**Stappen:**

1 In een zaak kies je actie *Ontvangstbevestiging sturen*

2 Kies eventueel de afzender van de ontvangstbevestiging, dit is het mailadres van waaruit de mail verstuurd wordt.

3 Vul de ontvanger in, dit is het mailadres waar de mail naartoe wordt gestuurd. Hier kan één adres worden ingevuld. Als het mailadres van de initiator bekend is dan kan je deze direct toevoegen door op het poppetje icoon in het veld te klikken.

4 Vul het onderwerp in, deze wordt overgenomen uit het template en kan aangepast worden

5 Maak het bericht op, dit is de body van de e-mail die een standaard vulling heeft vanuit het template en kan aangepast worden.

6 Voeg eventueel een bijlage toe, alle documenten die aan de zaak zijn toegevoegd kunnen als bijlage aan de e-mail worden toegevoegd.

7 Klik op ‘Versturen’ om de actie af te ronden

Zolang er geen ontvangstbevestiging handmatig of automatisch is verstuurd blijft er een indicatie staan in de zaak:

![Geen ontvangstbevestiging verstuurd](./images/geen-onvangstbevestiging-verstuurd.png)

### E-mail versturen

Met deze actie wordt een e-mail vanuit de zaak verstuurd. De mail wordt als document aan de zaak toegevoegd.

**Stappen:**

1 In een zaak kies je actie *E-mail versturen*

2 Kies eventueel de afzender van de mail, dit is het mailadres van waaruit de mail verstuurd wordt.

3 Vul de ontvanger in, dit is het mailadres waar de mail naartoe wordt gestuurd. Hier kan één adres worden ingevuld. Als het mailadres van de initiator bekend is dan kan je deze direct toevoegen door op het poppetje icoon in het veld te klikken.

4 Kies de vertrouwelijkheidaanduiding voor het document (PDF van de e-mail) dat aan de zaak wordt toegevoegd. Dit veld is verplicht en staat niet standaard ingevuld.

5 Vul het onderwerp in, deze wordt overgenomen uit het template en kan aangepast worden

6 Maak het bericht op, dit is de body van de e-mail die een standaard vulling heeft vanuit het template en kan aangepast worden

7 Voeg eventueel een bijlage toe, alle documenten die aan de zaak zijn toegevoegd kunnen als bijlage aan de e-mail worden toegevoegd

8 Klik op ‘Versturen’ om de actie af te ronden

### Document maken

Deze actie maakt het mogelijk om een document met sjablonen in een documentcreatieapplicatie een document te maken en aan de zaak toe te voegen.  
> Deze optie moet in het zaaktype aanstaan, anders is deze niet zichtbaar in het menu

**Stappen**

1 In een zaak kies je actie *Document maken*

2 Kies de sjabloongroep en daarvan het sjabloon van het te maken document en vul de titel in en als gewenst een beschrijving

3 Pas als gewenst de creatiedatum en behandelaar aan

4 Klik op de Toevoegen knop om de documentcreatieapplicatie te starten. Deze opent in een nieuw tabblad

5 Maak het document en klik op Klaar en sluit dit tabblad af

6 Het document is aan de zaak toegevoegd en beschikbaar in het documentenoverzicht

### Document toevoegen

Om een bestaand document aan een zaak toe te voegen kan deze actie gebruikt worden. De verplichte metadata moeten worden ingevuld bij het toevoegen.

Als het document de status ‘Definitief’ krijgt dan kan het niet meer aangepast worden. Als een ontvangstdatum wordt ingevuld dan wordt de status automatisch op Definitief gezet. Ook bij het toevoegen van een document aan een beëindigde zaak wordt de status automatisch op Definitief gezet. Met deze actie kunnen meerdere documenten tegelijkertijd worden toegevoegd. Bij een opvolgend toe te voegen document worden de metadata overgenomen van de vorige.

**Stappen**

1 In een zaak kies je actie *Document toevoegen*

2 Upload een document en vul bijbehorende metadata van het document in

3 Klik op Nog een document toevoegen om direct een volgend document toe te voegen. Vul voor dit document ook de metadata.

4 Klik op Opslaan

5 Het document is aan de zaak toegevoegd en beschikbaar in het documentenoverzicht

### Document verzenden

Als een of meerdere documenten door een behandelaar zelf per post verzonden worden dan kan dit met de ‘Document verzenden’ actie vastgelegd worden. Een document wordt dan voorzien van een verzenddatum en een ‘is verzonden’ indicatie zodat het duidelijk is dat dit document is verzonden en wanneer dit is gebeurd. Alleen documenten die aan de voorwaarden voor verzenden voldoen kunnen met deze actie worden verzonden.

**Stappen**

1 In een zaak kies je actie *Document verzenden*

2 Selecteer het document dat verzonden wordt

In de lijst van te verzenden documenten staan alleen documenten die:

- van het bestandstype PDF zijn
- status ‘Definitief’ hebben
- geen ontvangstdatum hebben
- niet de vertrouwelijkheidsaanduiding ‘Geheim, Zeer geheim’ of ‘Confidentieel’ hebben

3 Vul de datum in dat het document verzonden wordt

4 Vul een toelichting in

5 Klik op ‘Verzenden’

Nadat de actie is afgerond is het document voorzien van een ‘is verzonden’ indicatie.

![Document verzenden](./images/document-verzenden.png)

>Zweef met de muis over de indicatie om de verzenddatum te zien!

### Zaak afbreken

In sommige gevallen is het nodig om een zaak vroegtijdig af te breken zonder de fasen van de behandeling te doorlopen. Dit is bijvoorbeeld het geval als een klant het verzoek intrekt. Om een zaak te beëindigen zonder de procesfasen te doorlopen is de Zaak afbreken actie beschikbaar. Hiermee hoeft alleen de reden voor het afbreken ingevuld te worden. De ingevulde reden bepaalt ook het resultaat van de zaak waardoor de zaak op de juiste manier gearchiveerd wordt.

**Stappen**

1 In een zaak kies je actie *Zaak afbreken*

2 Kies de reden dat de zaak wordt afgebroken

3 Klik op ‘Zaak afbreken’

### Intake afronden

Als de intake fase is afgerond dan kan de zaak naar de volgende fase gebracht worden met deze actie. Deze actie is alleen beschikbaar als alle 'Aanvullende informatie' taken zijn afgerond. In het dialoogvenster moet aangegeven worden of de zaak ontvankelijk is of niet. Als ‘Ja’ wordt gekozen dan wordt de intake fase afgerond en wordt de 'In behandeling' fase gestart. Als ‘Nee’ wordt gekozen dan wordt de zaak beëindigd. Er kan in beide gevallen gekozen worden om een e-mail te versturen.

**Stappen**

1 In een zaak kies je actie *Intake afronden*

2 Maak een keuze of de zaak ontvankelijk is

Als ‘Ja’ wordt gekozen ga dan verder met stap 3 en 4. Bij ‘Nee’ ga je naar stap 5 en verder.

3 Geef aan of je een bericht over het in behandeling nemen per mail wilt versturen. Als je hiervoor kiest controleer dan eerst of de afzender van de mail, dit is het mailadres van waaruit de mail verstuurd wordt, juist is. Daarna vul je het e-mailadres van de ontvanger in. Als het e-mailadres van de initiator bekend is dan kan je deze direct toevoegen door op het poppetje icoon in het veld te klikken. Om de inhoud van het bericht te bekijken klik je op het pijltje in het ‘Bericht’ veld.

4 Klik of ‘Intake afronden’. De actie is nu afgerond.

5 Vul de reden in dat de zaak niet ontvankelijk is. Deze reden wordt vastgelegd in de zaakhistorie.

6 Geef aan of je een bericht over het niet in behandeling nemen per mail wilt versturen. Als je hiervoor kiest dan vul je het e-mailadres van de ontvanger in.

7 Klik of ‘Intake afronden’. De actie is nu afgerond.

### Initiator koppelen

De initiator van een zaak is de persoon of het bedrijf die het verzoek heeft geïnitieerd. Een zaak kan bij het aanmaken deze initiator al toegekend hebben. Als dit niet het geval is dan kan handmatig een initiator worden toegevoegd.

Als geconfigureerd bij het betreffende zaaktype, dan is de initiator bij een zaak bovenaan het zaakgegevensscherm te vinden. Als er geen initiator is toegekend dan staat in dit blok ‘geen initiator’ vermeld. Met het ‘Initiator toevoegen’ icoon kan een persoon of bedrijf worden gezocht en worden toegekend.

![Initiator koppelen](./images/initiator-toekennen.png)

Als een zaak wel een initiator heeft toegekend gekregen dan kan deze gewijzigd worden met het potlood icoon, of ontkoppeld worden met het 'ontkoppel' icoon, deze zijn dan beschikbaar in plaats van het ‘initiator koppelen’ icoon.

![Initiator wijzigen](./images/initiator-wijzigen.png)

Als relevant voor de toegekende initiator zal er een indicatie zichtbaar worden in de vorm van een icoon. De volgende indicatoren zijn er mogelijk:
 - In onderzoek
 - Geheimhouding op persoonsgegevens
 - Overleden
 - Niet-ingezetene
 - Onder curatele
 - Opschorten bijhouden
 - Emigratie
 - Ministerieel besluit
 
![Initiator indicatie](./images/Inidicator-initiator.png)

>Het telefoonnummer en e-mailadres van de initiator komen uit een andere bron dan de persoonsgegevens en zijn niet altijd aanwezig!

**Stappen**

1 In een zaak klik je op de ‘Initiator toevoegen’ icoon (poppetje +) of op de ‘Initiator wijzigen’ icoon (potlood)

2 In het scherm dat opent kies je bovenin voor een persoon of bedrijf

3 Zoek de persoon of het bedrijf
Een persoon kan gezocht worden op een aantal velden, dit zijn:
- bsn
- geslachtsnaam en geboortedatum
- geslachtsnaam, voornamen en gemeentecode
- postcode en huisnummer
- gemeentecode, huisnummer en straat

Een bedrijf of rechtspersoon kan gezocht worden op de volgende velden:
- KvK-nummer
- vestigingsnummer
- RSIN (rechtspersoon)
- handelsnaam
- postcode en huisnummer

Na het invullen van een zoekveld geeft het zoekscherm aan welke andere velden ingevuld moeten worden. De knop ‘Zoek’ wordt pas actief als een juiste combinatie van velden is ingevuld.

4 Klik in de lijst van zoekresultaten op het poppetje icoon om een persoon of bedrijf aan de zaak toe te kennen.
De initiator verschijnt nadat deze is toegevoegd boven in het zaakgegevensscherm. Via het oog icoon is het mogelijk om naar de persoons- of bedrijfsgegevenspagina te gaan. Het is mogelijk om de initiator te verwijderen door op het prullenbak icoon te klikken.

Als de initiator een bedrijf is dan kunnen extra gegevens over het bedrijf worden opgehaald via het ‘Volledig profiel ophalen’ icoon.

![Extra gegevens initiator](./images/extra-gegevens-initiator.png)

>Klik op het pijltje rechtsboven om de gegevens in- en uit te klappen!
>Klik op het oog icoon om naar de persoons- of bedrijfsgegevenspagina te gaan!
>Klik op het pagina icoon om meer bedrijfsgegevens op te halen. Deze functie is alleen voor een bedrijf beschikbaar!

### Betrokkene koppelen

Een betrokkene is een persoon of bedrijf die een rol speelt bij een zaak. Deze kunnen, als bij het betreffende zaaktype geconfigureerd, handmatig aan een zaak worden toegevoegd op een vergelijkbare wijze als het toekennen van een initiator. Een zaak kan meerdere betrokkenen hebben.

**Stappen**

1 In een zaak kies je de actie *Betrokkene koppelen*

2 In het scherm dat opent kies je bovenin voor een persoon of bedrijf

3 Kies de soort betrokkenheid van de betrokkene

4 Vul een toelichting in, deze wordt vastgelegd in de zaakhistorie

5 Zoek de persoon of het bedrijf

Een persoon kan gezocht worden op een aantal velden, dit zijn:

- bsn
- geslachtsnaam en geboortedatum
- geslachtsnaam, voornamen en gemeentecode
- postcode en huisnummer
- gemeentecode, huisnummer en straat

Een bedrijf of rechtspersoon kan gezocht worden op de volgende velden:

- KvK-nummer
- vestigingsnummer
- RSIN (rechtspersoon)
- handelsnaam
- postcode en huisnummer

Na het invullen van een zoekveld geeft het zoekscherm aan welke andere velden ingevuld moeten worden. De knop ‘Zoek’ wordt pas actief als een juiste combinatie van velden is ingevuld.

6 Klik in de lijst van zoekresultaten op het poppetje icoon om een persoon of bedrijf aan de zaak toe te voegen

Betrokkenen zijn nadat ze zijn toegevoegd te vinden onder de tab ‘Betrokkenen’ in het zaakgegevensscherm. Deze tab is niet bij de zaak aanwezig als er geen betrokkene is toegevoegd.

Vanuit het overzicht is het via het oog icoon mogelijk om naar de persoons- of bedrijfsgegevenspagina te gaan. Daarnaast kan een betrokkene ontkoppeld worden door op het ontkoppel icoon te klikken (een reden is verplicht).

![Betrokkene gegevens en ontkoppelen](./images/betrokkene-gegevens-en-ontkoppelen.png)

>De letter achter de identificatie geeft aan of het een persoon, vestiging of rechtspersoon betreft.
>Klik op de drie puntjes om de naam van de betrokkene op te halen en te tonen.

### BAG-object toevoegen

Met deze actie kan een adres en andere typen BAG-objecten uit de Basisregistratie adressen en gebouwen (BAG) aan een zaak worden toegevoegd.

**Stappen:**

1 In een zaak kies je in het menu de 'Koppelingen' actie *BAG object koppelen*

2 In het scherm dat opent zoek je of postcode, of straatnaam (met of zonder nummer), of plaats. Of een combinatie of deze 3 opties.

De lijst van zoekresultaten bevat gevonden adressen. Om de bijbehorende BAG-objecten van een adres te zien klap je het adres uit door op het pijltje te klikken. De typen BAG-objecten die nu getoond worden zijn nummeraanduiding, openbare ruimte, woonplaats en pand.

3 Klik in de lijst van zoekresultaten op het huis icoon om het BAG-object aan de zaak toe te voegen. Het BAG-object wordt direct aan de zaak toegevoegd terwijl het ‘BAG-object toevoegen’ scherm nog open is. Als je de gewenste objecten gekoppeld hebt sluit je het scherm door op het kruisje te klikken.

BAG-objecten zijn nadat ze zijn toegevoegd te vinden onder de tab ‘BAG objecten’ in het zaakgegevensscherm. Deze tab is niet bij de zaak aanwezig als er geen BAG-object is toegevoegd.

Vanuit het overzicht is het via het oog icoon mogelijk om naar de BAG-objecten gegevenspagina te gaan. Daarnaast kan een BAG-object ontkoppeld worden door op het ontkoppel icoon te klikken (een reden is verplicht).

![BAG gegevens en ontkoppelen](./images/bag-gegevens-en-ontkoppelen.png)

## Taken

### Werking van taken

Tijdens het behandelen van een zaak zijn er taken beschikbaar. Een taak is een activiteit die nodig is voor de behandeling van de zaak die door een collega binnen de organisatie moet worden uitgevoerd, bijvoorbeeld de uitkomst van aanvullend gevraagde informatie vastleggen of een goedkeuring geven. De medewerker die de taak uitvoert werkt ook in de ZAC en krijgt de taak toegekend.

Een taak is beschikbaar in het actiemenu en wordt aangemaakt door de behandelaar van een zaak. Iedere fase van het afhandelproces heeft een of meerdere taken die in die fase gebruikt kunnen worden. Taken kunnen herhaaldelijk worden uitgevoerd. Alle taken moeten afgehandeld zijn om de zaak naar de volgende fase door te zetten.

Een taak bestaat uit twee delen: het taakstartscherm en het taakbehandelscherm.

### Starten van taken

In het taakstartscherm kan de zaakbehandelaar de gegevens die voor de taak gelden invullen. In sommige taken is het ook mogelijk om een document aan te vinken dat van belang voor de taak is. Als een taak per e-mail wordt uitgezet dan kan in dit scherm ook het e-mailadres worden ingevuld. Tot slot kan de zaakbehandelaar in dit scherm kiezen aan welke groep en eventueel aan welke behandelaar de taak wordt toegekend. Het taakbehandelscherm bevat de gegevens en velden die de taakbehandelaar nodig heeft om de uitkomst van de taak vast te leggen.

***Beschikbare taak in de ‘Intake’ fase***

Taak: Aanvullende informatie

Deze taak is bedoeld om ontbrekende informatie op te vragen bij de klant of een belanghebbende. De taak ondersteunt deze activiteit door een mail te versturen, de zaak eventueel op te schorten, de uiterlijke afhandeldatum vast te leggen en een taak aan te maken om deze datum te kunnen bewaken.

***Beschikbare taken in de ‘In behandeling’ fase***

Taak: Advies intern

Deze taak is bedoeld om aan een adviseur een advies over de zaak te vragen. De adviseur is een groep of een medewerker die ook in de ZAC werkt. Het gevraagde advies kan betrekking hebben op een document, maar dat is niet verplicht. De taak ondersteunt de adviseur bij het vastleggen van het advies en kan door de behandelaar van de zaak gebruikt worden om de voortgang van de activiteit te bewaken.

Taak: Advies extern

Deze taak is bedoeld om aan een adviseur die niet in de ZAC werkt een advies over de zaak te vragen. Het gevraagde advies kan betrekking hebben op een document, maar dat is niet verplicht. De taak ondersteunt deze activiteit door een mail naar de adviseur te sturen, de vraag vast te leggen en kan door de behandelaar van de zaak gebruikt worden om de voortgang van de activiteit te bewaken.

Taak: Goedkeuren

Deze taak is bedoeld om aan een goedkeuring van iets over de zaak te vragen, bijvoorbeeld een voorgenomen oplossingsrichting of besluit. De goedkeurder is een groep of een medewerker die ook in de ZAC werkt. De goedkeuring kan betrekking hebben op een document, maar dat is niet verplicht.

Taak: Document verzenden

Deze taak is bedoeld om een document door een interne groep of medewerker te laten verzenden.

### Inzien en behandelen van taken

Nadat een taak is aangemaakt verschijnt deze in het overzicht van taken. Vanuit het overzicht kan een taak geopend worden om deze te bekijken of te behandelen.

![Taken bekijken](./images/taken-bekijken.png)

>Klik op het schuifje om ook de eerder afgeronde taken in het overzicht te zien.
>Klik op het uitklappijltje in de kolomkop om meer gegevens over de taken te zien.

Na het tussentijds opslaan of afronden van een taak ga je terug naar de plek waar je de taak hebt geopend: de zaak, het dashboard of de takenwerkvoorraad. Heb je de taak via een directe link, via zoeken of in een nieuw tabblad geopend, dan ga je naar het dashboard. Heb je de taak vanuit een e-mail geopend, dan blijf je op de taak staan.

### Werking van de Taak: Aanvullende informatie

Deze taak is bedoeld om ontbrekende informatie op te vragen bij de klant of een belanghebbende. Om de taak aan te maken volg je de volgende stappen:

**Stappen:**

1 In een zaak kies je de taak *Aanvullende informatie*

2 In het taakstartscherm dat opent, controleer je eerst of de afzender van de mail, dit is het mailadres van waaruit de mail verstuurd wordt, juist is. Daarna vul je het e-mailadres van de ontvanger in. Als het e-mailadres van de initiator bekend is dan kan je deze direct toevoegen door op het poppetje icoon in het veld te klikken.

3 Maak het bericht van de e-mail op. Deze is op basis van een mailtemplate voorgevuld.

Het is bij het opmaken van het bericht mogelijk om gebruik te maken van variabelen. Deze zijn in het menu bij het bericht beschikbaar en kunnen vanuit de lijst in het bericht geplaatst worden. Na het verzenden van de mail worden deze gevuld met de waarde die ze representeren.

4 Voeg eventueel een bijlage aan de mail toe door deze te selecteren

5 De fatale datum is de datum dat de taak uiterlijk moet zijn afgehandeld, deze is bepaald op basis van een instelling in de ZAPs en kan eventueel worden aangepast.

6 Als je de zaak wilt opschorten dan vink je deze optie aan. De streef- en fatale datum van de zaak worden dan opgeschort tot de datum die als fatale datum bij de taak is aangegeven (zie de vorige stap). Een zaak kan maar eenmaal opgeschort worden dus als dit al een keer gebeurd is dan is deze optie niet beschikbaar

7 Kies de groep en/of de behandelaar aan wie de taak toegekend moet worden

De groep is voor ingevuld op basis van een instelling in de ZAPs. Het is mogelijk om deze groep te wijzigen of om zelf een behandelaar te kiezen. Er kan alleen een behandelaar gekozen worden die bij de gekozen groep hoort.

8 Klik op ‘Starten’ om de taak aan te maken

De taak verschijnt nu bij de zaak in het overzicht van taken. Om de taak te behandelen kan deze via het oog icoon geopend worden vanuit dit overzicht. Daarnaast is de taak beschikbaar via de werklijsten. Volg de volgende stappen om de taak te behandelen.

**Stappen:**

1 Open de taak door op het oog icoon te klikken

Bovenaan de taak is de verzonden mail te zien. Deze mail is ook als document bij de zaak beschikbaar.

2 Vul de gevraagde gegevens van de taak in.

3 Als de zaak is opgeschort is het mogelijk om bij het afronden van deze taak de zaak automatisch te laten hervatten. Geef bij ‘Zaak hervatten’ aan of dit gewenst is. Deze optie is alleen beschikbaar als de zaak is opgeschort.

4 Als het nodig is om een document aan de zaak toe te voegen of een nieuw document te maken dan zijn deze acties beschikbaar in het linker menu

5 Klik op ‘Opslaan en afronden’ om de taak af te ronden. Met de knop ‘Tussentijds opslaan’ worden de vastgelegde gegevens opgeslagen maar, wordt de taak niet afgerond.

### Werking van de Taak: Advies intern

Deze taak is bedoeld om een advies over de zaak te vragen bij een interne adviseur. Om de taak aan te maken volg je de volgende stappen:

**Stappen:**

1 In een zaak kies je de taak *Advies intern*

2 In het taakstartscherm dat opent, vul je vraag voor de adviseur in. Als er relevante documenten zijn waar de adviseur naar moet kijken dan vink je deze in.

3 Kies de groep en/of de behandelaar aan wie de taak toegekend moet worden

De groep is voor ingevuld op basis van een instelling in de ZAPs. Het is mogelijk om deze groep te wijzigen of om zelf een behandelaar te kiezen. Er kan alleen een behandelaar gekozen worden die bij de gekozen groep hoort.

4 Klik op ‘Starten’ om de taak aan te maken

De taak verschijnt nu bij de zaak in het overzicht van taken. Om de taak te behandelen kan deze via het oog icoon geopend worden vanuit dit overzicht. Daarnaast is de taak beschikbaar via de werklijsten. Volg de volgende stappen om de taak te behandelen:

**Stappen:**

1 Open de taak door op het oog icoon te klikken

Bovenaan de taak is de vraag en eventuele door de behandelaar geselecteerde relevante documenten te zien. De documenten kunnen bekeken of gedownload worden door op de knoppen in de regel te klikken. Ctrl + oog icoon opent het document in een nieuw tabblad.

2 Vul de gevraagde gegevens van de taak in.

3 Als het nodig is om een document aan de zaak toe te voegen of een nieuw document te maken dan zijn deze acties beschikbaar in het linker menu

4 Klik op ‘Opslaan en afronden’ om de taak af te ronden. Met de knop ‘Tussentijds opslaan’ worden de vastgelegde gegevens opgeslagen maar, wordt de taak niet afgerond.

### Werking van de Taak: Goedkeuren

Deze taak is bedoeld om een goedkeuring over de zaak te vragen bij een interne groep of medewerker. Om de taak aan te maken volg je de volgende stappen:

**Stappen:**

1 In een zaak kies je de taak *Goedkeuren*

2 In het taakstartscherm dat opent, vul je vraag voor de goedkeurder in. Als er relevante documenten zijn waar de goedkeurder naar moet kijken dan vink je deze in.

3 Kies de groep en/of de behandelaar aan wie de taak toegekend moet worden

De groep is voor ingevuld op basis van een instelling in de ZAPs. Het is mogelijk om deze groep te wijzigen of om zelf een behandelaar te kiezen. Er kan alleen een behandelaar gekozen worden die bij de gekozen groep hoort.

4 Klik op ‘Starten’ om de taak aan te maken

De taak verschijnt nu bij de zaak in het overzicht van taken. Om de taak te behandelen kan deze via het oog icoon geopend worden vanuit dit overzicht. Daarnaast is de taak beschikbaar via de werklijsten. Volg de volgende stappen om de taak te behandelen:

**Stappen:**

1 Open de taak door op het oog icoon te klikken

Bovenaan de taak is de vraag en eventuele door de behandelaar geselecteerde relevante documenten te zien. De documenten kunnen bekeken of gedownload worden door op de knoppen in de regel te klikken. Ctrl + oog icoon opent het document in een nieuw tabblad.

2 Vul de gevraagde gegevens van de taak in.

3 Plaats als dit nodig is een digitale ondertekening op het document door de checkbox in de regel van het document aan te vinken

4 Als het nodig is om een document aan de zaak toe te voegen of een nieuw document te maken dan zijn deze acties beschikbaar in het linker menu

5 Klik op ‘Opslaan en afronden’ om de taak af te ronden. Met de knop ‘Tussentijds opslaan’ worden de vastgelegde gegevens opgeslagen, maar wordt de taak niet afgerond.

### Werking van de Taak: Advies extern

Deze taak is bedoeld om een advies dat bij een externe adviseur is gevraagd vast te leggen bij de zaak. Een externe adviseur is iemand die niet in de ZAC werkt en dus ook iet de taak kan afhandelen. Deze taak is dan ook bedoeld om het gevraagde advies vast te leggen en zo inzichtelijk te maken dat dit gedaan is. Verder kan de aangemaakte taak gebruikt worden om de voortgang te bewaken en het gegeven advies in vast te leggen. Om de taak aan te maken volg je de volgende stappen:

**Stappen:**

1 In een zaak kies je de taak *Advies extern*

2 In het taakstartscherm dat opent, vul je vraag die je aan de adviseur hebt gesteld in. Vul ook in wie de adviseur is aan wie je de vraag gesteld hebt en via welke bron je dat gedaan hebt. Zo is het voor de betrokken groep inzichtelijk op welk moment welke vraag aan wie gesteld is.

3 Kies de groep en/of de behandelaar aan wie de taak toegekend moet worden.

De groep is voor ingevuld op basis van een instelling in de ZAPs. Het is mogelijk om deze groep te wijzigen of om zelf een behandelaar te kiezen. Er kan alleen een behandelaar gekozen worden die bij de gekozen groep hoort.

4 Klik op ‘Starten’ om de taak aan te maken

De taak verschijnt nu bij de zaak in het overzicht van taken. Om de taak te behandelen kan deze via het oog icoon geopend worden vanuit dit overzicht. Daarnaast is de taak beschikbaar via de werklijsten. Volg de volgende stappen om de taak te behandelen:

**Stappen:**

1 Open de taak door op het oog icoon te klikken

Bovenaan de taak zijn de gegevens van het gevraagde advies te zien.

2 Vul de gevraagde gegevens van de taak in.

3 Als het nodig is om een document aan de zaak toe te voegen of een nieuw document te maken dan zijn deze acties beschikbaar in het linker menu

4 Klik op ‘Opslaan en afronden’ om de taak af te ronden. Met de knop ‘Tussentijds opslaan’ worden de vastgelegde gegevens opgeslagen, maar wordt de taak niet afgerond.

### Werking van de Taak: Document verzenden

Deze taak is bedoeld om een document door een interne groep of medewerker te laten verzenden. Het is een alternatief van de _actie_ Document verzenden waarbij je als behandelaar zelf het document verzendt. Nadat de taak is afgerond wordt ook hier het document dan voorzien van een verzenddatum en een ‘is verzonden’ indicatie zodat het duidelijk is dat dit document is verzonden en wanneer dit is gebeurd. Alleen documenten die aan de voorwaarden voor verzenden voldoen kunnen met deze taak worden verzonden.

Om de taak aan te maken volg je de volgende stappen:

**Stappen:**

1 In een zaak kies je de taak *Document verzenden*

2 In het taakstartscherm dat opent, selecteer je het document dat verzonden moet worden.

In de lijst van te verzenden documenten staan alleen documenten die:

- van het bestandstype PDF zijn
- status ‘Definitief’ hebben
- geen ontvangstdatum hebben
- niet de vertrouwelijkheidsaanduiding ‘Geheim, Zeer geheim’ of ‘Confidentieel’ hebben

3 Vul een toelichting op de taak in, deze is door de behandelaar van de taak te zien

4 Kies de groep en/of de behandelaar aan wie de taak toegekend moet worden

De groep is vooringevuld op basis van een instelling in de ZAPs. Het is mogelijk om deze groep te wijzigen of om zelf een behandelaar te kiezen. Er kan alleen een behandelaar gekozen worden die bij de gekozen groep hoort.

5 Klik op ‘Starten’ om de taak aan te maken

De taak verschijnt nu bij de zaak in het overzicht van taken. Om de taak te behandelen kan deze via het oog icoon geopend worden vanuit dit overzicht. Daarnaast is de taak beschikbaar via de werklijsten. Volg de volgende stappen om de taak te behandelen:

**Stappen:**

1 Open de taak door op het oog icoon te klikken

Bovenaan de taak is het document dat verzonden moet worden te zien, dit kunnen er meerdere zijn. De documenten kunnen bekeken of gedownload worden door op de knoppen in de regel te klikken. Ctrl + oog icoon opent het document in een nieuw tabblad.

2 Vul de verzenddatum van het document in.

3 Vul indien nodig de toelichting die door de aanmaker van de taak is gegeven aan, deze wordt vastgelegd als toelichting in de taakhistorie

4 Klik op ‘Opslaan en afronden’ om de taak af te ronden. Met de knop ‘Tussentijds opslaan’ worden de vastgelegde gegevens opgeslagen, maar wordt de taak niet afgerond.

Nadat de actie is afgerond is het document voorzien van een ‘is verzonden’ indicatie.

## Zaak koppelen

### Werking van zaakrelaties

In sommige werkprocessen of -situaties komt het voor dat zaken een relatie met elkaar hebben. Het is in de ZAC mogelijk om twee zaken aan elkaar te koppelen. Of een bepaalde relatie gelegd mag worden is afhankelijk van of dit in de zaaktypen is ingesteld. Als dit niet is ingesteld dan biedt de ZAC ook niet de mogelijkheid om deze koppeling te maken.
ZAC kent hoofd- en deelzaakrelaties tussen twee zaken en gerelateerde zaken.

Toelichting op de afhankelijkheid van zaaktype inrichting:

- Om een hoofd-deelzaakrelatie te leggen moet in het zaaktype van de hoofdzaak zijn ingesteld dat deze relatie gelegd mag worden en een zaak mag niet zowel hoofd als deelzaak zijn.
- Om een gerelateerde-zaak-koppeling te leggen is geen configuratie nodig in een zaaktype; alle zaken kunnen gekoppeld worden.

Een deelzaak wordt gebruikt om een deel van het proces dat tot de uitkomst van de hoofdzaak leidt tot stand te laten komen. Hierbij geldt dat de hoofdzaak pas mag worden afgehandeld als de deelzaak is afgehandeld. Deze relatie mag dan ook alleen tussen openstaande zaken gelegd worden. Verder heeft een deelzaak in de ZAC dezelfde functionaliteit als een reguliere zaak beschikbaar.

Een gerelateerde zaak koppeling heeft verder geen consequenties en is alleen een symbolische koppeling.

### Zaak koppelen om een zaakrelatie te leggen

**Stappen:**

1 In een zaak kies je de optie onder koppelen *Zaak koppelen*

2 In de zaak opent een formulier, waarin je de keuze kunt maken tussen de 3 verschillende koppelingen:

- Hoofdzaak koppelen aan deelzaak
- Deelzaak koppelen aan hoofdzaak
- Deze zaak relateren aan een andere zaak

3 In het zoekveld kan je een deel van of de volledige naam van de zaak invoeren

4 In het zoekresultaat komen als er meerdere resultaten zijn er alleen de eerste 10 resultaten te staan. Bij deze zullen zaken die niet de koppelmogelijkheid bieden niet te kiezen zijn. Alleen de zaken met een blauw koppelteken zijn te kiezen.

5 Klik op het Koppelteken om de koppeling te leggen

![koppeling](./images/koppelformulier.png)

### Inzien gekoppelde zaken

Als een zaak een gekoppelde zaak heeft, is deze bij een geopende zaak te benaderen via het tabblad ‘Gerelateerde zaken’. Deze tab is alleen aanwezig als er een gekoppelde zaak is. Daarnaast heeft bij en hoofd-deelzaak relatie een gekoppelde zaak de indicatie ‘Is hoofdzaak’ of ‘Is deelzaak’ op de zaakgegevenspagina, de andere relatie heeft de indicatie ‘Gerelateerd’. 
Om naar de gekoppelde zaak te gaan kan op het oog icoon geklikt worden.

Het is ook mogelijk om vanuit een zaak de documenten van de gekoppelde zaak te bekijken. Deze kunnen in het zaakdocumentenoverzichten worden weergegeven door het ‘Toon documenten van gerelateerde zaken’ schuifje aan te zetten.

![koppeling](./images/koppeling-inzien.png)

### Ontkoppelen zaken

Gekoppelde zaken kunnen weer los van elkaar gemaakt worden door ze te ontkoppelen.

**Stappen:**

1 In een zaak open je het tabblad ‘Gerelateerde zaken’

2 Klik in de regel van de zaak die je wilt ontkoppelen op het Zaak ontkoppelen icoon

3 Vul de reden waarom je zaak gaat ontkoppelen in

4 Klik op ‘Ontkoppelen’ om de koppeling te verwijderen

## Zaak afhandelen

### Besluit vastleggen

De uitkomst van de behandeling van een zaak kan als zaakbesluit worden vastgelegd. Bij dit besluit kan ook het document waarin dit besluit is vastgelegd worden toegevoegd. Het is mogelijk om meerdere besluiten bij een zaak vast te leggen.

Of een besluit kan worden vastgelegd is afhankelijk van of dit is ingesteld bij het zaaktype. In het zaaktype kan ook zijn ingesteld dat een besluit verplicht moet worden vastgelegd als bij die zaak een bepaald resultaattype wordt vastgelegd. In dat resultaat kan namelijk vastliggen dat de bewaartermijn pas in mag gaan zodra de ingangs- of vervaldatum van dat besluit is bereikt.

**Stappen:**

1 In een zaak kies je de actie *Besluit vastleggen*

2 In het scherm dat opent kies je het resultaat dat de zaak gaat krijgen

3 Kies het besluit uit de lijst van beschikbare besluittypen

4 Op basis van het gekozen resultaat bepaalt het systeem of de vervaldatum van het besluit verplicht moet worden ingevuld. Vul de ingangsdatum en, indien bekend, de vervaldatum van het besluit in.

5 Op basis van het geselecteerde beslissingstype bepaalt het systeem of publicatie- en uiterlijke reactiedatum kunnen worden gebruikt en vult deze vooraf in. Vul de effectieve publicatie- en uiterlijke reactiedatum in, indien deze afwijken van de standaard. 
>De uiterlijke reactiedatum van het besluit kan niet eerder worden ingesteld dan de gedefinieerde reactietermijn 

6 Selecteer het document waarin het besluit is opgenomen. Alleen documenttypen waarvan bij het besluittype is ingesteld dat deze gekozen mogen worden verschijnen in het overzicht.

![Besluit vastleggen](./images/besluit-vastleggen.png)

>Dit document is te koppelen omdat het documenttype ‘Besluit’ aan het besluittype ‘BesluitType1’ is gekoppeld.

7 Klik op ‘Aanmaken’ om het besluit vast te leggen

8 Om eventueel een volgend besluit vast te leggen herhaal je de voorgaande stappen. Bij een volgend besluit is het eerder vastgelegde resultaat al voor ingevuld.

Nadat het besluit is aangemaakt wordt deze naast het blok met zaakgegevens weergegeven. Als er meerdere besluiten zijn toegevoegd dan is de meest recent toegevoegde opengeklapt en staan de oudere besluiten eronder. Deze kunnen opengeklapt worden door er op te klikken.

> Het meest recent toegevoegde besluit bepaald de uitslag van de behandeling van de zaak.

### Besluit wijzigen

De gegevens van een vastgelegd besluit kunnen gewijzigd worden. Door op het potlood icoon te klikken kan het besluitscherm weer geopend worden en zijn gegevens aan te passen. Het besluittype is niet aan te passen. Het is verplicht om hierbij een reden op te geven, deze wordt gebruikt bij het vastleggen in de historie.

**Stappen:**

1 In een zaak klik je bij het besluit dat je wilt wijzigen op het potlood icoon *Besluit wijzigen*

2 In het scherm dat opent, wijzig je de gegevens

3 Vul de reden voor het wijzigen in, deze wordt vastgelegd in de besluithistorie

4 Klik op ‘Wijzigen’ om het besluit weer op te slaan

### Besluit intrekken

Een besluit kan ingetrokken worden door deze een vervaldatum en -reden te geven. Om dit uit te voeren is het stop icoon beschikbaar bij een besluit. Als een besluit een verzonden document heeft dan wordt de behandelaar daarop geattendeerd.

**Stappen:**

1 In een zaak klik je bij het besluit dat je wilt intrekken op het stop icoon *Besluit intrekken*

2 In het scherm dat opent, vul je in per wanneer het besluit vervalt en kies je een vervalreden

3 Vul de toelichting voor het intrekken in

4 Klik op ‘Wijzigen’ om het besluit weer op te slaan

## Zaak afhandelen

Met deze actie kan een zaak die helemaal gereed is worden afgehandeld. Deze actie is dan ook alleen beschikbaar als alle taken zijn afgerond.

Bij het afhandelen van de zaak wordt het resultaat vastgelegd. Dit resultaat bepaalt vervolgens op welke wijze de zaak gearchiveerd wordt. Het kan voorkomen dat bij een bepaald resultaat een besluit is vastgelegd, dit wordt in die situatie door de ZAC afgedwongen.

**Stappen:**

1 In een zaak kies je de actie *Zaak afhandelen*

2 In het scherm dat opent kies je het resultaat dat de zaak krijgt. Als je voor de zaak al een besluit hebt vastgelegd dan is dit resultaat al vastgelegd via die actie. Als je dit resultaat nog wilt wijzigen dan ga je naar stap 7.

3 Vul eventueel een toelichting in, deze wordt vastgelegd in de zaakhistorie

4 Geef aan of je een e-mail over het afhandelen van de zaak wilt versturen. Als je deze aanvinkt, ga je naar stap 5, anders ga je verder met stap 6

5 Controleer eerst of de afzender van de mail, dit is het mailadres van waaruit de mail verstuurd wordt, juist is. Daarna vul je het e-mailadres van de ontvanger in. Als het e-mailadres van de initiator bekend is dan kan je deze direct toevoegen door op het poppetje icoon in het veld te klikken. Om de inhoud van het bericht te bekijken klik je op het pijltje in het ‘Bericht’ veld.

6 Klik op ‘Zaak afhandelen’ om de actie uit te voeren

7 Sluit de actie *Zaak afhandelen* door te klikken op ‘Annuleren’

8 Klik op het potlood icoon van het vastgelegde besluit

9 In het scherm dat opent pas je het resultaat aan en vul je de reden voor het wijzigen in

10 Klik op ‘Wijzigen’ om de aanpassingen in het besluit vast te leggen

11 Om de zaak af te handelen ga je weer terug naar stap 1

## Zaak heropenen

Een beëindigde zaak heeft een beperkt aantal mogelijkheden om gegevens te wijzigen. Door een zaak te heropenen worden de einddatum en de eindstatus van de zaak verwijderd. Er kan daarna een aantal van de gegevens, waaronder het resultaat en het besluit, alsnog gewijzigd worden. Daarnaast kunnen bijvoorbeeld documenten worden toegevoegd of ontkoppeld. Een heropende zaak kan net als een openstaande zaak worden afgehandeld met de *zaak afhandelen* actie.

Het afhandelproces is niet beschikbaar bij een heropende zaak wat betekent dat er geen nieuwe taken gestart kunnen worden. Ook is andere proces gerelateerde functionaliteit zoals opschorten en verlengen niet beschikbaar

De heropenen optie is alleen mogelijk als een gebruiker een bepaalde rol heeft, dat is de 'Recordmanager' rol.

**Stappen:**

1 In een zaak kies je de actie *Zaak heropenen*

2 Vul de reden dat de zaak wordt heropend in. Deze reden wordt vastgelegd in de zaakhistorie.

3 Klik op ‘Zaak heropenen’ om de actie uit te voeren

<div style="page-break-after: always"></div>

# Persoons-/bedrijfspagina

De gegevens van een persoon of bedrijf kunnen bekeken worden vanuit de persoons- of bedrijfsgegevenspagina. De pagina bevat de gegevens van de persoon of bedrijf zoals bij de bron opgehaald plus de contactgegevens zoals deze in Open Klant geregistreerd zijn.

Daarnaast bevat de pagina een overzicht van alle zaken waar de persoon of bedrijf bij betrokken is die in de ZAC worden behandeld. Het overzicht bevat, net als de werklijsten, sorteer- en filtermogelijkheden en toont standaard de openstaande zaken. Het is ook mogelijk om afgeronde zaken aan het overzicht toe te voegen.

Deze pagina is te benaderen door vanuit een zaak op het oog icoon van een initiator of betrokkene te klikken of door een persoon of bedrijf via de zoekfunctie te openen.

![Persoons bedrijfspagina](./images/persoons-bedrijfspagina.png)

>Klik op het schuifje om ook afgehandelde zaken in het overzicht te zien.
>Als er in Open Klant contactgegevens aanwezig zijn dan worden deze getoond, zo niet, dan staat er een streepje.
>Als er contactmomenten aanwezig zijn dan worden deze getoond, zo niet, dan is het overzicht leeg.
>Klik op het pagina icoon om meer bedrijfsgegevens op te halen. Deze functie is alleen voor een bedrijf beschikbaar.

<div style="page-break-after: always"></div>

# BAG-object pagina

De gegevens van een BAG-object kunnen bekeken worden vanuit de BAG-objectgegevenspagina. De pagina bevat de gegevens van het BAG-object zoals bij de bron opgehaald. Afhankelijk van het type BAG-object dat geopend is worden ook de gegevens van de bijbehorende BAG-objecten getoond. Bijvoorbeeld: als de BAG-object pagina van een nummeraanduiding is geopend dan kunnen ook de gegevens van de openbare ruimte en de woonplaats bekeken worden.

Daarnaast bevat de pagina een overzicht van alle zaken waar het BAG-object aan toegevoegd is en die in de ZAC worden behandeld. Het overzicht bevat, net als de werklijsten, sorteer- en filtermogelijkheden en toont standaard de openstaande zaken. Het is ook mogelijk om afgeronde zaken aan het overzicht toe te voegen.

Deze pagina is te benaderen door vanuit een zaak op het oog icoon van een BAG-object te klikken of door een BAG-object via de zoekfunctie te openen.

![BAG-object pagina](./images/bag-object-pagina.png)

>Klik op het schuifje om ook afgehandelde zaken in het overzicht te zien.

<div style="page-break-after: always"></div>

# Documenten

## Overzicht

Een zaak kan één of meerdere documenten toegevoegd hebben. Toegevoegde documenten zijn in een overzicht onder de zaakgegevens te zien. Het overzicht kan gesorteerd worden door in de kolomkop op het pijl icoon te klikken. Bij een geopende taak is het overzicht eveneens beschikbaar.

Bij ieder document kan het oog icoon gebuikt worden om de documentgegevenspagina te openen. Als een document bewerkt mag worden dan is hiervoor het potlood icoon direct beschikbaar. Door op het kebabmenu te klikken kunnen andere functies voor documenten benaderd worden zonder de documentgegevenspagina te hoeven openen.

![Documenten overzicht](./images/documenten-overzicht.png)

>Klik op het icoon naast de titel om een documentvoorbeeld te zien!
>Zweef met de muis over een indicatie om meer erover te weten te komen!
>Klik op het kebab menu om meerdere functies te kunnen gebruiken!
>Klik op het schuifje om ook documenten uit gekoppelde zaken in het overzicht te zien!
>Selecteer documenten en klik daarna op het zip icoon om een zip bestand van de documenten te maken.

## Document verplaatsen

Het kan gebeuren dat een document bij een verkeerde zaak wordt toegevoegd. Een document naar een andere zaak verplaatsen kan met het verplaats icoon.

**Stappen**

1 In het documentenoverzicht klik je bij het document dat je wilt verplaatsen op de drie puntjes en vervolgens op het verplaats icoon. Een formulier opent met de mogelijkheid om op zaaknummer te zoeken. 
2 Na het zoeken kan het koppelen aan een andere zaak kan gedaan worden door op de verplaatsknop aan de rechterzijde van een gevonden zaak te klikken. De zaken waar niet aan gekoppeld kan worden zullen in grijs getoond worden en kunnen niet gekozen worden. Om te annuleren kan je op het kruis rechtsboven klikken.

![Document verplaatsen](./images/document-verplaatsen.png)

![Document verplaatsen](./images/document-verplaatsen-2.png)

## Document ontkoppelen

Als een document bij een zaak is toegevoegd waar deze niet thuishoort dan kan deze ontkoppeld worden. Het document wordt dan bij de zaak weggehaald en komt in de werklijst Ontkoppelde documenten terecht. Vanuit deze werklijst kan het document naar een andere zaak verplaatst of verwijderd worden.

**Stappen**

1 In het documentenoverzicht klik je bij het document dat je wilt ontkoppelen op het kebab menu en vervolgens op het ontkoppelen icoon.

![Document ontkoppelen](./images/document-ontkoppelen.png)

2 Vul de reden voor het ontkoppelen in en klik op ‘Ja’

3 De actie is uitgevoerd en het document is toegevoegd aan de werklijst Ontkoppelde documenten

## Documenten raadplegen

Vanuit het overzicht kan een document geopend worden door op het oog icoon te klikken. Ctrl + oog icoon opent het item in een nieuw tabblad. Van documenten die het van het bestandsformaat PDF of een afbeelding zijn kan een documentvoorbeeld worden bekeken door op het icoon naast de titel te klikken.

Als het document geopend is wordt het documentgegevensscherm met daarin alle metadata getoond. Van documenten van het bestandsformaat PDF of een afbeelding wordt een documentvoorbeeld getoond. Het bestand kan vanuit hier met de *Downloaden* actie worden geopend.

Als er meerdere versies van een document zijn dan kan de gebruiker met de &lt; en &gt; pijltjes naar een andere versie gaan.

## Document bewerken

Een bestand van het MS Word, Excel of PowerPoint formaat kan inhoudelijk bewerkt worden. Hierdoor ontstaat een nieuwe versie van het document. Dit is alleen mogelijk als de status van het document niet ‘Definitief’ is.

Een bestand bewerken kan vanuit de documentgegevenspagina met de *Bewerken actie*. Het is ook mogelijk om dit direct vanuit het documentenoverzicht te doen, als een document bewerkt kan worden dan is hierbij het potlood icoon beschikbaar waarmee direct bewerkt kan worden.

Hieronder staan de stappen om te bewerken vanuit de documentgegevenspagina.

**Stappen**

1 Op de documentgegevenspagina kies je de actie *Bewerken*

2 Bewerk het bestand in vanuit de applicatie waarin het geopend is

3 Sla het bestand op

4 Een nieuwe versie van het document is toegevoegd

## Metadata bewerken

De metadata van een document kunnen aangepast worden. Hierdoor ontstaat een nieuwe versie van het document. Dit is alleen mogelijk als de status van het document niet ‘Definitief’ is.

**Stappen**

1 Op de documentgegevenspagina kies je de actie *Nieuwe versie*

2 In het scherm dat opent, bewerk je de metadata

3 Klik op ‘Toevoegen’

## Document ondertekenen

Documenten kunnen digitaal ondertekend worden door een gebruiker van de ZAC. Dit kan zowel vanuit het document zelf als vanuit de Goedkeuren taak. Bij een ondertekening wordt gebruiker die heeft ondertekend en de datum en tijdstip van ondertekening vastgelegd. Een ondertekening leidt altijd tot een nieuwe versie van het document en een aanpassing van de status naar ‘Definitief’. Een versie van een document kan eenmaal ondertekend worden.

**Stappen:**

1 Op de documentgegevenspagina kies je de actie *Ondertekenen*

2 In het dialoogvenster dat opent, geef je aan of je wilt ondertekenen door op ‘Ja’ te klikken

Een document vanuit een ‘Goedkeuren’ taak ondertekenen werkt zoals hierna omschreven.

**Stappen:**

1 Open de 'Goedkeuren taak'

2 Het document (of meerdere) dat de zaakbehandelaar heeft gemarkeerd voor ondertekening staat in het overzicht bij Ondertekenen.

3 Vink het document aan in de check box om de ondertekening te zetten

4 Klik op ‘Opslaan’ of ‘Opslaan en afronden’

![Taak afronden](./images/taak-afronden.png)

## Document converteren naar PDF

Van een document kan een PDF-versie gemaakt worden via de ‘Converteren’ actie. Dit is alleen mogelijk met MS Office documenten die de status ‘Definitief’ hebben.

**Stappen**

1 Op de documentgegevenspagina kies je de actie *Converteren*. De conversie wordt hierna direct gestart.

2 De PDF wordt als nieuwe versie van het document toegevoegd

## Document verwijderen

Een document kan verwijderd worden door het document vanuit een zaak of de werklijst ‘Ontkoppelde documenten’ te openen en gebruik te maken van de ‘Verwijderen’ actie. Deze actie is alleen mogelijk als een gebruiker een bepaalde rol heeft, dat is nu de 'Recordmanager' rol.

**Stappen:**

1 Op de documentgegevenspagina kies je de actie *Verwijderen*

2 Vul de reden voor het verwijderen in

3 Klik op ‘Document verwijderen’ om de actie uit te voeren

![Document verwijderen](./images/document-verwijderen.png)

### Meerdere ontkoppelde documenten tegelijk verwijderen of koppelen

In de werklijst ‘Ontkoppelde documenten’ kun je meerdere documenten tegelijk verwijderen of aan een zaak koppelen.

**Stappen:**

1 Vink de documenten aan die je wilt verwerken. Het selectievakje in de kop selecteert alle documenten op de huidige pagina. Wijzig je de pagina, de sortering of een filter, dan wordt de selectie gewist

2 Onder de lijst verschijnen de knoppen *Verwijderen* en *Koppelen*, met het aantal geselecteerde documenten

3 Bij *Verwijderen* bevestig je de vraag ‘Weet u dit zeker?’. Bij *Koppelen* zoek je in het paneel de zaak waaraan je de documenten wilt koppelen

4 Na afloop zie je hoeveel documenten zijn verwerkt. Lukt het bij een document niet, bijvoorbeeld omdat het is vergrendeld, dan blijft dat document in de lijst staan en zie je per document de reden. De overige documenten worden wel verwerkt. Is Open Zaak niet beschikbaar, dan blijven de niet-verwerkte documenten geselecteerd en kun je het later opnieuw proberen

Staat er bij een document een waarschuwing dat het niet meer bestaat in Open Zaak, dan kun je het document niet openen of koppelen. Verwijder het document om het uit de lijst te halen.

<div style="page-break-after: always"></div>

# Notities

Er kan op ieder moment bij een zaak een notitie worden vastgelegd. Een notitie kan handig zijn om bijvoorbeeld een aantekening vast te leggen die tijdens de behandeling kan helpen maar geen informatie bevat over de uiteindelijke uitkomst van de zaak.

De notities open je met de handeling Notities in het menu van de zaak, onder Zaak. Als er notities bij een zaak aanwezig zijn, dan staat het aantal tussen haakjes achter de naam, bijvoorbeeld Notities (2). De notities openen in een paneel aan de rechterkant van het zaakscherm, de oudste bovenaan en de nieuwste onderaan. Met het kruis rechtsboven sluit je het paneel, of met Annuleren onder het veld Notitie. Wie notities alleen mag inzien, ziet in plaats daarvan de knop Sluiten.

> De raadpleger mag notities alleen inzien, niet aanpassen of verwijderen. Een behandelaar mag notities van andere behandelaren inzien, maar niet aanpassen of verwijderen. 

## Notitie aanmaken

Een nieuwe notitie kan vanuit de Notities functie gestart worden.

**Stappen:**

1 In een zaak klik je in het menu op Notities

2 Typ de tekst in het veld Notitie onder de notities

![Notitie aanmaken](./images/notitie-aanmaken.png)

3 Klik op Toevoegen om de notitie op te slaan

4 De notitie staat onderaan de lijst en de lijst scrolt naar de nieuwe notitie

## Notitie bewerken

Een bestaande notitie kan aangepast worden.

**Stappen:**

1 In een zaak klik je in het menu op Notities

2 Klik op het potlood icoon om de tekst box te activeren

![Notitie bewerken](./images/notitie-bewerken.png)

3 Pas de notitie aan

4 Klik op het vinkje om de notitie weer op te slaan. Met het kruis kan de aanpassing geannuleerd worden

## Notitie verwijderen

Een notitie kan verwijderd worden via de Notities functie. Let op de notitie is daarmee direct verwijderd en niet meer terug te halen.

**Stappen:**

1 In een zaak klik je in het menu op Notities

2 Klik op het prullenbak icoon om de notitie te verwijderen.

<div style="page-break-after: always"></div>

# Zoeken

Met de zoekfunctie kan gezocht worden naar gegevens over zaken die in de ZAC behandeld worden en de bijbehorende documenten en taken.

De zoekfunctie is vanuit de werkbalk te openen en kan direct gebruikt worden door het invoeren van zoektermen. Het zoekpaneel kan ook geopend worden door op het vergrootglas icoon te klikken en daarna in het scherm de zoektermen in te geven.

In het zoekpaneel kan gekozen worden voor vier categorieën: zaken, personen, bedrijven en BAG-objecten. Iedere categorie heeft haar eigen zoekscherm dat benaderd kan worden door op respectievelijk het dossier, poppetje, gebouw of kompas icoon te klikken.

## Werking van zoeken op zaken

Een zoekopdracht begint met het invullen van één of meer zoektermen in het ‘Zoeken’ veld. Hierbij kunnen onder andere de volgende hulpmiddelen gebruikt worden:

- Zoeken met booleaanse operatoren AND (&& of +), OR en NOT (!) Voorbeeld: bbq + park geeft alleen resultaten waarin beide woorden voorkomen
- Een zoekterm vindt ook de woorden waar de zoekterm een deel van is. Voorbeeld: regressie vindt ook Regressietest, en vergunning vindt ook bouwvergunning

Na het uitvoeren van de zoekopdracht kunnen de resultaten gefilterd worden op de zaak-, taak- of documentkenmerken die aan de linkerkant van het panel met checkboxen beschikbaar zijn. Het aanvinken van een optie filtert direct de zoekresultaten.

Het is tevens mogelijk om deze kenmerken juist uit te sluiten van de zoekresultaten. Om dit te activeren kan het schuifje boven de kenmerken verplaatst worden waardoor deze rood wordt en kunnen opties aangevinkt worden om uit te sluiten.

Door bij de zoekopdracht een keuze te maken bij ‘Zoeken in’ wordt alleen binnen dat specifieke kenmerk gezocht en worden andere zoekresultaten ook uitgesloten. Het ‘Zoeken in’ keuzeveld bevindt zich voor het ‘Zoeken’ veld

Bij de filteropties zit ook de mogelijkheid om te filteren op zaakinitiator. Dit kan door een bsn, vestigingsnummer of RSIN in te vullen of door een persoon of bedrijf te zoeken op een ander kenmerk door op het poppetje icoon te klikken.

Tot slot kan er gefilterd worden op datumkenmerken door een bereik in te vullen.

Een zoekresultaat kan geopend worden door op het oog icoon te klikken. Ctrl + oog icoon opent het item in een nieuw tabblad. Om een zoekopdracht te wissen kan op het X icoon in het ‘Zoeken’ veld geklikt worden. De zoekterm en de gekozen filters worden dan gewist en er kan aan een nieuwe zoekopdracht begonnen worden.

## Werking zoeken van personen

Een persoon zoeken werkt op een vergelijkbare manier als het toekennen van een initiator. De zoekfunctie voor personen is echter bedoeld om de persoonsgegevens en de zaken waarvan deze persoon initiator of betrokkene is te bekijken. Bij het openen van een zoekresultaat wordt de persoonspagina met deze gegevens getoond.

Een persoon kan gezocht worden op een aantal velden, dit zijn:

- bsn
- geslachtsnaam en geboortedatum
- geslachtsnaam, voornamen en gemeentecode
- postcode en huisnummer
- gemeentecode, huisnummer en straat

Na het invullen van een zoekveld geeft het zoekscherm aan welke andere velden ingevuld moeten worden. De knop ‘Zoek’ wordt pas actief als een juiste combinatie van velden is ingevuld.

Door in de lijst van zoekresultaten op het poppetje icoon te klikken opent de persoonspagina. In het overzicht van zaken kan, net als in de werklijsten, gefilterd en gesorteerd worden. Door te klikken op het oog icoon kan een item geopend worden, Ctrl + oog icoon opent het item in een nieuw tabblad.

## Werking zoeken van bedrijven

Een bedrijf zoeken werkt op dezelfde manier als een persoon zoeken en lijkt dus sterk op het toekennen van een initiator.

Een zoekopdracht begint met het invullen van de zoektermen. Een vestiging van een bedrijf kan gezocht worden op kvk-nummer, vestigingsnummer of handelsnaam. Een rechtspersoon kan alleen gezocht worden op RSIN.

Door in de lijst van zoekresultaten op het gebouw icoon te klikken opent de bedrijfspagina. In het overzicht van zaken kan, net als in de werklijsten, gefilterd en gesorteerd worden. Door te klikken op het oog icoon kan een item geopend worden, Ctrl + oog icoon opent het item in een nieuw tabblad.

## Werking zoeken van BAG-objecten

Een BAG-object zoeken werkt op dezelfde wijze als bij het toevoegen van een BAG-object.

Een BAG-object zoek je door (een combinatie van) straatnaam, postcode, huisnummer en woonplaats in te vullen. De lijst van zoekresultaten bevat gevonden adressen. Om de bijbehorende BAG-objecten van een adres te zien klap je het adres uit door op het pijltje te klikken. De typen BAG-objecten die nu getoond worden zijn nummeraanduiding, openbare ruimte, woonplaats en pand.

Door in de lijst van zoekresultaten op het oog icoon te klikken opent de BAG-objectpagina. De pagina bevat de gegevens van het BAG-object zoals bij de bron opgehaald. Afhankelijk van het type BAG-object dat geopend is worden ook de gegevens van de bijbehorende BAG-objecten getoond. Bijvoorbeeld: als de BAG-object pagina van een nummeraanduiding is geopend dan kunnen ook de gegevens van de openbare ruimte en de woonplaats bekeken worden.

Daarnaast bevat de pagina een overzicht van alle zaken waar het BAG-object aan toegevoegd is en die in de ZAC worden behandeld. Het overzicht bevat, net als de werklijsten, sorteer- en filtermogelijkheden en toont standaard de openstaande zaken. Het is ook mogelijk om afgeronde zaken aan het overzicht toe te voegen.

<div style="page-break-after: always"></div>

# Goed om te weten

## Begrippenlijst

**Zaak** een samenhangend geheel van werk dat in een Zaakregistratiecomponent wordt opgeslagen en in de ZAC wordt behandeld

**Taak** een stap in een proces of model dat in de ZAC wordt opgeslagen en bedoeld is om de behandeling van een zaak uit te voeren

**Document** een informatieobject dat in een Documentregistratiecomponent is opgeslagen en bedoeld is om de behandeling van een zaak uit te voeren

**Zaakspecifiek geautoriseerde zaak** een zaak waartoe alleen een beperkte groep medewerkers toegang heeft. Zie [Zaak zaakspecifiek autoriseren](#zaak-zaakspecifiek-autoriseren).

**Zaakafhandel-parameters** beheeronderdeel in de ZAC, afgekort als ‘ZAPs’, waarin per zaaktype aspecten van de zaakbehandeling ingesteld kunnen worden.

## Indicaties

De volgende indicaties worden gebruikt in de ZAC

| Indicatie      | Waar     | Icoon                    |
|----------------|----------|--------------------------|
| Is opgeschort  | Zaak     | Pauze                    |
| Is heropend    | Zaak     | Herstart ronde pijl      |
| Is hoofdzaak   | Zaak     | Boomdiagram gevuld       |
| Is deelzaak    | Zaak     | Boomdiagram open         |
| Is verlengd    | Zaak     | Klok met pijl voorwaarts |
| Is zaakspecifiek geautoriseerd | Zaak | Slot |
| Is vergrendeld | Document | Slot                     |
| Is ondertekend | Document | Document met vink        |
| Heeft besluit  | Document | Hamer                    |
| Gebruiksrecht  | Document | Privacy                  |
| Is verzonden   | Document | Brievenbus met envelop   |
| In onderzoek   | Initiator| Persoon met vergrootglas|
| Geheimhouding op persoonsgegevens | Initiator| Persoon met sleutel |
| Overleden      | Initiator| Bloem |
| Niet-ingezetene | Initiator| Persoon met streep erdoor |
| Onder curatele | Initiator| Persoon die een ander persoon vasthoud |
| Opschorten bijhouden | Initiator| Persoon met uitroepteken |
| Emigratie | Initiator| Vliegtuig |
| Ministerieel besluit | Initiator| Document met vinkje |
