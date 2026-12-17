/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.log

enum class UnitOfWorkType {
    REST_REQUEST,
    WEBSOCKET_MESSAGE,
    FLOWABLE_JOB,
    CDI_EVENT,
    COROUTINE,
    NOTIFICATION
}
