/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.detekt

const val LOG_EVENT_STUB = """
package nl.info.zac.log

abstract class LogEvent(val description: String)
"""

const val LOG_FIELD_NAMES_STUB = """
package nl.info.zac.log

object LogFieldNames {
    const val ZAAK_UUID = "zaakUuid"
    const val ZAAK_IDENTIFICATIE = "zaakIdentificatie"
    const val GROUP_ID = "groupId"
}
"""
