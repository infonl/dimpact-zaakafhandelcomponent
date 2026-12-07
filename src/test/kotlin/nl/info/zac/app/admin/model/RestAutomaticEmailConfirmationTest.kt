/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.admin.model

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import nl.info.zac.admin.model.createAutomaticEmailConfirmation
import nl.info.zac.admin.model.createZaaktypeBpmnConfiguration

class RestAutomaticEmailConfirmationTest : BehaviorSpec({
    given("a configuration with stored confirmation email parameters, and changed ones that carry their id") {
        val zaaktypeConfiguration = createZaaktypeBpmnConfiguration().apply {
            zaaktypeEmailParameters = createAutomaticEmailConfirmation(id = 1234L, zaaktypeConfiguration = this)
        }
        val storedEmailParameters = zaaktypeConfiguration.zaaktypeEmailParameters
        val restAutomaticEmailConfirmation = RestAutomaticEmailConfirmation(
            id = 1234L,
            isEnabled = false,
            templateName = "fakeOtherTemplateName",
            emailSender = "GEMEENTE",
            emailReply = "MEDEWERKER"
        )

        `when`("the changed parameters are converted for that configuration") {
            val zaaktypeEmailParameters = restAutomaticEmailConfirmation.toAutomaticEmailConfirmation(
                zaaktypeConfiguration
            )

            then(
                """
                the stored parameters get the changed values, so that a second save updates the stored row instead of
                failing on a new object with the id of that row
                """
            ) {
                with(zaaktypeEmailParameters) {
                    this shouldBeSameInstanceAs storedEmailParameters
                    id shouldBe 1234L
                    isEnabled shouldBe false
                    templateName shouldBe "fakeOtherTemplateName"
                    emailSender shouldBe "GEMEENTE"
                    emailReply shouldBe "MEDEWERKER"
                }
            }
        }
    }

    given(
        """
        a configuration without confirmation email parameters, and the parameters of another zaaktype version,
        including their id
        """
    ) {
        val newVersionConfiguration = createZaaktypeBpmnConfiguration()
        val restAutomaticEmailConfirmation = RestAutomaticEmailConfirmation(
            id = 1234L,
            isEnabled = true,
            templateName = "fakeTemplateName"
        )

        `when`("the parameters are converted for that configuration") {
            val zaaktypeEmailParameters = restAutomaticEmailConfirmation.toAutomaticEmailConfirmation(
                newVersionConfiguration
            )

            then(
                """
                they become new parameters of that configuration without an id, so that storing it creates a new row
                instead of failing on the row of the other version
                """
            ) {
                with(zaaktypeEmailParameters) {
                    id shouldBe null
                    isEnabled shouldBe true
                    templateName shouldBe "fakeTemplateName"
                    zaaktypeConfiguration shouldBeSameInstanceAs newVersionConfiguration
                }
            }
        }
    }
})
