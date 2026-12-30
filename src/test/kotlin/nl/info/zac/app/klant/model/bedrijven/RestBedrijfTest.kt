/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.klant.model.bedrijven

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import nl.info.client.kvk.model.BedrijfType
import nl.info.client.kvk.model.createResultaatItem

class RestBedrijfTest : BehaviorSpec({

    afterEach {
        checkUnnecessaryStub()
    }

    given("KVK search results of which one has a type that ZAC does not know") {
        val resultaatItems = listOf(
            createResultaatItem(kvkNummer = "fakeKvkNummer1", type = "fakeUnknownType"),
            createResultaatItem(kvkNummer = "fakeKvkNummer2", type = "Hoofdvestiging")
        )

        `when`("they are converted to RestBedrijf") {
            val restBedrijven = resultaatItems.map { it.toRestBedrijf() }

            then("all search results are kept and only the unknown type is empty") {
                restBedrijven.map { it.kvkNummer } shouldBe listOf("fakeKvkNummer1", "fakeKvkNummer2")
                restBedrijven.map { it.type } shouldBe listOf(null, BedrijfType.HOOFDVESTIGING)
            }
        }
    }
})
