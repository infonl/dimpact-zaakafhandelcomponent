/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.screenevent.event

/**
 * Resource ids of screen events without an object of their own, such as a list. They are part of the OpenAPI spec as
 * the schema `FixedScreenEventResourceId`, so that the frontend subscribes with a generated type.
 */
object FixedScreenEventResourceId {
    const val ZAAKTYPE_CONFIGURATIES = "zaaktype-configuraties"
    const val MAIL_TEMPLATES = "mail-templates"
    const val REFERENTIETABELLEN = "referentietabellen"
    const val BPMN_PROCESS_DEFINITIONS = "bpmn-process-definitions"
    const val INBOX_DOCUMENTEN = "inbox-documenten"
    const val ONTKOPPELDE_DOCUMENTEN = "ontkoppelde-documenten"
    const val INBOX_PRODUCTAANVRAGEN = "inbox-productaanvragen"
}

/**
 * The detail of a [ScreenEventType.SIGNALERING_INSTELLINGEN] event about the settings of a group rather than a user.
 */
const val SIGNALERING_INSTELLINGEN_OF_GROUP = "group"
