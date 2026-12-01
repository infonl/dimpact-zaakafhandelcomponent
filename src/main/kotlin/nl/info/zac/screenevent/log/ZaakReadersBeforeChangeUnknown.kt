/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.log

import nl.info.zac.log.LogEvent

class ZaakReadersBeforeChangeUnknown(
    val errorType: String
) : LogEvent("The readers of a zaak before a change of its readers could not be read")
