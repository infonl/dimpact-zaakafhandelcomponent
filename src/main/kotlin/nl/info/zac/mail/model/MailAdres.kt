/*
 * SPDX-FileCopyrightText: 2022 Atos, 2024 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.mail.model

import jakarta.json.bind.annotation.JsonbProperty
import jakarta.mail.Address
import jakarta.mail.internet.InternetAddress
import nl.info.zac.util.isValidEmail

data class MailAdres(
    @field:JsonbProperty("Email") val email: String,
    @field:JsonbProperty("Name") val name: String?
) {
    init {
        require(isValidEmail(email)) { "The email address is not valid" }
    }

    fun toAddress(): Address = InternetAddress(email, name)

    override fun toString() = "$email ($name)"
}
