/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search.model

/**
 * @property woorddeelVeld the unstemmed copy of a free-text field, in which a searched word also matches as part of a
 * longer word. `null` for a field that only matches whole values or whole words.
 */
enum class ZoekVeld(val veld: String, val woorddeelVeld: String? = null) {
    ALLE("text", "text_rev"),

    ZAAK_IDENTIFICATIE("zaak_identificatie"),
    ZAAK_OMSCHRIJVING("zaak_omschrijving", "zaak_omschrijving_rev"),
    ZAAK_TOELICHTING("zaak_toelichting", "zaak_toelichting_rev"),
    ZAAK_INITIATOR("zaak_initiatorIdentificatie"),
    ZAAK_BETROKKENE_ADVISEUR("zaak_betrokkene_adviseur"),
    ZAAK_BETROKKENE_BELANGHEBBENDE("zaak_betrokkene_belanghebbende"),
    ZAAK_BETROKKENE_BESLISSER("zaak_betrokkene_beslisser"),
    ZAAK_BETROKKENE_KLANTCONTACTER("zaak_betrokkene_klantcontacter"),
    ZAAK_BETROKKENE_ZAAKCOORDINATOR("zaak_betrokkene_zaakcoordinator"),
    ZAAK_BETROKKENE_MEDE_INITIATOR("zaak_betrokkene_mede_initiator"),
    ZAAK_BETROKKENEN("zaak_betrokkenen"),
    ZAAK_BAGOBJECTEN("zaak_bagObjecten"),

    TAAK_ZAAK_ID("taak_zaakId"),
    TAAK_TOELICHTING("taak_toelichting", "taak_toelichting_rev"),

    DOCUMENT_TITEL("informatieobject_titel", "informatieobject_titel_rev"),
    DOCUMENT_BESCHRIJVING("informatieobject_beschrijving", "informatieobject_beschrijving_rev")
}

val ZOEK_VELDEN = ZoekVeld.entries.toTypedArray().map { it.name }
