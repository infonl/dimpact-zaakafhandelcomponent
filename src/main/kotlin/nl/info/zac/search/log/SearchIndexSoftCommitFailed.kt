/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search.log

import nl.info.zac.log.LogEvent

data object SearchIndexSoftCommitFailed : LogEvent(
    "Soft commit of the search index failed, so the search index event waits for a later commit"
)
