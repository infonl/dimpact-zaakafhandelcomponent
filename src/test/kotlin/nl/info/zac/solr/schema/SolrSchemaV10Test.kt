/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.solr.schema

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import nl.info.zac.search.model.ZoekVeld
import nl.info.zac.solr.SolrSchemaUpdate
import org.apache.solr.common.util.Utils
import java.io.ByteArrayOutputStream

private fun SolrSchemaUpdate.toJsonMaps() = schemaUpdates.map { update ->
    ByteArrayOutputStream().also { outputStream ->
        update.getContentWriter("application/json").write(outputStream)
    }.toString(Charsets.UTF_8).let { Utils.fromJSONString(it) as Map<*, *> }
}

private fun List<Map<*, *>>.sourcesCopiedInto(destination: String, operation: String) =
    mapNotNull { it[operation] as? Map<*, *> }
        .filter { destination in (it["dest"] as List<*>) }
        .map { it["source"] }

class SolrSchemaV10Test : BehaviorSpec({
    given("Solr schema version 10") {
        val solrSchemaV10 = SolrSchemaV10()

        `when`("its version and reindex targets are read") {
            then("the version is 10 and no zoekobject types are marked for reindexing at startup") {
                solrSchemaV10.versie shouldBe 10
                solrSchemaV10.teHerindexerenZoekObjectTypes shouldBe emptySet()
            }
        }

        `when`("its schema updates are read") {
            val schemaUpdates = solrSchemaV10.toJsonMaps()
            val addedFields = schemaUpdates.mapNotNull { it["add-field"] as? Map<*, *> }
            val copyFields = schemaUpdates.mapNotNull { it["add-copy-field"] as? Map<*, *> }
                .map { it["source"] to (it["dest"] as List<*>).single() }
            val zoekVeldenWithWoorddeelVeld = ZoekVeld.entries.filter { it.woorddeelVeld != null && it != ZoekVeld.ALLE }

            then("it adds the woorddeel field of every free-text zoekveld but the one of all text, which exists") {
                addedFields.map { it["name"] } shouldContainExactlyInAnyOrder
                    zoekVeldenWithWoorddeelVeld.map { it.woorddeelVeld }
            }

            then("every woorddeel field is unstemmed text with reversed wildcards, indexed but not stored") {
                addedFields.forEach {
                    it["type"] shouldBe "text_general_rev"
                    it["indexed"] shouldBe true
                    it["stored"] shouldBe false
                }
            }

            then("every free-text field is copied into its woorddeel field") {
                zoekVeldenWithWoorddeelVeld.forEach { zoekVeld ->
                    copyFields.contains(zoekVeld.veld to zoekVeld.woorddeelVeld) shouldBe true
                }
            }

            then("exactly the fields that the earlier versions copy into all text are copied into its woorddeel field") {
                val earlierSchemaUpdates = listOf(
                    SolrSchemaV1(), SolrSchemaV2(), SolrSchemaV3(), SolrSchemaV4(), SolrSchemaV5(),
                    SolrSchemaV6(), SolrSchemaV7(), SolrSchemaV8(), SolrSchemaV9()
                ).flatMap { it.toJsonMaps() }
                val sourcesOfAllText = earlierSchemaUpdates.sourcesCopiedInto(ZoekVeld.ALLE.veld, "add-copy-field") -
                    earlierSchemaUpdates.sourcesCopiedInto(ZoekVeld.ALLE.veld, "delete-copy-field").toSet()

                schemaUpdates.sourcesCopiedInto(ZoekVeld.ALLE.woorddeelVeld!!, "add-copy-field") shouldContainExactlyInAnyOrder
                    sourcesOfAllText
            }
        }
    }
})
