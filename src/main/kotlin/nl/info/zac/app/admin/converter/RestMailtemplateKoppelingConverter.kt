/*
 * SPDX-FileCopyrightText: 2022 Atos, 2025 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.app.admin.converter

import nl.info.zac.admin.model.ZaaktypeMailtemplateParameters
import nl.info.zac.app.admin.model.RestMailtemplate
import nl.info.zac.app.admin.model.RestMailtemplateKoppeling
import nl.info.zac.app.admin.model.toMailTemplate
import nl.info.zac.app.admin.model.toRestMailtemplate
import nl.info.zac.exception.InputValidationFailedException

fun ZaaktypeMailtemplateParameters.toRestMailtemplateKoppeling() = RestMailtemplateKoppeling(
    id = id,
    mailtemplate = checkNotNull(mailTemplate) { "Mailtemplate koppeling with id '$id' has no mailtemplate" }
        .toRestMailtemplate()
)

fun RestMailtemplateKoppeling.toZaaktypeMailtemplateParameters(): ZaaktypeMailtemplateParameters {
    // the request body can omit the mailtemplate at runtime despite the non-null type
    val suppliedMailtemplate: RestMailtemplate? = mailtemplate
    return ZaaktypeMailtemplateParameters().apply {
        mailTemplate = (
            suppliedMailtemplate
                ?: throw InputValidationFailedException(message = "Mailtemplate koppeling has no mailtemplate")
            ).toMailTemplate()
    }
}
