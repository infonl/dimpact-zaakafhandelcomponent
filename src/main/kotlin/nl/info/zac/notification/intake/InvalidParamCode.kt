/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

/**
 * The codes of an entry in `invalid-params`, as Open Notificaties and the other ZGW APIs use them.
 */
enum class InvalidParamCode(val code: String) {
    REQUIRED("required"),
    INVALID("invalid"),
    PARSE_ERROR("parse_error")
}
