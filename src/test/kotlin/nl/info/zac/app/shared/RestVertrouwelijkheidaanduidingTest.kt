/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.shared

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.client.zgw.drc.model.generated.VertrouwelijkheidaanduidingEnum

class RestVertrouwelijkheidaanduidingTest : BehaviorSpec({
    context("Converting a vertrouwelijkheidaanduiding to the enum of the Documenten API") {
        given("a vertrouwelijkheidaanduiding") {
            `when`("it is converted") {
                then("the result is the constant with the same name") {
                    RestVertrouwelijkheidaanduiding.ZEER_GEHEIM.toDrcVertrouwelijkheidaanduidingEnum() shouldBe
                        VertrouwelijkheidaanduidingEnum.ZEER_GEHEIM
                }
            }
        }

        given("no vertrouwelijkheidaanduiding") {
            `when`("it is converted") {
                then("the result is the blank value of the Documenten API") {
                    null.toDrcVertrouwelijkheidaanduidingEnum() shouldBe VertrouwelijkheidaanduidingEnum.EMPTY
                }
            }
        }
    }
})
