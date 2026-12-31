/*
 * SPDX-FileCopyrightText: 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.search.model

import nl.info.zac.app.policy.model.toRestDocumentRechten
import nl.info.zac.app.policy.model.toRestTaakRechten
import nl.info.zac.app.policy.model.toRestZaakRechten
import nl.info.zac.policy.output.createDocumentRechten
import nl.info.zac.policy.output.createTaakRechten
import nl.info.zac.policy.output.createZaakRechten
import nl.info.zac.search.model.DatumVeld
import nl.info.zac.search.model.DocumentIndicatie
import nl.info.zac.search.model.FilterParameters
import nl.info.zac.search.model.FilterResultaat
import nl.info.zac.search.model.FilterVeld
import nl.info.zac.search.model.SorteerVeld
import nl.info.zac.search.model.ZaakIndicatie
import nl.info.zac.search.model.ZoekParameters
import nl.info.zac.search.model.ZoekResultaat
import nl.info.zac.search.model.createZaakZoekObject
import nl.info.zac.search.model.zoekobject.ZaakZoekObject
import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.shared.model.SorteerRichting
import nl.info.zac.time.DateRange
import java.util.EnumMap
import java.util.EnumSet
import java.util.UUID

fun createRestDocumentZoekObject(
    id: String = "fakeId",
    type: ZoekObjectType = ZoekObjectType.DOCUMENT,
    identificatie: String = "fakeIdentificatie",
) = RestDocumentZoekObject(
    id = id,
    type = type,
    identificatie = identificatie,
    indicaties = EnumSet.noneOf(DocumentIndicatie::class.java),
    rechten = createDocumentRechten().toRestDocumentRechten()
)

fun createRestTaakZoekObject(
    id: String = "fakeId",
    type: ZoekObjectType = ZoekObjectType.TAAK,
    identificatie: String = "fakeIdentificatie",
    zaakUuid: String = "fakeZaakUuid",
) = RestTaakZoekObject(
    id = id,
    type = type,
    identificatie = identificatie,
    zaakUuid = zaakUuid,
    rechten = createTaakRechten().toRestTaakRechten()
)

fun createRestZaakKoppelenZoekObject(
    id: String = "fakeId",
    type: ZoekObjectType = ZoekObjectType.ZAAK,
    identificatie: String = "fakeIdentificatie",
) = RestZaakKoppelenZoekObject(
    id = id,
    type = type,
    identificatie = identificatie
)

fun createRestZaakZoekObject(
    id: String = "fakeId",
    type: ZoekObjectType = ZoekObjectType.ZAAK,
    identificatie: String = "fakeIdentificatie",
) = RestZaakZoekObject(
    id = id,
    type = type,
    identificatie = identificatie,
    indicaties = EnumSet.noneOf(ZaakIndicatie::class.java),
    rechten = createZaakRechten().toRestZaakRechten()
)

@Suppress("LongParameterList")
fun createRestZoekParameters(
    type: ZoekObjectType = ZoekObjectType.ZAAK,
    zoeken: Map<String, String> = mapOf("fakeKey" to "fakeValue"),
    filters: Map<FilterVeld, FilterParameters> = mapOf(
        FilterVeld.BEHANDELAAR to FilterParameters(listOf("fakeFilterValue"), false)
    ),
    datums: Map<DatumVeld, RestDateRange> = mapOf(
        DatumVeld.STARTDATUM to RestDateRange()
    ),
    sorteerVeld: SorteerVeld = SorteerVeld.CREATED,
    sorteerRichting: SorteerRichting = SorteerRichting.ASC,
    rows: Int = 0,
    page: Int = 0,
    alleenMijnZaken: Boolean = false,
    alleenOpenstaandeZaken: Boolean = false,
    alleenAfgeslotenZaken: Boolean = false,
    alleenMijnTaken: Boolean = false
) = RestZoekParameters(
    type = type,
    zoeken = zoeken,
    filters = filters,
    datums = datums,
    sorteerVeld = sorteerVeld,
    sorteerRichting = sorteerRichting,
    rows = rows,
    page = page,
    isAlleenMijnZaken = alleenMijnZaken,
    isAlleenOpenstaandeZaken = alleenOpenstaandeZaken,
    isAlleenAfgeslotenZaken = alleenAfgeslotenZaken,
    isAlleenMijnTaken = alleenMijnTaken
)

fun createRestZoekKoppelenParameters(
    page: Int = 0,
    rows: Int = 10,
    zaakIdentificator: String = "fakeZaakIdentificator",
    informationObjectTypeUuids: List<UUID> = listOf(UUID.randomUUID())
) = RestZoekKoppelenParameters(
    page = page,
    rows = rows,
    zaakIdentificator = zaakIdentificator,
    informationObjectTypeUuids = informationObjectTypeUuids
)

fun createRestZoekResultaatForDocumentZoekObjects(
    items: List<RestDocumentZoekObject> = listOf(createRestDocumentZoekObject()),
    count: Long = 1L,
    filters: Map<out FilterVeld, MutableList<FilterResultaat>> = emptyMap()
) = RestZoekResultaat(
    items,
    count
).apply {
    this.filters.putAll(filters)
}

fun createRestZoekResultaatForTaakZoekObjects(
    items: List<RestTaakZoekObject> = listOf(createRestTaakZoekObject()),
    count: Long = 1L,
    filters: Map<out FilterVeld, MutableList<FilterResultaat>> = emptyMap()
) = RestZoekResultaat(
    items,
    count
).apply {
    this.filters.putAll(filters)
}

fun createRestZoekResultaatForZaakKoppelenZoekObjects(
    items: List<RestZaakKoppelenZoekObject> = listOf(createRestZaakKoppelenZoekObject()),
    count: Long = 1L,
    filters: Map<out FilterVeld, MutableList<FilterResultaat>> = emptyMap()
) = RestZoekResultaat(
    items,
    count
).apply {
    this.filters.putAll(filters)
}

fun createRestZoekResultaatForZaakZoekObjects(
    items: List<RestZaakZoekObject> = listOf(createRestZaakZoekObject()),
    count: Long = 1L,
    filters: Map<out FilterVeld, MutableList<FilterResultaat>> = emptyMap()
) = RestZoekResultaat(
    items,
    count
).apply {
    this.filters.putAll(filters)
}

@Suppress("LongParameterList")
fun createZoekParameters(
    rows: Int = 0,
    start: Int = 0,
    zoekObjectType: ZoekObjectType = ZoekObjectType.ZAAK,
    datums: EnumMap<DatumVeld, DateRange> = EnumMap<DatumVeld, DateRange>(DatumVeld::class.java),
    sorteerVeld: SorteerVeld = SorteerVeld.CREATED,
    sorteerRichting: SorteerRichting? = SorteerRichting.ASC
) = ZoekParameters(zoekObjectType).apply {
    this.rows = rows
    this.start = start
    this.datums = datums
    this.setSortering(sorteerVeld, sorteerRichting)
}

fun createZoekResultaatForZaakZoekObjecten(
    items: List<ZaakZoekObject> = listOf(createZaakZoekObject()),
    count: Long = 1L
) = ZoekResultaat(
    items,
    count
)
