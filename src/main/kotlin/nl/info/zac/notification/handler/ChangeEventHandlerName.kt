/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.handler

/**
 * The stored names of the handlers. Renaming one makes stored change events lose the status of that handler.
 */
enum class ChangeEventHandlerName(val code: String) {
    SIGNALERINGEN("signaleringen"),
    PRODUCTAANVRAAG("productaanvraag"),
    INDEXING("indexing"),
    INBOX_DOCUMENTS("inbox-documents"),
    DETACHED_DOCUMENTS("detached-documents"),
    FLOWABLE_PROCESS_DATA("flowable-process-data"),
    ZAAKTYPE("zaaktype"),
    BESLUITTYPE_AND_INFORMATIEOBJECTTYPE("besluittype-and-informatieobjecttype"),
    SCREEN_EVENTS("screen-events");

    companion object {
        fun fromCode(code: String) = entries.single { it.code == code }
    }
}
