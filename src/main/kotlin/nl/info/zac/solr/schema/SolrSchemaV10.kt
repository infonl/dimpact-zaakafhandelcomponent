/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.solr.schema

import nl.info.zac.search.model.zoekobject.ZoekObjectType
import nl.info.zac.solr.FieldType.TEXT_GENERAL_REV
import nl.info.zac.solr.SolrSchemaUpdate
import nl.info.zac.solr.addCopyField
import nl.info.zac.solr.addField
import org.apache.solr.client.solrj.request.schema.SchemaRequest

/**
 * Solr schema version 10 implementation.
 *
 * Adds an unstemmed copy of every free-text search field, and fills the existing `text_rev` field with the same
 * fields as `text`, so that a searched word also matches as part of a longer word: 'regressie' finds
 * 'Regressietest'. The Dutch stemming of the free-text fields shortens the indexed words ('bouwvergunning' becomes
 * 'bouwvergunn'), so a wildcard on those fields cannot find every word that contains the searched word.
 */
class SolrSchemaV10 : SolrSchemaUpdate {
    companion object {
        private const val TEXT_REV = "text_rev"

        private val WOORDDEEL_VELDEN = mapOf(
            "zaak_omschrijving" to "zaak_omschrijving_rev",
            "zaak_toelichting" to "zaak_toelichting_rev",
            "taak_toelichting" to "taak_toelichting_rev",
            "informatieobject_titel" to "informatieobject_titel_rev",
            "informatieobject_beschrijving" to "informatieobject_beschrijving_rev"
        )

        private val TEXT_VELDEN = listOf(
            "id",
            "informatieobject_auteur",
            "informatieobject_beschrijving",
            "informatieobject_bestandsnaam",
            "informatieobject_documentType",
            "informatieobject_identificatie",
            "informatieobject_status",
            "informatieobject_titel",
            "taak_behandelaarGebruikersnaam",
            "taak_behandelaarNaam",
            "taak_data",
            "taak_groepNaam",
            "taak_naam",
            "taak_status",
            "taak_toelichting",
            "taak_zaaktypeIdentificatie",
            "taak_zaaktypeOmschrijving",
            "zaak_behandelaarGebruikersnaam",
            "zaak_behandelaarNaam",
            "zaak_communicatiekanaal",
            "zaak_groepNaam",
            "zaak_identificatie",
            "zaak_initiatorIdentificatie",
            "zaak_omschrijving",
            "zaak_redenOpschorting",
            "zaak_redenVerlenging",
            "zaak_resultaatToelichting",
            "zaak_resultaattypeOmschrijving",
            "zaak_statusToelichting",
            "zaak_statustypeOmschrijving",
            "zaak_toelichting",
            "zaak_zaaktypeIdentificatie",
            "zaak_zaaktypeOmschrijving"
        )
    }

    override val versie = 10

    // Reindexing existing zaken, taken and documenten is run manually per environment, to avoid a possibly
    // very long reindex at startup on environments with a lot of data, as in SolrSchemaV8. Until then, a search
    // on an existing row matches whole words only, as before.
    override val teHerindexerenZoekObjectTypes = emptySet<ZoekObjectType>()

    override val schemaUpdates: List<SchemaRequest.Update> =
        WOORDDEEL_VELDEN.flatMap { (veld, woorddeelVeld) ->
            listOf<SchemaRequest.Update>(
                addField(name = woorddeelVeld, type = TEXT_GENERAL_REV, indexed = true, stored = false),
                addCopyField(veld, woorddeelVeld)
            )
        } + TEXT_VELDEN.map { addCopyField(it, TEXT_REV) }
}
