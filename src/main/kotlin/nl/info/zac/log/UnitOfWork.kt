/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.log

/**
 * One unit of work, such as a REST request, and the log events written during it, for the one [UnitOfWorkCompleted]
 * record that [ZacLogger.withUnitOfWork] writes when it ends. The log events of a unit of work write no record of their
 * own.
 *
 * The code that starts the unit of work sets the fields that describe it, such as [httpStatus]; the log events are
 * added by [ZacLogger] itself.
 */
class UnitOfWork internal constructor(
    val unitOfWorkType: UnitOfWorkType,
    internal val previousUnitOfWork: UnitOfWork?,
    internal val startTime: Long
) {
    var zacVersion: String? = null
    var httpMethod: String? = null
    var path: String? = null
    var httpStatus: Int? = null
    var jobHandlerType: String? = null
    var cdiEventType: String? = null

    /**
     * A failure that the code of the unit of work catches and handles itself, so that it does not end the work that
     * follows, such as later retry rounds. It makes the outcome [Outcome.FAILURE] and is the exception of the record,
     * which keeps the level of its events.
     */
    var caughtFailure: Throwable? = null

    private val loggedEvents = mutableListOf<LoggedEvent>()

    @Synchronized
    internal fun addLoggedEvent(loggedEvent: LoggedEvent) = loggedEvents.add(loggedEvent)

    @Synchronized
    internal fun loggedEvents(): List<LoggedEvent> = loggedEvents.toList()
}

