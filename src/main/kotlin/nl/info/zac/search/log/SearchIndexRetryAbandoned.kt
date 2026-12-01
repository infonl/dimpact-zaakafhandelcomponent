/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search.log

import nl.info.zac.log.LogEvent
import nl.info.zac.search.model.zoekobject.ZoekObjectType

class SearchIndexRetryAbandoned(
    val zoekObjectType: ZoekObjectType,
    val attempts: Int
) : LogEvent("Indexing an object again failed too often, or too many objects wait for it; a reindex brings it up to date")
