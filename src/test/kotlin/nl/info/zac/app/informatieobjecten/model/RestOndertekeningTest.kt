/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.informatieobjecten.model

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.mockk.checkUnnecessaryStub
import nl.info.client.zgw.drc.model.createOndertekening
import nl.info.client.zgw.drc.model.generated.SoortEnum
import java.time.LocalDate

class RestOndertekeningTest : BehaviorSpec({

    afterEach {
        checkUnnecessaryStub()
    }

    given("an ondertekening with a date and a blank soort") {
        val datum = LocalDate.of(2026, 1, 1)
        val ondertekening = createOndertekening(type = SoortEnum.EMPTY, date = datum)

        `when`("it is converted to RestOndertekening") {
            val restOndertekening = ondertekening.toRestOndertekening()

            then("the date is kept, so that the document still counts as signed") {
                restOndertekening shouldBe RestOndertekening(soort = null, datum = datum)
            }
        }
    }
})
