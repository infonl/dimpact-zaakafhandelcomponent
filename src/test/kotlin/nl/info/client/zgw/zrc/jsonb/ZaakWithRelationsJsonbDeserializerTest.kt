/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.zrc.jsonb

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import jakarta.json.bind.JsonbException
import nl.info.client.zgw.util.JSONB
import nl.info.client.zgw.zrc.model.RolMedewerker
import nl.info.client.zgw.zrc.model.ZaakWithEigenschappen
import nl.info.client.zgw.zrc.model.ZaakWithRelations
import java.util.UUID

class ZaakWithRelationsJsonbDeserializerTest : BehaviorSpec({
    val zaakUUID = UUID.randomUUID()
    val zaakURL = "https://example.com/zaken/$zaakUUID"

    fun zaakJson(expand: String?, eigenschappen: String = """["$zaakURL/zaakeigenschappen/1"]""") = """
        {
            "url": "$zaakURL",
            "uuid": "$zaakUUID",
            "identificatie": "fakeIdentificatie",
            "rollen": ["https://example.com/rollen/1"],
            "status": "https://example.com/statussen/1",
            "resultaat": null,
            "zaakobjecten": [],
            "eigenschappen": $eigenschappen,
            "zaakinformatieobjecten": ["https://example.com/zaakinformatieobjecten/1"]
            ${expand?.let { """, "_expand": $it""" }.orEmpty()}
        }
    """.trimIndent()

    val rollenJson = """
        "rollen": [{
            "betrokkeneType": "medewerker",
            "omschrijving": "fakeRolOmschrijving",
            "betrokkeneIdentificatie": { "identificatie": "fakeMedewerkerId" }
        }]
    """.trimIndent()
    val statusJson = """"status": { "statustoelichting": "fakeStatustoelichting" }"""
    val eigenschappenJson = """"eigenschappen": [{ "naam": "fakeNaam", "waarde": "fakeWaarde" }]"""
    val zaakinformatieobjectenJson = """"zaakinformatieobjecten": [{ "informatieobject": "https://example.com/documenten/1" }]"""

    given("a zaak without resultaat and zaakobjecten, of which every other relation is expanded") {
        val json = zaakJson(expand = "{ $rollenJson, $statusJson, $eigenschappenJson, $zaakinformatieobjectenJson }")

        `when`("it is deserialized") {
            val zaakWithRelations = JSONB.fromJson(json, ZaakWithRelations::class.java)

            then("the zaak and its relations are read") {
                with(zaakWithRelations) {
                    zaak.uuid shouldBe zaakUUID
                    zaak.identificatie shouldBe "fakeIdentificatie"
                    rollen.single().shouldBeInstanceOf<RolMedewerker>().identificatienummer shouldBe "fakeMedewerkerId"
                    status?.statustoelichting shouldBe "fakeStatustoelichting"
                    resultaat shouldBe null
                    zaakobjecten shouldBe emptyList()
                    zaakeigenschappen.single().waarde shouldBe "fakeWaarde"
                    zaakinformatieobjecten.single().informatieobject.toString() shouldBe "https://example.com/documenten/1"
                }
            }
        }
    }

    listOf(
        "a zaak that the Zaken API did not expand at all" to (zaakJson(expand = null) to "rollen"),
        "a zaak of which the eigenschappen are not expanded" to
            (zaakJson(expand = "{ $rollenJson, $statusJson, $zaakinformatieobjectenJson }") to "eigenschappen"),
        "a zaak of which only one of two eigenschappen is expanded" to
            (
                zaakJson(
                    expand = "{ $rollenJson, $statusJson, $eigenschappenJson, $zaakinformatieobjectenJson }",
                    eigenschappen = """["$zaakURL/zaakeigenschappen/1", "$zaakURL/zaakeigenschappen/2"]"""
                ) to "eigenschappen"
                ),
        "a zaak of which the status is not expanded" to
            (zaakJson(expand = "{ $rollenJson, $eigenschappenJson, $zaakinformatieobjectenJson }") to "status")
    ).forEach { (description, jsonAndRelation) ->
        given(description) {
            val (json, relation) = jsonAndRelation

            `when`("it is deserialized") {
                val jsonbException = shouldThrow<JsonbException> {
                    JSONB.fromJson(json, ZaakWithRelations::class.java)
                }

                then("it is refused, so that the missing relation never looks absent") {
                    generateSequence<Throwable>(jsonbException) { it.cause }.last().message shouldContain "'$relation'"
                }
            }
        }
    }

    listOf(
        "a zaak of which the only eigenschap is expanded" to true,
        "a zaak of which the only eigenschap is not expanded" to false
    ).forEach { (description, isExpanded) ->
        given(description) {
            val json = zaakJson(expand = if (isExpanded) "{ $eigenschappenJson }" else "{}")

            `when`("it is deserialized as a zaak with eigenschappen") {
                val deserialize = { JSONB.fromJson(json, ZaakWithEigenschappen::class.java) }

                then("the eigenschap is read, or else the zaak is refused") {
                    if (isExpanded) {
                        deserialize().zaakeigenschappen.single().waarde shouldBe "fakeWaarde"
                    } else {
                        shouldThrow<JsonbException> { deserialize() }
                    }
                }
            }
        }
    }
})
