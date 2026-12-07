/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.admin.converter

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import nl.info.zac.app.admin.model.RestMailtemplate
import nl.info.zac.app.admin.model.RestMailtemplateKoppeling
import nl.info.zac.exception.InputValidationFailedException
import nl.info.zac.mailtemplates.model.Mail

class RestMailtemplateKoppelingConverterTest : BehaviorSpec({
    Given("A mailtemplate koppeling without a mailtemplate, as sent by a request body of {}") {
        val restMailtemplateKoppeling = RestMailtemplateKoppeling::class.java.getDeclaredConstructor()
            .newInstance()

        When("converted to zaaktype mailtemplate parameters") {
            val exception = shouldThrow<InputValidationFailedException> {
                restMailtemplateKoppeling.toZaaktypeMailtemplateParameters()
            }

            Then("an input validation exception is thrown, which results in a 400") {
                exception.message shouldBe "Mailtemplate koppeling has no mailtemplate"
            }
        }
    }

    Given("A mailtemplate koppeling with a mailtemplate") {
        val restMailtemplateKoppeling = RestMailtemplateKoppeling(
            mailtemplate = RestMailtemplate(
                mailTemplateNaam = "name",
                onderwerp = "subject",
                body = "body",
                mail = Mail.ZAAK_ALGEMEEN,
                variabelen = emptySet(),
                isDefaultMailtemplate = false
            )
        )

        When("converted to zaaktype mailtemplate parameters") {
            val parameters = restMailtemplateKoppeling.toZaaktypeMailtemplateParameters()

            Then("the mailtemplate is converted") {
                parameters.mailTemplate!!.mailTemplateNaam shouldBe "name"
            }
        }
    }
})
