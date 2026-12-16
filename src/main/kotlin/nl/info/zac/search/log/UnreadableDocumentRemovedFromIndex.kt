/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.search.log

import nl.info.zac.log.LogEvent

data object UnreadableDocumentRemovedFromIndex : LogEvent(
    "A document whose removal from the search index failed could not be read on the last retry, so it was removed " +
        "without checking whether it is linked to a zaak again"
)
